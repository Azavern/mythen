package com.mythen.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsentAndNfr009Test {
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

    private fun sampleRequest(
        id: String,
        host: String = "host-a",
        account: String = "acct-1",
        args: String = "--dir=/work/***",
        createdAtMs: Long = 1_000L,
        expiresAtMs: Long = 61_000L,
    ) = ConsentRequest(
        requestId = id,
        host = host,
        account = account,
        destination = "ssh-setup",
        operation = "install_config",
        expectedEffect = "writes one config file",
        privilege = "user",
        costNotice = "free local setup",
        maskedArguments = args,
        recoveryHint = "request a new preview",
        createdAtMs = createdAtMs,
        expiresAtMs = expiresAtMs,
    )

    @Test
    fun approveOnceAndPreventReplayExecution() {
        var now = 2_000L
        var executions = 0
        val gate = ConsentGate { now }
        val req = sampleRequest("req-1")
        gate.preview(req)

        val first = gate.decide(
            requestId = req.requestId,
            approve = true,
            currentHost = req.host,
            currentAccount = req.account,
            currentArgs = req.maskedArguments,
            executor = {
                executions += 1
                Result.success(1)
            },
        )
        assertEquals(ConsentOutcome.APPROVED, first.outcome)
        assertEquals(1, first.effectCount)
        assertEquals(RecoveryAction.DISMISS, first.recoveryAction)
        assertEquals(1, executions)
        assertNull(gate.current())

        // Re-previewing and re-deciding the same requestId executes zero extra times.
        gate.preview(req)
        assertNull(gate.current())
        val replay = gate.decide(
            requestId = req.requestId,
            approve = true,
            currentHost = req.host,
            currentAccount = req.account,
            currentArgs = req.maskedArguments,
            executor = {
                executions += 1
                Result.success(1)
            },
        )
        assertEquals(ConsentOutcome.REFUSED, replay.outcome)
        assertEquals(0, replay.effectCount)
        assertEquals(RecoveryAction.DISMISS, replay.recoveryAction)
        assertEquals(1, executions)
    }

    @Test
    fun rejectChangedHostAccountArgsAndDelimiterInjection() {
        val gate = ConsentGate { 5_000L }

        val cases = listOf(
            Triple("host-b", "acct-1", "--dir=/work/***"),
            Triple("host-a", "acct-2", "--dir=/work/***"),
            Triple("host-a", "acct-1", "--dir=/other/***"),
        )
        cases.forEachIndexed { index, (host, account, args) ->
            val req = sampleRequest("req-mismatch-$index")
            var executions = 0
            gate.preview(req)
            val result = gate.decide(req.requestId, true, host, account, args) {
                executions += 1
                Result.success(1)
            }
            assertEquals(ConsentOutcome.REFUSED, result.outcome)
            assertEquals(0, result.effectCount)
            assertEquals(RecoveryAction.RETRY_FRESH_PREVIEW, result.recoveryAction)
            assertEquals(0, executions)
        }

        // Delimiter collision check.
        val injectedReq = sampleRequest("req-delim", host = "a|b", account = "c")
        var delimExecutions = 0
        gate.preview(injectedReq)
        val delimResult = gate.decide(injectedReq.requestId, true, "a", "b|c", injectedReq.maskedArguments) {
            delimExecutions += 1
            Result.success(1)
        }
        assertEquals(ConsentOutcome.REFUSED, delimResult.outcome)
        assertEquals(0, delimExecutions)
    }

    @Test
    fun stepOneApprovedStepTwoRefusedAndDistinctRecoveryOutcomes() {
        var now = 2_000L
        val controller = MythenController(VersionedAppStore(InMemoryProtectedStorage()), SampleOnlyTransport()) { now }
        controller.startFreshOrReopen()
        controller.unlock(true)
        controller.selectSkipOnboarding()

        val step1 = sampleRequest("step-1")
        controller.openConsentPreview(step1)
        val r1 = controller.approveActiveConsent(step1.host, step1.account, step1.maskedArguments)
        assertEquals(ConsentOutcome.APPROVED, r1.outcome)
        assertEquals(1, controller.state.liveSetupEffectCount)

        val step2 = sampleRequest("step-2")
        controller.openConsentPreview(step2)
        val r2 = controller.declineActiveConsent(isCancel = false)
        assertEquals(ConsentOutcome.REFUSED, r2.outcome)
        assertEquals(RecoveryAction.DISMISS, r2.recoveryAction)
        assertEquals(1, controller.state.liveSetupEffectCount)

        val step3 = sampleRequest("step-3")
        controller.openConsentPreview(step3)
        val r3 = controller.declineActiveConsent(isCancel = true)
        assertEquals(ConsentOutcome.CANCELLED, r3.outcome)
        assertEquals(RecoveryAction.DISMISS, r3.recoveryAction)

        val step4 = sampleRequest("step-4", createdAtMs = 2_000L, expiresAtMs = 3_000L)
        controller.openConsentPreview(step4)
        now = 3_000L
        val r4 = controller.approveActiveConsent(step4.host, step4.account, step4.maskedArguments)
        assertEquals(ConsentOutcome.EXPIRED, r4.outcome)
        assertEquals(RecoveryAction.RETRY_FRESH_PREVIEW, r4.recoveryAction)

        val step5 = sampleRequest("step-5", createdAtMs = 3_000L, expiresAtMs = 10_000L)
        controller.openConsentPreview(step5)
        val r5 = controller.approveActiveConsent(
            step5.host,
            step5.account,
            step5.maskedArguments,
            simulateOutcome = ConsentOutcome.FAILED,
        )
        assertEquals(ConsentOutcome.FAILED, r5.outcome)
        assertEquals(0, r5.effectCount)
        assertEquals(RecoveryAction.RETRY_FRESH_PREVIEW, r5.recoveryAction)

        val step6 = sampleRequest("step-6", createdAtMs = 3_000L, expiresAtMs = 10_000L)
        controller.openConsentPreview(step6)
        val r6 = controller.approveActiveConsent(
            step6.host,
            step6.account,
            step6.maskedArguments,
            simulateOutcome = ConsentOutcome.UNKNOWN,
        )
        assertEquals(ConsentOutcome.UNKNOWN, r6.outcome)
        assertNull(r6.effectCount)
        assertEquals(RecoveryAction.INSPECT_TARGET, r6.recoveryAction)
        assertEquals(1, controller.state.liveSetupEffectCount)
    }

    @Test
    fun tenExpiredPreviewsOnDisconnectReconnectExecuteZeroInheritedSteps() {
        var now = 1_000L
        val gate = ConsentGate { now }
        var executions = 0

        val requests = (1..10).map { i ->
            sampleRequest(
                id = "expired-preview-$i",
                createdAtMs = 1_000L,
                expiresAtMs = 5_000L + (i * 100L),
            )
        }
        requests.forEach { gate.preview(it) }

        now = 20_000L
        val invalidated = gate.expirePendingOnDisconnect(now)
        assertEquals(10, invalidated.size)
        assertTrue(invalidated.all { it.outcome == ConsentOutcome.EXPIRED })
        assertTrue(invalidated.all { it.effectCount == 0 })
        assertTrue(invalidated.all { it.recoveryAction == RecoveryAction.RECONNECT_AND_CHECK })
        assertNull(gate.current())

        // Attempting to decide any of the 10 invalidated previews executes zero steps.
        requests.forEach { req ->
            val res = gate.decide(req.requestId, true, req.host, req.account, req.maskedArguments) {
                executions += 1
                Result.success(1)
            }
            assertEquals(ConsentOutcome.REFUSED, res.outcome)
            assertEquals(0, res.effectCount)
        }
        assertEquals(0, executions)
    }

    @Test
    fun controllerDisconnectInvalidatesPendingPreviewsEvenWhileLocked() {
        var now = 1_000L
        val controller = MythenController(VersionedAppStore(InMemoryProtectedStorage()), SampleOnlyTransport()) { now }
        controller.startFreshOrReopen()
        controller.unlock(true)

        val requests = (1..10).map { i ->
            sampleRequest("ctrl-preview-$i", createdAtMs = 1_000L, expiresAtMs = 10_000L)
        }
        requests.forEach { controller.openConsentPreview(it) }

        controller.onDeviceLocked()
        assertTrue(controller.state.locked)

        controller.simulateDisconnectAndReconnect(elapsedMs = 30_000L)
        assertNull(controller.state.activeConsent)
        assertEquals(ConsentOutcome.EXPIRED, controller.state.lastConsentResult?.outcome)
        assertEquals(RecoveryAction.RECONNECT_AND_CHECK, controller.state.lastConsentResult?.recoveryAction)
        assertEquals(0, controller.state.liveSetupEffectCount)

        controller.unlock(true)
        val afterUnlock = controller.approveActiveConsent("host-a", "acct-1", "--dir=/work/***")
        assertEquals(ConsentOutcome.REFUSED, afterUnlock.outcome)
        assertEquals(0, controller.state.liveSetupEffectCount)
    }
}
