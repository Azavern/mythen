package com.mythen.core

import com.mythen.core.alerts.ActivityEvent
import com.mythen.core.alerts.ActivityLedger
import com.mythen.core.alerts.AlertEventType
import com.mythen.core.alerts.AlertLocale
import com.mythen.core.alerts.AlertStatus
import com.mythen.core.alerts.GenericNotificationFormatter
import com.mythen.core.alerts.TelegramPython
import com.mythen.core.alerts.VpsTelegramScriptGenerator
import com.mythen.core.alerts.redactTelegramBotUrl
import com.mythen.core.recovery.ArchiveExportResult
import com.mythen.core.recovery.Argon2KdfParams
import com.mythen.core.recovery.BackupCategory
import com.mythen.core.recovery.BackupExportInput
import com.mythen.core.recovery.ChatHistoryMode
import com.mythen.core.recovery.ExportChatCandidate
import com.mythen.core.recovery.MythenArchiveCodec
import com.mythen.core.recovery.PortableChatMessage
import com.mythen.core.recovery.PortableChatThread
import com.mythen.core.recovery.PortableSettings
import com.mythen.core.ssh.HostPin
import com.mythen.core.ssh.SshProfile
import com.mythen.core.ssh.SshTarget
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Automated Phase 11 qualification checks for NFR-005 (secret marker non-exposure)
 * and NFR-008 (offline / zero-spend personal access).
 */
class QualificationAuditTest {
    private class MemoryStorage : ProtectedStorage {
        var primary: ByteArray? = null
        var backup: ByteArray? = null
        override fun read(): StorageReadResult = primary?.let { StorageReadResult.Ok(it.copyOf()) } ?: StorageReadResult.Missing
        override fun writeAtomic(bytes: ByteArray): Boolean {
            primary = bytes.copyOf()
            return true
        }
        override fun readBackup(): StorageReadResult = backup?.let { StorageReadResult.Ok(it.copyOf()) } ?: StorageReadResult.Missing
        override fun writeBackup(bytes: ByteArray): Boolean {
            backup = bytes.copyOf()
            return true
        }
    }

    @Test
    fun `NFR-005 three synthetic secrets with begin middle end markers never leak into diagnostics exports or alerts`() {
        val secret1 = "SEC1_BEGIN_84f2__SEC1_MID_91a7__SEC1_END_33c9"
        val secret2 = "SEC2_BEGIN_10b4__SEC2_MID_72d8__SEC2_END_65e1"
        val secret3 = "SEC3_BEGIN_55f0__SEC3_MID_44a3__SEC3_END_88b2"
        val markers = listOf(
            "SEC1_BEGIN_84f2", "SEC1_MID_91a7", "SEC1_END_33c9",
            "SEC2_BEGIN_10b4", "SEC2_MID_72d8", "SEC2_END_65e1",
            "SEC3_BEGIN_55f0", "SEC3_MID_44a3", "SEC3_END_88b2",
            secret1, secret2, secret3,
        )

        // 1. Controller redacted events (draft, prompt, consent arguments)
        val controller = MythenController(VersionedAppStore(MemoryStorage()), SampleOnlyTransport()) { 1_000L }
        controller.startFreshOrReopen()
        controller.unlock(true)
        controller.selectSkipOnboarding()
        controller.startPractice(isReplay = true)
        controller.advancePracticeStep(secret1)
        controller.exitPractice()
        controller.startLiveSetup()
        controller.updateLiveDraft(secret2)
        controller.openConsentPreview(
            ConsentRequest(
                requestId = "req-nfr005",
                host = "audit.example.test",
                account = "audit-user",
                destination = "audit-dest",
                operation = "audit-op",
                expectedEffect = "none",
                privilege = "user",
                costNotice = "none",
                maskedArguments = "--token=$secret3",
                recoveryHint = "retry",
                createdAtMs = 1_000L,
                expiresAtMs = 60_000L,
            ),
        )
        controller.approveActiveConsent("audit.example.test", "audit-user", "--token=$secret3", ConsentOutcome.UNKNOWN)
        val eventDump = controller.state.redactedEvents.joinToString("\n") { Json.encodeToString(it) }
        for (marker in markers) {
            assertFalse("Redacted event leaked marker $marker", eventDump.contains(marker))
        }

        // 2. Encrypted archive export ciphertext and excluded categories (keys, pins, URIs, VPS chats)
        val profile = SshProfile(
            id = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
            label = "Audit VPS",
            target = SshTarget("audit.example.test", 22, "audit-user"),
            pin = HostPin("ssh-ed25519", "SHA256:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"),
            savedKeyUri = "content://keys/$secret2",
            savedKeyName = secret3,
        )
        val archiveRes = MythenArchiveCodec.exportArchive(
            input = BackupExportInput(
                selectedCategories = setOf(
                    BackupCategory.SETTINGS,
                    BackupCategory.SSH_PROFILES,
                    BackupCategory.DEVICE_CHATS,
                ),
                settings = PortableSettings(locale = "ID"),
                sshProfiles = listOf(profile),
                chats = listOf(
                    ExportChatCandidate(
                        thread = PortableChatThread(
                            conversationId = "vps-secret",
                            title = secret1,
                            updatedAtMs = 1_000L,
                            messages = listOf(PortableChatMessage("m1", "USER", secret2, 1_000L)),
                        ),
                        historyMode = ChatHistoryMode.VPS,
                    ),
                ),
            ),
            passphrase = "strong-audit-passphrase-99".toCharArray(),
            createdAtMs = 1_000L,
            kdfParams = Argon2KdfParams(Argon2KdfParams.EXPECTED_VERSION, 1_024, 1, 1),
        ) as ArchiveExportResult.Success
        val archiveBytesLatin1 = String(archiveRes.bytes, Charsets.ISO_8859_1)
        for (marker in markers) {
            assertFalse("Encrypted archive leaked marker $marker", archiveBytesLatin1.contains(marker))
        }

        // 3. Activity ledger & generic Android/Telegram notifications must never accept or emit secrets
        val ledger = ActivityLedger()
        val safeEvent = ActivityEvent(
            eventId = "evt-1",
            runId = "run-1",
            profileId = "profile-1",
            observedAtMs = 1_000L,
            status = AlertStatus.WAITING_INPUT,
            summaryKey = "agent.input.requested",
        )
        assertTrue(ledger.record(safeEvent))
        val androidEn = GenericNotificationFormatter.formatAndroid(safeEvent, AlertLocale.EN)
        val androidId = GenericNotificationFormatter.formatAndroid(safeEvent, AlertLocale.ID)
        val tgEn = GenericNotificationFormatter.formatTelegramText(AlertEventType.INPUT_REQUESTED, AlertLocale.EN)
        val tgId = GenericNotificationFormatter.formatTelegramText(AlertEventType.INPUT_REQUESTED, AlertLocale.ID)
        assertNotNull(androidEn)
        assertNotNull(androidId)
        val alertText = listOfNotNull(androidEn?.title, androidEn?.body, androidId?.title, androidId?.body, tgEn, tgId).joinToString("\n")
        for (marker in markers) {
            assertFalse("Notification text leaked marker $marker", alertText.contains(marker))
        }
        assertFalse("Telegram URL redaction failed", redactTelegramBotUrl("https://api.telegram.org/bot123456:ABCDEFGH_12345678/sendMessage").contains("ABCDEFGH_12345678"))

        // 4. Exported VPS Telegram sender script must contain zero embedded tokens or markers
        val script = VpsTelegramScriptGenerator.generateSenderScript()
        assertFalse(script.contains("bot_token="))
        assertTrue(TelegramPython.program("event").isNotBlank())
        for (marker in markers) {
            assertFalse("Sender script leaked marker $marker", script.contains(marker))
        }
    }

    @Test
    fun `NFR-008 personal offline mode works without spending or donation reachability`() {
        val controller = MythenController(VersionedAppStore(MemoryStorage()), SampleOnlyTransport()) { 1_000L }
        controller.startFreshOrReopen()
        controller.unlock(true)
        controller.setDonationReachable(false)
        assertFalse(controller.state.donationUrlReachable)

        for (feature in listOf("onboarding", "practice", "replay", "live_setup", "consent_preview", "settings")) {
            assertTrue("Feature $feature blocked when donation endpoint unreachable", controller.canAccessFeature(feature))
        }
        controller.setLocale(AppLocale.EN)
        assertEquals(AppLocale.EN, controller.state.locale)
        controller.setLocale(AppLocale.ID)
        assertEquals(AppLocale.ID, controller.state.locale)
        controller.selectSkipOnboarding()
        assertEquals(LaunchRoute.WORKSPACE, controller.state.route)
    }
}
