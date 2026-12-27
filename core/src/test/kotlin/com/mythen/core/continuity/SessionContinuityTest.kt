package com.mythen.core.continuity

import com.mythen.core.ProtectedStorage
import com.mythen.core.StorageReadResult
import com.mythen.core.ssh.ExecResult
import com.mythen.core.ssh.HostPin
import com.mythen.core.ssh.HostReport
import com.mythen.core.ssh.ProfileCatalog
import com.mythen.core.ssh.SshConnection
import com.mythen.core.ssh.SshFailure
import com.mythen.core.ssh.SshProblem
import com.mythen.core.ssh.SshProfile
import com.mythen.core.ssh.SshTarget
import com.mythen.core.ssh.resolveHostChain
import java.util.UUID
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SessionContinuityTest {
    private val fpA = "SHA256:" + "A".repeat(43)
    private val fpB = "SHA256:" + "B".repeat(43)
    private val bootA1 = "11111111-2222-4333-8444-aaaaaaaaaaaa"
    private val bootA2 = "99999999-8888-4777-8666-bbbbbbbbbbbb"
    private val bootB1 = "33333333-4444-4555-8666-cccccccccccc"

    private fun uuid(n: Int): String =
        UUID.fromString("00000000-0000-4000-8000-${n.toString().padStart(12, '0')}").toString()

    private class MemoryStorage : ProtectedStorage {
        var primary: ByteArray? = null
        var backup: ByteArray? = null
        var unavailableReason: String? = null
        override fun read(): StorageReadResult {
            unavailableReason?.let { return StorageReadResult.Unavailable(it) }
            return primary?.let { StorageReadResult.Ok(it.copyOf()) } ?: StorageReadResult.Missing
        }
        override fun writeAtomic(bytes: ByteArray): Boolean {
            if (unavailableReason != null) return false
            primary = bytes.copyOf()
            return true
        }
        override fun readBackup(): StorageReadResult {
            unavailableReason?.let { return StorageReadResult.Unavailable(it) }
            return backup?.let { StorageReadResult.Ok(it.copyOf()) } ?: StorageReadResult.Missing
        }
        override fun writeBackup(bytes: ByteArray): Boolean {
            if (unavailableReason != null) return false
            backup = bytes.copyOf()
            return true
        }
    }

    private class ScriptedExecConnection(
        private val handler: (String) -> ExecResult,
    ) : SshConnection {
        override var active: Boolean = true
        val executedCommands = mutableListOf<String>()

        override fun inspect(): HostReport = HostReport("ubuntu", "24.04", "x86_64", "ops", true)

        override fun execCommand(
            command: String,
            stdin: ByteArray?,
            timeoutMs: Long,
            maxOutputBytes: Int,
        ): ExecResult {
            executedCommands.add(command)
            if (!active) throw SshFailure(SshProblem.UNREACHABLE)
            return handler(command)
        }

        override fun close() {
            active = false
        }
    }

    private fun identityA1(profileA: String = uuid(1)) = ContinuitySessionIdentity(
        sessionId = "A1",
        profileId = profileA,
        hostLabel = "Host A",
        hostFingerprint = fpA,
        account = "alpha",
        workspace = "/srv/project-a",
        principal = "owner-1",
        remoteInstanceId = "mythen_build_a:\$1:1700000001",
        hostBootId = bootA1,
        hostEpoch = 1,
        controllerId = "ctrl-phone-1",
        controllerEpoch = 1,
        policyRevision = 1,
        kind = SessionKind.TERMINAL,
        displayLabel = "Build",
        supportsControllerTransfer = true,
    )

    private fun identityA2(profileA: String = uuid(1), transferSupported: Boolean = true) = ContinuitySessionIdentity(
        sessionId = "A2",
        profileId = profileA,
        hostLabel = "Host A",
        hostFingerprint = fpA,
        account = "alpha",
        workspace = "/srv/project-a",
        principal = "owner-1",
        remoteInstanceId = "agent-run-a2",
        hostBootId = bootA1,
        hostEpoch = 1,
        controllerId = "ctrl-phone-1",
        controllerEpoch = 1,
        policyRevision = 1,
        kind = SessionKind.AGENT,
        displayLabel = "Agent",
        supportsControllerTransfer = transferSupported,
    )

    private fun identityB1(profileB: String = uuid(2)) = ContinuitySessionIdentity(
        sessionId = "B1",
        profileId = profileB,
        hostLabel = "Host B",
        hostFingerprint = fpB,
        account = "bravo",
        workspace = "/srv/project-b",
        principal = "owner-1",
        remoteInstanceId = "mythen_build_b:\$2:1700000002",
        hostBootId = bootB1,
        hostEpoch = 1,
        controllerId = "ctrl-phone-1",
        controllerEpoch = 1,
        policyRevision = 1,
        kind = SessionKind.TERMINAL,
        displayLabel = "Build",
        supportsControllerTransfer = false,
    )

    private fun sampleApproval(
        requestId: String = "req-edit-1",
        sessionId: String = "A2",
        expiresAtMs: Long = 60_000L,
        controllerId: String = "ctrl-phone-1",
        controllerEpoch: Int = 1,
        hostBootId: String = bootA1,
        hostEpoch: Int = 1,
        policyRevision: Int = 1,
    ) = PendingApprovalIntent(
        requestId = requestId,
        sessionId = sessionId,
        intentRevision = 1,
        hostBootId = hostBootId,
        hostEpoch = hostEpoch,
        controllerId = controllerId,
        controllerEpoch = controllerEpoch,
        policyRevision = policyRevision,
        scope = "project.edit",
        expiresAtMs = expiresAtMs,
    )

    @Test
    fun expiredRequestAfterReconnectCoversSurvivingExpiryChangedControllerEndedAndReboot() {
        val profileA = uuid(1)
        val profileB = uuid(2)

        // Sub-case 1: Surviving valid request after disconnect + lock + unlock + verified reconnect.
        run {
            var now = 1_000L
            val coord = SessionContinuityCoordinator(clock = { now })
            val a2 = identityA2(profileA)
            val b1 = identityB1(profileB)
            coord.registerSession(a2, ProcessLifetimeMode.PERSISTENT, TaskStatus.RUNNING, select = false)
            coord.registerSession(b1, ProcessLifetimeMode.PERSISTENT, TaskStatus.IDLE, select = true)
            val req = sampleApproval("req-surviving", expiresAtMs = 50_000L)
            assertTrue(coord.offerApprovalRequest("A2", req))

            // Interrupt B after send; A remains separate; lock app.
            val uncertainB = coord.sendInput("B1", "ctrl-phone-1", "send-b-1", "make test\n".toByteArray(), DeliveryFault.AFTER_DISPATCH)
            assertEquals(DeliveryState.DISPATCHED_UNKNOWN, uncertainB.deliveryState)
            assertNull(uncertainB.effectCount)
            coord.lockApp()

            // Reconnect blocked while locked (SEC-005).
            val lockedReattach = coord.reconnectAndVerify(
                "A2",
                RemoteSessionVerification(
                    profileId = profileA, hostFingerprint = fpA, account = "alpha", workspace = "/srv/project-a",
                    principal = "owner-1", remoteInstanceId = a2.remoteInstanceId, hostBootId = bootA1, hostEpoch = 1,
                    policyRevision = 1, policyPermitsAccess = true, processAlive = true,
                    activeControllerId = "ctrl-phone-1", activeControllerEpoch = 1,
                    taskStatus = TaskStatus.WAITING_INPUT, livePendingRequest = req, observedAtMs = 2_000L,
                ),
            )
            assertEquals(ReattachOutcome.LOCKED, lockedReattach.outcome)

            // Unlock and reconnect B first; reconnecting B must NEVER refresh A2.
            coord.unlockApp()
            now = 5_000L
            val reattachB = coord.reconnectAndVerify(
                "B1",
                RemoteSessionVerification(
                    profileId = profileB, hostFingerprint = fpB, account = "bravo", workspace = "/srv/project-b",
                    principal = "owner-1", remoteInstanceId = b1.remoteInstanceId, hostBootId = bootB1, hostEpoch = 1,
                    policyRevision = 1, policyPermitsAccess = true, processAlive = true,
                    activeControllerId = "ctrl-phone-1", activeControllerEpoch = 1,
                    taskStatus = TaskStatus.IDLE, livePendingRequest = null, observedAtMs = now,
                ),
            )
            assertEquals(ReattachOutcome.REATTACHED_WRITER, reattachB.outcome)
            assertTrue(coord.snapshot("A2")!!.observationStale)
            // Uncertain attempt on B is NOT replayed!
            assertEquals(1, coord.remoteEffects().count { it.sessionId == "B1" })
            val replayB = coord.sendInput("B1", "ctrl-phone-1", "send-b-1", "make test\n".toByteArray())
            assertEquals(DeliveryState.REJECTED_STALE, replayB.deliveryState)
            assertEquals(0, replayB.effectCount)

            // Verify A2 and record ONE fresh denial, then confirm duplicate replay has 0 effect.
            val reattachA = coord.reconnectAndVerify(
                "A2",
                RemoteSessionVerification(
                    profileId = profileA, hostFingerprint = fpA, account = "alpha", workspace = "/srv/project-a",
                    principal = "owner-1", remoteInstanceId = a2.remoteInstanceId, hostBootId = bootA1, hostEpoch = 1,
                    policyRevision = 1, policyPermitsAccess = true, processAlive = true,
                    activeControllerId = "ctrl-phone-1", activeControllerEpoch = 1,
                    taskStatus = TaskStatus.WAITING_INPUT, livePendingRequest = req, observedAtMs = now,
                ),
            )
            assertEquals(ReattachOutcome.REATTACHED_WRITER, reattachA.outcome)
            assertEquals(req, reattachA.pendingApproval)

            val denyOnce = coord.decideApproval("A2", "ctrl-phone-1", "dec-1", req.requestId, req.intentRevision, ApprovalDecisionKind.DENY)
            assertEquals(DeliveryState.CONFIRMED, denyOnce.deliveryState)
            assertEquals(1, denyOnce.effectCount)
            // Acknowledging a decision must NOT falsely mark task COMPLETED.
            assertEquals(TaskStatus.RUNNING, coord.snapshot("A2")!!.taskStatus)

            val dupDeny = coord.decideApproval("A2", "ctrl-phone-1", "dec-2", req.requestId, req.intentRevision, ApprovalDecisionKind.ALLOW)
            assertEquals(DeliveryState.REJECTED_STALE, dupDeny.deliveryState)
            assertEquals(0, dupDeny.effectCount)
            assertEquals(1, coord.remoteEffects().count { it.sessionId == "A2" })
        }

        // Sub-case 2: Expired request after reconnect -> rejected with REJECTED_EXPIRED, 0 effects.
        run {
            var now = 1_000L
            val coord = SessionContinuityCoordinator(clock = { now })
            val a2 = identityA2(profileA)
            coord.registerSession(a2, ProcessLifetimeMode.PERSISTENT, TaskStatus.RUNNING)
            val req = sampleApproval("req-exp", expiresAtMs = 10_000L)
            assertTrue(coord.offerApprovalRequest("A2", req))
            coord.disconnectHost(profileA)
            now = 20_000L
            val reattach = coord.reconnectAndVerify(
                "A2",
                RemoteSessionVerification(
                    profileId = profileA, hostFingerprint = fpA, account = "alpha", workspace = "/srv/project-a",
                    principal = "owner-1", remoteInstanceId = a2.remoteInstanceId, hostBootId = bootA1, hostEpoch = 1,
                    policyRevision = 1, policyPermitsAccess = true, processAlive = true,
                    activeControllerId = "ctrl-phone-1", activeControllerEpoch = 1,
                    taskStatus = TaskStatus.WAITING_INPUT, livePendingRequest = req, observedAtMs = now,
                ),
            )
            assertEquals(ReattachOutcome.REATTACHED_WRITER, reattach.outcome)
            assertNull(reattach.pendingApproval)
            val lateDecision = coord.decideApproval("A2", "ctrl-phone-1", "dec-exp", req.requestId, req.intentRevision, ApprovalDecisionKind.ALLOW)
            assertEquals(DeliveryState.REJECTED_EXPIRED, lateDecision.deliveryState)
            assertEquals(0, lateDecision.effectCount)
            assertTrue(coord.remoteEffects().isEmpty())
        }

        // Sub-case 3: Changed controller -> client becomes READ_ONLY and cannot decide.
        run {
            val coord = SessionContinuityCoordinator(clock = { 5_000L })
            val a2 = identityA2(profileA)
            coord.registerSession(a2, ProcessLifetimeMode.PERSISTENT, TaskStatus.WAITING_INPUT)
            val req = sampleApproval("req-ctrl", expiresAtMs = 60_000L)
            assertTrue(coord.offerApprovalRequest("A2", req))
            coord.disconnectHost(profileA)
            val reattach = coord.reconnectAndVerify(
                "A2",
                RemoteSessionVerification(
                    profileId = profileA, hostFingerprint = fpA, account = "alpha", workspace = "/srv/project-a",
                    principal = "owner-1", remoteInstanceId = a2.remoteInstanceId, hostBootId = bootA1, hostEpoch = 1,
                    policyRevision = 1, policyPermitsAccess = true, processAlive = true,
                    activeControllerId = "ctrl-tablet-2", activeControllerEpoch = 2,
                    taskStatus = TaskStatus.WAITING_INPUT, livePendingRequest = req, observedAtMs = 5_000L,
                ),
            )
            assertEquals(ReattachOutcome.CONTROLLER_CHANGED_READ_ONLY, reattach.outcome)
            assertEquals(ControllerRole.READ_ONLY, reattach.role)
            val rejected = coord.decideApproval("A2", "ctrl-phone-1", "dec-ro", req.requestId, req.intentRevision, ApprovalDecisionKind.DENY)
            assertEquals(DeliveryState.REJECTED_READ_ONLY, rejected.deliveryState)
            assertEquals(0, rejected.effectCount)
            assertTrue(coord.remoteEffects().isEmpty())
        }

        // Sub-case 4: Ended task/process -> PROCESS_ENDED, 0 effects.
        run {
            val coord = SessionContinuityCoordinator(clock = { 5_000L })
            val a2 = identityA2(profileA)
            coord.registerSession(a2, ProcessLifetimeMode.PERSISTENT, TaskStatus.WAITING_INPUT)
            val req = sampleApproval("req-ended", expiresAtMs = 60_000L)
            assertTrue(coord.offerApprovalRequest("A2", req))
            coord.disconnectHost(profileA)
            val reattach = coord.reconnectAndVerify(
                "A2",
                RemoteSessionVerification(
                    profileId = profileA, hostFingerprint = fpA, account = "alpha", workspace = "/srv/project-a",
                    principal = "owner-1", remoteInstanceId = a2.remoteInstanceId, hostBootId = bootA1, hostEpoch = 1,
                    policyRevision = 1, policyPermitsAccess = true, processAlive = false,
                    activeControllerId = "ctrl-phone-1", activeControllerEpoch = 1,
                    taskStatus = TaskStatus.COMPLETED, livePendingRequest = null, observedAtMs = 5_000L,
                ),
            )
            assertEquals(ReattachOutcome.PROCESS_ENDED, reattach.outcome)
            assertEquals(ProcessState.ENDED, reattach.processState)
            val rejected = coord.decideApproval("A2", "ctrl-phone-1", "dec-end", req.requestId, req.intentRevision, ApprovalDecisionKind.DENY)
            assertEquals(DeliveryState.REJECTED_STALE, rejected.deliveryState)
            assertEquals(0, rejected.effectCount)
            assertTrue(coord.remoteEffects().isEmpty())
        }

        // Sub-case 5: Host reboot (bootId changed) -> HOST_REBOOTED, reused name cannot attach, 0 effects.
        run {
            val coord = SessionContinuityCoordinator(clock = { 5_000L })
            val a2 = identityA2(profileA)
            coord.registerSession(a2, ProcessLifetimeMode.PERSISTENT, TaskStatus.WAITING_INPUT)
            val req = sampleApproval("req-reboot", expiresAtMs = 60_000L)
            assertTrue(coord.offerApprovalRequest("A2", req))
            coord.disconnectHost(profileA)
            val reattach = coord.reconnectAndVerify(
                "A2",
                RemoteSessionVerification(
                    profileId = profileA, hostFingerprint = fpA, account = "alpha", workspace = "/srv/project-a",
                    principal = "owner-1", remoteInstanceId = a2.remoteInstanceId, hostBootId = bootA2, hostEpoch = 2,
                    policyRevision = 1, policyPermitsAccess = true, processAlive = true,
                    activeControllerId = "ctrl-phone-1", activeControllerEpoch = 1,
                    taskStatus = TaskStatus.WAITING_INPUT, livePendingRequest = req, observedAtMs = 5_000L,
                ),
            )
            assertEquals(ReattachOutcome.HOST_REBOOTED, reattach.outcome)
            assertEquals(ProcessState.REBOOT_INVALIDATED, reattach.processState)
            val rejected = coord.decideApproval("A2", "ctrl-phone-1", "dec-rb", req.requestId, req.intentRevision, ApprovalDecisionKind.DENY)
            assertEquals(DeliveryState.REJECTED_STALE, rejected.deliveryState)
            assertEquals(0, rejected.effectCount)
            // End session also refuses to kill a replacement process after reboot.
            var stopCalls = 0
            val stopRes = coord.endSession("A2", "ctrl-phone-1") {
                stopCalls++
                RemoteStopReport.Confirmed()
            }
            assertEquals(StopOutcome.REFUSED_REBOOTED, stopRes.outcome)
            assertEquals(0, stopCalls)
        }
    }

    @Test
    fun duplicateBuildLabelOnHostsAAndBRemainsStrictlyIsolatedAcrossOutagesAndAlerts() {
        val profileA = uuid(1)
        val profileB = uuid(2)
        val coord = SessionContinuityCoordinator(clock = { 1_000L })

        coord.registerSession(identityA1(profileA), ProcessLifetimeMode.PERSISTENT, TaskStatus.IDLE, initialDraft = "draft-a1", select = false)
        coord.registerSession(identityA2(profileA), ProcessLifetimeMode.PERSISTENT, TaskStatus.RUNNING, initialDraft = "draft-a2", select = false)
        coord.registerSession(identityB1(profileB), ProcessLifetimeMode.PERSISTENT, TaskStatus.IDLE, initialDraft = "draft-b1", select = true)

        assertEquals("Build", coord.snapshot("A1")!!.identity.displayLabel)
        assertEquals("Build", coord.snapshot("B1")!!.identity.displayLabel)

        // Start paste preview on B1; incoming approval alert on A2 must NOT steal selection, focus, or paste.
        assertNotNull(coord.startPastePreview("B1", "ctrl-phone-1", "echo safe-b1\n"))
        assertTrue(coord.offerApprovalRequest("A2", sampleApproval("req-a2", expiresAtMs = 60_000L)))
        assertEquals("B1", coord.selectedSessionId())
        assertEquals("B1", coord.focusedSessionId())
        assertEquals("B1", coord.pendingPaste()?.sessionId)

        // Switching to A1 invalidates B1's paste preview so stale paste can never land on A1 or B1.
        coord.selectSession("A1")
        assertNull(coord.pendingPaste())
        val stalePaste = coord.confirmPaste("A1", "ctrl-phone-1", "paste-stale")
        assertEquals(DeliveryState.REJECTED_STALE, stalePaste.deliveryState)
        assertEquals(0, stalePaste.effectCount)

        // Disconnecting Host A leaves Host B fully usable for 10 independent commands (NFR-004, SEC-004).
        coord.disconnectHost(profileA)
        assertEquals(TransportState.OFFLINE, coord.hostTransportState(profileA))
        assertEquals(TransportState.AUTHENTICATED, coord.hostTransportState(profileB))
        assertEquals(ProcessState.UNKNOWN, coord.snapshot("A1")!!.processState)
        assertEquals(ProcessState.LIVE, coord.snapshot("B1")!!.processState)

        coord.selectSession("B1")
        for (i in 1..10) {
            val res = coord.sendInput("B1", "ctrl-phone-1", "b-cmd-$i", "marker-b-$i\n".toByteArray())
            assertEquals(DeliveryState.CONFIRMED, res.deliveryState)
        }
        assertEquals(10, coord.remoteEffects().count { it.sessionId == "B1" })
        assertEquals(0, coord.remoteEffects().count { it.sessionId == "A1" })

        // Host pin mismatch on A2 invalidates host A completely without affecting host B.
        val pinMismatch = coord.reconnectAndVerify(
            "A2",
            RemoteSessionVerification(
                profileId = profileA, hostFingerprint = "SHA256:" + "Z".repeat(43), account = "alpha",
                workspace = "/srv/project-a", principal = "owner-1", remoteInstanceId = "agent-run-a2",
                hostBootId = bootA1, hostEpoch = 1, policyRevision = 1, policyPermitsAccess = true,
                processAlive = true, activeControllerId = "ctrl-phone-1", activeControllerEpoch = 1,
                taskStatus = TaskStatus.RUNNING, observedAtMs = 2_000L,
            ),
        )
        assertEquals(ReattachOutcome.HOST_PIN_MISMATCH, pinMismatch.outcome)
        assertEquals(TransportState.BROKEN, coord.hostTransportState(profileA))
        assertEquals(TransportState.AUTHENTICATED, coord.hostTransportState(profileB))
    }

    @Test
    fun singleControllerEnforcesReadOnlySecondViewAndTransfersOnlyAtVerifiedIdleAfterRelease() {
        val profileA = uuid(1)
        val coord = SessionContinuityCoordinator(clock = { 1_000L })
        coord.registerSession(identityA2(profileA, transferSupported = true), ProcessLifetimeMode.PERSISTENT, TaskStatus.RUNNING)
        val req = sampleApproval("req-1", expiresAtMs = 60_000L)
        assertTrue(coord.offerApprovalRequest("A2", req))

        // Second view is strictly READ_ONLY and cannot send input, decide approval, or end session.
        val secondView = coord.openView("A2", "ctrl-second-view")!!
        assertEquals(ControllerRole.READ_ONLY, secondView.role)
        assertFalse(secondView.canSendInput)
        assertFalse(secondView.canDecideApproval)

        val roSend = coord.sendInput("A2", "ctrl-second-view", "ro-send-1", "hi".toByteArray())
        assertEquals(DeliveryState.REJECTED_READ_ONLY, roSend.deliveryState)
        assertEquals(0, roSend.effectCount)

        val roApprove = coord.decideApproval("A2", "ctrl-second-view", "ro-dec-1", req.requestId, req.intentRevision, ApprovalDecisionKind.ALLOW)
        assertEquals(DeliveryState.REJECTED_READ_ONLY, roApprove.deliveryState)
        assertEquals(0, roApprove.effectCount)

        // Original controller still owns the untouched pending request.
        assertEquals(req, coord.snapshot("A2")!!.pendingApproval)
        val origView = coord.openView("A2", "ctrl-phone-1")!!
        assertEquals(ControllerRole.WRITER, origView.role)
        assertTrue(origView.canDecideApproval)

        // Transfer refused while approval is pending.
        assertEquals(
            ControllerTransferOutcome.REFUSED_PENDING_APPROVAL,
            coord.releaseController("A2", "ctrl-phone-1").outcome,
        )

        // Decide approval -> task RUNNING -> transfer still refused because not IDLE!
        assertEquals(
            DeliveryState.CONFIRMED,
            coord.decideApproval("A2", "ctrl-phone-1", "orig-dec-1", req.requestId, req.intentRevision, ApprovalDecisionKind.DENY).deliveryState,
        )
        assertEquals(
            ControllerTransferOutcome.REFUSED_NOT_IDLE,
            coord.releaseController("A2", "ctrl-phone-1").outcome,
        )

        // Claim without prior explicit release is refused even at IDLE.
        coord.setTaskStatus("A2", TaskStatus.IDLE)
        assertEquals(
            ControllerTransferOutcome.REFUSED_NOT_RELEASED,
            coord.claimController("A2", "ctrl-second-view", verifiedNextEpoch = 2).outcome,
        )
        // Non-controller cannot release control.
        assertEquals(
            ControllerTransferOutcome.REFUSED_NOT_CONTROLLER,
            coord.releaseController("A2", "ctrl-second-view").outcome,
        )

        // Explicit release at verified IDLE freezes BOTH sides until authoritative claim.
        val released = coord.releaseController("A2", "ctrl-phone-1")
        assertEquals(ControllerTransferOutcome.RELEASED_PENDING_CLAIM, released.outcome)
        assertEquals(ControllerRole.RELINQUISHED, released.role)
        assertEquals(DeliveryState.REJECTED_READ_ONLY, coord.sendInput("A2", "ctrl-phone-1", "mid-handoff-old", "x".toByteArray()).deliveryState)
        assertEquals(DeliveryState.REJECTED_READ_ONLY, coord.sendInput("A2", "ctrl-second-view", "mid-handoff-new", "x".toByteArray()).deliveryState)

        // Wrong epoch rejected; exact next epoch succeeds and permanently strips old controller.
        assertEquals(
            ControllerTransferOutcome.REFUSED_EPOCH_MISMATCH,
            coord.claimController("A2", "ctrl-second-view", verifiedNextEpoch = 5).outcome,
        )
        val claimed = coord.claimController("A2", "ctrl-second-view", verifiedNextEpoch = 2)
        assertEquals(ControllerTransferOutcome.TRANSFERRED, claimed.outcome)
        assertEquals("ctrl-second-view", claimed.activeControllerId)
        assertEquals(2, claimed.controllerEpoch)

        assertEquals(DeliveryState.REJECTED_READ_ONLY, coord.sendInput("A2", "ctrl-phone-1", "old-after-transfer", "x".toByteArray()).deliveryState)
        assertEquals(DeliveryState.CONFIRMED, coord.sendInput("A2", "ctrl-second-view", "new-after-transfer", "ok".toByteArray()).deliveryState)

        // Drop mid-transfer leaves both sides safely SUSPENDED_AMBIGUOUS / READ_ONLY.
        val releaseAgain = coord.releaseController("A2", "ctrl-second-view")
        assertEquals(ControllerTransferOutcome.RELEASED_PENDING_CLAIM, releaseAgain.outcome)
        coord.disconnectHost(profileA)
        assertEquals(ControllerRole.SUSPENDED_AMBIGUOUS, coord.snapshot("A2")!!.controllerRole)

        // Unsupported integration refuses transfer outright.
        coord.registerSession(identityB1(uuid(2)), ProcessLifetimeMode.PERSISTENT, TaskStatus.IDLE)
        assertEquals(
            ControllerTransferOutcome.REFUSED_UNSUPPORTED,
            coord.releaseController("B1", "ctrl-phone-1").outcome,
        )
    }

    @Test
    fun tmuxContinuityManagerValidatesNamesQuotesSafelyHandlesFallbackRebootAndUnknownStop() {
        val tmux = TmuxContinuityManager()

        // Valid session names pass; injection/malformed names are strictly rejected.
        assertEquals("mythen_build-01_main", tmux.validateSessionName("mythen_build-01_main"))
        val badNames = listOf(
            "",
            "build",
            "mythen_",
            "mythen_" + "a".repeat(33),
            "mythen_ok;rm -rf /",
            "mythen_$(id)",
            "mythen_a b",
            "mythen_a'b",
            "mythen_a\nb",
        )
        for (bad in badNames) {
            assertFalse("Expected invalid session name: $bad", tmux.isValidSessionName(bad))
            try {
                tmux.validateSessionName(bad)
                fail("Expected IllegalArgumentException for $bad")
            } catch (_: IllegalArgumentException) {
                // Expected.
            }
        }

        // The tmux format must use the actual delimiter consumed by the parser.
        assertTrue(tmux.buildCreateCommand("mythen_dev").contains('\t'))
        assertEquals("'a'\\''b'", tmux.shellQuote("a'b"))
        val createWithSpecialDir = tmux.buildCreateCommand("mythen_dev", workingDir = "/srv/it's here")
        assertTrue(createWithSpecialDir.contains("-c '/srv/it'\\''s here'"))

        // 1. Verified tmux + boot_id defaults to PERSISTENT (FR-045) and honors explicit TEMPORARY (FR-046).
        val capableConn = ScriptedExecConnection { cmd ->
            when {
                cmd.contains("tmux -V") -> ExecResult(0, "BOOT=$bootA1\nTMUX=tmux 3.4\n".toByteArray(), ByteArray(0), false)
                cmd.startsWith("tmux new-session") -> ExecResult(0, "\$7\t1735000001\n".toByteArray(), ByteArray(0), false)
                cmd.contains("display-message") -> ExecResult(0, "BOOT=$bootA1\nmythen_dev\t\$7\t1735000001\t1\n".toByteArray(), ByteArray(0), false)
                cmd.startsWith("tmux kill-session") -> ExecResult(0, ByteArray(0), ByteArray(0), false)
                else -> ExecResult(0, ByteArray(0), ByteArray(0), false)
            }
        }
        val probeOk = tmux.probeHost(capableConn)
        assertTrue(probeOk.tmuxAvailable)
        assertEquals("tmux 3.4", probeOk.tmuxVersion)
        assertEquals(bootA1, probeOk.bootId)
        assertTrue(probeOk.persistentSupported)

        val defaultLaunch = tmux.decideLaunchLifetime(probeOk, requested = null)
        assertEquals(ProcessLifetimeMode.PERSISTENT, defaultLaunch.effectiveMode)
        assertFalse(defaultLaunch.requiresTemporaryConfirmation)

        val tempOverride = tmux.decideLaunchLifetime(probeOk, requested = ProcessLifetimeMode.TEMPORARY)
        assertEquals(ProcessLifetimeMode.TEMPORARY, tempOverride.effectiveMode)
        assertTrue(tempOverride.disconnectionRiskDisclosed)

        // 2. Missing tmux explicitly offers TEMPORARY fallback + separate setup preview without installing (FR-046).
        val noTmuxConn = ScriptedExecConnection {
            ExecResult(0, "BOOT=$bootA1\nTMUX=\n".toByteArray(), ByteArray(0), false)
        }
        val probeMissing = tmux.probeHost(noTmuxConn)
        assertFalse(probeMissing.tmuxAvailable)
        assertFalse(probeMissing.persistentSupported)
        assertEquals("tmux_missing", probeMissing.fallbackReason)
        val fallbackLaunch = tmux.decideLaunchLifetime(probeMissing, requested = null)
        assertEquals(ProcessLifetimeMode.TEMPORARY, fallbackLaunch.effectiveMode)
        assertTrue(fallbackLaunch.requiresTemporaryConfirmation)
        assertTrue(fallbackLaunch.disconnectionRiskDisclosed)
        assertTrue(fallbackLaunch.offerSeparateSetupPreview)
        assertTrue(noTmuxConn.executedCommands.none { it.contains("apt") || it.contains("install") })

        // 3. Create + verify + Disconnect (detach only, zero kill-session!) + End session (FR-047).
        val created = tmux.createSession(capableConn, "mythen_dev", bootA1) as TmuxCreateResult.Created
        assertEquals("\$7", created.binding.tmuxSessionId)
        val reattachOk = tmux.verifyForReattach(capableConn, created.binding)
        assertTrue(reattachOk is TmuxReattachCheck.Verified)

        capableConn.executedCommands.clear()
        val ownChannel = object : com.mythen.core.ssh.TerminalChannel {
            override var active = true
            override fun close() { active = false }
            override fun write(bytes: ByteArray) = error("unexpected send")
            override fun read(buffer: ByteArray): Int = error("unexpected read")
            override fun resize(cols: Int, rows: Int) = error("unexpected resize")
        }
        tmux.disconnectSession(ownChannel)
        assertFalse(ownChannel.active)
        assertTrue(capableConn.executedCommands.isEmpty())
        assertTrue(tmux.buildAttachCommand(created.binding).contains("'\$7'"))

        // Missing/truncated evidence must not discard a survivor or claim successful termination.
        val incomplete = ScriptedExecConnection {
            ExecResult(0, "BOOT=$bootA1\nincomplete\n".toByteArray(), ByteArray(0), false)
        }
        assertTrue(tmux.verifyForReattach(incomplete, created.binding) is TmuxReattachCheck.Unreachable)
        assertTrue(tmux.endSession(incomplete, created.binding) is TmuxEndResult.UnknownStop)
        assertTrue(incomplete.executedCommands.none { it.contains("kill-session") })

        // 4. Reboot (bootId mismatch) refuses stale reattach AND refuses kill-session (SEC-020).
        val rebootedConn = ScriptedExecConnection {
            ExecResult(0, "BOOT=$bootA2\nmythen_dev\t\$7\t1735000001\t0\n".toByteArray(), ByteArray(0), false)
        }
        val rebootCheck = tmux.verifyForReattach(rebootedConn, created.binding)
        assertTrue(rebootCheck is TmuxReattachCheck.RebootDetected)
        val killAfterReboot = tmux.endSession(rebootedConn, created.binding)
        assertTrue(killAfterReboot is TmuxEndResult.RefusedRebooted)
        assertTrue(rebootedConn.executedCommands.none { it.contains("kill-session") })

        // 5. Reused session name with different tmuxSessionId refuses stale reattach.
        val reusedNameConn = ScriptedExecConnection {
            ExecResult(0, "BOOT=$bootA1\nmythen_dev\t\$99\t1735009999\t0\n".toByteArray(), ByteArray(0), false)
        }
        assertTrue(tmux.verifyForReattach(reusedNameConn, created.binding) is TmuxReattachCheck.ReusedNameMismatch)

        // 6. End session with confirmed exit 0 vs dropped connection -> honest UNKNOWN_STOP (FR-047).
        val endConfirmed = tmux.endSession(capableConn, created.binding)
        assertTrue(endConfirmed is TmuxEndResult.ConfirmedStopped)
        assertTrue(capableConn.executedCommands.last().contains("'\$7'"))

        val droppingKillConn = ScriptedExecConnection { cmd ->
            if (cmd.startsWith("tmux kill-session")) {
                throw SshFailure(SshProblem.UNREACHABLE)
            }
            ExecResult(0, "BOOT=$bootA1\nmythen_dev\t\$7\t1735000001\t1\n".toByteArray(), ByteArray(0), false)
        }
        val endUnknown = tmux.endSession(droppingKillConn, created.binding)
        assertTrue(endUnknown is TmuxEndResult.UnknownStop)

        // 7. Missing boot_id prevents claiming verified persistence even when tmux binary exists.
        val noBootIdConn = ScriptedExecConnection {
            ExecResult(0, "BOOT=\nTMUX=tmux 3.4\n".toByteArray(), ByteArray(0), false)
        }
        val probeNoBoot = tmux.probeHost(noBootIdConn)
        assertTrue(probeNoBoot.tmuxAvailable)
        assertNull(probeNoBoot.bootId)
        assertFalse(probeNoBoot.persistentSupported)
        assertEquals("boot_id_unverified", probeNoBoot.fallbackReason)

        // 8. listSessions filters out non-mythen and malformed lines strictly.
        val listConn = ScriptedExecConnection {
            ExecResult(
                0,
                (
                    "mythen_dev\t\$7\t1735000001\t1\n" +
                        "other_session\t\$8\t1735000002\t0\n" +
                        "mythen_bad;id\t\$9\t1735000003\t0\n" +
                        "malformed_line\n"
                    ).toByteArray(),
                ByteArray(0),
                false,
            )
        }
        val listed = tmux.listSessions(listConn)
        assertEquals(1, listed.size)
        assertEquals("mythen_dev", listed.single().sessionName)
    }

    @Test
    fun versionedContinuityStoreSurvivesProcessDeathWithoutSecretsOrUncertainReplay() {
        val storage = MemoryStorage()
        val store = VersionedContinuityStore(storage)
        val profileA = uuid(1)
        val profileB = uuid(2)
        val secretMarker = "SUPER_SECRET_PASSWORD_MARKER_999"
        val promptMarker = "PRIVATE_RAW_PROMPT_MARKER_888"

        val coord = SessionContinuityCoordinator(clock = { 10_000L })
        coord.registerSession(
            identityA1(profileA),
            ProcessLifetimeMode.PERSISTENT,
            TaskStatus.RUNNING,
            tmuxBinding = TmuxAttachmentBinding("mythen_build_a", "\$1", "1700000001", bootA1),
            initialDraft = "$promptMarker $secretMarker",
        )
        // Temporary session must NEVER be persisted across process death.
        coord.registerSession(
            identityB1(profileB),
            ProcessLifetimeMode.TEMPORARY,
            TaskStatus.RUNNING,
            initialDraft = "temp-only-$secretMarker",
            select = false,
        )

        // Trigger uncertain send containing raw secret/prompt markers.
        val uncertain = coord.sendInput(
            "A1",
            "ctrl-phone-1",
            "attempt-uncertain-1",
            "echo $promptMarker $secretMarker\n".toByteArray(),
            DeliveryFault.AFTER_DISPATCH,
        )
        assertEquals(DeliveryState.DISPATCHED_UNKNOWN, uncertain.deliveryState)

        val exported = coord.exportForPersistence()
        assertEquals(1, exported.records.size)
        assertEquals("A1", exported.records.single().identity.sessionId)
        assertTrue(store.save(exported))

        // Inspect persisted JSON and audit log: zero passwords, keys, raw prompts, or temporary session records.
        val persistedJson = String(storage.primary!!, Charsets.UTF_8)
        assertFalse(persistedJson.contains(secretMarker))
        assertFalse(persistedJson.contains(promptMarker))
        assertFalse(persistedJson.contains("B1"))
        val auditDump = coord.auditLog().joinToString("\n") { it.toString() }
        assertFalse(auditDump.contains(secretMarker))
        assertFalse(auditDump.contains(promptMarker))

        // Simulate Android process death into a brand new coordinator instance.
        val revived = SessionContinuityCoordinator(clock = { 20_000L })
        val restored = revived.restoreAfterProcessDeath(store) as ContinuityRestoreResult.Restored
        assertEquals(1, restored.sessionCount)
        assertEquals(1, restored.uncertainAttemptCount)
        assertTrue(revived.isLocked())
        assertTrue(revived.remoteEffects().isEmpty())

        val revivedA1 = revived.snapshot("A1")!!
        assertEquals(TransportState.OFFLINE, revivedA1.transportState)
        assertEquals(ProcessState.UNKNOWN, revivedA1.processState)
        assertEquals(ControllerRole.READ_ONLY, revivedA1.controllerRole)
        assertTrue(revivedA1.observationStale)
        assertTrue("attempt-uncertain-1" in revivedA1.uncertainAttemptIds)

        // Unlock + reconnect: uncertain attempt MUST NOT replay automatically or manually by same ID.
        revived.unlockApp()
        val reattach = revived.reconnectAndVerify(
            "A1",
            RemoteSessionVerification(
                profileId = profileA, hostFingerprint = fpA, account = "alpha", workspace = "/srv/project-a",
                principal = "owner-1", remoteInstanceId = identityA1(profileA).remoteInstanceId,
                hostBootId = bootA1, hostEpoch = 1, policyRevision = 1, policyPermitsAccess = true,
                processAlive = true, activeControllerId = "ctrl-phone-1", activeControllerEpoch = 1,
                taskStatus = TaskStatus.IDLE, observedAtMs = 20_000L,
            ),
        )
        assertEquals(ReattachOutcome.REATTACHED_WRITER, reattach.outcome)
        assertTrue(revived.remoteEffects().isEmpty())
        val replayAttempt = revived.sendInput("A1", "ctrl-phone-1", "attempt-uncertain-1", "echo again\n".toByteArray())
        assertEquals(DeliveryState.REJECTED_STALE, replayAttempt.deliveryState)
        assertEquals(0, replayAttempt.effectCount)

        // Backup recovery and fail-closed on unavailable storage.
        assertTrue(store.save(PersistedContinuityCatalog(records = exported.records)))
        assertNotNull(storage.backup)
        storage.primary = "corrupt-json{".toByteArray()
        assertTrue(store.load() is ContinuityStoreResult.Ok)
        storage.unavailableReason = "keystore_locked"
        assertTrue(store.load() is ContinuityStoreResult.Unavailable)
        assertFalse(store.save(exported))
    }

    @Test
    fun twentyInterruptionsAcrossFourBoundariesProduceZeroDuplicatesOrAutoApprovals() {
        val profileA = uuid(1)
        val profileB = uuid(2)
        var now = 1_000L
        val coord = SessionContinuityCoordinator(clock = { now })
        val a2 = identityA2(profileA)
        val b1 = identityB1(profileB)
        coord.registerSession(a2, ProcessLifetimeMode.PERSISTENT, TaskStatus.RUNNING, select = false)
        coord.registerSession(b1, ProcessLifetimeMode.PERSISTENT, TaskStatus.IDLE, select = true)

        fun reconnectB() {
            now += 100L
            assertEquals(
                ReattachOutcome.REATTACHED_WRITER,
                coord.reconnectAndVerify(
                    "B1",
                    RemoteSessionVerification(
                        profileId = profileB, hostFingerprint = fpB, account = "bravo", workspace = "/srv/project-b",
                        principal = "owner-1", remoteInstanceId = b1.remoteInstanceId, hostBootId = bootB1,
                        hostEpoch = 1, policyRevision = 1, policyPermitsAccess = true, processAlive = true,
                        activeControllerId = "ctrl-phone-1", activeControllerEpoch = 1,
                        taskStatus = TaskStatus.IDLE, observedAtMs = now,
                    ),
                ).outcome,
            )
        }

        fun reconnectA(req: PendingApprovalIntent?) {
            now += 100L
            assertEquals(
                ReattachOutcome.REATTACHED_WRITER,
                coord.reconnectAndVerify(
                    "A2",
                    RemoteSessionVerification(
                        profileId = profileA, hostFingerprint = fpA, account = "alpha", workspace = "/srv/project-a",
                        principal = "owner-1", remoteInstanceId = a2.remoteInstanceId, hostBootId = bootA1,
                        hostEpoch = 1, policyRevision = 1, policyPermitsAccess = true, processAlive = true,
                        activeControllerId = "ctrl-phone-1", activeControllerEpoch = 1,
                        taskStatus = if (req != null) TaskStatus.WAITING_INPUT else TaskStatus.RUNNING,
                        livePendingRequest = req, observedAtMs = now,
                    ),
                ).outcome,
            )
        }

        var expectedRemoteEffects = 0
        // 5 interruptions before send + 5 after send.
        for (fault in listOf(DeliveryFault.BEFORE_DISPATCH, DeliveryFault.AFTER_DISPATCH)) {
            for (i in 1..5) {
                val id = "send-${fault.name}-$i"
                val res = coord.sendInput("B1", "ctrl-phone-1", id, "cmd-$i".toByteArray(), fault)
                if (fault == DeliveryFault.BEFORE_DISPATCH) {
                    assertEquals(DeliveryState.UNSENT, res.deliveryState)
                } else {
                    assertEquals(DeliveryState.DISPATCHED_UNKNOWN, res.deliveryState)
                    expectedRemoteEffects++
                }
                reconnectB()
                // Retrying same ID never duplicates; fresh send still succeeds.
                assertEquals(DeliveryState.REJECTED_STALE, coord.sendInput("B1", "ctrl-phone-1", id, "cmd-$i".toByteArray()).deliveryState)
                assertEquals(DeliveryState.CONFIRMED, coord.sendInput("B1", "ctrl-phone-1", "$id-fresh", "ok".toByteArray()).deliveryState)
                expectedRemoteEffects++
            }
        }

        // 5 interruptions before approval + 5 after approval.
        for (fault in listOf(DeliveryFault.BEFORE_DISPATCH, DeliveryFault.AFTER_DISPATCH)) {
            for (i in 1..5) {
                val req = sampleApproval("req-${fault.name}-$i", expiresAtMs = now + 60_000L)
                assertTrue(coord.offerApprovalRequest("A2", req))
                val decId = "dec-${fault.name}-$i"
                val res = coord.decideApproval("A2", "ctrl-phone-1", decId, req.requestId, req.intentRevision, ApprovalDecisionKind.DENY, fault)
                if (fault == DeliveryFault.BEFORE_DISPATCH) {
                    assertEquals(DeliveryState.UNSENT, res.deliveryState)
                    reconnectA(req)
                    // Original request still awaits deliberate fresh decision.
                    assertEquals(
                        DeliveryState.CONFIRMED,
                        coord.decideApproval("A2", "ctrl-phone-1", "$decId-fresh", req.requestId, req.intentRevision, ApprovalDecisionKind.DENY).deliveryState,
                    )
                    expectedRemoteEffects++
                } else {
                    assertEquals(DeliveryState.DISPATCHED_UNKNOWN, res.deliveryState)
                    expectedRemoteEffects++
                    reconnectA(null)
                    // Replay is strictly blocked.
                    assertEquals(
                        DeliveryState.REJECTED_STALE,
                        coord.decideApproval("A2", "ctrl-phone-1", "$decId-replay", req.requestId, req.intentRevision, ApprovalDecisionKind.ALLOW).deliveryState,
                    )
                }
            }
        }
        assertEquals(expectedRemoteEffects, coord.remoteEffects().size)
    }

    @Test
    fun proxyJumpCycleChainAndPinClearingHoldWithContinuity() {
        val pin1 = HostPin("ssh-ed25519", fpA)
        val pin2 = HostPin("ssh-ed25519", fpB)
        val jump = SshProfile(uuid(10), "Jump", SshTarget("jump.example", 22, "ops"), pin1)
        val target = SshProfile(uuid(11), "App", SshTarget("app.internal", 22, "ops"), pin2, jumpProfileId = jump.id)
        val catalog = ProfileCatalog(profiles = listOf(jump, target))
        assertEquals(listOf(jump, target), resolveHostChain(catalog, target.id))

        val editedCatalog = catalog.updateProfile(target.copy(target = SshTarget("app-v2.internal", 22, "ops")))
        assertNull(editedCatalog.findById(target.id)?.pin)

        val cyclic = ProfileCatalog(
            profiles = listOf(
                jump.copy(jumpProfileId = target.id),
                target,
            ),
        )
        try {
            resolveHostChain(cyclic, target.id)
            fail("Expected INVALID_TARGET for ProxyJump cycle")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.INVALID_TARGET, failure.reason)
        }
    }

    @Test
    fun oneMiBFloodAnd100SelectionsAcrossDuplicateLabelsStayBelow200MsP95() {
        val profileA = uuid(1)
        val profileB = uuid(2)
        val coord = SessionContinuityCoordinator(clock = { 1_000L })
        coord.registerSession(identityA1(profileA), ProcessLifetimeMode.PERSISTENT, TaskStatus.RUNNING, select = true)
        coord.registerSession(identityA2(profileA), ProcessLifetimeMode.PERSISTENT, TaskStatus.RUNNING, select = false)
        coord.registerSession(identityB1(profileB), ProcessLifetimeMode.PERSISTENT, TaskStatus.RUNNING, select = false)

        // Feed exactly 1 MiB (1,048,576 bytes) of output into A1 in 4 KiB chunks.
        val chunk = ByteArray(4096) { i -> ('a'.code + (i % 26)).toByte() }
        repeat(256) {
            coord.appendOutput("A1", chunk)
        }
        val flooded = coord.snapshot("A1")!!
        assertEquals(1_048_576L, flooded.outputTotalBytes)
        assertTrue(flooded.outputTruncated)

        // Warmup selections.
        repeat(10) { i ->
            coord.selectSession(if (i % 2 == 0) "A1" else "B1")
        }

        // Measure 100 selections across duplicate "Build" labels on A1 and B1 with receiver marker checks (NFR-001..NFR-003).
        val samplesNanos = LongArray(100)
        var droppedSelections = 0
        for (i in 0 until 100) {
            val targetSession = if (i % 2 == 0) "A1" else "B1"
            val expectedProfile = if (i % 2 == 0) profileA else profileB
            val startNs = System.nanoTime()
            val metrics = coord.selectSession(targetSession)
            val elapsedNs = System.nanoTime() - startNs
            samplesNanos[i] = elapsedNs
            if (metrics == null || metrics.selectedSessionId != targetSession || metrics.profileId != expectedProfile) {
                droppedSelections++
            }
            val marker = "route-marker-$i"
            val sendRes = coord.sendInput(targetSession, "ctrl-phone-1", "bench-$i", marker.toByteArray())
            assertEquals(DeliveryState.CONFIRMED, sendRes.deliveryState)
        }

        assertEquals(0, droppedSelections)
        val effects = coord.remoteEffects()
        assertEquals(100, effects.size)
        for (i in 0 until 100) {
            val expectedSession = if (i % 2 == 0) "A1" else "B1"
            val expectedProfile = if (i % 2 == 0) profileA else profileB
            assertEquals(expectedSession, effects[i].sessionId)
            assertEquals(expectedProfile, effects[i].profileId)
            assertEquals("route-marker-$i", effects[i].payload)
        }

        val sorted = samplesNanos.sorted()
        val p95Ms = sorted[94].toDouble() / TimeUnit.MILLISECONDS.toNanos(1).toDouble()
        val worstMs = sorted[99].toDouble() / TimeUnit.MILLISECONDS.toNanos(1).toDouble()
        println("NFR-003 benchmark (1 MiB, 100 selections): p95=${"%.4f".format(p95Ms)} ms, worst=${"%.4f".format(worstMs)} ms, dropped=$droppedSelections")
        assertTrue("Expected p95 < 200 ms, got $p95Ms ms", p95Ms < 200.0)
    }
}
