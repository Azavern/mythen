package com.mythen.core.recovery

import com.mythen.core.ProtectedStorage
import com.mythen.core.StorageReadResult
import com.mythen.core.chat.ChatConversation
import com.mythen.core.chat.ChatMessage
import com.mythen.core.chat.ChatRole
import com.mythen.core.chat.ChatScope
import com.mythen.core.chat.ChatStoreKind
import com.mythen.core.chat.DeviceEncryptedChatStore
import com.mythen.core.chat.SaveState
import com.mythen.core.chat.StoreResult
import com.mythen.core.ssh.HostPin
import com.mythen.core.ssh.SshProfile
import com.mythen.core.ssh.SshTarget
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CleanupAndBackupTest {
    private val fastKdf = Argon2KdfParams(
        version = Argon2KdfParams.EXPECTED_VERSION,
        memoryKb = 1_024,
        iterations = 1,
        parallelism = 1,
    )
    private val passphrase = "correct-horse-staple-42".toCharArray()
    private val mb = 1_000_000L
    private val fixedNowMs = 1_760_000_000_000L

    private fun workedFixture(
        principal: String = "owner-1",
        workspace: String = "ws-personal",
        storeId: String = "vps-store-a",
    ): List<RetentionCandidate> = listOf(
        RetentionCandidate("c-45d", revision = 1, byteSize = 25 * mb, lastUpdatedMs = fixedNowMs - 45 * MILLIS_PER_DAY, active = false, principal = principal, workspace = workspace, storeId = storeId),
        RetentionCandidate("c-20d", revision = 1, byteSize = 15 * mb, lastUpdatedMs = fixedNowMs - 20 * MILLIS_PER_DAY, active = false, principal = principal, workspace = workspace, storeId = storeId),
        RetentionCandidate("c-10d", revision = 1, byteSize = 30 * mb, lastUpdatedMs = fixedNowMs - 10 * MILLIS_PER_DAY, active = false, principal = principal, workspace = workspace, storeId = storeId),
        RetentionCandidate("c-02d", revision = 1, byteSize = 50 * mb, lastUpdatedMs = fixedNowMs - 2 * MILLIS_PER_DAY, active = false, principal = principal, workspace = workspace, storeId = storeId),
    )

    @Test
    fun `retention policy starts with both limits off and rejects zero or negative values`() {
        val defaultPolicy = RetentionPolicy(storeId = "device-store")
        assertNull(defaultPolicy.maxAgeDays)
        assertNull(defaultPolicy.maxTotalBytes)
        assertFalse(defaultPolicy.autoCleanupEnabled)
        assertEquals(CleanupMode.ASK_EVERY_TIME, defaultPolicy.mode())

        assertNotNull(validateRetentionLimits(maxAgeDays = 0, maxTotalBytes = null))
        assertNotNull(validateRetentionLimits(maxAgeDays = -5, maxTotalBytes = null))
        assertNotNull(validateRetentionLimits(maxAgeDays = null, maxTotalBytes = 0L))
        assertNotNull(validateRetentionLimits(maxAgeDays = null, maxTotalBytes = -100L))
        assertNull(validateRetentionLimits(maxAgeDays = 30, maxTotalBytes = 100 * mb))

        try {
            RetentionPolicy(storeId = "s", maxAgeDays = 0)
            throw AssertionError("Expected IllegalArgumentException for maxAgeDays = 0")
        } catch (_: IllegalArgumentException) {
            // expected
        }
        try {
            RetentionPolicy(storeId = "s", maxTotalBytes = -1L)
            throw AssertionError("Expected IllegalArgumentException for maxTotalBytes = -1")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }

    @Test
    fun `blueprint 120 MB fixture covers all combinations and counts overlap once`() {
        val manager = PersonalRetentionManager(clock = { fixedNowMs })
        val scope = CleanupScope(principal = "owner-1", workspace = "ws-personal", storeId = "vps-store-a")
        val items = workedFixture()

        // Off / Off -> none, 120 MB remaining
        val none = manager.previewCleanup(RetentionPolicy("vps-store-a"), scope, items)
        assertTrue(none.selectedIds.isEmpty())
        assertEquals(120 * mb, none.projectedRemainingBytes)

        // 30 days / Off -> 45-day chat (25 MB), 95 MB remaining
        val ageOnly = manager.previewCleanup(RetentionPolicy("vps-store-a", maxAgeDays = 30), scope, items)
        assertEquals(listOf("c-45d"), ageOnly.selectedIds)
        assertEquals(25 * mb, ageOnly.recoverableBytes)
        assertEquals(95 * mb, ageOnly.projectedRemainingBytes)

        // Off / 100 MB -> 45-day chat (25 MB), 95 MB remaining
        val sizeOnly = manager.previewCleanup(RetentionPolicy("vps-store-a", maxTotalBytes = 100 * mb), scope, items)
        assertEquals(listOf("c-45d"), sizeOnly.selectedIds)
        assertEquals(25 * mb, sizeOnly.recoverableBytes)
        assertEquals(95 * mb, sizeOnly.projectedRemainingBytes)

        // 30 days + 100 MB -> same 25 MB counted ONCE, 95 MB remaining
        val overlap = manager.previewCleanup(RetentionPolicy("vps-store-a", maxAgeDays = 30, maxTotalBytes = 100 * mb), scope, items)
        assertEquals(listOf("c-45d"), overlap.selectedIds)
        assertEquals(25 * mb, overlap.recoverableBytes)
        assertEquals(95 * mb, overlap.projectedRemainingBytes)

        // 30 days + 80 MB -> adds 20-day chat (15 MB), 80 MB remaining
        val tighter = manager.previewCleanup(RetentionPolicy("vps-store-a", maxAgeDays = 30, maxTotalBytes = 80 * mb), scope, items)
        assertEquals(listOf("c-45d", "c-20d"), tighter.selectedIds)
        assertEquals(40 * mb, tighter.recoverableBytes)
        assertEquals(80 * mb, tighter.projectedRemainingBytes)
        assertEquals(0L, tighter.unresolvedExcessBytes)
    }

    @Test
    fun `equality boundaries unreliable timestamps and exclusions behave safely`() {
        val manager = PersonalRetentionManager(clock = { fixedNowMs })
        val scope = CleanupScope(principal = "owner-1", workspace = "ws-personal", storeId = "device-store")

        // Age equality: exactly 30 days qualifies; 29 days 23h does not.
        // Size equality: total exactly 100 MB proposes zero extra deletions.
        val boundaryItems = listOf(
            RetentionCandidate("exact-30d", 1, 20 * mb, fixedNowMs - 30 * MILLIS_PER_DAY, false, "owner-1", "ws-personal", "device-store"),
            RetentionCandidate("newer-than-30d", 1, 80 * mb, fixedNowMs - (30 * MILLIS_PER_DAY - 1000L), false, "owner-1", "ws-personal", "device-store"),
        )
        val exactAge = manager.previewCleanup(RetentionPolicy("device-store", maxAgeDays = 30), scope, boundaryItems)
        assertEquals(listOf("exact-30d"), exactAge.selectedIds)

        val exactSize = manager.previewCleanup(RetentionPolicy("device-store", maxTotalBytes = 100 * mb), scope, boundaryItems)
        assertTrue(exactSize.selectedIds.isEmpty())
        assertEquals(100 * mb, exactSize.projectedRemainingBytes)

        // Future timestamp refused
        val futureItems = listOf(
            RetentionCandidate("future", 1, 50 * mb, fixedNowMs + 60_000L, false, "owner-1", "ws-personal", "device-store"),
        )
        val futurePreview = manager.previewCleanup(RetentionPolicy("device-store", maxAgeDays = 1, maxTotalBytes = 10 * mb), scope, futureItems)
        assertTrue(futurePreview.selectedIds.isEmpty())
        assertTrue(futurePreview.estimateStale)
        assertEquals(CleanupRejectionReason.UNRELIABLE_TIMESTAMP, futurePreview.uncertaintyReason)

        // Unreliable timestamp flag refused
        val unreliableItems = listOf(
            RetentionCandidate("bad-ts", 1, 50 * mb, fixedNowMs - 40 * MILLIS_PER_DAY, false, "owner-1", "ws-personal", "device-store", timestampReliable = false),
        )
        val unreliablePreview = manager.previewCleanup(RetentionPolicy("device-store", maxAgeDays = 1), scope, unreliableItems)
        assertTrue(unreliablePreview.selectedIds.isEmpty())
        assertEquals(CleanupRejectionReason.UNRELIABLE_TIMESTAMP, unreliablePreview.uncertaintyReason)

        // Oversized active thread, other principal, other store, temporary, audit, and shared data strictly excluded
        val mixedItems = listOf(
            RetentionCandidate("active-huge", 1, 150 * mb, fixedNowMs - 90 * MILLIS_PER_DAY, active = true, "owner-1", "ws-personal", "device-store"),
            RetentionCandidate("other-principal", 1, 90 * mb, fixedNowMs - 90 * MILLIS_PER_DAY, active = false, "owner-2", "ws-personal", "device-store"),
            RetentionCandidate("other-store", 1, 90 * mb, fixedNowMs - 90 * MILLIS_PER_DAY, active = false, "owner-1", "ws-personal", "vps-store-b"),
            RetentionCandidate("temp-chat", 1, 90 * mb, fixedNowMs - 90 * MILLIS_PER_DAY, active = false, "owner-1", "ws-personal", "device-store", isTemporary = true),
            RetentionCandidate("audit-rec", 1, 90 * mb, fixedNowMs - 90 * MILLIS_PER_DAY, active = false, "owner-1", "ws-personal", "device-store", isAudit = true),
            RetentionCandidate("shared-rec", 1, 90 * mb, fixedNowMs - 90 * MILLIS_PER_DAY, active = false, "owner-1", "ws-personal", "device-store", isShared = true),
        )
        val mixedPreview = manager.previewCleanup(RetentionPolicy("device-store", maxAgeDays = 1, maxTotalBytes = 100 * mb), scope, mixedItems)
        assertTrue(mixedPreview.selectedIds.isEmpty())
        assertEquals(150 * mb, mixedPreview.totalBytesInScope)
        assertEquals(50 * mb, mixedPreview.unresolvedExcessBytes)

        // Host offline marks preview stale and refuses commit
        val offlineScope = scope.copy(hostConnected = false)
        val offlinePreview = manager.previewCleanup(RetentionPolicy("device-store", maxAgeDays = 1), offlineScope, boundaryItems)
        assertTrue(offlinePreview.estimateStale)
        assertEquals(CleanupRejectionReason.DISCONNECTED, offlinePreview.uncertaintyReason)
        val offlineCommit = manager.commitCleanup(
            token = offlinePreview,
            currentPolicy = RetentionPolicy("device-store", maxAgeDays = 1),
            currentScope = offlineScope,
            currentCandidates = boundaryItems,
            userConfirmedBatch = true,
            executor = { _, _, _, _, _ -> DeletionOutcome.CONFIRMED },
        )
        assertEquals(CleanupCommitStatus.REJECTED_DISCONNECTED, offlineCommit.status)
    }

    @Test
    fun `changed_cleanup_batch rejects edit account change cancel expiry and disconnect`() {
        var now = fixedNowMs
        val manager = PersonalRetentionManager(clock = { now })
        val scope = CleanupScope("owner-1", "ws-personal", "vps-store-a")
        val policy = RetentionPolicy("vps-store-a", maxAgeDays = 30, maxTotalBytes = 80 * mb)
        val items = workedFixture()
        var deleteCalls = 0

        // 1. Message added after preview (revision & byteSize changed)
        val token1 = manager.previewCleanup(policy, scope, items)
        val edited = items.map {
            if (it.conversationId == "c-45d") it.copy(revision = 2, byteSize = 26 * mb) else it
        }
        val editResult = manager.commitCleanup(token1, policy, scope, edited, true, { _, _, _, _, _ ->
            deleteCalls++
            DeletionOutcome.CONFIRMED
        })
        assertEquals(CleanupCommitStatus.REJECTED_CHANGED_BATCH, editResult.status)
        assertEquals(0, editResult.confirmedCount)
        assertEquals(2, editResult.retainedCount)
        assertEquals(0, editResult.unknownCount)
        assertEquals(0, deleteCalls)

        // 2. Account / principal changed
        val token2 = manager.previewCleanup(policy, scope, items)
        val wrongAccount = manager.commitCleanup(token2, policy, scope.copy(principal = "owner-2"), items, true, { _, _, _, _, _ ->
            deleteCalls++
            DeletionOutcome.CONFIRMED
        })
        assertEquals(CleanupCommitStatus.REJECTED_WRONG_SCOPE, wrongAccount.status)
        assertEquals(0, deleteCalls)

        // 3. Cancelled token
        val token3 = manager.previewCleanup(policy, scope, items)
        manager.cancelPreview(token3.tokenId)
        val cancelled = manager.commitCleanup(token3, policy, scope, items, true, { _, _, _, _, _ ->
            deleteCalls++
            DeletionOutcome.CONFIRMED
        })
        assertEquals(CleanupCommitStatus.REJECTED_EXPIRED, cancelled.status)
        assertEquals(0, deleteCalls)

        // 4. Expired token
        val token4 = manager.previewCleanup(policy, scope, items, ttlMs = 10_000L)
        now += 10_000L
        val expired = manager.commitCleanup(token4, policy, scope, items, true, { _, _, _, _, _ ->
            deleteCalls++
            DeletionOutcome.CONFIRMED
        })
        assertEquals(CleanupCommitStatus.REJECTED_EXPIRED, expired.status)
        assertEquals(0, deleteCalls)

        // 5. Disconnected before commit
        val token5 = manager.previewCleanup(policy, scope, items)
        val disconnected = manager.commitCleanup(token5, policy, scope.copy(hostConnected = false), items, true, { _, _, _, _, _ ->
            deleteCalls++
            DeletionOutcome.CONFIRMED
        })
        assertEquals(CleanupCommitStatus.REJECTED_DISCONNECTED, disconnected.status)
        assertEquals(0, deleteCalls)
    }

    @Test
    fun `revoke after first of two removals leaves second untouched and reports separate counts`() {
        val manager = PersonalRetentionManager(clock = { fixedNowMs })
        val scope = CleanupScope("owner-1", "ws-personal", "vps-store-a")
        val policy = RetentionPolicy("vps-store-a", maxAgeDays = 30, maxTotalBytes = 80 * mb, autoCleanupEnabled = true)
        val items = workedFixture()

        manager.enableAutoCleanup("owner-1", "ws-personal", "vps-store-a", policy)
        val token = manager.previewCleanup(policy, scope, items)
        assertEquals(listOf("c-45d", "c-20d"), token.selectedIds)

        val deleted = mutableListOf<String>()
        val result = manager.commitCleanup(
            token = token,
            currentPolicy = policy,
            currentScope = scope,
            currentCandidates = items,
            userConfirmedBatch = false,
            executor = { expected, _, _, _, _ ->
                deleted.add(expected.conversationId)
                // Revoke automatic mode immediately after the first removal.
                manager.revokeAutoCleanup("owner-1", "ws-personal", "vps-store-a")
                DeletionOutcome.CONFIRMED
            },
        )
        assertEquals(CleanupCommitStatus.PARTIAL_REVOKED, result.status)
        assertEquals(listOf("c-45d"), deleted)
        assertEquals(1, result.confirmedCount)
        assertEquals(1, result.retainedCount)
        assertEquals(0, result.unknownCount)
        assertEquals(listOf("c-45d"), result.confirmedIds)
        assertEquals(listOf("c-20d"), result.retainedIds)
        assertNull(manager.activeAutoGrant("owner-1", "ws-personal", "vps-store-a"))

        // Unknown interrupted outcome reported separately from confirmed and retained.
        val token2 = manager.previewCleanup(policy.withAutoCleanup(false), scope, items)
        val interrupted = manager.commitCleanup(
            token = token2,
            currentPolicy = policy.withAutoCleanup(false),
            currentScope = scope,
            currentCandidates = items,
            userConfirmedBatch = true,
            executor = { _, _, _, _, _ -> DeletionOutcome.UNKNOWN_INTERRUPTED },
        )
        assertEquals(CleanupCommitStatus.PARTIAL_INTERRUPTED, interrupted.status)
        assertEquals(0, interrupted.confirmedCount)
        assertEquals(1, interrupted.retainedCount)
        assertEquals(1, interrupted.unknownCount)
        assertEquals(listOf("c-45d"), interrupted.unknownIds)
        assertEquals(listOf("c-20d"), interrupted.retainedIds)

        // Multi-client unchecked blocks automatic cleanup.
        val policyRev3 = policy.withAutoCleanup(true)
        manager.enableAutoCleanup("owner-1", "ws-personal", "vps-store-a", policyRev3)
        val token3 = manager.previewCleanup(policyRev3, scope, items)
        val multiClientBlocked = manager.commitCleanup(
            token = token3,
            currentPolicy = policyRev3,
            currentScope = scope.copy(multiClientActivityVerified = false),
            currentCandidates = items,
            userConfirmedBatch = false,
            executor = { _, _, _, _, _ -> throw AssertionError("Must not delete when multi-client check is unknown") },
        )
        assertEquals(CleanupCommitStatus.REJECTED_UNVERIFIED_MULTI_CLIENT, multiClientBlocked.status)
    }

    @Test
    fun `all seven non-empty backup category combinations round-trip exactly`() {
        val secretPin = HostPin("ssh-ed25519", "SHA256:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA")
        val profile = SshProfile(
            id = UUID.fromString("11111111-1111-1111-1111-111111111111").toString(),
            label = "Alpha VPS",
            target = SshTarget("alpha.example.test", 22, "devuser"),
            pin = secretPin,
            savedKeyUri = "content://keys/SECRET_KEY_URI_MARKER",
            savedKeyName = "SECRET_KEY_NAME_MARKER",
        )
        val settings = PortableSettings(
            locale = "ID",
            appearance = "DARK",
            sessionLayout = "QUICK_TABS",
            retentionLimits = listOf(RetentionPolicy("device-store", maxAgeDays = 30, autoCleanupEnabled = true)),
        )
        val deviceThread = PortableChatThread(
            conversationId = "dev-chat-1",
            title = "Local Marker Thread",
            updatedAtMs = fixedNowMs,
            messages = listOf(PortableChatMessage("m1", "USER", "DEVICE_CHAT_MARKER", fixedNowMs)),
        )
        val vpsThread = PortableChatThread(
            conversationId = "vps-chat-1",
            title = "Remote Thread",
            updatedAtMs = fixedNowMs,
            messages = listOf(PortableChatMessage("m2", "USER", "VPS_CHAT_SHOULD_EXCLUDE", fixedNowMs)),
        )
        val tempThread = PortableChatThread(
            conversationId = "tmp-chat-1",
            title = "Temp Thread",
            updatedAtMs = fixedNowMs,
            messages = listOf(PortableChatMessage("m3", "USER", "TEMP_CHAT_SHOULD_EXCLUDE", fixedNowMs)),
        )

        val combinations = listOf(
            setOf(BackupCategory.SETTINGS),
            setOf(BackupCategory.SSH_PROFILES),
            setOf(BackupCategory.DEVICE_CHATS),
            setOf(BackupCategory.SETTINGS, BackupCategory.SSH_PROFILES),
            setOf(BackupCategory.SETTINGS, BackupCategory.DEVICE_CHATS),
            setOf(BackupCategory.SSH_PROFILES, BackupCategory.DEVICE_CHATS),
            setOf(BackupCategory.SETTINGS, BackupCategory.SSH_PROFILES, BackupCategory.DEVICE_CHATS),
        )

        for (combo in combinations) {
            val exported = MythenArchiveCodec.exportArchive(
                input = BackupExportInput(
                    selectedCategories = combo,
                    settings = settings,
                    sshProfiles = listOf(profile),
                    chats = listOf(
                        ExportChatCandidate(deviceThread, ChatHistoryMode.DEVICE_ONLY),
                        ExportChatCandidate(vpsThread, ChatHistoryMode.VPS),
                        ExportChatCandidate(tempThread, ChatHistoryMode.TEMPORARY),
                    ),
                ),
                passphrase = passphrase,
                createdAtMs = fixedNowMs,
                kdfParams = fastKdf,
            )
            assertTrue("Export failed for $combo", exported is ArchiveExportResult.Success)
            val success = exported as ArchiveExportResult.Success

            // Ciphertext must not leak plaintext manifest or category markers.
            val rawUtf8 = String(success.bytes, Charsets.ISO_8859_1)
            assertFalse(rawUtf8.contains("DEVICE_CHAT_MARKER"))
            assertFalse(rawUtf8.contains("alpha.example.test"))
            assertFalse(rawUtf8.contains("SECRET_KEY_URI_MARKER"))
            assertFalse(rawUtf8.contains("selectedCategories"))

            val previewRes = MythenArchiveCodec.previewRestore(success.bytes, passphrase)
            assertTrue("Preview failed for $combo", previewRes is RestorePreviewResult.Ready)
            val preview = (previewRes as RestorePreviewResult.Ready).preview
            assertEquals(combo, preview.manifest.selectedCategories.toSet())
            assertEquals(BackupCategory.SETTINGS in combo, preview.settingsToApply != null)
            assertEquals(BackupCategory.SSH_PROFILES in combo, preview.profilesToAdd.isNotEmpty())
            assertEquals(BackupCategory.DEVICE_CHATS in combo, preview.chatsToAdd.isNotEmpty())
            assertEquals(BackupCategory.DEVICE_CHATS in combo, preview.manifest.sensitiveTextWarning)

            if (BackupCategory.SETTINGS in combo) {
                assertTrue(preview.settingsToApply!!.retentionLimits.all { !it.autoCleanupEnabled })
            }
            if (BackupCategory.SSH_PROFILES in combo) {
                val restored = preview.profilesToAdd.single()
                assertNull(restored.profile.pin)
                assertNull(restored.profile.savedKeyUri)
                assertNull(restored.profile.savedKeyName)
                assertFalse(restored.connected)
                assertFalse(restored.trustVerified)
                assertTrue(restored.credentialsRequired)
            }
            if (BackupCategory.DEVICE_CHATS in combo) {
                assertEquals(listOf("dev-chat-1"), preview.chatsToAdd.map { it.conversationId })
                assertTrue(preview.chatsToAdd.none { it.conversationId in setOf("vps-chat-1", "tmp-chat-1") })
            }
        }
    }

    @Test
    fun `archive rejects empty selection weak passphrase wrong passphrase tamper truncation version and oversize`() {
        val input = BackupExportInput(
            selectedCategories = setOf(BackupCategory.SETTINGS),
            settings = PortableSettings(locale = "EN"),
        )

        // Empty selection
        val empty = MythenArchiveCodec.exportArchive(input.copy(selectedCategories = emptySet()), passphrase, kdfParams = fastKdf)
        assertEquals(ArchiveError.EMPTY_CATEGORY_SELECTION, (empty as ArchiveExportResult.Failed).error)

        // Weak / blank passphrases
        for (bad in listOf("", "   ", "short", "aaaaaaaaaaaa")) {
            val weak = MythenArchiveCodec.exportArchive(input, bad.toCharArray(), kdfParams = fastKdf)
            assertEquals(ArchiveError.WEAK_PASSPHRASE, (weak as ArchiveExportResult.Failed).error)
        }

        val ok = MythenArchiveCodec.exportArchive(input, passphrase, kdfParams = fastKdf) as ArchiveExportResult.Success

        // Wrong passphrase
        val wrongPass = MythenArchiveCodec.previewRestore(ok.bytes, "wrong-passphrase-999".toCharArray())
        assertEquals(ArchiveError.AUTHENTICATION_FAILED, (wrongPass as RestorePreviewResult.Rejected).error)

        // Tampered header byte (authenticated via AAD)
        val tamperedHeader = ok.bytes.copyOf().also { it[15] = (it[15].toInt() + 1).toByte() }
        assertEquals(
            ArchiveError.AUTHENTICATION_FAILED,
            (MythenArchiveCodec.previewRestore(tamperedHeader, passphrase) as RestorePreviewResult.Rejected).error,
        )

        // Tampered ciphertext byte
        val tamperedBody = ok.bytes.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 0x01).toByte() }
        assertEquals(
            ArchiveError.AUTHENTICATION_FAILED,
            (MythenArchiveCodec.previewRestore(tamperedBody, passphrase) as RestorePreviewResult.Rejected).error,
        )

        // Truncated archive
        val truncated = ok.bytes.copyOfRange(0, ok.bytes.size - 1)
        assertEquals(
            ArchiveError.AUTHENTICATION_FAILED,
            (MythenArchiveCodec.previewRestore(truncated, passphrase) as RestorePreviewResult.Rejected).error,
        )
        val tiny = ok.bytes.copyOfRange(0, 20)
        assertEquals(
            ArchiveError.TRUNCATED_ARCHIVE,
            (MythenArchiveCodec.previewRestore(tiny, passphrase) as RestorePreviewResult.Rejected).error,
        )

        // Unsupported version
        val badVersion = ok.bytes.copyOf().also {
            it[8] = 0x00
            it[9] = 0x02
        }
        assertEquals(
            ArchiveError.UNSUPPORTED_VERSION,
            (MythenArchiveCodec.previewRestore(badVersion, passphrase) as RestorePreviewResult.Rejected).error,
        )

        // Oversized input cap
        assertEquals(
            ArchiveError.OVERSIZED_INPUT,
            (MythenArchiveCodec.previewRestore(ok.bytes, passphrase, maxArchiveBytes = ok.bytes.size - 1) as RestorePreviewResult.Rejected).error,
        )

        // Partial export sink failure never claims success
        val partial = MythenArchiveCodec.exportToSink(input, passphrase, { false }, kdfParams = fastKdf)
        assertTrue(partial is ArchiveExportResult.Failed)
        assertTrue((partial as ArchiveExportResult.Failed).partialFileMayExist)
    }

    @Test
    fun `restore_untrusted_profile strips all forbidden secrets trust and grants and keeps store unchanged on cancel`() {
        val secretMarkers = listOf(
            "MARKER_PW_781",
            "MARKER_PRIVKEY_923",
            "MARKER_PASSPHRASE_441",
            "MARKER_KEYURI_552",
            "MARKER_KEYNAME_663",
            "MARKER_PIN_774",
            "MARKER_BOTTOKEN_885",
            "MARKER_SESSION_996",
            "MARKER_AUTOG_107",
            "MARKER_LOCKBYP_218",
            "MARKER_APPROVAL_329",
        )
        val craftedJson = """
            {
              "schemaVersion": 1,
              "manifest": {
                "archiveId": "arch-evil-1",
                "schemaVersion": 1,
                "createdAtMs": $fixedNowMs,
                "selectedCategories": ["SETTINGS", "SSH_PROFILES"],
                "settingsCount": 1,
                "sshProfilesCount": 1,
                "deviceChatsCount": 0,
                "excludedSummary": [],
                "sensitiveTextWarning": false
              },
              "botToken": "MARKER_BOTTOKEN_885",
              "pendingApprovals": ["MARKER_APPROVAL_329"],
              "settings": {
                "locale": "EN",
                "appearance": "DARK",
                "sessionLayout": "GROUPED_PANEL",
                "lockBypass": "MARKER_LOCKBYP_218",
                "automationGrant": "MARKER_AUTOG_107",
                "retentionLimits": [
                  {
                    "storeId": "device-store",
                    "maxAgeDays": 30,
                    "autoCleanupEnabled": true,
                    "policyRevision": 4
                  }
                ]
              },
              "sshProfiles": [
                {
                  "id": "22222222-2222-2222-2222-222222222222",
                  "label": "Untrusted Host",
                  "host": "untrusted.example.test",
                  "port": 2222,
                  "account": "alice",
                  "password": "MARKER_PW_781",
                  "privateKey": "MARKER_PRIVKEY_923",
                  "passphrase": "MARKER_PASSPHRASE_441",
                  "savedKeyUri": "MARKER_KEYURI_552",
                  "savedKeyName": "MARKER_KEYNAME_663",
                  "pin": "MARKER_PIN_774",
                  "sessionHandle": "MARKER_SESSION_996",
                  "pendingApproval": "MARKER_APPROVAL_329"
                }
              ]
            }
        """.trimIndent()

        val forgedArchive = MythenArchiveCodec.encryptRawPayloadForTest(craftedJson, passphrase, fastKdf)
        val inconsistent = MythenArchiveCodec.encryptRawPayloadForTest(
            craftedJson.replace("\"sshProfilesCount\": 1", "\"sshProfilesCount\": 2"), passphrase, fastKdf,
        )
        assertTrue(
            MythenArchiveCodec.previewRestore(
                inconsistent, passphrase, requestedCategories = setOf(BackupCategory.SETTINGS),
            ) is RestorePreviewResult.Rejected,
        )
        val existingProfile = SshProfile(
            id = "33333333-3333-3333-3333-333333333333",
            label = "Existing Host",
            target = SshTarget("existing.example.test", 22, "bob"),
            pin = HostPin("ssh-ed25519", "SHA256:BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB"),
        )
        val existingStore = BackupDeviceStore(
            settings = PortableSettings(locale = "ID", sessionLayout = "PERSISTENT_LIST"),
            sshProfiles = listOf(existingProfile),
            deviceChats = emptyList(),
            autoCleanupEnabled = false,
            deviceLockEnabled = true,
        )

        val previewRes = MythenArchiveCodec.previewRestore(
            archiveBytes = forgedArchive,
            passphrase = passphrase,
            existingStore = existingStore,
            conflictPolicy = RestoreConflictPolicy.KEEP_EXISTING,
        )
        assertTrue(previewRes is RestorePreviewResult.Ready)
        val preview = (previewRes as RestorePreviewResult.Ready).preview

        // ZERO secret markers may appear anywhere in preview summary or stripped field names.
        val previewDump = preview.toString()
        for (marker in secretMarkers) {
            assertFalse("Secret marker leaked in preview: $marker", previewDump.contains(marker))
        }
        assertEquals(0, preview.activeConnectionsStarted)
        assertEquals(0, preview.trustGrantsRestored)
        assertEquals(0, preview.credentialsRestored)
        assertEquals(0, preview.approvalsRestored)
        assertEquals(0, preview.autoCleanupGrantsRestored)
        assertTrue(preview.strippedForbiddenFields.contains("root.botToken"))
        assertTrue(preview.strippedForbiddenFields.contains("sshProfiles.password"))
        assertTrue(preview.strippedForbiddenFields.contains("sshProfiles.privateKey"))
        assertTrue(preview.strippedForbiddenFields.contains("sshProfiles.pin"))
        assertTrue(preview.strippedForbiddenFields.contains("settings.retentionLimits.autoCleanupEnabled"))

        // Cancelled or interrupted commit leaves store completely unchanged.
        val cancelled = MythenArchiveCodec.commitRestore(existingStore, preview, userConfirmed = false)
        assertEquals(existingStore, (cancelled as RestoreCommitResult.Unchanged).store)
        val interrupted = MythenArchiveCodec.commitRestore(existingStore, preview, userConfirmed = true, interruptedBeforeCommit = true)
        assertEquals(existingStore, (interrupted as RestoreCommitResult.Unchanged).store)

        // Confirmed commit applies only sanitized inactive profile while keeping existing store intact.
        val committed = MythenArchiveCodec.commitRestore(existingStore, preview, userConfirmed = true)
        assertTrue(committed is RestoreCommitResult.Committed)
        val result = committed as RestoreCommitResult.Committed
        assertEquals(2, result.store.sshProfiles.size)
        assertEquals(existingProfile, result.store.sshProfiles.first())
        val imported = result.store.sshProfiles.last()
        assertEquals("Untrusted Host", imported.label)
        assertNull(imported.pin)
        assertNull(imported.savedKeyUri)
        assertNull(imported.savedKeyName)
        assertFalse(result.store.autoCleanupEnabled)
        assertTrue(result.store.deviceLockEnabled)
        assertEquals(existingStore.settings, result.store.settings) // KEEP_EXISTING default preserved settings

        val storeDump = result.store.toString()
        for (marker in secretMarkers) {
            assertFalse("Secret marker leaked into restored store: $marker", storeDump.contains(marker))
        }
    }

    @Test
    fun `selective single-category restore and conflict policies work on populated device`() {
        val profile = SshProfile(
            id = "44444444-4444-4444-4444-444444444444",
            label = "Build Server",
            target = SshTarget("build.example.test", 22, "ops"),
        )
        val chat = PortableChatThread(
            conversationId = "local-1",
            title = "Notes",
            updatedAtMs = fixedNowMs,
            messages = listOf(PortableChatMessage("m1", "USER", "hello local", fixedNowMs)),
        )
        val full = MythenArchiveCodec.exportArchive(
            input = BackupExportInput(
                selectedCategories = setOf(BackupCategory.SETTINGS, BackupCategory.SSH_PROFILES, BackupCategory.DEVICE_CHATS),
                settings = PortableSettings(locale = "EN"),
                sshProfiles = listOf(profile),
                chats = listOf(ExportChatCandidate(chat, ChatHistoryMode.DEVICE_ONLY)),
            ),
            passphrase = passphrase,
            kdfParams = fastKdf,
        ) as ArchiveExportResult.Success

        // Restore ONLY local chats onto a fresh device with no VPS profile.
        val chatOnlyPreview = (MythenArchiveCodec.previewRestore(
            archiveBytes = full.bytes,
            passphrase = passphrase,
            requestedCategories = setOf(BackupCategory.DEVICE_CHATS),
        ) as RestorePreviewResult.Ready).preview
        val chatOnly = (MythenArchiveCodec.commitRestore(BackupDeviceStore(), chatOnlyPreview, true) as RestoreCommitResult.Committed).store
        assertTrue(chatOnly.sshProfiles.isEmpty())
        assertEquals(listOf("local-1"), chatOnly.deviceChats.map { it.conversationId })

        // Restore colliding profile with IMPORT_COPY on different target creates inactive copy; same target preserves existing.
        val populatedDiffTarget = BackupDeviceStore(
            sshProfiles = listOf(profile.copy(id = "55555555-5555-5555-5555-555555555555", target = SshTarget("other.example.test", 22, "ops"))),
            deviceChats = listOf(chat.copy(title = "Different Title")),
        )
        val copyPreview = (MythenArchiveCodec.previewRestore(
            archiveBytes = full.bytes,
            passphrase = passphrase,
            requestedCategories = setOf(BackupCategory.SSH_PROFILES, BackupCategory.DEVICE_CHATS),
            existingStore = populatedDiffTarget,
            conflictPolicy = RestoreConflictPolicy.IMPORT_COPY,
        ) as RestorePreviewResult.Ready).preview
        val copyStore = (MythenArchiveCodec.commitRestore(populatedDiffTarget, copyPreview, true) as RestoreCommitResult.Committed).store
        assertEquals(2, copyStore.sshProfiles.size)
        assertTrue(copyStore.sshProfiles.last().label.endsWith("(copy)"))
        assertNull(copyStore.sshProfiles.last().pin)
        assertEquals(2, copyStore.deviceChats.size)
        assertTrue(copyStore.deviceChats.last().title.endsWith("(copy)"))

        // Identical reimport with SKIP_IDENTICAL adds zero duplicates.
        val identicalStore = BackupDeviceStore(sshProfiles = listOf(profile), deviceChats = listOf(chat))
        val skipPreview = (MythenArchiveCodec.previewRestore(
            archiveBytes = full.bytes,
            passphrase = passphrase,
            requestedCategories = setOf(BackupCategory.SSH_PROFILES, BackupCategory.DEVICE_CHATS),
            existingStore = identicalStore,
            conflictPolicy = RestoreConflictPolicy.SKIP_IDENTICAL,
        ) as RestorePreviewResult.Ready).preview
        assertTrue(skipPreview.profilesToAdd.isEmpty())
        assertTrue(skipPreview.chatsToAdd.isEmpty())
        assertTrue(skipPreview.conflicts.all { it.resolution == "SKIP_IDENTICAL" })
    }

    @Test
    fun `FR-041 automatic cleanup executes without prompt then revocation restores confirmation mode`() {
        val manager = PersonalRetentionManager(clock = { fixedNowMs })
        val policy = RetentionPolicy(storeId = "vps-store-a", maxAgeDays = 30, policyRevision = 1)
        val scope = CleanupScope("owner-1", "ws-personal", "vps-store-a", hostConnected = true, multiClientActivityVerified = true)
        val items = workedFixture()
        val deleted = mutableListOf<String>()

        // Opt in to automatic cleanup.
        val autoPolicy = policy.withAutoCleanup(true)
        manager.enableAutoCleanup("owner-1", "ws-personal", "vps-store-a", autoPolicy)
        val autoPreview = manager.previewCleanup(autoPolicy, scope, items)
        val autoResult = manager.commitCleanup(
            token = autoPreview,
            currentPolicy = autoPolicy,
            currentScope = scope,
            currentCandidates = items,
            userConfirmedBatch = false,
            executor = { candidate, _, _, _, _ ->
                deleted.add(candidate.conversationId)
                DeletionOutcome.CONFIRMED
            },
        )
        assertEquals(CleanupCommitStatus.COMMITTED, autoResult.status)
        assertEquals(listOf("c-45d"), deleted)

        // Revoke automatic cleanup -> next batch without explicit confirmation must be refused.
        manager.revokeAutoCleanup("owner-1", "ws-personal", "vps-store-a")
        assertNull(manager.activeAutoGrant("owner-1", "ws-personal", "vps-store-a"))
        val remaining = items.filterNot { it.conversationId == "c-45d" } +
            RetentionCandidate("c-60d", revision = 1, byteSize = 10 * mb, lastUpdatedMs = fixedNowMs - 60 * MILLIS_PER_DAY, active = false, principal = "owner-1", workspace = "ws-personal", storeId = "vps-store-a")
        val nextPolicy = autoPolicy.withAutoCleanup(false)
        val refusedPreview = manager.previewCleanup(nextPolicy, scope, remaining)
        val refused = manager.commitCleanup(
            token = refusedPreview,
            currentPolicy = nextPolicy,
            currentScope = scope,
            currentCandidates = remaining,
            userConfirmedBatch = false,
            executor = { _, _, _, _, _ -> throw AssertionError("Must not delete after revocation without confirmation") },
        )
        assertEquals(CleanupCommitStatus.REJECTED_REVOKED, refused.status)

        // Explicit confirmation succeeds in confirmation mode.
        val confirmedPreview = manager.previewCleanup(nextPolicy, scope, remaining)
        val confirmed = manager.commitCleanup(
            token = confirmedPreview,
            currentPolicy = nextPolicy,
            currentScope = scope,
            currentCandidates = remaining,
            userConfirmedBatch = true,
            executor = { candidate, _, _, _, _ ->
                deleted.add(candidate.conversationId)
                DeletionOutcome.CONFIRMED
            },
        )
        assertEquals(CleanupCommitStatus.COMMITTED, confirmed.status)
        assertEquals(listOf("c-45d", "c-60d"), deleted)
    }

    @Test
    fun `FR-044 removeImportedThreads rolls back only newly added threads leaving pre-existing chats intact`() {
        val storage = object : ProtectedStorage {
            var data: ByteArray? = null
            var backup: ByteArray? = null
            override fun read(): StorageReadResult = data?.let { StorageReadResult.Ok(it.copyOf()) } ?: StorageReadResult.Missing
            override fun writeAtomic(bytes: ByteArray): Boolean {
                data = bytes.copyOf()
                return true
            }
            override fun readBackup(): StorageReadResult = backup?.let { StorageReadResult.Ok(it.copyOf()) } ?: StorageReadResult.Missing
            override fun writeBackup(bytes: ByteArray): Boolean {
                backup = bytes.copyOf()
                return true
            }
        }
        val store = DeviceEncryptedChatStore(storage = storage)
        val existingScope = ChatScope("owner", "local", "personal", ChatStoreKind.DEVICE_ENCRYPTED, "existing-1")
        val existing = ChatConversation(
            scope = existingScope,
            title = "Existing Thread",
            revision = 1L,
            createdAtMs = fixedNowMs - 10_000L,
            updatedAtMs = fixedNowMs - 5_000L,
            messages = listOf(ChatMessage("m-existing", ChatRole.USER, "keep me", SaveState.SAVED, fixedNowMs - 5_000L, fixedNowMs - 5_000L)),
            active = false,
        )
        assertTrue(store.importDeviceThreads(listOf(existing)) is StoreResult.Ok)

        val importedScope = ChatScope("owner", "local", "personal", ChatStoreKind.DEVICE_ENCRYPTED, "imported-1")
        val imported = existing.copy(scope = importedScope, title = "Imported Thread")
        assertTrue(store.importDeviceThreads(listOf(imported)) is StoreResult.Ok)
        assertEquals(2, (store.listConversations("owner", "local", "personal") as StoreResult.Ok).value.size)

        // Simulate later category failure -> roll back only imported-1.
        assertTrue(store.removeImportedThreads(setOf(importedScope)) is StoreResult.Ok)
        val afterRollback = (store.listConversations("owner", "local", "personal") as StoreResult.Ok).value
        assertEquals(listOf("existing-1"), afterRollback.map { it.scope.conversationId })
    }
}
