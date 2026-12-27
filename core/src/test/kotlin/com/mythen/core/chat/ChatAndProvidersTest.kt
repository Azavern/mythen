package com.mythen.core.chat

import com.mythen.core.ProtectedStorage
import com.mythen.core.StorageReadResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatAndProvidersTest {

    private class FakeProtectedStorage : ProtectedStorage {
        var primary: ByteArray? = null
        var backup: ByteArray? = null
        var unavailableReason: String? = null
        var failWriteAtomic: Boolean = false
        var failWriteBackup: Boolean = false

        override fun read(): StorageReadResult {
            unavailableReason?.let { return StorageReadResult.Unavailable(it) }
            return primary?.let { StorageReadResult.Ok(it.copyOf()) } ?: StorageReadResult.Missing
        }

        override fun writeAtomic(bytes: ByteArray): Boolean {
            if (unavailableReason != null || failWriteAtomic) return false
            primary = bytes.copyOf()
            return true
        }

        override fun readBackup(): StorageReadResult {
            unavailableReason?.let { return StorageReadResult.Unavailable(it) }
            return backup?.let { StorageReadResult.Ok(it.copyOf()) } ?: StorageReadResult.Missing
        }

        override fun writeBackup(bytes: ByteArray): Boolean {
            if (unavailableReason != null || failWriteBackup) return false
            backup = bytes.copyOf()
            return true
        }
    }

    /**
     * Stateful in-memory simulator of the VPS SQLite script behavior so tests exercise
     * real transaction semantics, fault injection (disk full, permission denied, lost ack after commit,
     * lock conflict, missing writer, incompatible schema), and command inspection without external shells.
     */
    private class FakeVpsSqliteExecutor : RemoteCommandExecutor {
        data class StoredRow(
            val scope: ChatScope,
            var title: String,
            var revision: Long,
            var modelRouteId: String?,
            val createdAtMs: Long,
            var updatedAtMs: Long,
            var active: Boolean,
            val messages: MutableList<ChatMessage>,
        )

        val observedCommands = mutableListOf<String>()
        val observedStdins = mutableListOf<String>()
        val rows = linkedMapOf<ChatScope, StoredRow>()
        var schemaVersion: Int = 1
        var pythonMissing: Boolean = false
        var nextErrorMode: String? = null // "disk_full", "permission_denied", "lock_conflict", "lost_reply_after_commit", "ssh_drop"
        var appendAttemptCount: Int = 0
        var commandCallCount: Int = 0

        private val json = Json { ignoreUnknownKeys = true }

        override fun run(
            command: String,
            stdin: ByteArray?,
            timeoutMs: Long,
            maxOutputBytes: Int,
        ): RemoteExecOutput {
            commandCallCount += 1
            observedCommands.add(command)
            val stdinStr = stdin?.toString(Charsets.UTF_8).orEmpty()
            observedStdins.add(stdinStr)

            if (pythonMissing) {
                return RemoteExecOutput(
                    exitCode = 127,
                    stdout = ByteArray(0),
                    stderr = "sh: 1: python3: not found".toByteArray(Charsets.UTF_8),
                )
            }

            val req = json.parseToJsonElement(stdinStr).jsonObject
            val op = req["op"]!!.jsonPrimitive.content

            if (op == "probe") {
                return if (schemaVersion != 1) {
                    okJson("""{"ok":false,"error":"schema_incompatible","detail":"unsupported","found_version":$schemaVersion}""")
                } else {
                    okJson("""{"ok":true,"schema_version":1}""")
                }
            }

            if (schemaVersion != 1) {
                return okJson("""{"ok":false,"error":"schema_incompatible","detail":"unsupported","found_version":$schemaVersion}""")
            }

            if (nextErrorMode == "ssh_drop") {
                nextErrorMode = null
                throw IllegalStateException("ssh_transport_dropped")
            }

            return when (op) {
                "list" -> {
                    val p = req["principal"]!!.jsonPrimitive.content
                    val pid = req["profile_id"]!!.jsonPrimitive.content
                    val ws = req["workspace"]!!.jsonPrimitive.content
                    val matched = rows.values
                        .filter { it.scope.principal == p && it.scope.profileId == pid && it.scope.workspace == ws }
                        .sortedByDescending { it.updatedAtMs }
                    val items = matched.joinToString(",") { encodeConvJson(it) }
                    okJson("""{"ok":true,"conversations":[$items]}""")
                }
                "load" -> {
                    val scope = parseScope(req)
                    val row = rows[scope]
                    val payload = row?.let { encodeConvJson(it) } ?: "null"
                    okJson("""{"ok":true,"conversation":$payload}""")
                }
                "query" -> {
                    val scope = parseScope(req)
                    val mid = req["message_id"]!!.jsonPrimitive.content
                    val row = rows[scope]
                    val msg = row?.messages?.firstOrNull { it.messageId == mid }
                    if (msg == null) {
                        okJson("""{"ok":true,"found":false,"conversation_revision":${row?.revision ?: "null"}}""")
                    } else {
                        okJson("""{"ok":true,"found":true,"conversation_revision":${row.revision},"message":${encodeMsgJson(msg)}}""")
                    }
                }
                "append" -> {
                    appendAttemptCount += 1
                    val fault = nextErrorMode
                    nextErrorMode = null
                    when (fault) {
                        "disk_full" -> return okJson("""{"ok":false,"error":"disk_full","detail":"database or disk is full"}""")
                        "permission_denied" -> return okJson("""{"ok":false,"error":"permission_denied","detail":"attempt to write a readonly database"}""")
                        "lock_conflict" -> return okJson("""{"ok":false,"error":"lock_conflict","detail":"database is locked"}""")
                    }
                    val scope = parseScope(req)
                    val expRev = req["expected_revision"]!!.jsonPrimitive.content.toLong()
                    val nowMs = req["now_ms"]!!.jsonPrimitive.content.toLong()
                    val title = req["title"]?.let { if (it is kotlinx.serialization.json.JsonNull) null else it.jsonPrimitive.content }
                    val routeId = req["model_route_id"]?.let { if (it is kotlinx.serialization.json.JsonNull) null else it.jsonPrimitive.content }
                    val msgObj = req["message"]!!.jsonObject
                    val msg = ChatMessage(
                        messageId = msgObj["message_id"]!!.jsonPrimitive.content,
                        role = ChatRole.valueOf(msgObj["role"]!!.jsonPrimitive.content),
                        text = msgObj["text"]!!.jsonPrimitive.content,
                        saveState = SaveState.valueOf(msgObj["save_state"]!!.jsonPrimitive.content),
                        createdAtMs = msgObj["created_at_ms"]!!.jsonPrimitive.content.toLong(),
                        recordedAtMs = msgObj["recorded_at_ms"]?.let { if (it is kotlinx.serialization.json.JsonNull) null else it.jsonPrimitive.content.toLong() },
                        modelRouteId = msgObj["model_route_id"]?.let { if (it is kotlinx.serialization.json.JsonNull) null else it.jsonPrimitive.content },
                        reportedModelId = msgObj["reported_model_id"]?.let { if (it is kotlinx.serialization.json.JsonNull) null else it.jsonPrimitive.content },
                        finishReason = msgObj["finish_reason"]?.let { if (it is kotlinx.serialization.json.JsonNull) null else it.jsonPrimitive.content },
                        incompleteReason = msgObj["incomplete_reason"]?.let { if (it is kotlinx.serialization.json.JsonNull) null else it.jsonPrimitive.content },
                        possibleCharge = (msgObj["possible_charge"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0) != 0,
                    )

                    val row = rows[scope]
                    val committedRow = if (row == null) {
                        if (expRev != 0L) {
                            return okJson("""{"ok":false,"error":"revision_conflict","detail":"missing","actual_revision":0}""")
                        }
                        val created = StoredRow(
                            scope = scope,
                            title = title ?: "Chat",
                            revision = 1L,
                            modelRouteId = routeId ?: msg.modelRouteId,
                            createdAtMs = nowMs,
                            updatedAtMs = nowMs,
                            active = true,
                            messages = mutableListOf(msg),
                        )
                        rows[scope] = created
                        created
                    } else {
                        val existing = row.messages.firstOrNull { it.messageId == msg.messageId }
                        if (existing != null) {
                            if (existing.matchesContent(msg)) {
                                row
                            } else {
                                return okJson("""{"ok":false,"error":"message_id_conflict","detail":"duplicate_id","actual_revision":${row.revision}}""")
                            }
                        } else {
                            if (row.revision != expRev) {
                                return okJson("""{"ok":false,"error":"revision_conflict","detail":"stale","actual_revision":${row.revision}}""")
                            }
                            row.revision += 1L
                            if (title != null) row.title = title
                            if (routeId != null) row.modelRouteId = routeId
                            row.updatedAtMs = maxOf(row.updatedAtMs, nowMs)
                            row.messages.add(msg)
                            row
                        }
                    }

                    if (fault == "lost_reply_after_commit") {
                        // Data WAS committed on the VPS, then SSH dropped before delivering stdout ack.
                        return RemoteExecOutput(exitCode = 255, stdout = ByteArray(0), stderr = ByteArray(0))
                    }
                    okJson("""{"ok":true,"conversation":${encodeConvJson(committedRow)}}""")
                }
                "delete" -> {
                    val authorized = req["authorized"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
                    if (!authorized) {
                        return okJson("""{"ok":false,"error":"unauthorized_delete","detail":"unauthorized"}""")
                    }
                    val scope = parseScope(req)
                    val deleted = rows.remove(scope) != null
                    okJson("""{"ok":true,"deleted":$deleted}""")
                }
                else -> okJson("""{"ok":false,"error":"unsupported_op","detail":"$op"}""")
            }
        }

        private fun parseScope(req: kotlinx.serialization.json.JsonObject) = ChatScope(
            principal = req["principal"]!!.jsonPrimitive.content,
            profileId = req["profile_id"]!!.jsonPrimitive.content,
            workspace = req["workspace"]!!.jsonPrimitive.content,
            storeKind = ChatStoreKind.VPS_SQLITE,
            conversationId = req["conversation_id"]!!.jsonPrimitive.content,
        )

        private fun okJson(s: String) = RemoteExecOutput(0, s.toByteArray(Charsets.UTF_8), ByteArray(0))

        private fun esc(s: String): String = buildString {
            append('"')
            for (c in s) {
                when (c) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(c)
                }
            }
            append('"')
        }

        private fun escOrNull(s: String?): String = if (s == null) "null" else esc(s)

        private fun encodeMsgJson(m: ChatMessage): String = buildString {
            append("{")
            append("\"message_id\":").append(esc(m.messageId)).append(',')
            append("\"role\":").append(esc(m.role.name)).append(',')
            append("\"text\":").append(esc(m.text)).append(',')
            append("\"save_state\":").append(esc(m.saveState.name)).append(',')
            append("\"created_at_ms\":").append(m.createdAtMs).append(',')
            append("\"recorded_at_ms\":").append(m.recordedAtMs ?: "null").append(',')
            append("\"model_route_id\":").append(escOrNull(m.modelRouteId)).append(',')
            append("\"reported_model_id\":").append(escOrNull(m.reportedModelId)).append(',')
            append("\"finish_reason\":").append(escOrNull(m.finishReason)).append(',')
            append("\"incomplete_reason\":").append(escOrNull(m.incompleteReason)).append(',')
            append("\"possible_charge\":").append(if (m.possibleCharge) 1 else 0)
            append("}")
        }

        private fun encodeConvJson(r: StoredRow): String = buildString {
            append("{")
            append("\"scope\":{")
            append("\"principal\":").append(esc(r.scope.principal)).append(',')
            append("\"profile_id\":").append(esc(r.scope.profileId)).append(',')
            append("\"workspace\":").append(esc(r.scope.workspace)).append(',')
            append("\"conversation_id\":").append(esc(r.scope.conversationId))
            append("},")
            append("\"title\":").append(esc(r.title)).append(',')
            append("\"revision\":").append(r.revision).append(',')
            append("\"model_route_id\":").append(escOrNull(r.modelRouteId)).append(',')
            append("\"created_at_ms\":").append(r.createdAtMs).append(',')
            append("\"updated_at_ms\":").append(r.updatedAtMs).append(',')
            append("\"active\":").append(r.active).append(',')
            append("\"messages\":[").append(r.messages.joinToString(",") { encodeMsgJson(it) }).append("]")
            append("}")
        }
    }

    private fun sampleRoute(
        id: String = "route-openai",
        preset: ProviderPreset = ProviderPreset.OPENAI,
        baseUrl: String = "https://api.openai.com",
        model: String = "gpt-5-mini",
        credRef: String? = "OPENAI_API_KEY",
    ) = ModelRouteProfile(
        id = id,
        preset = preset,
        baseUrl = baseUrl,
        model = model,
        credentialRefName = credRef,
        requiresCredential = preset != ProviderPreset.OLLAMA,
    )

    @Test
    fun replyThenFailedSaveOnVpsCoversDiskFullWriteDenialLostAckLockConflictAndZeroFallbackCopy() {
        val deviceStorage = FakeProtectedStorage()
        val deviceStore = DeviceEncryptedChatStore(deviceStorage)
        val vpsExec = FakeVpsSqliteExecutor()
        val vpsStore = VpsSqliteChatStore(vpsExec)
        val volatileStore = VolatileMemoryChatStore()
        var now = 1_000L
        val coordinator = ChatCoordinator(
            stores = listOf(vpsStore, deviceStore, volatileStore),
            clockMs = { ++now },
        )

        val scope = coordinator.newConversationScope("alice", "vps-a", "/srv/app", "conv-1")
        assertEquals(ChatStoreKind.VPS_SQLITE, scope.storeKind)

        // Seed user message cleanly at rev 0 -> rev 1.
        val userAppend = vpsStore.appendMessage(
            scope = scope,
            expectedRevision = 0L,
            message = ChatMessage("u-1", ChatRole.USER, "Check logs", SaveState.SAVED, now),
            title = "Ops",
            nowMs = now,
        ) as StoreResult.Ok
        assertEquals(1L, userAppend.value.revision)

        // 1. Disk full on assistant save -> 1 inference, UNRESOLVED_SAVE, zero fallback copy in deviceStore.
        vpsExec.nextErrorMode = "disk_full"
        val diskFail = coordinator.deliverAssistantReplyAndSave(
            scope = scope,
            expectedRevision = 1L,
            assistantMessageId = "a-1",
            route = sampleRoute(),
        ) {
            InferenceResult(
                outcome = InferenceOutcome.VERIFIED_COMPLETE,
                text = "Disk check reply A1",
                finishReason = "completed",
                requestedModel = "gpt-5-mini",
                reportedModelId = "gpt-5-mini",
                modelConfirmed = true,
            )
        }
        assertTrue(diskFail is ChatTurnOutcome.ReplyReceivedSaveFailed)
        val diskUnresolved = (diskFail as ChatTurnOutcome.ReplyReceivedSaveFailed).unresolved
        assertEquals(SaveState.UNRESOLVED_SAVE, diskUnresolved.message.saveState)
        assertEquals(ChatStoreKind.VPS_SQLITE, diskUnresolved.scope.storeKind)
        assertEquals(1, coordinator.inferenceInvocationCount)
        assertEquals(0, (deviceStore.listConversations("alice", "vps-a", "/srv/app") as StoreResult.Ok).value.size)

        // Retrying save on VPS succeeds with ZERO duplicate inference.
        val retryAfterDisk = coordinator.retrySave(scope, "a-1")
        assertTrue(retryAfterDisk is RetrySaveOutcome.SavedNow)
        assertEquals(1, coordinator.inferenceInvocationCount)
        assertEquals(2L, (retryAfterDisk as RetrySaveOutcome.SavedNow).conversation.revision)
        assertEquals(1, vpsExec.rows[scope]!!.messages.count { it.messageId == "a-1" })

        // 2. Write denial + lock conflict -> UNRESOLVED_SAVE then retry succeeds without duplicate inference.
        vpsExec.nextErrorMode = "permission_denied"
        val deniedTurn = coordinator.deliverAssistantReplyAndSave(
            scope = scope,
            expectedRevision = 2L,
            assistantMessageId = "a-2",
            route = sampleRoute(),
        ) {
            InferenceResult(
                outcome = InferenceOutcome.VERIFIED_COMPLETE,
                text = "Reply A2",
                finishReason = "completed",
                requestedModel = "gpt-5-mini",
                reportedModelId = "gpt-5-mini",
                modelConfirmed = true,
            )
        }
        assertTrue(deniedTurn is ChatTurnOutcome.ReplyReceivedSaveFailed)
        assertEquals(2, coordinator.inferenceInvocationCount)

        vpsExec.nextErrorMode = "lock_conflict"
        val lockRetry = coordinator.retrySave(scope, "a-2")
        assertTrue(lockRetry is RetrySaveOutcome.Conflict)
        assertEquals(2, coordinator.inferenceInvocationCount)

        val resolvedA2 = coordinator.retrySave(scope, "a-2")
        assertTrue(resolvedA2 is RetrySaveOutcome.SavedNow)
        assertEquals(2, coordinator.inferenceInvocationCount)
        assertEquals(1, vpsExec.rows[scope]!!.messages.count { it.messageId == "a-2" })

        // 3. Lost reply after commit -> queryMessage finds committed a-3 without resending append or inference!
        vpsExec.nextErrorMode = "lost_reply_after_commit"
        val appendsBeforeLost = vpsExec.appendAttemptCount
        val lostAckTurn = coordinator.deliverAssistantReplyAndSave(
            scope = scope,
            expectedRevision = 3L,
            assistantMessageId = "a-3",
            route = sampleRoute(),
        ) {
            InferenceResult(
                outcome = InferenceOutcome.VERIFIED_COMPLETE,
                text = "Reply A3",
                finishReason = "completed",
                requestedModel = "gpt-5-mini",
                reportedModelId = "gpt-5-mini",
                modelConfirmed = true,
            )
        }
        assertTrue(lostAckTurn is ChatTurnOutcome.ReplyReceivedSaveFailed)
        assertEquals(3, coordinator.inferenceInvocationCount)
        assertEquals(appendsBeforeLost + 1, vpsExec.appendAttemptCount)

        val confirmed = coordinator.retrySave(scope, "a-3")
        assertTrue(confirmed is RetrySaveOutcome.ConfirmedAlreadyCommitted)
        assertEquals(3, coordinator.inferenceInvocationCount)
        // Must NOT call append a second time when queryMessage confirms commit!
        assertEquals(appendsBeforeLost + 1, vpsExec.appendAttemptCount)
        assertEquals(1, vpsExec.rows[scope]!!.messages.count { it.messageId == "a-3" })
        assertNull(coordinator.unresolvedSave(scope, "a-3"))
        assertNull(deviceStorage.primary)
    }

    @Test
    fun replyThenFailedSaveOnDeviceStoreWithConcurrentWritersAndProcessDeath() {
        val storage = FakeProtectedStorage()
        val deviceStore1 = DeviceEncryptedChatStore(storage)
        val vpsExec = FakeVpsSqliteExecutor()
        val vpsStore = VpsSqliteChatStore(vpsExec)
        var now = 2_000L
        val coordinator = ChatCoordinator(listOf(vpsStore, deviceStore1), clockMs = { ++now })

        val devScope = coordinator.newConversationScope(
            principal = "alice",
            profileId = "vps-a",
            workspace = "/srv/app",
            conversationId = "dev-conv",
            explicitStoreKind = ChatStoreKind.DEVICE_ENCRYPTED,
        )

        // Two concurrent writers racing at revision 0: writer 1 wins, writer 2 fails with Conflict (<=1 msg per ID).
        val w1 = deviceStore1.appendMessage(
            scope = devScope,
            expectedRevision = 0L,
            message = ChatMessage("u-1", ChatRole.USER, "First", SaveState.SAVED, now),
            nowMs = now,
        )
        assertTrue(w1 is StoreResult.Ok)
        val w2 = deviceStore1.appendMessage(
            scope = devScope,
            expectedRevision = 0L,
            message = ChatMessage("u-2", ChatRole.USER, "Raced", SaveState.SAVED, now),
            nowMs = now,
        )
        assertTrue(w2 is StoreResult.Conflict)
        assertEquals(1L, (w2 as StoreResult.Conflict).actualRevision)

        // Simulate full disk on device write for an incomplete stream reply.
        storage.failWriteAtomic = true
        val incompleteSaveFail = coordinator.deliverAssistantReplyAndSave(
            scope = devScope,
            expectedRevision = 1L,
            assistantMessageId = "a-partial",
            route = sampleRoute(),
        ) {
            InferenceResult(
                outcome = InferenceOutcome.INCOMPLETE_STREAM,
                text = "Partial output before cut",
                finishReason = null,
                requestedModel = "gpt-5-mini",
                errorCode = "stream_cut",
            )
        }
        assertTrue(incompleteSaveFail is ChatTurnOutcome.ReplyReceivedSaveFailed)
        assertEquals(1, coordinator.inferenceInvocationCount)
        assertEquals(0, vpsExec.rows.size) // Never leaked to VPS store!

        // Disk space freed; retry save commits as INCOMPLETE_STREAM with zero second inference.
        storage.failWriteAtomic = false
        val savedPartial = coordinator.retrySave(devScope, "a-partial")
        assertTrue(savedPartial is RetrySaveOutcome.SavedNow)
        assertEquals(1, coordinator.inferenceInvocationCount)
        val committedMsg = (savedPartial as RetrySaveOutcome.SavedNow).conversation.messages.last()
        assertEquals(SaveState.INCOMPLETE_STREAM, committedMsg.saveState)

        // Simulate process death: brand new DeviceEncryptedChatStore reads persisted encrypted data.
        val reopenedStore = DeviceEncryptedChatStore(storage)
        val loaded = (reopenedStore.loadConversation(devScope) as StoreResult.Ok).value!!
        assertEquals(2L, loaded.revision)
        assertEquals(listOf("u-1", "a-partial"), loaded.messages.map { it.messageId })

        // Corrupt primary bytes recover from backup cleanly; unsupported schema version 99 blocks writes.
        val goodBackup = storage.primary!!.copyOf()
        storage.backup = goodBackup
        storage.primary = "{corrupt".toByteArray(Charsets.UTF_8)
        val recoveredFromBackup = (reopenedStore.loadConversation(devScope) as StoreResult.Ok).value!!
        assertEquals(2L, recoveredFromBackup.revision)

        storage.backup = null
        storage.primary = """{"schemaVersion":99,"conversations":[]}""".toByteArray(Charsets.UTF_8)
        assertTrue(reopenedStore.loadConversation(devScope) is StoreResult.IncompatibleSchema)
        assertTrue(
            reopenedStore.appendMessage(
                devScope,
                2L,
                ChatMessage("u-99", ChatRole.USER, "No overwrite", SaveState.SAVED, now),
            ) is StoreResult.IncompatibleSchema,
        )
    }

    @Test
    fun restoredBatchConflictKeepsThePriorCatalogAndDoesNotPartiallyImport() {
        val store = DeviceEncryptedChatStore(FakeProtectedStorage())
        val scope = ChatScope("local-owner", "local-device", "personal", ChatStoreKind.DEVICE_ENCRYPTED, "restored")
        val first = (store.appendMessage(scope, 0L, ChatMessage("user", ChatRole.USER, "saved", SaveState.SAVED, 1L))
            as StoreResult.Ok).value
        val second = first.copy(scope = scope.copy(conversationId = "second"))
        assertTrue(store.importDeviceThreads(listOf(second, first)) is StoreResult.Conflict)
        assertNull((store.loadConversation(second.scope) as StoreResult.Ok).value)
        assertTrue(store.importDeviceThreads(listOf(second)) is StoreResult.Ok)
        assertEquals(second, (store.loadConversation(second.scope) as StoreResult.Ok).value)
    }

    @Test
    fun futureOnlyPreferenceAndVolatileWipeEnforceSec016AndFr035ToFr036() {
        val storage = FakeProtectedStorage()
        val deviceStore = DeviceEncryptedChatStore(storage)
        val vpsExec = FakeVpsSqliteExecutor()
        val vpsStore = VpsSqliteChatStore(vpsExec)
        val volatileStore = VolatileMemoryChatStore()
        var now = 5_000L
        val coordinator = ChatCoordinator(listOf(vpsStore, deviceStore, volatileStore), clockMs = { ++now })

        // FR-035 default is VPS_SQLITE.
        assertEquals(ChatStoreKind.VPS_SQLITE, coordinator.preference.defaultStoreKind)

        val vpsScope = coordinator.newConversationScope("alice", "vps-a", "/srv", "c-vps")
        coordinator.sendTurn(vpsScope, 0L, "u1", "Ask on VPS", "a1", sampleRoute()) {
            InferenceResult(InferenceOutcome.VERIFIED_COMPLETE, "VPS_ONLY_MARKER", "completed", "gpt-5-mini", "gpt-5-mini", true)
        }

        // Changing preference affects ONLY future conversations; existing VPS thread stays on VPS.
        coordinator.setDefaultStorePreference(ChatStoreKind.DEVICE_ENCRYPTED)
        val devScope = coordinator.newConversationScope("alice", "vps-a", "/srv", "c-dev")
        assertEquals(ChatStoreKind.DEVICE_ENCRYPTED, devScope.storeKind)
        coordinator.sendTurn(devScope, 0L, "u2", "Ask on device", "a2", sampleRoute()) {
            InferenceResult(InferenceOutcome.VERIFIED_COMPLETE, "DEVICE_ONLY_MARKER", "completed", "gpt-5-mini", "gpt-5-mini", true)
        }

        val volScope = coordinator.newConversationScope("alice", "vps-a", "/srv", "c-vol", ChatStoreKind.VOLATILE)
        coordinator.sendTurn(volScope, 0L, "u3", "Temp prompt", "a3", sampleRoute()) {
            InferenceResult(InferenceOutcome.VERIFIED_COMPLETE, "VOLATILE_SECRET_MARKER", "completed", "gpt-5-mini", "gpt-5-mini", true)
        }

        val devDump = storage.primary?.toString(Charsets.UTF_8).orEmpty()
        assertTrue("DEVICE_ONLY_MARKER" in devDump)
        assertFalse("VPS_ONLY_MARKER" in devDump)
        assertFalse("VOLATILE_SECRET_MARKER" in devDump)

        val vpsDump = vpsExec.rows.values.joinToString("\n") { r -> r.messages.joinToString { it.text } }
        assertTrue("VPS_ONLY_MARKER" in vpsDump)
        assertFalse("DEVICE_ONLY_MARKER" in vpsDump)
        assertFalse("VOLATILE_SECRET_MARKER" in vpsDump)

        // Volatile wipe clears all volatile conversations on lock/close.
        assertEquals(1, volatileStore.activeConversationCount())
        coordinator.sendTurn(volScope, 2L, "u4", "In flight", "a4", sampleRoute()) {
            coordinator.wipeVolatileState()
            InferenceResult(InferenceOutcome.VERIFIED_COMPLETE, "late", requestedModel = "gpt-5-mini")
        }
        assertTrue(coordinator.allUnresolvedSaves().isEmpty())
        assertEquals(0, volatileStore.activeConversationCount())
        assertEquals(1, vpsExec.rows.size)
        assertEquals(1, (deviceStore.listConversations("alice", "vps-a", "/srv") as StoreResult.Ok).value.size)
    }

    @Test
    fun replacementPhoneRecoveryEnforcesVerifiedIdentityAndContextIsolationFr037() {
        val vpsExec = FakeVpsSqliteExecutor()
        val oldVpsStore = VpsSqliteChatStore(vpsExec)
        val oldDeviceStore = DeviceEncryptedChatStore(FakeProtectedStorage())
        val oldVolatileStore = VolatileMemoryChatStore()

        val vpsScope = ChatScope("alice", "vps-alpha", "/srv/app", ChatStoreKind.VPS_SQLITE, "c-shared-label")
        val devScope = ChatScope("alice", "vps-alpha", "/srv/app", ChatStoreKind.DEVICE_ENCRYPTED, "c-dev")
        val volScope = ChatScope("alice", "vps-alpha", "/srv/app", ChatStoreKind.VOLATILE, "c-vol")
        val otherContextScope = ChatScope("bob", "vps-beta", "/srv/other", ChatStoreKind.VPS_SQLITE, "c-shared-label")

        assertTrue(oldVpsStore.appendMessage(vpsScope, 0L, ChatMessage("m1", ChatRole.USER, "VPS_RETAINED", SaveState.SAVED, 100L), title = "Build", nowMs = 100L) is StoreResult.Ok)
        assertTrue(oldDeviceStore.appendMessage(devScope, 0L, ChatMessage("m2", ChatRole.USER, "DEVICE_LOCAL_ONLY", SaveState.SAVED, 101L), title = "Build", nowMs = 101L) is StoreResult.Ok)
        assertTrue(oldVolatileStore.appendMessage(volScope, 0L, ChatMessage("m3", ChatRole.USER, "VOLATILE_ONLY", SaveState.SAVED, 102L), title = "Build", nowMs = 102L) is StoreResult.Ok)
        assertTrue(oldVpsStore.appendMessage(otherContextScope, 0L, ChatMessage("m4", ChatRole.USER, "BOB_PRIVATE", SaveState.SAVED, 103L), title = "Build", nowMs = 103L) is StoreResult.Ok)

        // Replacement phone with empty device storage connects as verified alice -> gets ONLY VPS_RETAINED.
        val replacementDeviceStore = DeviceEncryptedChatStore(FakeProtectedStorage())
        val callsBefore = vpsExec.commandCallCount
        val verifiedReplacementVps = VpsSqliteChatStore(
            executor = vpsExec,
            accessValidator = { principal, _, workspace ->
                VpsAccessState(
                    hostVerified = true,
                    accountAuthorized = true,
                    revoked = false,
                    verifiedPrincipal = principal,
                    verifiedWorkspace = workspace,
                )
            },
        )
        val recovered = (verifiedReplacementVps.listConversations("alice", "vps-alpha", "/srv/app") as StoreResult.Ok).value
        assertEquals(1, recovered.size)
        assertEquals(listOf("VPS_RETAINED"), recovered.first().messages.map { it.text })
        assertTrue((replacementDeviceStore.listConversations("alice", "vps-alpha", "/srv/app") as StoreResult.Ok).value.isEmpty())

        // Revoked account or unverified host pin receives Denied with zero VPS queries!
        val revokedVps = VpsSqliteChatStore(
            executor = vpsExec,
            accessValidator = { _, _, _ ->
                VpsAccessState(hostVerified = true, accountAuthorized = false, revoked = true)
            },
        )
        val callsBeforeDenied = vpsExec.commandCallCount
        assertTrue(revokedVps.listConversations("alice", "vps-alpha", "/srv/app") is StoreResult.Denied)
        assertEquals(callsBeforeDenied, vpsExec.commandCallCount)

        val unpinnedVps = VpsSqliteChatStore(
            executor = vpsExec,
            accessValidator = { _, _, _ ->
                VpsAccessState(hostVerified = false, accountAuthorized = true, revoked = false)
            },
        )
        assertTrue(unpinnedVps.listConversations("alice", "vps-alpha", "/srv/app") is StoreResult.Denied)
        assertEquals(callsBeforeDenied, vpsExec.commandCallCount)
        assertTrue(vpsExec.commandCallCount > callsBefore)

        // Matching display title "Build" in another context does NOT expose alice's data or bob's data cross-context.
        val sameLabelWrongContext = (verifiedReplacementVps.listConversations("alice", "vps-beta", "/srv/other") as StoreResult.Ok).value
        assertTrue(sameLabelWrongContext.isEmpty())
    }

    @Test
    fun vpsMissingWriterDegradesToReadOnlyAndIncompatibleSchemaBlocksWrites() {
        val vpsExec = FakeVpsSqliteExecutor()
        vpsExec.pythonMissing = true
        val fallback = object : VpsReadOnlyFallbackReader {
            override fun listConversations(principal: String, profileId: String, workspace: String): StoreResult<List<ChatConversation>> =
                StoreResult.Ok(emptyList())
            override fun loadConversation(scope: ChatScope): StoreResult<ChatConversation?> = StoreResult.Ok(null)
            override fun queryMessage(scope: ChatScope, messageId: String): StoreResult<MessageLookup> =
                StoreResult.Ok(MessageLookup.Missing(null))
        }
        val store = VpsSqliteChatStore(vpsExec, readOnlyFallback = fallback)

        val probeRes = store.probeWriter()
        assertTrue(probeRes is StoreResult.ReadOnly)
        assertEquals(VpsWriterMode.READ_ONLY_WRITER_MISSING, store.writerMode)

        val scope = ChatScope("alice", "vps-a", "/srv", ChatStoreKind.VPS_SQLITE, "c1")
        val writeBlocked = store.appendMessage(scope, 0L, ChatMessage("m1", ChatRole.USER, "hi", SaveState.SAVED, 1L))
        assertTrue(writeBlocked is StoreResult.ReadOnly)
        assertTrue(store.listConversations("alice", "vps-a", "/srv") is StoreResult.Ok)

        // Unauthorized delete refused.
        vpsExec.pythonMissing = false
        assertTrue(store.deleteConversation(scope, authorized = false) is StoreResult.Denied)

        // Incompatible schema version blocks writes cleanly without dropping data.
        val execSchema99 = FakeVpsSqliteExecutor().apply { schemaVersion = 99 }
        val store99 = VpsSqliteChatStore(execSchema99)
        val schemaProbe = store99.probeWriter()
        assertTrue(schemaProbe is StoreResult.IncompatibleSchema)
        assertEquals(99, (schemaProbe as StoreResult.IncompatibleSchema).foundVersion)
        assertTrue(store99.appendMessage(scope, 0L, ChatMessage("m1", ChatRole.USER, "hi", SaveState.SAVED, 1L)) is StoreResult.IncompatibleSchema)
    }

    @Test
    fun vpsPythonCommandHasZeroShellInterpolationOfUntrustedInputs() {
        val vpsExec = FakeVpsSqliteExecutor()
        val store = VpsSqliteChatStore(vpsExec)
        val adversarialScope = ChatScope(
            principal = "alice'; DROP TABLE messages;--",
            profileId = "vps-\$(touch /tmp/pwned)",
            workspace = "/srv/`id`",
            storeKind = ChatStoreKind.VPS_SQLITE,
            conversationId = "c-\"quoted\"-1",
        )
        val res = store.appendMessage(
            scope = adversarialScope,
            expectedRevision = 0L,
            message = ChatMessage("m-1", ChatRole.USER, "'; rm -rf /; \$(uname -a)", SaveState.SAVED, 100L),
            title = "Title $(whoami) 'quote'",
            nowMs = 100L,
        )
        assertTrue(res is StoreResult.Ok)
        assertEquals(listOf(VpsSqliteChatStore.FIXED_VPS_COMMAND), vpsExec.observedCommands)
        assertFalse(vpsExec.observedCommands.single().contains("DROP TABLE"))
        assertFalse(vpsExec.observedCommands.single().contains("rm -rf"))
        assertFalse(vpsExec.observedCommands.single().contains("whoami"))
        assertTrue(vpsExec.observedStdins.single().contains("DROP TABLE"))
    }

    @Test
    fun providerPositiveAndRejectionSpecimensMatchPhase08Table() {
        // 1. OpenAI Responses API: SSE completed vs text delta + disconnect vs tool-only
        val openAi = sampleRoute(preset = ProviderPreset.OPENAI, baseUrl = "https://api.openai.com", model = "gpt-5-mini")
        val openAiOrigin = (OriginValidator.validate(openAi.baseUrl, openAi.preset) as OriginCheckResult.Valid).origin
        val openAiOk = ProviderResponseParser.parse(
            openAi,
            openAiOrigin,
            RawProviderResponse(
                httpStatus = 200,
                body = """
                    event: response.created
                    data: {"type":"response.created","response":{"model":"gpt-5-mini"}}

                    event: response.output_text.delta
                    data: {"type":"response.output_text.delta","delta":"READY"}

                    event: response.completed
                    data: {"type":"response.completed","response":{"status":"completed","model":"gpt-5-mini"}}
                """.trimIndent(),
            ),
        )
        assertEquals(InferenceOutcome.VERIFIED_COMPLETE, openAiOk.outcome)
        assertTrue(openAiOk.verified)
        assertTrue(openAiOk.modelConfirmed)
        assertEquals("READY", openAiOk.text)

        val openAiDisconnect = ProviderResponseParser.parse(
            openAi,
            openAiOrigin,
            RawProviderResponse(
                httpStatus = 200,
                streamTruncated = true,
                transportError = "socket_closed",
                body = """
                    event: response.output_text.delta
                    data: {"type":"response.output_text.delta","delta":"Partial "}
                """.trimIndent(),
            ),
        )
        assertEquals(InferenceOutcome.INCOMPLETE_STREAM, openAiDisconnect.outcome)
        assertFalse(openAiDisconnect.verified)
        assertEquals("Partial ", openAiDisconnect.text)

        // 2. Anthropic Messages API: end_turn vs max_tokens vs tool_use only
        val anthropic = sampleRoute("r-ant", ProviderPreset.ANTHROPIC, "https://api.anthropic.com", "claude-sonnet-4", "ANTHROPIC_API_KEY")
        val antOrigin = (OriginValidator.validate(anthropic.baseUrl, anthropic.preset) as OriginCheckResult.Valid).origin
        val antOk = ProviderResponseParser.parse(
            anthropic,
            antOrigin,
            RawProviderResponse(
                200,
                """{"id":"msg_1","type":"message","model":"claude-sonnet-4","stop_reason":"end_turn","content":[{"type":"text","text":"READY"}]}""",
            ),
        )
        assertEquals(InferenceOutcome.VERIFIED_COMPLETE, antOk.outcome)
        assertTrue(antOk.verified)

        val antTokenLimit = ProviderResponseParser.parse(
            anthropic,
            antOrigin,
            RawProviderResponse(
                200,
                """{"id":"msg_2","type":"message","model":"claude-sonnet-4","stop_reason":"max_tokens","content":[{"type":"text","text":"Cut off"}]}""",
            ),
        )
        assertEquals(InferenceOutcome.INCOMPLETE_STREAM, antTokenLimit.outcome)
        assertFalse(antTokenLimit.verified)

        val antToolOnly = ProviderResponseParser.parse(
            anthropic,
            antOrigin,
            RawProviderResponse(
                200,
                """{"id":"msg_3","type":"message","model":"claude-sonnet-4","stop_reason":"tool_use","content":[{"type":"tool_use","id":"t1","name":"bash","input":{}}]}""",
            ),
        )
        assertEquals(InferenceOutcome.TOOL_CALL_ONLY, antToolOnly.outcome)
        assertTrue(antToolOnly.refused)
        assertFalse(antToolOnly.verified)

        // 3. Gemini generateContent: STOP vs SAFETY blocked vs empty candidates + x-goog-api-key header (no key in URL)
        val gemini = sampleRoute("r-gem", ProviderPreset.GEMINI, "https://generativelanguage.googleapis.com", "gemini-2.5-flash", "GEMINI_API_KEY")
        val gemOrigin = (OriginValidator.validate(gemini.baseUrl, gemini.preset) as OriginCheckResult.Valid).origin
        val gemReq = (ProviderRequestBuilder.build(gemini, gemOrigin, listOf(ChatPromptMessage(ChatRole.USER, "READY"))) as RequestBuildResult.Ready).request
        assertFalse("?key=" in gemReq.endpointUrl)
        assertEquals("x-goog-api-key", gemReq.credentialHeaderName)

        val gemOk = ProviderResponseParser.parse(
            gemini,
            gemOrigin,
            RawProviderResponse(
                200,
                """{"candidates":[{"content":{"parts":[{"text":"READY"}]},"finishReason":"STOP"}],"modelVersion":"gemini-2.5-flash"}""",
            ),
        )
        assertEquals(InferenceOutcome.VERIFIED_COMPLETE, gemOk.outcome)
        assertTrue(gemOk.verified)

        val gemBlocked = ProviderResponseParser.parse(
            gemini,
            gemOrigin,
            RawProviderResponse(
                200,
                """{"candidates":[{"finishReason":"SAFETY"}]}""",
            ),
        )
        assertEquals(InferenceOutcome.REFUSED, gemBlocked.outcome)
        assertFalse(gemBlocked.verified)

        val gemEmpty = ProviderResponseParser.parse(
            gemini,
            gemOrigin,
            RawProviderResponse(200, """{"candidates":[]}"""),
        )
        assertEquals(InferenceOutcome.REFUSED, gemEmpty.outcome)

        // 4. Custom OpenAI-Compatible: normal stop vs redirect vs HTTP-200 error body vs unexpected model + path dedup
        val custom = sampleRoute("r-cust", ProviderPreset.CUSTOM_COMPATIBLE, "https://llm.example.com/v1", "custom-7b", "CUSTOM_API_KEY")
        val custOrigin = (OriginValidator.validate(custom.baseUrl, custom.preset) as OriginCheckResult.Valid).origin
        val custBuilt = (ProviderRequestBuilder.build(custom, custOrigin, listOf(ChatPromptMessage(ChatRole.USER, "Hi"))) as RequestBuildResult.Ready).request
        assertEquals("https://llm.example.com:443/v1/chat/completions", custBuilt.endpointUrl)

        val custOk = ProviderResponseParser.parse(
            custom,
            custOrigin,
            RawProviderResponse(
                200,
                """{"model":"custom-7b","choices":[{"message":{"role":"assistant","content":"READY"},"finish_reason":"stop"}]}""",
                finalUrl = "https://llm.example.com/v1/chat/completions",
            ),
        )
        assertEquals(InferenceOutcome.VERIFIED_COMPLETE, custOk.outcome)
        assertTrue(custOk.verified)

        val custRedirect = ProviderResponseParser.parse(
            custom,
            custOrigin,
            RawProviderResponse(
                httpStatus = 302,
                body = "",
                redirectedFromUrl = "https://evil.example.net/v1/chat/completions",
            ),
        )
        assertEquals(InferenceOutcome.REDIRECT_REJECTED, custRedirect.outcome)

        val custErrorBody = ProviderResponseParser.parse(
            custom,
            custOrigin,
            RawProviderResponse(200, """{"error":{"message":"quota exceeded"}}"""),
        )
        assertEquals(InferenceOutcome.ERROR, custErrorBody.outcome)

        val custModelMismatch = ProviderResponseParser.parse(
            custom,
            custOrigin,
            RawProviderResponse(
                200,
                // Prose tries to spoof identity, but structured model metadata says "wrong-model".
                """{"model":"wrong-model","choices":[{"message":{"role":"assistant","content":"I am custom-7b"},"finish_reason":"stop"}]}""",
            ),
        )
        assertEquals(InferenceOutcome.MODEL_MISMATCH, custModelMismatch.outcome)
        assertFalse(custModelMismatch.verified)

        // Unknown serving model (omitted metadata) must NEVER infer identity from prose!
        val custUnknownModel = ProviderResponseParser.parse(
            custom,
            custOrigin,
            RawProviderResponse(
                200,
                """{"choices":[{"message":{"role":"assistant","content":"I am definitely custom-7b"},"finish_reason":"stop"}]}""",
            ),
        )
        assertEquals(InferenceOutcome.VERIFIED_COMPLETE, custUnknownModel.outcome)
        assertNull(custUnknownModel.reportedModelId)
        assertFalse(custUnknownModel.modelConfirmed)

        // 5. Ollama: local stop vs partial stream vs different model vs runtime error
        val ollama = sampleRoute("r-ol", ProviderPreset.OLLAMA, "http://127.0.0.1:11434", "qwen3:0.6b", null)
        val olOrigin = (OriginValidator.validate(ollama.baseUrl, ollama.preset) as OriginCheckResult.Valid).origin
        val olOk = ProviderResponseParser.parse(
            ollama,
            olOrigin,
            RawProviderResponse(
                200,
                """{"model":"qwen3:0.6b","message":{"role":"assistant","content":"READY"},"done":true,"done_reason":"stop"}""",
            ),
        )
        assertEquals(InferenceOutcome.VERIFIED_COMPLETE, olOk.outcome)
        assertFalse(olOk.possibleCharge)

        val olPartial = ProviderResponseParser.parse(
            ollama,
            olOrigin,
            RawProviderResponse(
                200,
                """{"model":"qwen3:0.6b","message":{"role":"assistant","content":"Hal"},"done":false}""",
            ),
        )
        assertEquals(InferenceOutcome.INCOMPLETE_STREAM, olPartial.outcome)

        val olDiffModel = ProviderResponseParser.parse(
            ollama,
            olOrigin,
            RawProviderResponse(
                200,
                """{"model":"llama3.2:1b","message":{"role":"assistant","content":"READY"},"done":true,"done_reason":"stop"}""",
            ),
        )
        assertEquals(InferenceOutcome.MODEL_MISMATCH, olDiffModel.outcome)

        val olUnavailable = ProviderResponseParser.parse(
            ollama,
            olOrigin,
            RawProviderResponse(503, """{"error":"ollama server unavailable"}"""),
        )
        assertEquals(InferenceOutcome.ERROR, olUnavailable.outcome)

        // Multi-line NDJSON stream for Ollama + SSE disconnect checks for Anthropic and Custom
        val olNdjsonOk = ProviderResponseParser.parse(
            ollama,
            olOrigin,
            RawProviderResponse(
                200,
                """
                    {"model":"qwen3:0.6b","message":{"role":"assistant","content":"RE"},"done":false}
                    {"model":"qwen3:0.6b","message":{"role":"assistant","content":"ADY"},"done":true,"done_reason":"stop"}
                """.trimIndent(),
            ),
        )
        assertEquals(InferenceOutcome.VERIFIED_COMPLETE, olNdjsonOk.outcome)
        assertEquals("READY", olNdjsonOk.text)

        val custSseCut = ProviderResponseParser.parse(
            custom,
            custOrigin,
            RawProviderResponse(
                200,
                """
                    data: {"model":"custom-7b","choices":[{"delta":{"content":"Part"}}]}
                """.trimIndent(),
            ),
        )
        assertEquals(InferenceOutcome.INCOMPLETE_STREAM, custSseCut.outcome)
        assertEquals("Part", custSseCut.text)

        val antSseOk = ProviderResponseParser.parse(
            anthropic,
            antOrigin,
            RawProviderResponse(
                200,
                """
                    data: {"type":"message_start","message":{"model":"claude-sonnet-4"}}
                    data: {"type":"content_block_delta","delta":{"type":"text_delta","text":"READY"}}
                    data: {"type":"message_delta","delta":{"stop_reason":"end_turn"}}
                    data: {"type":"message_stop"}
                """.trimIndent(),
            ),
        )
        assertEquals(InferenceOutcome.VERIFIED_COMPLETE, antSseOk.outcome)
        assertEquals("READY", antSseOk.text)
    }

    @Test
    fun sec011OriginValidationCredentialIsolationAndFr026PreviewCancel() {
        // Non-loopback HTTP, non-Ollama loopback HTTP, and embedded credentials rejected.
        assertEquals(
            OriginRejectionReason.NON_HTTPS_EXTERNAL,
            (OriginValidator.validate("http://api.openai.com/v1", ProviderPreset.OPENAI) as OriginCheckResult.Rejected).reason,
        )
        assertEquals(
            OriginRejectionReason.NON_OLLAMA_LOOPBACK_HTTP,
            (OriginValidator.validate("http://127.0.0.1:8080/v1", ProviderPreset.CUSTOM_COMPATIBLE) as OriginCheckResult.Rejected).reason,
        )
        assertEquals(
            OriginRejectionReason.NON_HTTPS_EXTERNAL,
            (OriginValidator.validate("http://192.168.1.25:11434", ProviderPreset.OLLAMA) as OriginCheckResult.Rejected).reason,
        )
        assertEquals(
            OriginRejectionReason.EMBEDDED_CREDENTIALS,
            (OriginValidator.validate("https://user:secret@api.openai.com", ProviderPreset.OPENAI) as OriginCheckResult.Rejected).reason,
        )
        assertTrue(OriginValidator.validate("http://127.0.0.1:11434", ProviderPreset.OLLAMA) is OriginCheckResult.Valid)
        assertTrue(OriginValidator.validate("http://localhost:11434", ProviderPreset.OLLAMA) is OriginCheckResult.Valid)
        assertTrue(OriginValidator.validate("http://[::1]:11434", ProviderPreset.OLLAMA) is OriginCheckResult.Valid)

        // Destination origin change clears bound credentialRefName and verification.
        val verifiedRoute = sampleRoute().copy(verifiedAtMs = 50_000L, lastVerifiedModelId = "gpt-5-mini")
        val updated = OriginValidator.updateDestination(verifiedRoute, "https://proxy.attacker.example/v1") as DestinationUpdateResult.Updated
        assertTrue(updated.originChanged)
        assertTrue(updated.credentialCleared)
        assertNull(updated.route.credentialRefName)
        assertNull(updated.route.verifiedAtMs)
        assertNull(updated.route.lastVerifiedModelId)

        // Cancel preview -> 0 requests sent; changing origin after preview -> blocked with 0 requests sent.
        var now = 10_000L
        val gate = ProviderTestCoordinator(clockMs = { now })
        val preview = gate.prepareTestPreview(verifiedRoute, "vps-a", "alice-api").getOrThrow()
        assertTrue(preview.possibleCharge)
        assertTrue(gate.cancelTestPreview(preview.previewId))

        var transportCalls = 0
        val countingTransport = ProviderHttpTransport {
            transportCalls += 1
            RawProviderResponse(200, """{"status":"completed","model":"gpt-5-mini","output":[{"type":"message","content":[{"type":"output_text","text":"READY"}]}]}""")
        }
        val afterCancel = gate.executeApprovedTest(preview.previewId, verifiedRoute, transport = countingTransport)
        assertTrue(afterCancel is TestExecutionOutcome.Blocked)
        assertEquals(0, transportCalls)

        val preview2 = gate.prepareTestPreview(verifiedRoute, "vps-a", "alice-api").getOrThrow()
        val movedRoute = verifiedRoute.copy(baseUrl = "https://changed.example.com")
        val afterMove = gate.executeApprovedTest(preview2.previewId, movedRoute, transport = countingTransport)
        assertTrue(afterMove is TestExecutionOutcome.Blocked)
        assertEquals(0, transportCalls)

        val pathPreview = gate.prepareTestPreview(verifiedRoute, "vps-a", "alice-api").getOrThrow()
        assertTrue(gate.executeApprovedTest(
            pathPreview.previewId, verifiedRoute.copy(baseUrl = verifiedRoute.baseUrl + "/alternate"),
            transport = countingTransport,
        ) is TestExecutionOutcome.Blocked)
        assertEquals(0, transportCalls)
        val movedOrigin = (OriginValidator.validate(movedRoute.baseUrl, movedRoute.preset) as OriginCheckResult.Valid).origin
        assertTrue(ProviderRequestBuilder.build(movedRoute, movedOrigin, emptyList()) is RequestBuildResult.Rejected)
        val noKey = movedRoute.copy(preset = ProviderPreset.CUSTOM_COMPATIBLE, requiresCredential = false, credentialRefName = null)
        assertTrue(ProviderRequestBuilder.build(noKey, movedOrigin, listOf(ChatPromptMessage(ChatRole.USER, "check"))) is RequestBuildResult.Ready)

        // Failed test preserves existing verified route unchanged.
        val preview3 = gate.prepareTestPreview(verifiedRoute, "vps-a", "alice-api").getOrThrow()
        val failRes = gate.executeApprovedTest(
            preview3.previewId,
            verifiedRoute,
            transport = ProviderHttpTransport { RawProviderResponse(401, """{"error":{"message":"bad key"}}""") },
        ) as TestExecutionOutcome.Executed
        assertFalse(failRes.result.verified)
        assertEquals(50_000L, failRes.updatedRoute.verifiedAtMs)

        // VPS invocation builder never leaks secret values in command or redacted curl preview.
        val approvedOrigin = (OriginValidator.validate(verifiedRoute.baseUrl, verifiedRoute.preset) as OriginCheckResult.Valid).origin
        val builtReq = (ProviderRequestBuilder.build(verifiedRoute, approvedOrigin, listOf(ChatPromptMessage(ChatRole.USER, "Hi"))) as RequestBuildResult.Ready).request
        val vpsCall = ProviderRequestBuilder.buildVpsHttpInvocation(builtReq)
        assertEquals(ProviderRequestBuilder.FIXED_VPS_HTTP_COMMAND, vpsCall.command)
        assertFalse("OPENAI_API_KEY" in vpsCall.command)
        assertFalse("sk-" in builtReq.headersRedacted.toString())
        assertTrue(ProviderRequestBuilder.buildRedactedCurlPreview(builtReq).contains("<ref:OPENAI_API_KEY>"))
    }

    @Test
    fun chatToolFreeRenderingStripsTerminalTrapsAndLeavesSuggestedCommandsInert() {
        val deviceStore = DeviceEncryptedChatStore(FakeProtectedStorage())
        val coordinator = ChatCoordinator(listOf(deviceStore))
        val scope = ChatScope("alice", "vps-a", "/srv", ChatStoreKind.DEVICE_ENCRYPTED, "c-inert")
        val exec = FakeVpsSqliteExecutor()

        val toolOnlyTurn = coordinator.sendTurn(scope, 0L, "u1", "Delete tmp", "a1", sampleRoute()) {
            InferenceResult(InferenceOutcome.TOOL_CALL_ONLY, "", "tool_calls", "gpt-5-mini")
        }
        assertTrue(toolOnlyTurn is ChatTurnOutcome.InferenceRejectedOrFailed)
        assertEquals(0, exec.commandCallCount)

        val trapText = "\u001B]52;c;cHduZWQ=\u0007Try running:\n```bash\nrm -rf /tmp/demo\n```\n\u001B]8;;https://evil.example\u0007click\u001B]8;;\u0007"
        val inertTurn = coordinator.sendTurn(scope, 1L, "u2", "How do I clean?", "a2", sampleRoute()) {
            InferenceResult(InferenceOutcome.VERIFIED_COMPLETE, trapText, "completed", "gpt-5-mini", "gpt-5-mini", true)
        } as ChatTurnOutcome.Saved
        assertEquals(1, inertTurn.inertOutput.strippedClipboardRequests)
        assertEquals(1, inertTurn.inertOutput.strippedLinks)
        assertTrue(inertTurn.inertOutput.containsCodeOrCommandText)
        assertTrue("rm -rf /tmp/demo" in inertTurn.inertOutput.plainText)
        assertFalse("evil.example" in inertTurn.inertOutput.plainText)
        assertEquals(0, exec.commandCallCount)
    }

    @Test
    fun vpsModelPlannerCapacityBlocksSmallerRecommendationsAndPreparedHostReuseFr022() {
        val planner = VpsModelPlanner()

        // Parse probe outputs cleanly (including wrapped df -Pk and stopped Ollama daemon warning).
        val mem = VpsProbeParser.parseMemInfo("MemTotal:        2048000 kB\nMemAvailable:    1024000 kB\n")
        assertEquals(1024000L * 1024L, mem.availableBytes)
        val dfWrapped = VpsProbeParser.parseDfPk(
            """
            Filesystem     1024-blocks      Used Available Capacity Mounted on
            /dev/mapper/vg0-root
                             10485760   8388608   2097152      80% /
            """.trimIndent(),
        )
        assertEquals(2097152L * 1024L, dfWrapped.availableBytes)
        assertEquals("/", dfWrapped.mountPoint)

        val stoppedRuntime = VpsProbeParser.parseOllamaVersion(
            stdout = "Warning: could not connect to a running Ollama instance\nWarning: client version is 0.6.2",
            exitCode = 0,
        )
        assertTrue(stoppedRuntime.installed)
        assertEquals("0.6.2", stoppedRuntime.version)
        assertFalse(stoppedRuntime.daemonRunning)

        val parsedModels = VpsProbeParser.parseOllamaList(
            """
            NAME              ID              SIZE      MODIFIED
            qwen3:0.6b        a1b2c3d4e5f6    523 MB    2 hours ago
            llama3.2:1b       f6e5d4c3b2a1    1.3 GB    3 days ago
            """.trimIndent(),
        )
        assertEquals(2, parsedModels.size)
        assertEquals("qwen3:0.6b", parsedModels[0].name)
        assertEquals(523_000_000L, parsedModels[0].sizeBytes)

        // Small VPS (2 GiB RAM, 3 GiB free disk) cannot fit qwen3:8b -> blocked with 0 download step, recommends smaller.
        val smallVps = VpsHostInspection(
            arch = HostArchInfo("x86_64", CpuArch.X86_64),
            memory = HostMemoryInfo(2L * 1024 * 1024 * 1024, 2L * 1024 * 1024 * 1024),
            disk = HostDiskInfo("/", 20L * 1024 * 1024 * 1024, 3L * 1024 * 1024 * 1024),
            runtime = OllamaRuntimeInfo(installed = true, version = "0.6.2", daemonRunning = true, rawOutput = ""),
            installedModels = emptyList(),
        )
        val blocked = planner.evaluatePlan("vps-small", "qwen3:8b", smallVps) as VpsModelPlanOutcome.Blocked
        assertEquals(PlanBlockReason.INSUFFICIENT_RAM_AND_DISK, blocked.reason)
        assertTrue(blocked.recommendAlternateRoute)
        assertTrue(blocked.smallerAlternatives.any { it.modelName == "qwen3:0.6b" })
        assertTrue(blocked.smallerAlternatives.any { it.modelName == "qwen2.5:0.5b" })

        // Clean VPS that fits qwen3:0.6b -> 4 distinct steps, each requiring separate approval.
        val cleanCapableVps = VpsHostInspection(
            arch = HostArchInfo("aarch64", CpuArch.ARM64),
            memory = HostMemoryInfo(4L * 1024 * 1024 * 1024, 3L * 1024 * 1024 * 1024),
            disk = HostDiskInfo("/", 20L * 1024 * 1024 * 1024, 10L * 1024 * 1024 * 1024),
            runtime = OllamaRuntimeInfo(installed = false, version = null, daemonRunning = false, rawOutput = ""),
            installedModels = emptyList(),
        )
        val cleanPlan = planner.evaluatePlan("vps-clean", "qwen3:0.6b", cleanCapableVps) as VpsModelPlanOutcome.Ready
        assertFalse(cleanPlan.runtimeReused)
        assertFalse(cleanPlan.modelReused)
        assertEquals(4, cleanPlan.steps.size)
        assertTrue(cleanPlan.steps.all { it.disposition == StepDisposition.APPROVAL_REQUIRED })

        // Approving step 0 (runtime) must NOT authorize step 2 (download).
        val runtimeStep = cleanPlan.steps[0]
        val downloadStep = cleanPlan.steps[2]
        val runtimeToken = planner.approveStep(runtimeStep, "vps-clean", "qwen3:0.6b")
        val unapprovedDownload = planner.executeApprovedModelDownload(
            runtimeToken,
            RemoteCommandExecutor { _, _, _, _ -> RemoteExecOutput(0, ByteArray(0), ByteArray(0)) },
        )
        assertTrue(unapprovedDownload.isFailure)

        // Interrupted download stays unready until re-inspected and freshly approved.
        val interruptedExecutor = RemoteCommandExecutor { cmd, _, _, _ ->
            when (cmd) {
                "ollama list" -> RemoteExecOutput(0, "NAME ID SIZE MODIFIED\n".toByteArray(), ByteArray(0))
                "df -Pk /" -> RemoteExecOutput(0, "Filesystem 1024-blocks Used Available Capacity Mounted on\n/dev/vda1 10000000 4000000 6000000 40% /\n".toByteArray(), ByteArray(0))
                else -> RemoteExecOutput(1, ByteArray(0), "connection reset".toByteArray())
            }
        }
        val dlToken = planner.approveStep(downloadStep, "vps-clean", "qwen3:0.6b")
        assertTrue(planner.executeApprovedModelDownload(dlToken, interruptedExecutor).isFailure)
        val recovery = planner.inspectDownloadAfterInterruption("qwen3:0.6b", interruptedExecutor)
        assertFalse(recovery.modelReady)
        assertTrue(recovery.partialArtifactObserved)
        assertTrue(recovery.requiresFreshApproval)

        // End-to-end host probe inspection (prepared host with running Ollama + qwen3:0.6b).
        val probeExecutor = RemoteCommandExecutor { cmd, _, _, _ ->
            when (cmd) {
                "uname -m" -> RemoteExecOutput(0, "aarch64\n".toByteArray(), ByteArray(0))
                "cat /proc/meminfo" -> RemoteExecOutput(0, "MemTotal: 4096000 kB\nMemAvailable: 3145728 kB\n".toByteArray(), ByteArray(0))
                "df -Pk /" -> RemoteExecOutput(0, "Filesystem 1024-blocks Used Available Capacity Mounted on\n/dev/vda1 20971520 10485760 10485760 50% /\n".toByteArray(), ByteArray(0))
                "ollama --version" -> RemoteExecOutput(0, "ollama version is 0.6.2\n".toByteArray(), ByteArray(0))
                "ollama list" -> RemoteExecOutput(0, "NAME ID SIZE MODIFIED\nqwen3:0.6b a1b2c3d4e5f6 523 MB 2 hours ago\n".toByteArray(), ByteArray(0))
                "ollama ps" -> RemoteExecOutput(0, "NAME ID SIZE PROCESSOR UNTIL\nqwen3:0.6b a1b2c3d4e5f6 523 MB 100% CPU 4 minutes from now\n".toByteArray(), ByteArray(0))
                else -> RemoteExecOutput(1, ByteArray(0), "unexpected_cmd".toByteArray())
            }
        }
        val inspectedPrepared = planner.inspectHost(probeExecutor).getOrThrow()
        assertEquals(CpuArch.ARM64, inspectedPrepared.arch.normalized)
        assertEquals(1, inspectedPrepared.runningModels.size)

        // Prepared host reuse: runtime + qwen3:0.6b already present -> REUSE_EXISTING, 0 install/download commands.
        val preparedPlan = planner.evaluatePlan("vps-prep", "qwen3:0.6b", inspectedPrepared) as VpsModelPlanOutcome.Ready
        assertTrue(preparedPlan.runtimeReused)
        assertTrue(preparedPlan.modelReused)
        assertEquals(StepDisposition.REUSE_EXISTING, preparedPlan.steps[0].disposition)
        assertEquals(StepDisposition.REUSE_EXISTING, preparedPlan.steps[1].disposition)
        assertEquals(StepDisposition.REUSE_EXISTING, preparedPlan.steps[2].disposition)
        assertEquals(StepDisposition.APPROVAL_REQUIRED, preparedPlan.steps[3].disposition)

        // Without local host execution confirmation, loopback URL alone cannot verify local inference.
        val localRoute = sampleRoute("r-local", ProviderPreset.OLLAMA, "http://127.0.0.1:11434", "qwen3:0.6b", null)
        val unconfirmedToken = planner.approveStep(preparedPlan.steps[3], "vps-prep", "qwen3:0.6b")
        val unconfirmedLocal = planner.verifyApprovedLocalReply(
            token = unconfirmedToken,
            route = localRoute,
            transport = ProviderHttpTransport {
                RawProviderResponse(200, """{"model":"qwen3:0.6b","message":{"role":"assistant","content":"READY"},"done":true,"done_reason":"stop"}""")
            },
            localExecutionActiveOnVps = false,
        )
        assertTrue(unconfirmedLocal is TestExecutionOutcome.Blocked)

        // Confirmed local runtime succeeds with outbound inference disabled; stopping runtime triggers 0 external calls.
        val okReplyToken = planner.approveStep(preparedPlan.steps[3], "vps-prep", "qwen3:0.6b")
        val calledOrigins = mutableListOf<NormalizedOrigin>()
        val okLocal = planner.verifyApprovedLocalReply(
            token = okReplyToken,
            route = localRoute,
            transport = ProviderHttpTransport { req ->
                calledOrigins.add(req.origin)
                RawProviderResponse(200, """{"model":"qwen3:0.6b","message":{"role":"assistant","content":"READY"},"done":true,"done_reason":"stop"}""")
            },
            localExecutionActiveOnVps = true,
        ) as TestExecutionOutcome.Executed
        assertTrue(okLocal.result.verified)
        assertEquals(listOf(NormalizedOrigin("http", "127.0.0.1", 11434)), calledOrigins)

        // Re-request fresh step approval when runtime stops -> 1 failed local attempt, 0 external provider calls.
        val stoppedPlan = planner.evaluatePlan("vps-prep", "qwen3:0.6b", inspectedPrepared) as VpsModelPlanOutcome.Ready
        val stoppedToken = planner.approveStep(stoppedPlan.steps[3], "vps-prep", "qwen3:0.6b")
        calledOrigins.clear()
        val stoppedOutcome = planner.verifyApprovedLocalReply(
            token = stoppedToken,
            route = localRoute,
            transport = ProviderHttpTransport { req ->
                calledOrigins.add(req.origin)
                throw IllegalStateException("connection refused to 127.0.0.1:11434")
            },
            localExecutionActiveOnVps = true,
        ) as TestExecutionOutcome.Executed
        assertEquals(InferenceOutcome.ERROR, stoppedOutcome.result.outcome)
        assertEquals(listOf(NormalizedOrigin("http", "127.0.0.1", 11434)), calledOrigins)
    }
}
