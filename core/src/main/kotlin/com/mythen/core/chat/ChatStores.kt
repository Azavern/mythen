package com.mythen.core.chat

import com.mythen.core.ProtectedStorage
import com.mythen.core.StorageReadResult
import com.mythen.core.ssh.SshProfile
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

sealed class StoreResult<out T> {
    data class Ok<T>(val value: T) : StoreResult<T>()
    data class Conflict(val reason: String, val actualRevision: Long? = null) : StoreResult<Nothing>()
    data class Denied(val reason: String) : StoreResult<Nothing>()
    data class ReadOnly(val reason: String) : StoreResult<Nothing>()
    data class Unavailable(val reason: String) : StoreResult<Nothing>()
    data class WriteFailed(val reason: String) : StoreResult<Nothing>()
    data class IncompatibleSchema(val foundVersion: Int, val reason: String) : StoreResult<Nothing>()
}

sealed class MessageLookup {
    data class Found(val message: ChatMessage, val conversationRevision: Long) : MessageLookup()
    data class Missing(val conversationRevision: Long?) : MessageLookup()
}

interface ChatStore {
    val kind: ChatStoreKind

    fun listConversations(
        principal: String,
        profileId: String,
        workspace: String,
    ): StoreResult<List<ChatConversation>>

    fun loadConversation(scope: ChatScope): StoreResult<ChatConversation?>

    fun appendMessage(
        scope: ChatScope,
        expectedRevision: Long,
        message: ChatMessage,
        title: String? = null,
        modelRouteId: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): StoreResult<ChatConversation>

    fun queryMessage(scope: ChatScope, messageId: String): StoreResult<MessageLookup>

    fun deleteConversation(
        scope: ChatScope,
        expectedRevision: Long? = null,
        authorized: Boolean = false,
    ): StoreResult<Boolean>

    fun closeConversation(
        scope: ChatScope,
        expectedRevision: Long,
        nowMs: Long = System.currentTimeMillis(),
    ): StoreResult<ChatConversation>
}

@Serializable
private data class DeviceChatCatalogV1(
    val schemaVersion: Int = DEVICE_CHAT_SCHEMA_VERSION,
    val conversations: List<ChatConversation> = emptyList(),
)

private const val DEVICE_CHAT_SCHEMA_VERSION = 1

/**
 * Private device-encrypted chat store backed by [ProtectedStorage] (FR-035, FR-036, SEC-005, SEC-016).
 * Uses atomic primary + backup persistence with optimistic revision checks and strict schema validation.
 */
class DeviceEncryptedChatStore(
    private val storage: ProtectedStorage,
) : ChatStore {
    override val kind: ChatStoreKind = ChatStoreKind.DEVICE_ENCRYPTED

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Synchronized
    override fun listConversations(
        principal: String,
        profileId: String,
        workspace: String,
    ): StoreResult<List<ChatConversation>> {
        validateIdentifier(principal, "principal")
        validateIdentifier(profileId, "profileId")
        validateIdentifier(workspace, "workspace")
        return when (val loaded = loadCatalog()) {
            is CatalogLoad.Ready -> {
                val filtered = loaded.catalog.conversations
                    .filter {
                        it.scope.storeKind == kind &&
                            it.scope.principal == principal &&
                            it.scope.profileId == profileId &&
                            it.scope.workspace == workspace
                    }
                    .sortedByDescending { it.updatedAtMs }
                StoreResult.Ok(filtered)
            }
            is CatalogLoad.Failure -> loaded.error
        }
    }

    @Synchronized
    override fun loadConversation(scope: ChatScope): StoreResult<ChatConversation?> {
        if (scope.storeKind != kind) {
            return StoreResult.Denied("store_kind_mismatch:${scope.storeKind}")
        }
        return when (val loaded = loadCatalog()) {
            is CatalogLoad.Ready -> {
                StoreResult.Ok(loaded.catalog.conversations.firstOrNull { it.scope == scope })
            }
            is CatalogLoad.Failure -> loaded.error
        }
    }

    @Synchronized
    override fun appendMessage(
        scope: ChatScope,
        expectedRevision: Long,
        message: ChatMessage,
        title: String?,
        modelRouteId: String?,
        nowMs: Long,
    ): StoreResult<ChatConversation> {
        if (scope.storeKind != kind) {
            return StoreResult.Denied("store_kind_mismatch:${scope.storeKind}")
        }
        if (expectedRevision < 0L) {
            return StoreResult.Conflict("invalid_expected_revision")
        }
        val loaded = when (val res = loadCatalog()) {
            is CatalogLoad.Ready -> res.catalog
            is CatalogLoad.Failure -> return res.error
        }

        val conversations = loaded.conversations.toMutableList()
        val existingIdx = conversations.indexOfFirst { it.scope == scope }
        val updatedConversation = if (existingIdx < 0) {
            if (expectedRevision != 0L) {
                return StoreResult.Conflict("revision_conflict_missing_conversation", actualRevision = 0L)
            }
            val created = ChatConversation(
                scope = scope,
                title = title ?: "Chat",
                revision = 1L,
                modelRouteId = modelRouteId ?: message.modelRouteId,
                createdAtMs = nowMs,
                updatedAtMs = nowMs,
                messages = listOf(message),
                active = true,
            )
            conversations.add(created)
            created
        } else {
            val current = conversations[existingIdx]
            val existingMsg = current.messages.firstOrNull { it.messageId == message.messageId }
            if (existingMsg != null) {
                return if (existingMsg.matchesContent(message)) {
                    StoreResult.Ok(current)
                } else {
                    StoreResult.Conflict("message_id_conflict", actualRevision = current.revision)
                }
            }
            if (current.revision != expectedRevision) {
                return StoreResult.Conflict("revision_conflict", actualRevision = current.revision)
            }
            val next = current.copy(
                title = title ?: current.title,
                revision = current.revision + 1L,
                modelRouteId = modelRouteId ?: current.modelRouteId,
                updatedAtMs = maxOf(current.updatedAtMs, nowMs),
                messages = current.messages + message,
            )
            conversations[existingIdx] = next
            next
        }

        return when (val saveErr = saveCatalog(DeviceChatCatalogV1(DEVICE_CHAT_SCHEMA_VERSION, conversations))) {
            null -> StoreResult.Ok(updatedConversation)
            else -> saveErr
        }
    }

    @Synchronized
    override fun queryMessage(scope: ChatScope, messageId: String): StoreResult<MessageLookup> {
        if (scope.storeKind != kind) {
            return StoreResult.Denied("store_kind_mismatch:${scope.storeKind}")
        }
        validateIdentifier(messageId, "messageId")
        val loaded = when (val res = loadCatalog()) {
            is CatalogLoad.Ready -> res.catalog
            is CatalogLoad.Failure -> return res.error
        }
        val conv = loaded.conversations.firstOrNull { it.scope == scope }
            ?: return StoreResult.Ok(MessageLookup.Missing(conversationRevision = null))
        val msg = conv.messages.firstOrNull { it.messageId == messageId }
        return if (msg != null) {
            StoreResult.Ok(MessageLookup.Found(msg, conv.revision))
        } else {
            StoreResult.Ok(MessageLookup.Missing(conversationRevision = conv.revision))
        }
    }

    @Synchronized
    override fun deleteConversation(
        scope: ChatScope,
        expectedRevision: Long?,
        authorized: Boolean,
    ): StoreResult<Boolean> {
        if (scope.storeKind != kind) {
            return StoreResult.Denied("store_kind_mismatch:${scope.storeKind}")
        }
        if (!authorized) {
            return StoreResult.Denied("unauthorized_delete")
        }
        val loaded = when (val res = loadCatalog()) {
            is CatalogLoad.Ready -> res.catalog
            is CatalogLoad.Failure -> return res.error
        }
        val idx = loaded.conversations.indexOfFirst { it.scope == scope }
        if (idx < 0) {
            return StoreResult.Ok(false)
        }
        val current = loaded.conversations[idx]
        if (expectedRevision != null && current.revision != expectedRevision) {
            return StoreResult.Conflict("revision_conflict", actualRevision = current.revision)
        }
        val remaining = loaded.conversations.toMutableList().apply { removeAt(idx) }
        return when (val saveErr = saveCatalog(DeviceChatCatalogV1(DEVICE_CHAT_SCHEMA_VERSION, remaining))) {
            null -> StoreResult.Ok(true)
            else -> saveErr
        }
    }

    @Synchronized
    override fun closeConversation(
        scope: ChatScope,
        expectedRevision: Long,
        nowMs: Long,
    ): StoreResult<ChatConversation> {
        if (scope.storeKind != kind) {
            return StoreResult.Denied("store_kind_mismatch:${scope.storeKind}")
        }
        val loaded = when (val res = loadCatalog()) {
            is CatalogLoad.Ready -> res.catalog
            is CatalogLoad.Failure -> return res.error
        }
        val idx = loaded.conversations.indexOfFirst { it.scope == scope }
        if (idx < 0) {
            return StoreResult.Conflict("conversation_not_found")
        }
        val current = loaded.conversations[idx]
        if (current.revision != expectedRevision) {
            return StoreResult.Conflict("revision_conflict", actualRevision = current.revision)
        }
        val next = current.copy(
            active = false,
            revision = current.revision + 1L,
            updatedAtMs = maxOf(current.updatedAtMs, nowMs),
        )
        val updatedList = loaded.conversations.toMutableList().apply { set(idx, next) }
        return when (val saveErr = saveCatalog(DeviceChatCatalogV1(DEVICE_CHAT_SCHEMA_VERSION, updatedList))) {
            null -> StoreResult.Ok(next)
            else -> saveErr
        }
    }

    /** Restore the complete batch or nothing. Never replace an existing conversation. */
    @Synchronized
    fun importDeviceThreads(threads: List<ChatConversation>): StoreResult<Unit> {
        if (threads.isEmpty()) return StoreResult.Ok(Unit)
        if (threads.any { it.scope.storeKind != kind }) return StoreResult.Denied("store_kind_mismatch")
        val catalog = when (val loaded = loadCatalog()) {
            is CatalogLoad.Ready -> loaded.catalog
            is CatalogLoad.Failure -> return loaded.error
        }
        val ids = catalog.conversations.mapTo(mutableSetOf()) { it.scope }
        if (threads.any { !ids.add(it.scope) }) return StoreResult.Conflict("conversation_already_exists")
        return saveCatalog(catalog.copy(conversations = catalog.conversations + threads)) ?: StoreResult.Ok(Unit)
    }

    /** Roll back only the exact conversations added by a failed multi-store restore batch. */
    @Synchronized
    fun removeImportedThreads(scopes: Set<ChatScope>): StoreResult<Unit> {
        if (scopes.isEmpty()) return StoreResult.Ok(Unit)
        val catalog = when (val loaded = loadCatalog()) {
            is CatalogLoad.Ready -> loaded.catalog
            is CatalogLoad.Failure -> return loaded.error
        }
        val remaining = catalog.conversations.filterNot { it.scope in scopes }
        if (remaining.size == catalog.conversations.size) return StoreResult.Ok(Unit)
        return saveCatalog(catalog.copy(conversations = remaining)) ?: StoreResult.Ok(Unit)
    }

    private sealed class CatalogLoad {
        data class Ready(val catalog: DeviceChatCatalogV1) : CatalogLoad()
        data class Failure(val error: StoreResult<Nothing>) : CatalogLoad()
    }

    private fun loadCatalog(): CatalogLoad {
        return when (val primary = storage.read()) {
            is StorageReadResult.Missing -> CatalogLoad.Ready(DeviceChatCatalogV1())
            is StorageReadResult.Unavailable -> CatalogLoad.Failure(StoreResult.Unavailable(primary.reason))
            is StorageReadResult.Ok -> decodePrimaryOrBackup(primary.bytes)
        }
    }

    private fun decodePrimaryOrBackup(bytes: ByteArray): CatalogLoad {
        val raw = decodeUtf8Strict(bytes) ?: return restoreFromBackup("corrupt_utf8", incompatibleVersion = null)
        val obj = try {
            json.parseToJsonElement(raw) as? JsonObject
                ?: return restoreFromBackup("corrupt_json_object", incompatibleVersion = null)
        } catch (_: SerializationException) {
            return restoreFromBackup("corrupt_json", incompatibleVersion = null)
        } catch (_: IllegalArgumentException) {
            return restoreFromBackup("corrupt_json", incompatibleVersion = null)
        }

        val version = (obj["schemaVersion"] as? JsonPrimitive)?.intOrNull
        if (version == null) {
            return restoreFromBackup("missing_schema_version", incompatibleVersion = null)
        }
        if (version != DEVICE_CHAT_SCHEMA_VERSION) {
            return restoreFromBackup("unsupported_schema_version", incompatibleVersion = version)
        }

        val decoded = decodeValidV1(raw)
            ?: return restoreFromBackup("corrupt_schema_v1", incompatibleVersion = null)
        return CatalogLoad.Ready(decoded)
    }

    private fun restoreFromBackup(reason: String, incompatibleVersion: Int?): CatalogLoad {
        return when (val backup = storage.readBackup()) {
            is StorageReadResult.Unavailable -> CatalogLoad.Failure(
                StoreResult.Unavailable("backup_unavailable:${backup.reason}"),
            )
            is StorageReadResult.Missing -> {
                if (incompatibleVersion != null) {
                    CatalogLoad.Failure(StoreResult.IncompatibleSchema(incompatibleVersion, reason))
                } else {
                    CatalogLoad.Failure(StoreResult.Unavailable("$reason:backup_missing"))
                }
            }
            is StorageReadResult.Ok -> {
                val restored = decodeBackupV1(backup.bytes)
                if (restored != null) {
                    CatalogLoad.Ready(restored)
                } else if (incompatibleVersion != null) {
                    CatalogLoad.Failure(StoreResult.IncompatibleSchema(incompatibleVersion, "$reason:backup_invalid"))
                } else {
                    CatalogLoad.Failure(StoreResult.Unavailable("$reason:backup_corrupt"))
                }
            }
        }
    }

    private fun saveCatalog(catalog: DeviceChatCatalogV1): StoreResult<Nothing>? {
        val existing = storage.read()
        when (existing) {
            is StorageReadResult.Unavailable -> return StoreResult.Unavailable(existing.reason)
            is StorageReadResult.Ok -> {
                val rawExisting = decodeUtf8Strict(existing.bytes)
                if (rawExisting != null) {
                    val existingObj = try {
                        json.parseToJsonElement(rawExisting) as? JsonObject
                    } catch (_: Exception) {
                        null
                    }
                    val existingVersion = (existingObj?.get("schemaVersion") as? JsonPrimitive)?.intOrNull
                    if (existingVersion != null && existingVersion != DEVICE_CHAT_SCHEMA_VERSION) {
                        return StoreResult.IncompatibleSchema(
                            existingVersion,
                            "refuse_overwrite_incompatible_schema",
                        )
                    }
                    if (decodeValidV1(rawExisting) != null) {
                        if (!storage.writeBackup(existing.bytes)) {
                            return StoreResult.WriteFailed("backup_write_failed")
                        }
                    }
                }
            }
            is StorageReadResult.Missing -> Unit
        }
        val encoded = json.encodeToString(catalog).toByteArray(Charsets.UTF_8)
        return if (storage.writeAtomic(encoded)) {
            null
        } else {
            StoreResult.WriteFailed("atomic_write_failed")
        }
    }

    private fun decodeBackupV1(bytes: ByteArray): DeviceChatCatalogV1? {
        val raw = decodeUtf8Strict(bytes) ?: return null
        return decodeValidV1(raw)
    }

    private fun decodeValidV1(rawJson: String): DeviceChatCatalogV1? {
        return try {
            val decoded = json.decodeFromString<DeviceChatCatalogV1>(rawJson)
            if (decoded.schemaVersion != DEVICE_CHAT_SCHEMA_VERSION) {
                null
            } else if (decoded.conversations.any { it.scope.storeKind != kind }) {
                null
            } else {
                decoded
            }
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun decodeUtf8Strict(bytes: ByteArray): String? {
        if (bytes.isEmpty()) return null
        return try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            null
        }
    }
}

/**
 * In-memory-only volatile chat store (FR-035, FR-036, SEC-016).
 * Performs zero disk writes, is excluded from backup/export/recovery, and wipes all references on close/lock.
 */
class VolatileMemoryChatStore : ChatStore {
    override val kind: ChatStoreKind = ChatStoreKind.VOLATILE

    private val conversations = linkedMapOf<ChatScope, ChatConversation>()

    @Synchronized
    override fun listConversations(
        principal: String,
        profileId: String,
        workspace: String,
    ): StoreResult<List<ChatConversation>> {
        validateIdentifier(principal, "principal")
        validateIdentifier(profileId, "profileId")
        validateIdentifier(workspace, "workspace")
        val list = conversations.values
            .filter {
                it.scope.principal == principal &&
                    it.scope.profileId == profileId &&
                    it.scope.workspace == workspace
            }
            .sortedByDescending { it.updatedAtMs }
        return StoreResult.Ok(list)
    }

    @Synchronized
    override fun loadConversation(scope: ChatScope): StoreResult<ChatConversation?> {
        if (scope.storeKind != kind) {
            return StoreResult.Denied("store_kind_mismatch:${scope.storeKind}")
        }
        return StoreResult.Ok(conversations[scope])
    }

    @Synchronized
    override fun appendMessage(
        scope: ChatScope,
        expectedRevision: Long,
        message: ChatMessage,
        title: String?,
        modelRouteId: String?,
        nowMs: Long,
    ): StoreResult<ChatConversation> {
        if (scope.storeKind != kind) {
            return StoreResult.Denied("store_kind_mismatch:${scope.storeKind}")
        }
        if (expectedRevision < 0L) {
            return StoreResult.Conflict("invalid_expected_revision")
        }
        val current = conversations[scope]
        return if (current == null) {
            if (expectedRevision != 0L) {
                StoreResult.Conflict("revision_conflict_missing_conversation", actualRevision = 0L)
            } else {
                val created = ChatConversation(
                    scope = scope,
                    title = title ?: "Temporary chat",
                    revision = 1L,
                    modelRouteId = modelRouteId ?: message.modelRouteId,
                    createdAtMs = nowMs,
                    updatedAtMs = nowMs,
                    messages = listOf(message),
                    active = true,
                )
                conversations[scope] = created
                StoreResult.Ok(created)
            }
        } else {
            val existingMsg = current.messages.firstOrNull { it.messageId == message.messageId }
            if (existingMsg != null) {
                return if (existingMsg.matchesContent(message)) {
                    StoreResult.Ok(current)
                } else {
                    StoreResult.Conflict("message_id_conflict", actualRevision = current.revision)
                }
            }
            if (current.revision != expectedRevision) {
                return StoreResult.Conflict("revision_conflict", actualRevision = current.revision)
            }
            val next = current.copy(
                title = title ?: current.title,
                revision = current.revision + 1L,
                modelRouteId = modelRouteId ?: current.modelRouteId,
                updatedAtMs = maxOf(current.updatedAtMs, nowMs),
                messages = current.messages + message,
            )
            conversations[scope] = next
            StoreResult.Ok(next)
        }
    }

    @Synchronized
    override fun queryMessage(scope: ChatScope, messageId: String): StoreResult<MessageLookup> {
        if (scope.storeKind != kind) {
            return StoreResult.Denied("store_kind_mismatch:${scope.storeKind}")
        }
        validateIdentifier(messageId, "messageId")
        val conv = conversations[scope]
            ?: return StoreResult.Ok(MessageLookup.Missing(conversationRevision = null))
        val msg = conv.messages.firstOrNull { it.messageId == messageId }
        return if (msg != null) {
            StoreResult.Ok(MessageLookup.Found(msg, conv.revision))
        } else {
            StoreResult.Ok(MessageLookup.Missing(conversationRevision = conv.revision))
        }
    }

    @Synchronized
    override fun deleteConversation(
        scope: ChatScope,
        expectedRevision: Long?,
        authorized: Boolean,
    ): StoreResult<Boolean> {
        if (scope.storeKind != kind) {
            return StoreResult.Denied("store_kind_mismatch:${scope.storeKind}")
        }
        if (!authorized) {
            return StoreResult.Denied("unauthorized_delete")
        }
        val current = conversations[scope] ?: return StoreResult.Ok(false)
        if (expectedRevision != null && current.revision != expectedRevision) {
            return StoreResult.Conflict("revision_conflict", actualRevision = current.revision)
        }
        conversations.remove(scope)
        return StoreResult.Ok(true)
    }

    @Synchronized
    override fun closeConversation(
        scope: ChatScope,
        expectedRevision: Long,
        nowMs: Long,
    ): StoreResult<ChatConversation> {
        if (scope.storeKind != kind) {
            return StoreResult.Denied("store_kind_mismatch:${scope.storeKind}")
        }
        val current = conversations[scope] ?: return StoreResult.Conflict("conversation_not_found")
        if (current.revision != expectedRevision) {
            return StoreResult.Conflict("revision_conflict", actualRevision = current.revision)
        }
        val next = current.copy(
            active = false,
            revision = current.revision + 1L,
            updatedAtMs = maxOf(current.updatedAtMs, nowMs),
        )
        conversations[scope] = next
        return StoreResult.Ok(next)
    }

    @Synchronized
    fun wipe() {
        conversations.clear()
    }

    @Synchronized
    fun activeConversationCount(): Int = conversations.size
}

data class VpsAccessState(
    val hostVerified: Boolean,
    val accountAuthorized: Boolean,
    val revoked: Boolean = false,
    val verifiedPrincipal: String? = null,
    val verifiedWorkspace: String? = null,
)

enum class VpsWriterMode {
    UNKNOWN,
    WRITER_AVAILABLE,
    READ_ONLY_WRITER_MISSING,
    INCOMPATIBLE_SCHEMA,
    UNAVAILABLE,
}

sealed class VpsReadOnlyRequest {
    data class List(val principal: String, val profileId: String, val workspace: String) : VpsReadOnlyRequest()
    data class Load(val scope: ChatScope) : VpsReadOnlyRequest()
    data class QueryMessage(val scope: ChatScope, val messageId: String) : VpsReadOnlyRequest()
}

interface VpsReadOnlyFallbackReader {
    fun listConversations(principal: String, profileId: String, workspace: String): StoreResult<List<ChatConversation>>
    fun loadConversation(scope: ChatScope): StoreResult<ChatConversation?>
    fun queryMessage(scope: ChatScope, messageId: String): StoreResult<MessageLookup>
}

/**
 * Helper-free transactional VPS SQLite chat store (FR-010, FR-035..FR-037, SEC-002, SEC-015, SEC-016).
 *
 * Uses a strictly constant POSIX-sh invocation passing Python 3 + sqlite3 code with ZERO shell
 * interpolation; all dynamic values travel exclusively inside bounded JSON stdin and parameterized
 * SQLite `?` bindings. Targets `~/.local/share/mythen/chat_v1.sqlite` (`0700` dir, `0600` file,
 * WAL mode, `BEGIN IMMEDIATE` transactions). Never caches remote data locally on device when unavailable.
 */
class VpsSqliteChatStore(
    private val executor: RemoteCommandExecutor,
    private val accessValidator: (principal: String, profileId: String, workspace: String) -> VpsAccessState =
        { principal, _, workspace ->
            VpsAccessState(
                hostVerified = true,
                accountAuthorized = true,
                revoked = false,
                verifiedPrincipal = principal,
                verifiedWorkspace = workspace,
            )
        },
    private val readOnlyFallback: VpsReadOnlyFallbackReader? = null,
    private val timeoutMs: Long = 15_000L,
    private val maxOutputBytes: Int = 262_144,
    private val verifiedProfile: SshProfile? = null,
) : ChatStore {
    override val kind: ChatStoreKind = ChatStoreKind.VPS_SQLITE

    // Local profile UUIDs are random on each device. Only the remote database uses this
    // destination-scoped name. The authenticated account and workspace remain separate SQL keys.
    private val historyNamespace = verifiedProfile?.let { profile ->
        profile.pin?.let { pin ->
            val destination = listOf(
                profile.target.normalizedHost, profile.target.port.toString(), profile.target.account,
                pin.algorithm, pin.fingerprint,
            ).joinToString("\u0000")
            val digest = MessageDigest.getInstance("SHA-256").digest(destination.encodeToByteArray())
            "history-v1-" + Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
        }
    }

    @Volatile
    var writerMode: VpsWriterMode = VpsWriterMode.UNKNOWN
        private set

    private val json = Json {
        ignoreUnknownKeys = true
    }

    @Synchronized
    fun probeWriter(): StoreResult<VpsWriterMode> {
        val probePayload = buildJsonObject {
            put("op", "probe")
        }.toString().toByteArray(Charsets.UTF_8)

        val output = try {
            executor.run(FIXED_VPS_COMMAND, probePayload, timeoutMs, maxOutputBytes)
        } catch (ex: Exception) {
            writerMode = VpsWriterMode.UNAVAILABLE
            return StoreResult.Unavailable("ssh_exec_failed:${ex.message ?: "unknown"}")
        }

        if (isWriterMissingOutput(output)) {
            writerMode = VpsWriterMode.READ_ONLY_WRITER_MISSING
            return StoreResult.ReadOnly("vps_sqlite_writer_missing")
        }

        val parsed = parsePythonResponse(output)
        return when (parsed) {
            is PyResponse.Success -> {
                writerMode = VpsWriterMode.WRITER_AVAILABLE
                StoreResult.Ok(VpsWriterMode.WRITER_AVAILABLE)
            }
            is PyResponse.Error -> {
                if (parsed.code == "schema_incompatible") {
                    writerMode = VpsWriterMode.INCOMPATIBLE_SCHEMA
                    StoreResult.IncompatibleSchema(parsed.foundVersion ?: -1, parsed.detail)
                } else {
                    writerMode = VpsWriterMode.UNAVAILABLE
                    mapError(parsed)
                }
            }
        }
    }

    @Synchronized
    override fun listConversations(
        principal: String,
        profileId: String,
        workspace: String,
    ): StoreResult<List<ChatConversation>> {
        validateIdentifier(principal, "principal")
        validateIdentifier(profileId, "profileId")
        validateIdentifier(workspace, "workspace")
        checkAccess(principal, profileId, workspace)?.let { return it }

        if (writerMode == VpsWriterMode.READ_ONLY_WRITER_MISSING && readOnlyFallback != null) {
            return readOnlyFallback.listConversations(principal, profileId, workspace)
        }

        val reqJson = buildJsonObject {
            put("op", "list")
            put("principal", principal)
            putHistoryScope(profileId)
            put("workspace", workspace)
        }
        return when (val res = invokeScript(reqJson, isWrite = false)) {
            is ScriptInvoke.Ok -> {
                val arr = res.obj["conversations"]?.jsonArray ?: JsonArray(emptyList())
                val list = arr.mapNotNull { parseConversationElement(it.jsonObject) }
                    .filter {
                        it.scope.principal == principal &&
                            it.scope.profileId == profileId &&
                            it.scope.workspace == workspace
                    }
                    .sortedByDescending { it.updatedAtMs }
                StoreResult.Ok(list)
            }
            is ScriptInvoke.Err -> {
                if (writerMode == VpsWriterMode.READ_ONLY_WRITER_MISSING && readOnlyFallback != null) {
                    readOnlyFallback.listConversations(principal, profileId, workspace)
                } else {
                    res.error
                }
            }
        }
    }

    @Synchronized
    override fun loadConversation(scope: ChatScope): StoreResult<ChatConversation?> {
        if (scope.storeKind != kind) {
            return StoreResult.Denied("store_kind_mismatch:${scope.storeKind}")
        }
        checkAccess(scope.principal, scope.profileId, scope.workspace)?.let { return it }

        if (writerMode == VpsWriterMode.READ_ONLY_WRITER_MISSING && readOnlyFallback != null) {
            return readOnlyFallback.loadConversation(scope)
        }

        val reqJson = buildJsonObject {
            put("op", "load")
            putScopeFields(scope)
        }
        return when (val res = invokeScript(reqJson, isWrite = false)) {
            is ScriptInvoke.Ok -> {
                val convEl = res.obj["conversation"]
                if (convEl == null || convEl is JsonNull) {
                    StoreResult.Ok(null)
                } else {
                    val parsed = parseConversationElement(convEl.jsonObject)
                        ?: return StoreResult.Unavailable("malformed_vps_conversation")
                    if (parsed.scope != scope) {
                        StoreResult.Denied("scope_mismatch")
                    } else {
                        StoreResult.Ok(parsed)
                    }
                }
            }
            is ScriptInvoke.Err -> {
                if (writerMode == VpsWriterMode.READ_ONLY_WRITER_MISSING && readOnlyFallback != null) {
                    readOnlyFallback.loadConversation(scope)
                } else {
                    res.error
                }
            }
        }
    }

    @Synchronized
    override fun appendMessage(
        scope: ChatScope,
        expectedRevision: Long,
        message: ChatMessage,
        title: String?,
        modelRouteId: String?,
        nowMs: Long,
    ): StoreResult<ChatConversation> {
        if (scope.storeKind != kind) {
            return StoreResult.Denied("store_kind_mismatch:${scope.storeKind}")
        }
        if (expectedRevision < 0L) {
            return StoreResult.Conflict("invalid_expected_revision")
        }
        checkAccess(scope.principal, scope.profileId, scope.workspace)?.let { return it }

        if (writerMode == VpsWriterMode.READ_ONLY_WRITER_MISSING) {
            return StoreResult.ReadOnly("vps_sqlite_writer_missing")
        }
        if (writerMode == VpsWriterMode.INCOMPATIBLE_SCHEMA) {
            return StoreResult.IncompatibleSchema(-1, "vps_schema_incompatible_writes_disabled")
        }

        val reqJson = buildJsonObject {
            put("op", "append")
            putScopeFields(scope)
            put("expected_revision", expectedRevision)
            put("title", title)
            put("model_route_id", modelRouteId)
            put("now_ms", nowMs)
            put(
                "message",
                buildJsonObject {
                    put("message_id", message.messageId)
                    put("role", message.role.name)
                    put("text", message.text)
                    put("save_state", message.saveState.name)
                    put("created_at_ms", message.createdAtMs)
                    put("recorded_at_ms", message.recordedAtMs ?: nowMs)
                    put("model_route_id", message.modelRouteId)
                    put("reported_model_id", message.reportedModelId)
                    put("finish_reason", message.finishReason)
                    put("incomplete_reason", message.incompleteReason)
                    put("possible_charge", if (message.possibleCharge) 1 else 0)
                },
            )
        }
        return when (val res = invokeScript(reqJson, isWrite = true)) {
            is ScriptInvoke.Ok -> {
                val convEl = res.obj["conversation"]?.jsonObject
                    ?: return StoreResult.Unavailable("missing_committed_conversation")
                val parsed = parseConversationElement(convEl)
                    ?: return StoreResult.Unavailable("malformed_committed_conversation")
                if (parsed.scope != scope) return StoreResult.Denied("scope_mismatch")
                StoreResult.Ok(parsed)
            }
            is ScriptInvoke.Err -> res.error
        }
    }

    @Synchronized
    override fun queryMessage(scope: ChatScope, messageId: String): StoreResult<MessageLookup> {
        if (scope.storeKind != kind) {
            return StoreResult.Denied("store_kind_mismatch:${scope.storeKind}")
        }
        validateIdentifier(messageId, "messageId")
        checkAccess(scope.principal, scope.profileId, scope.workspace)?.let { return it }

        if (writerMode == VpsWriterMode.READ_ONLY_WRITER_MISSING && readOnlyFallback != null) {
            return readOnlyFallback.queryMessage(scope, messageId)
        }

        val reqJson = buildJsonObject {
            put("op", "query")
            putScopeFields(scope)
            put("message_id", messageId)
        }
        return when (val res = invokeScript(reqJson, isWrite = false)) {
            is ScriptInvoke.Ok -> {
                val found = res.obj["found"]?.jsonPrimitive?.booleanOrNull ?: false
                val rev = res.obj["conversation_revision"]?.jsonPrimitive?.longOrNull
                if (!found) {
                    StoreResult.Ok(MessageLookup.Missing(rev))
                } else {
                    val msgObj = res.obj["message"]?.jsonObject
                        ?: return StoreResult.Unavailable("malformed_queried_message")
                    val msg = parseMessageElement(msgObj)
                        ?: return StoreResult.Unavailable("malformed_queried_message")
                    StoreResult.Ok(MessageLookup.Found(msg, rev ?: 0L))
                }
            }
            is ScriptInvoke.Err -> {
                if (writerMode == VpsWriterMode.READ_ONLY_WRITER_MISSING && readOnlyFallback != null) {
                    readOnlyFallback.queryMessage(scope, messageId)
                } else {
                    res.error
                }
            }
        }
    }

    @Synchronized
    override fun deleteConversation(
        scope: ChatScope,
        expectedRevision: Long?,
        authorized: Boolean,
    ): StoreResult<Boolean> {
        if (scope.storeKind != kind) {
            return StoreResult.Denied("store_kind_mismatch:${scope.storeKind}")
        }
        if (!authorized) {
            return StoreResult.Denied("unauthorized_delete")
        }
        checkAccess(scope.principal, scope.profileId, scope.workspace)?.let { return it }

        if (writerMode == VpsWriterMode.READ_ONLY_WRITER_MISSING) {
            return StoreResult.ReadOnly("vps_sqlite_writer_missing")
        }
        if (writerMode == VpsWriterMode.INCOMPATIBLE_SCHEMA) {
            return StoreResult.IncompatibleSchema(-1, "vps_schema_incompatible_writes_disabled")
        }

        val reqJson = buildJsonObject {
            put("op", "delete")
            putScopeFields(scope)
            put("expected_revision", expectedRevision)
            put("authorized", authorized)
        }
        return when (val res = invokeScript(reqJson, isWrite = true)) {
            is ScriptInvoke.Ok -> {
                val deleted = res.obj["deleted"]?.jsonPrimitive?.booleanOrNull ?: false
                StoreResult.Ok(deleted)
            }
            is ScriptInvoke.Err -> res.error
        }
    }

    @Synchronized
    override fun closeConversation(
        scope: ChatScope,
        expectedRevision: Long,
        nowMs: Long,
    ): StoreResult<ChatConversation> {
        if (scope.storeKind != kind) {
            return StoreResult.Denied("store_kind_mismatch:${scope.storeKind}")
        }
        checkAccess(scope.principal, scope.profileId, scope.workspace)?.let { return it }

        if (writerMode == VpsWriterMode.READ_ONLY_WRITER_MISSING) {
            return StoreResult.ReadOnly("vps_sqlite_writer_missing")
        }
        if (writerMode == VpsWriterMode.INCOMPATIBLE_SCHEMA) {
            return StoreResult.IncompatibleSchema(-1, "vps_schema_incompatible_writes_disabled")
        }

        val reqJson = buildJsonObject {
            put("op", "close")
            putScopeFields(scope)
            put("expected_revision", expectedRevision)
            put("now_ms", nowMs)
        }
        return when (val res = invokeScript(reqJson, isWrite = true)) {
            is ScriptInvoke.Ok -> {
                val convEl = res.obj["conversation"]?.jsonObject
                    ?: return StoreResult.Unavailable("missing_closed_conversation")
                val parsed = parseConversationElement(convEl)
                    ?: return StoreResult.Unavailable("malformed_closed_conversation")
                if (parsed.scope != scope) return StoreResult.Denied("scope_mismatch")
                StoreResult.Ok(parsed)
            }
            is ScriptInvoke.Err -> res.error
        }
    }

    private fun checkAccess(
        principal: String,
        profileId: String,
        workspace: String,
    ): StoreResult<Nothing>? {
        if (verifiedProfile != null && (historyNamespace == null ||
                verifiedProfile.id != profileId || verifiedProfile.target.account != principal)
        ) return StoreResult.Denied("history_binding_mismatch")
        val state = accessValidator(principal, profileId, workspace)
        if (!state.hostVerified) {
            return StoreResult.Denied("host_identity_unverified")
        }
        if (state.revoked) {
            return StoreResult.Denied("account_revoked")
        }
        if (!state.accountAuthorized) {
            return StoreResult.Denied("account_unauthorized")
        }
        if (state.verifiedPrincipal != null && state.verifiedPrincipal != principal) {
            return StoreResult.Denied("principal_mismatch")
        }
        if (state.verifiedWorkspace != null && state.verifiedWorkspace != workspace) {
            return StoreResult.Denied("workspace_mismatch")
        }
        return null
    }

    private sealed class ScriptInvoke {
        data class Ok(val obj: JsonObject) : ScriptInvoke()
        data class Err(val error: StoreResult<Nothing>) : ScriptInvoke()
    }

    private sealed class PyResponse {
        data class Success(val obj: JsonObject) : PyResponse()
        data class Error(
            val code: String,
            val detail: String,
            val actualRevision: Long? = null,
            val foundVersion: Int? = null,
        ) : PyResponse()
    }

    private fun invokeScript(payload: JsonObject, isWrite: Boolean): ScriptInvoke {
        val stdinBytes = payload.toString().toByteArray(Charsets.UTF_8)
        val output = try {
            executor.run(FIXED_VPS_COMMAND, stdinBytes, timeoutMs, maxOutputBytes)
        } catch (ex: Exception) {
            return ScriptInvoke.Err(
                StoreResult.Unavailable("ssh_connection_lost:${ex.message ?: "unknown"}"),
            )
        }

        if (isWriterMissingOutput(output)) {
            writerMode = VpsWriterMode.READ_ONLY_WRITER_MISSING
            return if (isWrite) {
                ScriptInvoke.Err(StoreResult.ReadOnly("vps_sqlite_writer_missing"))
            } else {
                ScriptInvoke.Err(StoreResult.Unavailable("vps_sqlite_writer_missing"))
            }
        }

        if (output.truncated) {
            return ScriptInvoke.Err(StoreResult.Unavailable("vps_response_truncated"))
        }

        return when (val parsed = parsePythonResponse(output)) {
            is PyResponse.Success -> {
                if (isWrite || writerMode == VpsWriterMode.UNKNOWN) {
                    writerMode = VpsWriterMode.WRITER_AVAILABLE
                }
                ScriptInvoke.Ok(parsed.obj)
            }
            is PyResponse.Error -> {
                if (parsed.code == "schema_incompatible") {
                    writerMode = VpsWriterMode.INCOMPATIBLE_SCHEMA
                }
                ScriptInvoke.Err(mapError(parsed))
            }
        }
    }

    private fun isWriterMissingOutput(output: RemoteExecOutput): Boolean {
        if (output.exitCode == 127) return true
        val stderrLower = output.stderrText().lowercase()
        return "python3: not found" in stderrLower ||
            "python3: command not found" in stderrLower ||
            "no module named 'sqlite3'" in stderrLower ||
            "no module named \"sqlite3\"" in stderrLower ||
            "no module named sqlite3" in stderrLower
    }

    private fun parsePythonResponse(output: RemoteExecOutput): PyResponse {
        val stdoutStr = output.stdoutText().trim()
        if (stdoutStr.isEmpty()) {
            val stderrLower = output.stderrText().lowercase()
            return when {
                "permission denied" in stderrLower -> PyResponse.Error("permission_denied", "permission_denied")
                "no space left" in stderrLower || "disk full" in stderrLower -> PyResponse.Error("disk_full", "disk_full")
                "locked" in stderrLower || "busy" in stderrLower -> PyResponse.Error("lock_conflict", "lock_conflict")
                else -> PyResponse.Error("lost_reply", "empty_stdout_exit_${output.exitCode}")
            }
        }
        val obj = try {
            json.parseToJsonElement(stdoutStr) as? JsonObject
        } catch (_: Exception) {
            null
        } ?: return PyResponse.Error("malformed_response", "invalid_json_from_vps")

        val ok = obj["ok"]?.jsonPrimitive?.booleanOrNull ?: false
        if (ok) {
            return PyResponse.Success(obj)
        }
        val code = obj["error"]?.jsonPrimitive?.content ?: "unknown_error"
        val detail = obj["detail"]?.jsonPrimitive?.content ?: code
        val actualRev = obj["actual_revision"]?.jsonPrimitive?.longOrNull
        val foundVer = obj["found_version"]?.jsonPrimitive?.intOrNull
        return PyResponse.Error(code, detail, actualRev, foundVer)
    }

    private fun mapError(err: PyResponse.Error): StoreResult<Nothing> = when (err.code) {
        "revision_conflict", "message_id_conflict", "conversation_not_found", "lock_conflict" ->
            StoreResult.Conflict(err.code, err.actualRevision)
        "permission_denied", "unauthorized_delete" ->
            StoreResult.Denied(err.code)
        "disk_full" ->
            StoreResult.WriteFailed(err.code)
        "schema_incompatible" ->
            StoreResult.IncompatibleSchema(err.foundVersion ?: -1, err.detail)
        else ->
            StoreResult.Unavailable("${err.code}:${err.detail}")
    }

    private fun parseConversationElement(obj: JsonObject): ChatConversation? {
        return try {
            val scopeObj = obj["scope"]?.jsonObject ?: return null
            val remoteProfile = scopeObj["profile_id"]?.jsonPrimitive?.content ?: return null
            if (verifiedProfile != null && remoteProfile != historyNamespace && remoteProfile != verifiedProfile.id) {
                return null
            }
            val scope = ChatScope(
                principal = scopeObj["principal"]?.jsonPrimitive?.content ?: return null,
                profileId = verifiedProfile?.id ?: remoteProfile,
                workspace = scopeObj["workspace"]?.jsonPrimitive?.content ?: return null,
                storeKind = ChatStoreKind.VPS_SQLITE,
                conversationId = scopeObj["conversation_id"]?.jsonPrimitive?.content ?: return null,
            )
            val title = obj["title"]?.jsonPrimitive?.content ?: ""
            val revision = obj["revision"]?.jsonPrimitive?.longOrNull ?: return null
            val modelRouteId = obj["model_route_id"]?.let { if (it is JsonNull) null else it.jsonPrimitive.content }
            val createdAtMs = obj["created_at_ms"]?.jsonPrimitive?.longOrNull ?: return null
            val updatedAtMs = obj["updated_at_ms"]?.jsonPrimitive?.longOrNull ?: return null
            val activeInt = obj["active"]?.jsonPrimitive?.intOrNull
            val activeBool = obj["active"]?.jsonPrimitive?.booleanOrNull
            val active = activeBool ?: (activeInt != 0)
            val msgArr = obj["messages"]?.jsonArray ?: JsonArray(emptyList())
            val msgs = msgArr.map { parseMessageElement(it.jsonObject) ?: return null }
            ChatConversation(
                scope = scope,
                title = title,
                revision = revision,
                modelRouteId = modelRouteId,
                createdAtMs = createdAtMs,
                updatedAtMs = updatedAtMs,
                messages = msgs,
                active = active,
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseMessageElement(obj: JsonObject): ChatMessage? {
        return try {
            val messageId = obj["message_id"]?.jsonPrimitive?.content ?: return null
            val roleStr = obj["role"]?.jsonPrimitive?.content ?: return null
            val role = ChatRole.valueOf(roleStr)
            val text = obj["text"]?.jsonPrimitive?.content ?: return null
            val saveStateStr = obj["save_state"]?.jsonPrimitive?.content ?: return null
            val saveState = SaveState.valueOf(saveStateStr)
            val createdAtMs = obj["created_at_ms"]?.jsonPrimitive?.longOrNull ?: return null
            val recordedAtMs = obj["recorded_at_ms"]?.let { if (it is JsonNull) null else it.jsonPrimitive.longOrNull }
            val modelRouteId = obj["model_route_id"]?.let { if (it is JsonNull) null else it.jsonPrimitive.content }
            val reportedModelId = obj["reported_model_id"]?.let { if (it is JsonNull) null else it.jsonPrimitive.content }
            val finishReason = obj["finish_reason"]?.let { if (it is JsonNull) null else it.jsonPrimitive.content }
            val incompleteReason = obj["incomplete_reason"]?.let { if (it is JsonNull) null else it.jsonPrimitive.content }
            val chargeInt = obj["possible_charge"]?.jsonPrimitive?.intOrNull
            val chargeBool = obj["possible_charge"]?.jsonPrimitive?.booleanOrNull
            val possibleCharge = chargeBool ?: (chargeInt != 0)
            ChatMessage(
                messageId = messageId,
                role = role,
                text = text,
                saveState = saveState,
                createdAtMs = createdAtMs,
                recordedAtMs = recordedAtMs,
                modelRouteId = modelRouteId,
                reportedModelId = reportedModelId,
                finishReason = finishReason,
                incompleteReason = incompleteReason,
                possibleCharge = possibleCharge,
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putHistoryScope(profileId: String) {
        put("profile_id", historyNamespace ?: profileId)
        // Only this installation's own earlier UUID is a compatible fallback. Never import one.
        if (historyNamespace != null) put("legacy_id", profileId)
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putScopeFields(scope: ChatScope) {
        put("principal", scope.principal)
        putHistoryScope(scope.profileId)
        put("workspace", scope.workspace)
        put("conversation_id", scope.conversationId)
    }

    companion object {
        private const val SCHEMA_VERSION = 1

        // Strictly static Python 3 + sqlite3 script using double quotes only so single-quoted sh -c never needs escaping.
        // Zero user inputs appear in the command; every parameter travels as UTF-8 JSON via stdin and uses ? SQL bindings.
        val FIXED_PYTHON_SCRIPT: String = """
import errno, json, os, sqlite3, sys
os.umask(0o077)
def out(obj):
    sys.stdout.write(json.dumps(obj, separators=(",", ":")))
    sys.exit(0)
def fail(code, detail="", extra=None):
    res = {"ok": False, "error": code, "detail": detail}
    if extra:
        res.update(extra)
    out(res)
def map_exc(e):
    msg = str(e).lower()
    err_no = getattr(e, "errno", None)
    if "locked" in msg or "busy" in msg:
        fail("lock_conflict", str(e))
    if "full" in msg or err_no == errno.ENOSPC:
        fail("disk_full", str(e))
    if isinstance(e, PermissionError) or "readonly" in msg or "permission" in msg or err_no in (errno.EACCES, errno.EPERM):
        fail("permission_denied", str(e))
    fail("sqlite_error", str(e))
try:
    req = json.loads(sys.stdin.buffer.read().decode("utf-8"))
except Exception as e:
    fail("bad_request_json", str(e))
op = req.get("op", "")
base_dir = os.path.join(os.path.expanduser("~"), ".local", "share", "mythen")
db_path = os.path.join(base_dir, "chat_v1.sqlite")
if op in ("list", "load", "query"):
    if not os.path.exists(db_path):
        if op == "list":
            out({"ok": True, "conversations": []})
        elif op == "load":
            out({"ok": True, "conversation": None})
        else:
            out({"ok": True, "found": False, "conversation_revision": None})
    try:
        conn = sqlite3.connect(db_path, timeout=5.0, isolation_level=None)
        conn.execute("PRAGMA query_only=ON")
        conn.execute("PRAGMA busy_timeout=5000")
    except Exception as e:
        map_exc(e)
else:
    try:
        os.makedirs(base_dir, mode=0o700, exist_ok=True)
        os.chmod(base_dir, 0o700)
        conn = sqlite3.connect(db_path, timeout=5.0, isolation_level=None)
        if os.path.exists(db_path):
            os.chmod(db_path, 0o600)
        conn.execute("PRAGMA journal_mode=WAL")
        conn.execute("PRAGMA synchronous=NORMAL")
        conn.execute("PRAGMA busy_timeout=5000")
        conn.execute("PRAGMA foreign_keys=ON")
    except Exception as e:
        map_exc(e)
def check_schema_ro(cur):
    trow = cur.execute("SELECT name FROM sqlite_master WHERE type=? AND name=?", ("table", "meta")).fetchone()
    if trow is None:
        return 0
    row = cur.execute("SELECT value FROM meta WHERE key = ?", ("schema_version",)).fetchone()
    if row is None:
        return 1
    try:
        return int(row[0])
    except Exception:
        return -1
def ensure_schema(cur):
    cur.execute("CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
    cur.execute("CREATE TABLE IF NOT EXISTS conversations (principal TEXT NOT NULL, profile_id TEXT NOT NULL, workspace TEXT NOT NULL, conversation_id TEXT NOT NULL, title TEXT NOT NULL, revision INTEGER NOT NULL, model_route_id TEXT, created_at_ms INTEGER NOT NULL, updated_at_ms INTEGER NOT NULL, active INTEGER NOT NULL, PRIMARY KEY (principal, profile_id, workspace, conversation_id))")
    cur.execute("CREATE TABLE IF NOT EXISTS messages (principal TEXT NOT NULL, profile_id TEXT NOT NULL, workspace TEXT NOT NULL, conversation_id TEXT NOT NULL, message_id TEXT NOT NULL, seq INTEGER NOT NULL, role TEXT NOT NULL, text TEXT NOT NULL, save_state TEXT NOT NULL, created_at_ms INTEGER NOT NULL, recorded_at_ms INTEGER, model_route_id TEXT, reported_model_id TEXT, finish_reason TEXT, incomplete_reason TEXT, possible_charge INTEGER NOT NULL, PRIMARY KEY (principal, profile_id, workspace, conversation_id, message_id))")
    row = cur.execute("SELECT value FROM meta WHERE key = ?", ("schema_version",)).fetchone()
    if row is None:
        cur.execute("INSERT INTO meta (key, value) VALUES (?, ?)", ("schema_version", "1"))
        return 1
    try:
        ver = int(row[0])
    except Exception:
        ver = -1
    if ver != 1:
        return ver
    return 1
def row_to_msg(r):
    return {"message_id": r[0], "role": r[1], "text": r[2], "save_state": r[3], "created_at_ms": r[4], "recorded_at_ms": r[5], "model_route_id": r[6], "reported_model_id": r[7], "finish_reason": r[8], "incomplete_reason": r[9], "possible_charge": bool(r[10])}
def history_id(cur):
    pid = req["profile_id"]
    if "legacy_id" not in req:
        return pid
    rows = cur.execute("SELECT profile_id FROM conversations WHERE principal=? AND profile_id IN (?,?) AND workspace=? AND conversation_id=?", (req["principal"], pid, req["legacy_id"], req["workspace"], req["conversation_id"])).fetchall()
    if len(rows) > 1:
        fail("revision_conflict")
    return rows[0][0] if rows else pid
def fetch_conv(cur, p, pid, ws, cid):
    crow = cur.execute("SELECT title, revision, model_route_id, created_at_ms, updated_at_ms, active FROM conversations WHERE principal=? AND profile_id=? AND workspace=? AND conversation_id=?", (p, pid, ws, cid)).fetchone()
    if crow is None:
        return None
    mrows = cur.execute("SELECT message_id, role, text, save_state, created_at_ms, recorded_at_ms, model_route_id, reported_model_id, finish_reason, incomplete_reason, possible_charge FROM messages WHERE principal=? AND profile_id=? AND workspace=? AND conversation_id=? ORDER BY seq ASC", (p, pid, ws, cid)).fetchall()
    return {"scope": {"principal": p, "profile_id": pid, "workspace": ws, "conversation_id": cid}, "title": crow[0], "revision": crow[1], "model_route_id": crow[2], "created_at_ms": crow[3], "updated_at_ms": crow[4], "active": bool(crow[5]), "messages": [row_to_msg(m) for m in mrows]}
try:
    cur = conn.cursor()
    if op == "probe":
        cur.execute("BEGIN IMMEDIATE")
        ver = ensure_schema(cur)
        if ver != 1:
            cur.execute("ROLLBACK")
            fail("schema_incompatible", "unsupported_version", {"found_version": ver})
        cur.execute("COMMIT")
        out({"ok": True, "schema_version": 1})
    elif op == "list":
        cur.execute("BEGIN")
        ver = check_schema_ro(cur)
        if ver == 0:
            cur.execute("COMMIT")
            out({"ok": True, "conversations": []})
        if ver != 1:
            cur.execute("ROLLBACK")
            fail("schema_incompatible", "unsupported_version", {"found_version": ver})
        p, pid, ws = req["principal"], req["profile_id"], req["workspace"]
        rows = cur.execute("SELECT profile_id,conversation_id FROM conversations WHERE principal=? AND profile_id IN (?,?) AND workspace=? ORDER BY updated_at_ms DESC", (p, pid, req.get("legacy_id", pid), ws)).fetchall()
        if len({cid for _, cid in rows}) != len(rows):
            fail("revision_conflict")
        convs = [fetch_conv(cur, p, owner, ws, cid) for owner, cid in rows]
        cur.execute("COMMIT")
        out({"ok": True, "conversations": [c for c in convs if c is not None]})
    elif op == "load":
        cur.execute("BEGIN")
        ver = check_schema_ro(cur)
        if ver == 0:
            cur.execute("COMMIT")
            out({"ok": True, "conversation": None})
        if ver != 1:
            cur.execute("ROLLBACK")
            fail("schema_incompatible", "unsupported_version", {"found_version": ver})
        conv = fetch_conv(cur, req["principal"], history_id(cur), req["workspace"], req["conversation_id"])
        cur.execute("COMMIT")
        out({"ok": True, "conversation": conv})
    elif op == "query":
        cur.execute("BEGIN")
        ver = check_schema_ro(cur)
        if ver == 0:
            cur.execute("COMMIT")
            out({"ok": True, "found": False, "conversation_revision": None})
        if ver != 1:
            cur.execute("ROLLBACK")
            fail("schema_incompatible", "unsupported_version", {"found_version": ver})
        p, pid, ws, cid, mid = req["principal"], history_id(cur), req["workspace"], req["conversation_id"], req["message_id"]
        crow = cur.execute("SELECT revision FROM conversations WHERE principal=? AND profile_id=? AND workspace=? AND conversation_id=?", (p, pid, ws, cid)).fetchone()
        rev = crow[0] if crow is not None else None
        mrow = cur.execute("SELECT message_id, role, text, save_state, created_at_ms, recorded_at_ms, model_route_id, reported_model_id, finish_reason, incomplete_reason, possible_charge FROM messages WHERE principal=? AND profile_id=? AND workspace=? AND conversation_id=? AND message_id=?", (p, pid, ws, cid, mid)).fetchone()
        cur.execute("COMMIT")
        if mrow is None:
            out({"ok": True, "found": False, "conversation_revision": rev})
        else:
            out({"ok": True, "found": True, "conversation_revision": rev, "message": row_to_msg(mrow)})
    elif op == "append":
        cur.execute("BEGIN IMMEDIATE")
        ver = ensure_schema(cur)
        if ver != 1:
            cur.execute("ROLLBACK")
            fail("schema_incompatible", "unsupported_version", {"found_version": ver})
        p, pid, ws, cid = req["principal"], history_id(cur), req["workspace"], req["conversation_id"]
        exp_rev = int(req["expected_revision"])
        now_ms = int(req["now_ms"])
        msg = req["message"]
        mid = msg["message_id"]
        existing = cur.execute("SELECT role, text FROM messages WHERE principal=? AND profile_id=? AND workspace=? AND conversation_id=? AND message_id=?", (p, pid, ws, cid, mid)).fetchone()
        if existing is not None:
            if existing[0] == msg["role"] and existing[1] == msg["text"]:
                conv = fetch_conv(cur, p, pid, ws, cid)
                cur.execute("COMMIT")
                out({"ok": True, "conversation": conv})
            else:
                crow = cur.execute("SELECT revision FROM conversations WHERE principal=? AND profile_id=? AND workspace=? AND conversation_id=?", (p, pid, ws, cid)).fetchone()
                cur.execute("ROLLBACK")
                fail("message_id_conflict", "duplicate_id_different_content", {"actual_revision": crow[0] if crow else None})
        crow = cur.execute("SELECT revision, updated_at_ms FROM conversations WHERE principal=? AND profile_id=? AND workspace=? AND conversation_id=?", (p, pid, ws, cid)).fetchone()
        if crow is None:
            if exp_rev != 0:
                cur.execute("ROLLBACK")
                fail("revision_conflict", "missing_conversation", {"actual_revision": 0})
            cur.execute("INSERT INTO conversations (principal, profile_id, workspace, conversation_id, title, revision, model_route_id, created_at_ms, updated_at_ms, active) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", (p, pid, ws, cid, req.get("title") or "Chat", 1, req.get("model_route_id") or msg.get("model_route_id"), now_ms, now_ms, 1))
            next_seq = 1
        else:
            actual_rev = int(crow[0])
            if actual_rev != exp_rev:
                cur.execute("ROLLBACK")
                fail("revision_conflict", "stale_revision", {"actual_revision": actual_rev})
            max_seq_row = cur.execute("SELECT COALESCE(MAX(seq), 0) FROM messages WHERE principal=? AND profile_id=? AND workspace=? AND conversation_id=?", (p, pid, ws, cid)).fetchone()
            next_seq = int(max_seq_row[0]) + 1
            cur.execute("UPDATE conversations SET revision=?, title=COALESCE(?, title), model_route_id=COALESCE(?, model_route_id), updated_at_ms=? WHERE principal=? AND profile_id=? AND workspace=? AND conversation_id=? AND revision=?", (actual_rev + 1, req.get("title"), req.get("model_route_id"), max(int(crow[1]), now_ms), p, pid, ws, cid, actual_rev))
        cur.execute("INSERT INTO messages (principal, profile_id, workspace, conversation_id, message_id, seq, role, text, save_state, created_at_ms, recorded_at_ms, model_route_id, reported_model_id, finish_reason, incomplete_reason, possible_charge) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", (p, pid, ws, cid, mid, next_seq, msg["role"], msg["text"], msg["save_state"], int(msg["created_at_ms"]), msg.get("recorded_at_ms"), msg.get("model_route_id"), msg.get("reported_model_id"), msg.get("finish_reason"), msg.get("incomplete_reason"), 1 if msg.get("possible_charge") else 0))
        conv = fetch_conv(cur, p, pid, ws, cid)
        cur.execute("COMMIT")
        out({"ok": True, "conversation": conv})
    elif op == "close":
        cur.execute("BEGIN IMMEDIATE")
        ver = ensure_schema(cur)
        if ver != 1:
            cur.execute("ROLLBACK")
            fail("schema_incompatible", "unsupported_version", {"found_version": ver})
        p, pid, ws, cid = req["principal"], history_id(cur), req["workspace"], req["conversation_id"]
        exp_rev = int(req["expected_revision"])
        now_ms = int(req["now_ms"])
        crow = cur.execute("SELECT revision, updated_at_ms FROM conversations WHERE principal=? AND profile_id=? AND workspace=? AND conversation_id=?", (p, pid, ws, cid)).fetchone()
        if crow is None:
            cur.execute("ROLLBACK")
            fail("conversation_not_found", "missing_conversation")
        actual_rev = int(crow[0])
        if actual_rev != exp_rev:
            cur.execute("ROLLBACK")
            fail("revision_conflict", "stale_revision", {"actual_revision": actual_rev})
        cur.execute("UPDATE conversations SET active=0, revision=?, updated_at_ms=? WHERE principal=? AND profile_id=? AND workspace=? AND conversation_id=?", (actual_rev + 1, max(int(crow[1]), now_ms), p, pid, ws, cid))
        conv = fetch_conv(cur, p, pid, ws, cid)
        cur.execute("COMMIT")
        out({"ok": True, "conversation": conv})
    elif op == "delete":
        if not req.get("authorized", False):
            fail("unauthorized_delete", "explicit_authorization_required")
        cur.execute("BEGIN IMMEDIATE")
        ver = ensure_schema(cur)
        if ver != 1:
            cur.execute("ROLLBACK")
            fail("schema_incompatible", "unsupported_version", {"found_version": ver})
        p, pid, ws, cid = req["principal"], history_id(cur), req["workspace"], req["conversation_id"]
        exp_rev = req.get("expected_revision")
        crow = cur.execute("SELECT revision FROM conversations WHERE principal=? AND profile_id=? AND workspace=? AND conversation_id=?", (p, pid, ws, cid)).fetchone()
        if crow is None:
            cur.execute("COMMIT")
            out({"ok": True, "deleted": False})
        if exp_rev is not None and int(crow[0]) != int(exp_rev):
            cur.execute("ROLLBACK")
            fail("revision_conflict", "stale_revision", {"actual_revision": int(crow[0])})
        cur.execute("DELETE FROM messages WHERE principal=? AND profile_id=? AND workspace=? AND conversation_id=?", (p, pid, ws, cid))
        cur.execute("DELETE FROM conversations WHERE principal=? AND profile_id=? AND workspace=? AND conversation_id=?", (p, pid, ws, cid))
        cur.execute("COMMIT")
        out({"ok": True, "deleted": True})
    else:
        fail("unsupported_op", op)
except Exception as e:
    try:
        conn.execute("ROLLBACK")
    except Exception:
        pass
    map_exc(e)
""".trim()

        val FIXED_VPS_COMMAND: String = "python3 -c '$FIXED_PYTHON_SCRIPT'"
    }
}

data class UnresolvedSaveRecord(
    val scope: ChatScope,
    val expectedRevision: Long,
    val message: ChatMessage,
    val targetCommittedSaveState: SaveState,
    val failureReason: String,
    val title: String? = null,
    val modelRouteId: String? = null,
)

sealed class ChatTurnOutcome {
    data class Saved(
        val conversation: ChatConversation,
        val inferenceResult: InferenceResult,
        val inertOutput: InertChatOutput,
    ) : ChatTurnOutcome()

    data class ReplyReceivedSaveFailed(
        val unresolved: UnresolvedSaveRecord,
        val inferenceResult: InferenceResult,
        val inertOutput: InertChatOutput,
    ) : ChatTurnOutcome()

    data class RejectedBeforeInference(
        val reason: String,
        val storeError: StoreResult<Nothing>? = null,
    ) : ChatTurnOutcome()

    data class InferenceRejectedOrFailed(
        val inferenceResult: InferenceResult,
    ) : ChatTurnOutcome()
}

sealed class RetrySaveOutcome {
    data class SavedNow(val conversation: ChatConversation) : RetrySaveOutcome()
    data class ConfirmedAlreadyCommitted(
        val conversation: ChatConversation?,
        val message: ChatMessage,
    ) : RetrySaveOutcome()
    data class StillUnresolved(val unresolved: UnresolvedSaveRecord, val reason: String) : RetrySaveOutcome()
    data class Conflict(val reason: String, val actualRevision: Long? = null) : RetrySaveOutcome()
    data class NotFound(val reason: String) : RetrySaveOutcome()
}

/**
 * Coordinates tool-free Chat turns and storage boundaries (FR-018, FR-035..FR-037, SEC-010, SEC-016).
 * Separates model inference from history commits so a failed save never triggers duplicate inference
 * and never creates a hidden fallback copy in another store.
 */
class ChatCoordinator(
    stores: List<ChatStore>,
    initialPreference: ChatStoragePreference = ChatStoragePreference(ChatStoreKind.VPS_SQLITE),
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val storeMap: Map<ChatStoreKind, ChatStore> = stores.associateBy { it.kind }
    private val unresolvedSaves = java.util.concurrent.ConcurrentHashMap<Pair<ChatScope, String>, UnresolvedSaveRecord>()

    var preference: ChatStoragePreference = initialPreference
        private set

    @Volatile var volatileGeneration = 0L
        private set
    @Volatile var inferenceInvocationCount: Int = 0
        private set

    @Synchronized
    fun setDefaultStorePreference(nextKind: ChatStoreKind): ChatStoragePreference {
        preference = preference.withDefaultStore(nextKind)
        return preference
    }

    @Synchronized
    fun newConversationScope(
        principal: String,
        profileId: String,
        workspace: String,
        conversationId: String,
        explicitStoreKind: ChatStoreKind? = null,
    ): ChatScope = preference.scopeForNewConversation(
        principal = principal,
        profileId = profileId,
        workspace = workspace,
        conversationId = conversationId,
        explicitStoreKind = explicitStoreKind,
    )

    @Synchronized
    fun storeFor(kind: ChatStoreKind): ChatStore? = storeMap[kind]

    @Synchronized
    fun unresolvedSave(scope: ChatScope, messageId: String): UnresolvedSaveRecord? =
        unresolvedSaves[scope to messageId]

    @Synchronized
    fun allUnresolvedSaves(): List<UnresolvedSaveRecord> =
        unresolvedSaves.values.toList()

    fun sendTurn(
        scope: ChatScope,
        expectedRevision: Long,
        userMessageId: String,
        userText: String,
        assistantMessageId: String,
        route: ModelRouteProfile,
        title: String? = null,
        generation: Long = volatileGeneration,
        inferenceRunner: () -> InferenceResult,
    ): ChatTurnOutcome {
        val store = storeMap[scope.storeKind]
            ?: return ChatTurnOutcome.RejectedBeforeInference("store_unavailable:${scope.storeKind}")
        if (userText.isBlank()) {
            return ChatTurnOutcome.RejectedBeforeInference("empty_user_prompt")
        }

        val now = clockMs()
        val userMessage = ChatMessage(
            messageId = userMessageId,
            role = ChatRole.USER,
            text = userText,
            saveState = SaveState.SAVED,
            createdAtMs = now,
            recordedAtMs = now,
            modelRouteId = route.id,
            possibleCharge = route.requiresCredential,
        )

        fun appendUser() = store.appendMessage(
            scope = scope,
            expectedRevision = expectedRevision,
            message = userMessage,
            title = title,
            modelRouteId = route.id,
            nowMs = now,
        )

        val userAppend = if (scope.storeKind == ChatStoreKind.VOLATILE) {
            synchronized(this) {
                if (generation != volatileGeneration) return ChatTurnOutcome.RejectedBeforeInference("temporary_session_closed")
                appendUser()
            }
        } else appendUser()
        val afterUserConv = when (userAppend) {
            is StoreResult.Ok -> userAppend.value
            is StoreResult.Conflict -> return ChatTurnOutcome.RejectedBeforeInference("user_save_conflict:${userAppend.reason}", userAppend)
            is StoreResult.Denied -> return ChatTurnOutcome.RejectedBeforeInference("user_save_denied:${userAppend.reason}", userAppend)
            is StoreResult.ReadOnly -> return ChatTurnOutcome.RejectedBeforeInference("user_save_readonly:${userAppend.reason}", userAppend)
            is StoreResult.Unavailable -> return ChatTurnOutcome.RejectedBeforeInference("user_save_unavailable:${userAppend.reason}", userAppend)
            is StoreResult.WriteFailed -> return ChatTurnOutcome.RejectedBeforeInference("user_save_failed:${userAppend.reason}", userAppend)
            is StoreResult.IncompatibleSchema -> return ChatTurnOutcome.RejectedBeforeInference("user_save_schema:${userAppend.reason}", userAppend)
        }

        return deliverAssistantReplyAndSave(
            scope = scope,
            expectedRevision = afterUserConv.revision,
            assistantMessageId = assistantMessageId,
            route = route,
            title = title,
            generation = generation,
            inferenceRunner = inferenceRunner,
        )
    }

    fun deliverAssistantReplyAndSave(
        scope: ChatScope,
        expectedRevision: Long,
        assistantMessageId: String,
        route: ModelRouteProfile,
        title: String? = null,
        generation: Long = volatileGeneration,
        inferenceRunner: () -> InferenceResult,
    ): ChatTurnOutcome {
        val store = storeMap[scope.storeKind]
            ?: return ChatTurnOutcome.RejectedBeforeInference("store_unavailable:${scope.storeKind}")

        synchronized(this) {
            if (scope.storeKind == ChatStoreKind.VOLATILE && generation != volatileGeneration) {
                return ChatTurnOutcome.RejectedBeforeInference("temporary_session_closed")
            }
            inferenceInvocationCount += 1
        }
        val rawResult = inferenceRunner()

        // Enforce tool-free Chat (FR-018, SEC-010).
        if (rawResult.outcome == InferenceOutcome.TOOL_CALL_ONLY) {
            return ChatTurnOutcome.InferenceRejectedOrFailed(rawResult)
        }
        if (rawResult.error || (rawResult.refused && !rawResult.incomplete)) {
            return ChatTurnOutcome.InferenceRejectedOrFailed(rawResult)
        }
        if (rawResult.incomplete && rawResult.text.isBlank()) {
            return ChatTurnOutcome.InferenceRejectedOrFailed(rawResult)
        }
        if (rawResult.complete && rawResult.text.isBlank()) {
            return ChatTurnOutcome.InferenceRejectedOrFailed(
                rawResult.copy(
                    outcome = InferenceOutcome.ERROR,
                    complete = false,
                    error = true,
                    errorCode = rawResult.errorCode ?: "empty_assistant_text",
                ),
            )
        }

        val inert = renderInertChatText(rawResult.text)
        val now = clockMs()
        val targetCommitState = if (rawResult.incomplete) SaveState.INCOMPLETE_STREAM else SaveState.SAVED
        val assistantMsg = ChatMessage(
            messageId = assistantMessageId,
            role = ChatRole.ASSISTANT,
            text = inert.plainText,
            saveState = targetCommitState,
            createdAtMs = now,
            recordedAtMs = now,
            modelRouteId = route.id,
            reportedModelId = rawResult.reportedModelId,
            finishReason = rawResult.finishReason,
            incompleteReason = if (rawResult.incomplete) rawResult.errorMessage ?: rawResult.finishReason ?: "incomplete_stream" else null,
            possibleCharge = rawResult.possibleCharge,
        )

        fun commitReply() = when (
            val appendRes = store.appendMessage(
                scope = scope,
                expectedRevision = expectedRevision,
                message = assistantMsg,
                title = title,
                modelRouteId = route.id,
                nowMs = now,
            )
        ) {
            is StoreResult.Ok -> ChatTurnOutcome.Saved(appendRes.value, rawResult, inert)
            else -> {
                val reason = describeStoreFailure(appendRes)
                val unresolved = UnresolvedSaveRecord(
                    scope = scope,
                    expectedRevision = expectedRevision,
                    message = assistantMsg.copy(saveState = SaveState.UNRESOLVED_SAVE, recordedAtMs = null),
                    targetCommittedSaveState = targetCommitState,
                    failureReason = reason,
                    title = title,
                    modelRouteId = route.id,
                )
                unresolvedSaves[scope to assistantMessageId] = unresolved
                ChatTurnOutcome.ReplyReceivedSaveFailed(unresolved, rawResult, inert)
            }
        }
        if (scope.storeKind != ChatStoreKind.VOLATILE) return commitReply()
        return synchronized(this) {
            if (generation == volatileGeneration) commitReply()
            else ChatTurnOutcome.InferenceRejectedOrFailed(
                InferenceResult(InferenceOutcome.ERROR, "", requestedModel = route.model, errorCode = "temporary_session_closed"),
            )
        }
    }

    /**
     * Retries saving a previously received assistant message ONLY against its original store.
     * Queries the target store by [messageId] first and never repeats model inference.
     */
    fun retrySave(scope: ChatScope, messageId: String): RetrySaveOutcome {
        val key = scope to messageId
        val record = unresolvedSaves[key]
            ?: return RetrySaveOutcome.NotFound("no_unresolved_save_for_scope_and_message")
        val store = storeMap[record.scope.storeKind]
            ?: return RetrySaveOutcome.StillUnresolved(record, "store_unavailable:${record.scope.storeKind}")

        when (val lookup = store.queryMessage(record.scope, messageId)) {
            is StoreResult.Ok -> when (val found = lookup.value) {
                is MessageLookup.Found -> {
                    return if (found.message.matchesContent(record.message)) {
                        unresolvedSaves.remove(key)
                        val loaded = (store.loadConversation(record.scope) as? StoreResult.Ok)?.value
                        RetrySaveOutcome.ConfirmedAlreadyCommitted(loaded, found.message)
                    } else {
                        RetrySaveOutcome.Conflict("message_id_conflict", found.conversationRevision)
                    }
                }
                is MessageLookup.Missing -> {
                    val actualRev = found.conversationRevision
                    if (actualRev != null && actualRev != record.expectedRevision) {
                        return RetrySaveOutcome.Conflict(
                            reason = "revision_conflict_during_retry",
                            actualRevision = actualRev,
                        )
                    }
                }
            }
            else -> {
                val reason = describeStoreFailure(lookup)
                val updated = record.copy(failureReason = reason)
                unresolvedSaves[key] = updated
                return RetrySaveOutcome.StillUnresolved(updated, reason)
            }
        }

        val now = clockMs()
        val msgToCommit = record.message.copy(
            saveState = record.targetCommittedSaveState,
            recordedAtMs = now,
        )
        return when (
            val retryAppend = store.appendMessage(
                scope = record.scope,
                expectedRevision = record.expectedRevision,
                message = msgToCommit,
                title = record.title,
                modelRouteId = record.modelRouteId,
                nowMs = now,
            )
        ) {
            is StoreResult.Ok -> {
                unresolvedSaves.remove(key)
                RetrySaveOutcome.SavedNow(retryAppend.value)
            }
            is StoreResult.Conflict -> RetrySaveOutcome.Conflict(retryAppend.reason, retryAppend.actualRevision)
            else -> {
                val reason = describeStoreFailure(retryAppend)
                val updated = record.copy(failureReason = reason)
                unresolvedSaves[key] = updated
                RetrySaveOutcome.StillUnresolved(updated, reason)
            }
        }
    }

    @Synchronized
    fun wipeVolatileState() {
        volatileGeneration++
        (storeMap[ChatStoreKind.VOLATILE] as? VolatileMemoryChatStore)?.wipe()
        unresolvedSaves.keys.removeAll { it.first.storeKind == ChatStoreKind.VOLATILE }
    }

    private fun describeStoreFailure(result: StoreResult<*>): String = when (result) {
        is StoreResult.Conflict -> "conflict:${result.reason}"
        is StoreResult.Denied -> "denied:${result.reason}"
        is StoreResult.ReadOnly -> "read_only:${result.reason}"
        is StoreResult.Unavailable -> "unavailable:${result.reason}"
        is StoreResult.WriteFailed -> "write_failed:${result.reason}"
        is StoreResult.IncompatibleSchema -> "incompatible_schema:${result.foundVersion}:${result.reason}"
        is StoreResult.Ok -> "ok"
    }
}
