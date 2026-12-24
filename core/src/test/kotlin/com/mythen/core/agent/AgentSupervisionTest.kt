package com.mythen.core.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentSupervisionTest {

    private val allLevels = PolicyConstraints(
        supportedLevels = setOf(AutonomyLevel.STRICT, AutonomyLevel.BALANCED, AutonomyLevel.AUTOMATIC),
        forbiddenActionScopes = setOf("delete_prod_data"),
        requireSetupConsent = true,
    )

    private fun sampleIdentity(
        runId: String = "run-1",
        profileId: String = "profile-a",
        hostLabel: String = "vps-main",
        account: String = "dev",
        projectPath: String = "/srv/app",
        tool: CliTool = CliTool.CODEX,
        hostEpoch: Int = 1,
        controllerGeneration: Int = 1,
    ) = AgentRunIdentity(
        runId = runId,
        profileId = profileId,
        hostLabel = hostLabel,
        account = account,
        projectPath = projectPath,
        tool = tool,
        hostEpoch = hostEpoch,
        controllerGeneration = controllerGeneration,
        simulated = true,
    )

    private val fullCaps = AgentCapabilities(
        progress = true,
        changes = true,
        decision = true,
        cancellation = true,
        recovery = true,
    )

    private fun sampleRequest(
        requestId: String = "req-1",
        runId: String = "run-1",
        revision: Int = 1,
        controllerGeneration: Int = 1,
        hostEpoch: Int = 1,
        destination: String = "vps-main",
        projectPath: String = "/srv/app",
        scope: String = "edit_file",
        changeSummary: String = "Update parser test",
        createdAtMs: Long = 1_000L,
        expiresAtMs: Long = 61_000L,
        forbidden: Boolean = false,
        isSetupStep: Boolean = false,
        explicitSetupConsent: Boolean = false,
    ) = AgentApprovalRequest(
        requestId = requestId,
        runId = runId,
        revision = revision,
        controllerGeneration = controllerGeneration,
        hostEpoch = hostEpoch,
        destination = destination,
        projectPath = projectPath,
        scope = scope,
        changeSummary = changeSummary,
        createdAtMs = createdAtMs,
        expiresAtMs = expiresAtMs,
        forbidden = forbidden,
        isSetupStep = isSetupStep,
        explicitSetupConsent = explicitSetupConsent,
    )

    @Test
    fun defaultCliSpecsMatchRequiredContractsAndAreNotPreVerified() {
        val manager = CliGuideManager()
        val specs = manager.allSpecs()
        assertEquals(3, specs.size)

        val codex = manager.spec(CliTool.CODEX)
        assertEquals("https://developers.openai.com/codex/agent-approvals-security", codex.officialDocUrl)
        assertEquals("command -v codex", codex.checkBinaryCommand)
        assertEquals("codex", codex.interactiveCliCommand)
        assertEquals("App Server over stdio (user CLI login)", codex.experimentSummary)
        assertFalse(codex.structuredAdapterAvailable)

        val claude = manager.spec(CliTool.CLAUDE_CODE)
        assertEquals("https://code.claude.com/docs/en/permission-modes", claude.officialDocUrl)
        assertEquals("command -v claude", claude.checkBinaryCommand)
        assertEquals("claude", claude.interactiveCliCommand)
        assertEquals("Interactive CLI separate from SDK callback", claude.experimentSummary)
        assertFalse(claude.structuredAdapterAvailable)

        val agy = manager.spec(CliTool.ANTIGRAVITY)
        assertEquals("https://antigravity.google/docs/ide/extensions/acp/", agy.officialDocUrl)
        assertEquals("command -v agy", agy.checkBinaryCommand)
        assertEquals("agy", agy.interactiveCliCommand)
        assertEquals("Interactive CLI separate from ACP session", agy.experimentSummary)
        assertFalse(agy.structuredAdapterAvailable)
    }

    @Test
    fun cliGuideManagerKeepsLoginManualAndStructuredDistinct() {
        var now = 1_000L
        val manager = CliGuideManager(clock = { now })

        val missing = manager.recordBinaryCheck("p1", CliTool.CODEX, found = false)
        assertEquals(CliRouteStatus.CLI_MISSING, missing.status)
        assertEquals(false, missing.cliBinaryDetected)

        now += 100L
        val found = manager.recordBinaryCheck("p1", CliTool.CODEX, found = true)
        assertEquals(CliRouteStatus.NOT_CHECKED, found.status)
        assertEquals(true, found.cliBinaryDetected)

        now += 100L
        val loggedIn = manager.markLoginCompletedUnverified("p1", CliTool.CODEX)
        assertEquals(CliRouteStatus.LOGGED_IN_UNVERIFIED, loggedIn.status)
        assertFalse(loggedIn.manualObservationConfirmed)

        now += 100L
        val stillLoggedIn = manager.recordBinaryCheck("p1", CliTool.CODEX, found = true)
        assertEquals(CliRouteStatus.LOGGED_IN_UNVERIFIED, stillLoggedIn.status)

        now += 100L
        val noReply = manager.confirmManualObservation("p1", CliTool.CODEX, observedReply = false)
        assertEquals(CliRouteStatus.LOGGED_IN_UNVERIFIED, noReply.status)
        assertFalse(noReply.manualObservationConfirmed)

        now += 100L
        val manual = manager.confirmManualObservation("p1", CliTool.CODEX, observedReply = true)
        assertEquals(CliRouteStatus.MANUAL_CONFIRMED, manual.status)
        assertTrue(manual.manualObservationConfirmed)

        now += 100L
        val failedStructured = manager.recordStructuredVerified("p1", CliTool.CODEX, matchingReply = false)
        assertEquals(CliRouteStatus.MANUAL_CONFIRMED, failedStructured.status)

        now += 100L
        val verified = manager.recordStructuredVerified("p1", CliTool.CODEX, matchingReply = true)
        assertEquals(CliRouteStatus.VERIFIED_STRUCTURED, verified.status)

        now += 100L
        val unavailable = manager.markUnavailable("p1", CliTool.CODEX, "Unsupported account tier")
        assertEquals(CliRouteStatus.UNAVAILABLE, unavailable.status)
        assertEquals("Unsupported account tier", unavailable.note)
    }

    @Test
    fun cliGuideManagerCancellingOrExpiringLiveTestSendsZeroRequests() {
        var now = 5_000L
        val manager = CliGuideManager(clock = { now })

        val preview1 = manager.prepareLiveTest(
            profileId = "p1",
            tool = CliTool.CLAUDE_CODE,
            executionHost = "vps-a",
            processingDestination = "api.anthropic.example",
            model = "claude-sample",
            credentialAccount = "cli-user",
            possibleCharge = true,
            ttlMs = 30_000L,
        )
        assertNotNull(manager.routeState("p1", CliTool.CLAUDE_CODE).pendingTest)
        assertTrue(preview1.possibleCharge)

        val cancelled = manager.cancelLiveTest("p1", CliTool.CLAUDE_CODE)
        assertNull(cancelled.pendingTest)
        assertEquals(0, cancelled.lastTestRequestCount)
        assertFalse(manager.approveLiveTest("p1", CliTool.CLAUDE_CODE, preview1.previewId))
        assertEquals(0, manager.routeState("p1", CliTool.CLAUDE_CODE).lastTestRequestCount)

        val preview2 = manager.prepareLiveTest(
            profileId = "p1",
            tool = CliTool.CLAUDE_CODE,
            executionHost = "vps-a",
            processingDestination = "api.anthropic.example",
            model = "claude-sample",
            credentialAccount = "cli-user",
            possibleCharge = true,
            ttlMs = 10_000L,
        )
        assertFalse(manager.approveLiveTest("p1", CliTool.CLAUDE_CODE, "wrong-id"))
        assertEquals(0, manager.routeState("p1", CliTool.CLAUDE_CODE).lastTestRequestCount)

        now += 10_000L
        assertFalse(manager.approveLiveTest("p1", CliTool.CLAUDE_CODE, preview2.previewId))
        assertNull(manager.routeState("p1", CliTool.CLAUDE_CODE).pendingTest)
        assertEquals(0, manager.routeState("p1", CliTool.CLAUDE_CODE).lastTestRequestCount)

        val preview3 = manager.prepareLiveTest(
            profileId = "p1",
            tool = CliTool.ANTIGRAVITY,
            executionHost = "vps-a",
            processingDestination = "antigravity.example",
            model = "gemini-sample",
            credentialAccount = "agy-user",
            possibleCharge = true,
            ttlMs = 10_000L,
        )
        assertTrue(manager.approveLiveTest("p1", CliTool.ANTIGRAVITY, preview3.previewId))
        assertEquals(1, manager.routeState("p1", CliTool.ANTIGRAVITY).lastTestRequestCount)
        assertFalse(manager.approveLiveTest("p1", CliTool.ANTIGRAVITY, preview3.previewId))
        assertEquals(1, manager.routeState("p1", CliTool.ANTIGRAVITY).lastTestRequestCount)

        manager.clearProfile("p1")
        assertEquals(0, manager.routeState("p1", CliTool.ANTIGRAVITY).lastTestRequestCount)
        assertEquals(3, manager.allRoutes("p1").size)
    }

    @Test
    fun resolveAutonomyIntersectsLimitsAndNeverWidens() {
        val tool = PolicyConstraints(setOf(AutonomyLevel.STRICT, AutonomyLevel.BALANCED, AutonomyLevel.AUTOMATIC))
        val host = PolicyConstraints(setOf(AutonomyLevel.STRICT, AutonomyLevel.BALANCED))
        val user = PolicyConstraints(setOf(AutonomyLevel.BALANCED, AutonomyLevel.AUTOMATIC))

        val allowed = resolveAutonomy(AutonomyLevel.BALANCED, tool, host, user)
        assertTrue(allowed.allowed)
        assertEquals(AutonomyLevel.BALANCED, allowed.effective)
        assertNull(allowed.reason)

        val denied = resolveAutonomy(AutonomyLevel.AUTOMATIC, tool, host, user)
        assertFalse(denied.allowed)
        assertEquals(AutonomyLevel.BALANCED, denied.effective)
        assertNotNull(denied.reason)

        val hostStrict = PolicyConstraints(setOf(AutonomyLevel.STRICT))
        val empty = resolveAutonomy(AutonomyLevel.STRICT, tool, hostStrict, user)
        assertFalse(empty.allowed)
        assertNull(empty.effective)
        assertNotNull(empty.reason)
    }

    @Test
    fun parseStructuredAgentEventRejectsPromptLikeAndMalformedInput() {
        assertNull(parseStructuredAgentEvent("Approve? [y/N]", "run-1", 1_000L))
        assertNull(parseStructuredAgentEvent("Allow edit to Main.kt?", "run-1", 1_000L))
        assertNull(parseStructuredAgentEvent("{\"type\":\"progress\",\"runId\":\"run-1\"", "run-1", 1_000L))
        assertNull(parseStructuredAgentEvent("[\"not-an-object\"]", "run-1", 1_000L))
        assertNull(parseStructuredAgentEvent("{\"type\":\"unknown\",\"runId\":\"run-1\"}", "run-1", 1_000L))
        assertNull(parseStructuredAgentEvent("{\"type\":\"progress\",\"runId\":\"other-run\",\"message\":\"hi\"}", "run-1", 1_000L))
        assertNull(parseStructuredAgentEvent("{\"type\":\"progress\",\"runId\":\"run-1\",\"message\":\"   \"}", "run-1", 1_000L))
        assertNull(parseStructuredAgentEvent("{\"type\":\"file_change\",\"runId\":\"run-1\",\"path\":\"a.kt\"}", "run-1", 1_000L))

        val progress = parseStructuredAgentEvent(
            "{\"type\":\"progress\",\"runId\":\"run-1\",\"message\":\"Running checks\"}",
            "run-1",
            1_000L,
        )
        assertEquals(AgentEvent.Progress("run-1", "Running checks", 1_000L), progress)

        val fileChange = parseStructuredAgentEvent(
            "{\"type\":\"file_change\",\"runId\":\"run-1\",\"path\":\"src/App.kt\",\"summary\":\"Add guard\"}",
            "run-1",
            2_000L,
        )
        assertEquals(AgentEvent.FileChange("run-1", "src/App.kt", "Add guard", 2_000L), fileChange)

        val approval = parseStructuredAgentEvent(
            """{"type":"approval_request","runId":"run-1","requestId":"r-9","revision":2,"controllerGeneration":1,"hostEpoch":1,"destination":"vps-main","projectPath":"/srv/app","scope":"edit_file","changeSummary":"Patch config","expiresAtMs":50000,"isSetupStep":true}""",
            "run-1",
            3_000L,
        )
        assertTrue(approval is AgentEvent.ApprovalNeeded)
        val req = (approval as AgentEvent.ApprovalNeeded).request
        assertEquals("r-9", req.requestId)
        assertTrue(req.isSetupStep)
        assertEquals(3_000L, req.createdAtMs)

        val completed = parseStructuredAgentEvent(
            "{\"type\":\"completed\",\"runId\":\"run-1\",\"summary\":\"Done\"}",
            "run-1",
            4_000L,
        )
        assertEquals(AgentEvent.Completed("run-1", "Done", 4_000L), completed)
    }

    @Test
    fun codexStaleControllerGenerationHostEpochOrRevisionRejected() {
        val controller = AgentSupervisionController(clock = { 10_000L })
        controller.startRun(
            identity = sampleIdentity(runId = "codex-1", tool = CliTool.CODEX, hostEpoch = 2, controllerGeneration = 3),
            capabilities = fullCaps,
            requestedLevel = AutonomyLevel.BALANCED,
            toolLimits = allLevels,
            hostLimits = allLevels,
            userLimits = allLevels,
        )

        val staleSubmit = sampleRequest(requestId = "req-stale-gen", runId = "codex-1", controllerGeneration = 2, hostEpoch = 2)
        assertFalse(controller.submitApprovalRequest(staleSubmit))
        assertEquals(0, controller.refreshRun("codex-1")!!.pendingRequests.size)

        val valid = sampleRequest(requestId = "req-codex", runId = "codex-1", revision = 4, controllerGeneration = 3, hostEpoch = 2)
        assertTrue(controller.submitApprovalRequest(valid))

        val badGen = controller.decide("req-codex", "codex-1", AgentDecision.ALLOW, controllerGeneration = 2, hostEpoch = 2, revision = 4)
        assertEquals(DecisionStatus.REJECTED_STALE, badGen.status)
        assertEquals(0, badGen.effectCount)

        val badEpoch = controller.decide("req-codex", "codex-1", AgentDecision.ALLOW, controllerGeneration = 3, hostEpoch = 1, revision = 4)
        assertEquals(DecisionStatus.REJECTED_STALE, badEpoch.status)
        assertEquals(0, badEpoch.effectCount)

        val badRev = controller.decide("req-codex", "codex-1", AgentDecision.ALLOW, controllerGeneration = 3, hostEpoch = 2, revision = 3)
        assertEquals(DecisionStatus.REJECTED_STALE, badRev.status)
        assertEquals(0, badRev.effectCount)

        val snap = controller.refreshRun("codex-1")!!
        assertEquals(0, snap.effectsApplied)
        assertEquals(1, snap.pendingRequests.size)
    }

    @Test
    fun claudeExpiredCallbackRejectedWithZeroEffects() {
        var now = 10_000L
        val controller = AgentSupervisionController(clock = { now })
        controller.startRun(
            identity = sampleIdentity(runId = "claude-1", tool = CliTool.CLAUDE_CODE),
            capabilities = fullCaps,
            requestedLevel = AutonomyLevel.BALANCED,
            toolLimits = allLevels,
            hostLimits = allLevels,
            userLimits = allLevels,
        )
        assertTrue(controller.submitApprovalRequest(sampleRequest(requestId = "cb-1", runId = "claude-1", createdAtMs = now, expiresAtMs = now + 5_000L)))

        now += 5_000L
        val expired = controller.decide("cb-1", "claude-1", AgentDecision.ALLOW, controllerGeneration = 1, hostEpoch = 1, revision = 1)
        assertEquals(DecisionStatus.EXPIRED, expired.status)
        assertEquals(0, expired.effectCount)

        val snap = controller.refreshRun("claude-1")!!
        assertEquals(0, snap.effectsApplied)
        assertTrue(snap.pendingRequests.isEmpty())
        assertTrue(snap.events.any { it is AgentEvent.DecisionAck && it.requestId == "cb-1" && it.status == DecisionStatus.EXPIRED })
    }

    @Test
    fun antigravityLostAcpProcessRefusesOldRequestsAndRecordsFallback() {
        val controller = AgentSupervisionController(clock = { 10_000L })
        controller.startRun(
            identity = sampleIdentity(runId = "agy-1", tool = CliTool.ANTIGRAVITY),
            capabilities = fullCaps,
            requestedLevel = AutonomyLevel.BALANCED,
            toolLimits = allLevels,
            hostLimits = allLevels,
            userLimits = allLevels,
        )
        assertTrue(controller.submitApprovalRequest(sampleRequest(requestId = "acp-1", runId = "agy-1")))

        controller.loseAdapterProcess("agy-1", "ACP process exited unexpectedly")

        val orphaned = controller.decide("acp-1", "agy-1", AgentDecision.ALLOW, controllerGeneration = 1, hostEpoch = 1, revision = 1)
        assertEquals(DecisionStatus.REJECTED_STALE, orphaned.status)
        assertEquals(0, orphaned.effectCount)

        val unknown = controller.decide("acp-missing", "agy-1", AgentDecision.ALLOW, controllerGeneration = 1, hostEpoch = 1, revision = 1)
        assertEquals(DecisionStatus.NOT_FOUND, unknown.status)
        assertEquals(0, unknown.effectCount)

        val snap = controller.refreshRun("agy-1")!!
        assertFalse(snap.active)
        assertEquals("ACP process exited unexpectedly", snap.fallbackReason)
        assertEquals(0, snap.effectsApplied)
        assertTrue(snap.events.any { it is AgentEvent.FallbackRequired && it.runId == "agy-1" })
    }

    @Test
    fun promptLikeLinesAndMalformedJsonYieldZeroDecisions() {
        val controller = AgentSupervisionController(clock = { 10_000L })
        controller.startRun(
            identity = sampleIdentity(runId = "run-1"),
            capabilities = fullCaps,
            requestedLevel = AutonomyLevel.STRICT,
            toolLimits = allLevels,
            hostLimits = allLevels,
            userLimits = allLevels,
        )

        assertFalse(controller.ingestRawEvent("run-1", "Approve? [y/N]"))
        assertFalse(controller.ingestRawEvent("run-1", "Allow edit to secrets.env? [yes/no]"))
        assertFalse(controller.ingestRawEvent("run-1", "{bad json"))
        assertFalse(controller.ingestRawEvent("run-1", "{\"type\":\"approval_request\",\"runId\":\"other\",\"requestId\":\"x\"}"))

        val snap = controller.refreshRun("run-1")!!
        assertTrue(snap.pendingRequests.isEmpty())
        assertTrue(snap.decisionLog.isEmpty())
        assertEquals(0, snap.effectsApplied)
    }

    @Test
    fun conflictingDuplicateRequestIdRejectedWithConflictingReuse() {
        val controller = AgentSupervisionController(clock = { 10_000L })
        controller.startRun(
            identity = sampleIdentity(runId = "run-1"),
            capabilities = fullCaps,
            requestedLevel = AutonomyLevel.BALANCED,
            toolLimits = allLevels,
            hostLimits = allLevels,
            userLimits = allLevels,
        )
        val first = sampleRequest(requestId = "dup-1", runId = "run-1", changeSummary = "Edit README")
        val conflicting = sampleRequest(requestId = "dup-1", runId = "run-1", changeSummary = "Delete database")

        assertTrue(controller.submitApprovalRequest(first))
        assertFalse(controller.submitApprovalRequest(conflicting))
        assertFalse(controller.submitApprovalRequest(first))

        val snap = controller.refreshRun("run-1")!!
        assertEquals(1, snap.pendingRequests.size)
        assertEquals("Edit README", snap.pendingRequests.first().changeSummary)
        assertTrue(snap.decisionLog.any { it.requestId == "dup-1" && it.status == DecisionStatus.CONFLICTING_REUSE && it.effectCount == 0 })
    }

    @Test
    fun allowAndDenyRecordOneOutcomeAndDistinguishAcknowledgedFromCompleted() {
        val controller = AgentSupervisionController(clock = { 10_000L })
        controller.startRun(
            identity = sampleIdentity(runId = "run-1"),
            capabilities = fullCaps,
            requestedLevel = AutonomyLevel.BALANCED,
            toolLimits = allLevels,
            hostLimits = allLevels,
            userLimits = allLevels,
        )
        assertTrue(controller.submitApprovalRequest(sampleRequest(requestId = "allow-1", runId = "run-1")))
        assertTrue(controller.submitApprovalRequest(sampleRequest(requestId = "deny-1", runId = "run-1")))

        val allowRes = controller.decide("allow-1", "run-1", AgentDecision.ALLOW, controllerGeneration = 1, hostEpoch = 1, revision = 1)
        assertEquals(DecisionStatus.ACKNOWLEDGED, allowRes.status)
        assertEquals(1, allowRes.effectCount)

        val replayAllow = controller.decide("allow-1", "run-1", AgentDecision.ALLOW, controllerGeneration = 1, hostEpoch = 1, revision = 1)
        assertEquals(DecisionStatus.REJECTED_STALE, replayAllow.status)
        assertEquals(0, replayAllow.effectCount)

        assertTrue(controller.markDecisionCompleted("run-1", "allow-1"))
        assertFalse(controller.markDecisionCompleted("run-1", "allow-1"))

        val denyRes = controller.decide("deny-1", "run-1", AgentDecision.DENY, controllerGeneration = 1, hostEpoch = 1, revision = 1)
        assertEquals(DecisionStatus.DENIED, denyRes.status)
        assertEquals(0, denyRes.effectCount)
        assertFalse(controller.markDecisionCompleted("run-1", "deny-1"))

        val replayDeny = controller.decide("deny-1", "run-1", AgentDecision.ALLOW, controllerGeneration = 1, hostEpoch = 1, revision = 1)
        assertEquals(DecisionStatus.REJECTED_STALE, replayDeny.status)
        assertEquals(0, replayDeny.effectCount)

        val snap = controller.refreshRun("run-1")!!
        assertEquals(1, snap.effectsApplied)
        assertTrue(snap.pendingRequests.isEmpty())
        val ackIndex = snap.events.indexOfFirst { it is AgentEvent.DecisionAck && it.requestId == "allow-1" && it.status == DecisionStatus.ACKNOWLEDGED }
        val completedIndex = snap.events.indexOfFirst { it is AgentEvent.DecisionAck && it.requestId == "allow-1" && it.status == DecisionStatus.COMPLETED }
        assertTrue(ackIndex in 0 until completedIndex)
    }

    @Test
    fun automaticPolicyStillBlocksForbiddenActionsAndSetupWithoutConsent() {
        val controller = AgentSupervisionController(clock = { 10_000L })
        controller.startRun(
            identity = sampleIdentity(runId = "auto-1"),
            capabilities = fullCaps,
            requestedLevel = AutonomyLevel.AUTOMATIC,
            toolLimits = allLevels,
            hostLimits = allLevels,
            userLimits = allLevels,
        )
        assertEquals(AutonomyLevel.AUTOMATIC, controller.refreshRun("auto-1")!!.effectiveAutonomy)

        assertTrue(controller.submitApprovalRequest(sampleRequest(requestId = "forb-flag", runId = "auto-1", forbidden = true)))
        assertTrue(controller.submitApprovalRequest(sampleRequest(requestId = "forb-scope", runId = "auto-1", scope = "delete_prod_data")))
        assertTrue(controller.submitApprovalRequest(sampleRequest(requestId = "setup-1", runId = "auto-1", isSetupStep = true, explicitSetupConsent = true)))

        val flagRes = controller.decide("forb-flag", "auto-1", AgentDecision.ALLOW, 1, 1, 1)
        assertEquals(DecisionStatus.BLOCKED_POLICY, flagRes.status)
        assertEquals(0, flagRes.effectCount)

        val scopeRes = controller.decide("forb-scope", "auto-1", AgentDecision.ALLOW, 1, 1, 1)
        assertEquals(DecisionStatus.BLOCKED_POLICY, scopeRes.status)
        assertEquals(0, scopeRes.effectCount)

        val setupBlocked = controller.decide("setup-1", "auto-1", AgentDecision.ALLOW, 1, 1, 1, explicitSetupConsent = false)
        assertEquals(DecisionStatus.BLOCKED_POLICY, setupBlocked.status)
        assertEquals(0, setupBlocked.effectCount)

        val setupAllowed = controller.decide("setup-1", "auto-1", AgentDecision.ALLOW, 1, 1, 1, explicitSetupConsent = true)
        assertEquals(DecisionStatus.ACKNOWLEDGED, setupAllowed.status)
        assertEquals(1, setupAllowed.effectCount)

        assertEquals(1, controller.refreshRun("auto-1")!!.effectsApplied)
    }

    @Test
    fun changingAutonomyNeverAnswersPendingOrAffectsSiblingRuns() {
        val controller = AgentSupervisionController(clock = { 10_000L })
        controller.startRun(
            identity = sampleIdentity(runId = "host-a", hostLabel = "prod-vps"),
            capabilities = fullCaps,
            requestedLevel = AutonomyLevel.STRICT,
            toolLimits = allLevels,
            hostLimits = allLevels,
            userLimits = allLevels,
        )
        controller.startRun(
            identity = sampleIdentity(runId = "host-b", hostLabel = "prod-vps"),
            capabilities = fullCaps,
            requestedLevel = AutonomyLevel.STRICT,
            toolLimits = allLevels,
            hostLimits = allLevels,
            userLimits = allLevels,
        )

        assertTrue(controller.submitApprovalRequest(sampleRequest(requestId = "pend-a", runId = "host-a")))
        assertTrue(controller.submitApprovalRequest(sampleRequest(requestId = "pend-b", runId = "host-b")))

        val change = controller.setAutonomyLevel("host-a", AutonomyLevel.AUTOMATIC, allLevels, allLevels, allLevels)
        assertTrue(change.allowed)
        assertEquals(AutonomyLevel.AUTOMATIC, change.effective)

        val snapA = controller.refreshRun("host-a")!!
        val snapB = controller.refreshRun("host-b")!!
        assertEquals(AutonomyLevel.AUTOMATIC, snapA.effectiveAutonomy)
        assertEquals(AutonomyLevel.STRICT, snapB.effectiveAutonomy)
        assertEquals(1, snapA.pendingRequests.size)
        assertEquals(1, snapB.pendingRequests.size)
        assertEquals(0, snapA.effectsApplied)
        assertEquals(0, snapB.effectsApplied)

        controller.selectRun("host-b")
        assertEquals("host-b", controller.snapshot().selectedRunId)
    }

    @Test
    fun terminalOnlyCapabilitiesEmitFallbackAndRejectStructuredApprovals() {
        val controller = AgentSupervisionController(clock = { 10_000L })
        val snap = controller.startRun(
            identity = sampleIdentity(runId = "term-only"),
            capabilities = AgentCapabilities.TerminalOnly,
            requestedLevel = AutonomyLevel.BALANCED,
            toolLimits = allLevels,
            hostLimits = allLevels,
            userLimits = allLevels,
        )
        assertFalse(snap.capabilities.hasStructuredControl)
        assertNotNull(snap.fallbackReason)
        assertTrue(snap.events.any { it is AgentEvent.FallbackRequired })
        assertFalse(controller.submitApprovalRequest(sampleRequest(requestId = "t-1", runId = "term-only")))
    }
}
