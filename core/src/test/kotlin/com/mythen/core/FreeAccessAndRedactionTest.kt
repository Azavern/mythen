package com.mythen.core

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FreeAccessAndRedactionTest {
    private class InMemoryProtectedStorage : ProtectedStorage {
        var primary: ByteArray? = null
        var backup: ByteArray? = null

        override fun read(): StorageReadResult = primary?.let { StorageReadResult.Ok(it.copyOf()) }
            ?: StorageReadResult.Missing

        override fun writeAtomic(bytes: ByteArray): Boolean {
            primary = bytes.copyOf()
            return true
        }

        override fun readBackup(): StorageReadResult = backup?.let { StorageReadResult.Ok(it.copyOf()) }
            ?: StorageReadResult.Missing

        override fun writeBackup(bytes: ByteArray): Boolean {
            backup = bytes.copyOf()
            return true
        }
    }

    @Test
    fun donationSiteUnreachableDoesNotRestrictAnyFeature() {
        val controller = MythenController(VersionedAppStore(InMemoryProtectedStorage()), SampleOnlyTransport()) { 1_000L }
        controller.startFreshOrReopen()
        controller.unlock(true)

        val features = listOf("onboarding", "practice", "replay", "live_setup", "consent_preview", "settings")
        features.forEach { assertTrue(controller.canAccessFeature(it)) }

        controller.setDonationReachable(false)
        assertFalse(controller.state.donationUrlReachable)
        features.forEach { assertTrue(controller.canAccessFeature(it)) }

        controller.selectSkipOnboarding()
        assertEquals(LaunchRoute.WORKSPACE, controller.state.route)
        controller.startPractice(isReplay = true)
        controller.advancePracticeStep("offline check")
        assertEquals(1, controller.state.practiceStep)
        controller.exitPractice()
        controller.startLiveSetup()
        assertEquals(LaunchRoute.LIVE_SETUP, controller.state.route)
    }

    @Test
    fun redactedEventsNeverLeakDraftsSecretsPromptsOrPaths() {
        val secretDraft = "SUPER_SECRET_DRAFT_TOKEN_999"
        val secretPrompt = "PRIVATE_USER_PROMPT_XYZ"
        val secretHost = "private.internal.example.invalid"
        val secretAccount = "owner-secret-account"
        val secretArgs = "--password=MY_PASSWORD_42 --path=/home/private/key"

        val controller = MythenController(VersionedAppStore(InMemoryProtectedStorage()), SampleOnlyTransport()) { 1_000L }
        controller.startFreshOrReopen()
        controller.unlock(true)
        controller.selectSkipOnboarding()
        controller.startPractice(isReplay = true)
        controller.advancePracticeStep(secretPrompt)
        controller.exitPractice()
        controller.startLiveSetup()
        controller.updateLiveDraft(secretDraft)
        controller.openConsentPreview(
            ConsentRequest(
                requestId = "req-redact-1",
                host = secretHost,
                account = secretAccount,
                destination = "private-dest",
                operation = "private-op",
                expectedEffect = "private-effect",
                privilege = "admin",
                costNotice = "none",
                maskedArguments = secretArgs,
                recoveryHint = "retry",
                createdAtMs = 1_000L,
                expiresAtMs = 60_000L,
            ),
        )
        controller.approveActiveConsent(secretHost, secretAccount, secretArgs, ConsentOutcome.UNKNOWN)

        val serializedEvents = controller.state.redactedEvents.joinToString("\n") { Json.encodeToString(it) }
        val forbidden = listOf(
            secretDraft,
            secretPrompt,
            secretHost,
            secretAccount,
            secretArgs,
            "MY_PASSWORD_42",
            "/home/private/key",
            "private-dest",
            "private-op",
        )
        forbidden.forEach { sensitive ->
            assertFalse("Redacted events leaked sensitive text", serializedEvents.contains(sensitive))
        }

        val correlations = controller.state.redactedEvents.map { it.correlation }
        assertEquals(correlations.size, correlations.toSet().size)
    }

    @Test
    fun unknownOutcomePreservesNullEffectCountInResultAndRedactedEvent() {
        val controller = MythenController(VersionedAppStore(InMemoryProtectedStorage()), SampleOnlyTransport()) { 1_000L }
        controller.startFreshOrReopen()
        controller.unlock(true)

        val req = ConsentRequest(
            requestId = "req-unknown-1",
            host = "host-u",
            account = "acct-u",
            destination = "tool-u",
            operation = "op-u",
            expectedEffect = "uncertain",
            privilege = "scoped",
            costNotice = "free",
            maskedArguments = "***",
            recoveryHint = "inspect target",
            createdAtMs = 1_000L,
            expiresAtMs = 60_000L,
        )
        controller.openConsentPreview(req)
        val result = controller.approveActiveConsent(
            currentHost = req.host,
            currentAccount = req.account,
            currentArgs = req.maskedArguments,
            simulateOutcome = ConsentOutcome.UNKNOWN,
        )

        assertEquals(ConsentOutcome.UNKNOWN, result.outcome)
        assertNull(result.effectCount)
        assertEquals(RecoveryAction.INSPECT_TARGET, result.recoveryAction)

        val unknownEvent = controller.state.redactedEvents.last { it.event == "consent_unknown" }
        assertNull(unknownEvent.effectCount)
        val encoded = Json.encodeToString(unknownEvent)
        assertTrue(encoded.contains("\"effectCount\":null"))
        assertFalse(encoded.contains("\"effectCount\":0"))
    }
}
