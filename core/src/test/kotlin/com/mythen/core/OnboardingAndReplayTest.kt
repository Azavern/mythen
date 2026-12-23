package com.mythen.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingAndReplayTest {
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
    fun freshLaunchStartsLockedOnOnboardingAndSkipPersistsAcrossRestart() {
        val storage = InMemoryProtectedStorage()
        var now = 1_000L
        val store = VersionedAppStore(storage)
        val controller = MythenController(store, SampleOnlyTransport()) { now }
        var stateEvents = 0
        controller.onStateChanged = { stateEvents += 1 }

        controller.startFreshOrReopen()
        assertTrue(controller.state.locked)
        assertEquals(LaunchRoute.ONBOARDING, controller.state.route)
        assertFalse(controller.state.tutorialDismissed)
        assertTrue(stateEvents > 0)

        controller.unlock(deviceAuthorized = true)
        assertFalse(controller.state.locked)

        // Single action skips onboarding and opens empty workspace.
        controller.selectSkipOnboarding()
        assertEquals(LaunchRoute.WORKSPACE, controller.state.route)
        assertTrue(controller.state.tutorialDismissed)

        // Reopen with a new controller instance backed by the same storage.
        val reopened = MythenController(VersionedAppStore(storage), SampleOnlyTransport()) { now + 5_000L }
        reopened.startFreshOrReopen()
        assertTrue(reopened.state.locked)
        assertEquals(LaunchRoute.WORKSPACE, reopened.state.route)
        assertTrue(reopened.state.tutorialDismissed)
    }

    @Test
    fun firstTimePracticeRunsOfflineAndLeavingMidStepLeavesZeroSideEffects() {
        val storage = InMemoryProtectedStorage()
        val transport = SampleOnlyTransport()
        val controller = MythenController(VersionedAppStore(storage), transport) { 2_000L }
        controller.startFreshOrReopen()
        controller.unlock(true)

        val beforeSession = controller.state.liveSession
        val beforeEffects = controller.state.liveSetupEffectCount

        controller.startPractice(isReplay = false)
        assertEquals(LaunchRoute.PRACTICE, controller.state.route)
        assertFalse(controller.state.inReplay)
        assertFalse(controller.state.practiceCompleted)

        controller.advancePracticeStep("hello offline 1")
        assertEquals(1, controller.state.practiceStep)
        assertEquals(1, transport.callCount)
        assertFalse(transport.liveCapable)
        assertFalse(controller.state.practiceCompleted)

        // Exit mid-step before completing step 3.
        controller.exitPractice()
        assertEquals(LaunchRoute.ONBOARDING, controller.state.route)
        assertFalse(controller.state.tutorialDismissed)
        assertEquals(beforeSession, controller.state.liveSession)
        assertEquals(beforeEffects, controller.state.liveSetupEffectCount)
        assertEquals(null, controller.state.activeConsent)

        // Full practice reaches completed state after 3 simulated steps.
        controller.startPractice(isReplay = false)
        controller.advancePracticeStep("step 1")
        controller.advancePracticeStep("step 2")
        controller.advancePracticeStep("step 3")
        assertTrue(controller.state.practiceCompleted)
        assertEquals(3, controller.state.practiceStep)
        assertEquals(4, transport.callCount)
    }

    @Test
    fun replayPreservesLiveSessionDraftConsentAndReturnRoute() {
        val storage = InMemoryProtectedStorage()
        val persisted = PersistedAppState(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            tutorialCompletedOrDismissed = true,
            locale = "ID",
            lockEnabled = true,
            lockTimeout = "ONE_MINUTE",
            completedSetupSteps = listOf("host_added", "identity_pinned"),
        )
        val store = VersionedAppStore(storage)
        assertTrue(store.save(persisted))

        val transport = SampleOnlyTransport()
        val controller = MythenController(store, transport) { 10_000L }
        controller.startFreshOrReopen()
        controller.unlock(true)

        controller.startLiveSetup()
        controller.updateLiveDraft("keep-this-draft")
        val pending = ConsentRequest(
            requestId = "req-replay-1",
            host = "host-alpha",
            account = "acct-one",
            destination = "tool-alpha",
            operation = "apply_patch",
            expectedEffect = "update one config",
            privilege = "scoped",
            costNotice = "local only",
            maskedArguments = "--target=***",
            recoveryHint = "retry preview",
            createdAtMs = 10_000L,
            expiresAtMs = 70_000L,
        )
        controller.openConsentPreview(pending)

        val snapshotBefore = controller.state.liveSession
        val consentBefore = controller.state.activeConsent
        val effectsBefore = controller.state.liveSetupEffectCount

        controller.startPractice(isReplay = true)
        assertTrue(controller.state.inReplay)
        assertEquals(LaunchRoute.PRACTICE, controller.state.route)
        assertEquals(LaunchRoute.LIVE_SETUP, controller.state.returnRouteAfterReplay)

        controller.advancePracticeStep("replay command")
        controller.advancePracticeStep("replay follow-up")
        assertEquals(2, transport.callCount)

        // Exiting replay requires explicit action and restores prior live state intact.
        controller.exitPractice()
        assertFalse(controller.state.inReplay)
        assertEquals(LaunchRoute.LIVE_SETUP, controller.state.route)
        assertEquals(snapshotBefore, controller.state.liveSession)
        assertEquals("keep-this-draft", controller.state.liveSession.draftText)
        assertEquals(setOf("host_added", "identity_pinned"), controller.state.liveSession.completedSetupSteps)
        assertNotNull(controller.state.activeConsent)
        assertEquals(consentBefore, controller.state.activeConsent)
        assertEquals(effectsBefore, controller.state.liveSetupEffectCount)
    }

    @Test
    fun localeChangePersistsAndPreservesActiveDraft() {
        val storage = InMemoryProtectedStorage()
        val store = VersionedAppStore(storage)
        val controller = MythenController(store, SampleOnlyTransport()) { 5_000L }
        controller.startFreshOrReopen()
        controller.unlock(true)
        controller.selectSkipOnboarding()
        controller.startLiveSetup()
        controller.updateLiveDraft("draft-before-locale-change")

        controller.setLocale(AppLocale.ID)
        assertEquals(AppLocale.ID, controller.state.locale)
        assertEquals("draft-before-locale-change", controller.state.liveSession.draftText)
        assertEquals(LaunchRoute.LIVE_SETUP, controller.state.route)

        val reopened = MythenController(VersionedAppStore(storage), SampleOnlyTransport()) { 6_000L }
        reopened.startFreshOrReopen()
        assertEquals(AppLocale.ID, reopened.state.locale)
        assertEquals(LaunchRoute.WORKSPACE, reopened.state.route)
    }

    @Test
    fun liveCapableTransportIsBlockedDuringPractice() {
        var calls = 0
        val rogueTransport = object : PracticeTransport {
            override val liveCapable: Boolean = true
            override fun simulateReply(prompt: String): String {
                calls += 1
                return "should-never-run"
            }
        }
        val controller = MythenController(VersionedAppStore(InMemoryProtectedStorage()), rogueTransport) { 1_000L }
        controller.startFreshOrReopen()
        controller.unlock(true)
        controller.startPractice(isReplay = false)
        controller.advancePracticeStep("blocked")

        assertEquals(0, calls)
        assertEquals(0, controller.state.practiceStep)
        assertTrue(controller.state.redactedEvents.any { it.event == "practice_denied" })
    }
}
