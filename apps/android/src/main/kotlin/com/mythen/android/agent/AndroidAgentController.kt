package com.mythen.android.agent

import android.os.Handler
import android.os.Looper
import com.mythen.core.agent.AgentApprovalRequest
import com.mythen.core.agent.AgentCapabilities
import com.mythen.core.agent.AgentDecision
import com.mythen.core.agent.AgentRunIdentity
import com.mythen.core.agent.AgentRunSnapshot
import com.mythen.core.agent.AgentSupervisionController
import com.mythen.core.agent.AgentWorkspaceState
import com.mythen.core.agent.AutonomyLevel
import com.mythen.core.agent.CliCapabilitySpec
import com.mythen.core.agent.CliGuideManager
import com.mythen.core.agent.CliRouteState
import com.mythen.core.agent.CliRouteStatus
import com.mythen.core.agent.CliTool
import com.mythen.core.agent.DecisionResult
import com.mythen.core.agent.DefaultCliSpecs
import com.mythen.core.agent.DiscoverableHostTool
import com.mythen.core.agent.EffectiveAutonomy
import com.mythen.core.agent.LiveSshAgentRunner
import com.mythen.core.agent.LiveTestPreview
import com.mythen.core.agent.PolicyConstraints
import com.mythen.core.agent.ToolBinaryObservation
import com.mythen.core.ssh.SshConnection
import com.mythen.core.ssh.SshProfile

data class AgentScreenState(
    val profileId: String? = null,
    val hostLabel: String? = null,
    val account: String? = null,
    val isLiveMode: Boolean = true,
    val hostConnected: Boolean = false,
    val routes: List<CliRouteState> = emptyList(),
    val specs: List<CliCapabilitySpec> = DefaultCliSpecs,
    val binaryDiscoveries: Map<CliTool, ToolBinaryObservation> = emptyMap(),
    val hostTools: Map<DiscoverableHostTool, ToolBinaryObservation> = emptyMap(),
    val tmuxAvailable: Boolean = false,
    val discoveryInProgress: Boolean = false,
    val checkingTools: Set<CliTool> = emptySet(),
    val discoveryError: String? = null,
    val lastDiscoveryAtMs: Long? = null,
    val agentWorkspace: AgentWorkspaceState = AgentWorkspaceState(),
    val lastAutonomyFeedback: EffectiveAutonomy? = null,
    val lastDecisionResult: DecisionResult? = null,
    val lastInjectionIgnored: Boolean = false,
    val practiceDiagnosticsEnabled: Boolean = false,
)

/**
 * Bridges [CliGuideManager], [LiveSshAgentRunner], and [AgentSupervisionController] to the
 * Android UI layer (FR-016, FR-017, FR-019, FR-026, UI-07, UI-09, SEC-007..SEC-010).
 *
 * Enforces lock-state gating on every mutation, isolates per-profile discovery and runs,
 * distinguishes live SSH mode from explicit Practice / Diagnostic contract checks, emits
 * immutable [AgentScreenState] snapshots on the main thread, and never logs secrets.
 */
class AndroidAgentController(
    private val isLocked: () -> Boolean,
    private val onStateChanged: (AgentScreenState) -> Unit,
    private val connectionProvider: (String) -> SshConnection? = { null },
    private val runner: LiveSshAgentRunner = LiveSshAgentRunner(),
) {
    private val cliGuide = CliGuideManager()
    private val supervision = AgentSupervisionController()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val stateLock = Any()

    private var currentProfileId: String? = null
    private var currentHostLabel: String? = null
    private var currentAccount: String? = null
    private var currentDestination: String? = null
    private var lastAutonomyFeedback: EffectiveAutonomy? = null
    private var lastDecisionResult: DecisionResult? = null
    private var lastInjectionIgnored: Boolean = false
    private var practiceDiagnosticsEnabled: Boolean = false

    private val selectedRunByProfile = mutableMapOf<String, String>()
    private val hostToolsByProfile = mutableMapOf<String, MutableMap<DiscoverableHostTool, ToolBinaryObservation>>()
    private val discoveryInProgressByProfile = mutableSetOf<String>()
    private val checkingToolsByProfile = mutableMapOf<String, MutableSet<CliTool>>()
    private val discoveryErrorByProfile = mutableMapOf<String, String?>()
    private val lastDiscoveryAtByProfile = mutableMapOf<String, Long>()
    private val profileGeneration = mutableMapOf<String, Int>()
    private val clearedRunIds = mutableSetOf<String>()
    private var runSeq: Long = 0L
    private var requestSeq: Long = 0L
    private var revisionSeq: Int = 0

    @Volatile
    private var latestState: AgentScreenState = AgentScreenState(specs = cliGuide.allSpecs())

    val state: AgentScreenState
        get() = latestState

    fun selectProfile(profile: SshProfile) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val changedProfile = currentProfileId != profile.id
            currentProfileId = profile.id
            currentHostLabel = profile.label
            currentAccount = profile.target.account
            currentDestination = "${profile.target.account}@${profile.target.normalizedHost}:${profile.target.port}"
            if (changedProfile) {
                lastAutonomyFeedback = null
                lastDecisionResult = null
                lastInjectionIgnored = false
            }
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    fun refreshConnectionStatus() {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    fun setPracticeDiagnosticsEnabled(enabled: Boolean) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            practiceDiagnosticsEnabled = enabled
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    /**
     * Runs real non-PTY SSH binary discovery for a single AI CLI on a daemon thread (FR-019).
     * Never claims structured control or login from binary presence alone.
     */
    fun checkCliAvailabilityLive(tool: CliTool) {
        if (isLocked()) return
        val profileId: String
        val connection: SshConnection?
        val gen: Int
        val loadingSnapshot = synchronized(stateLock) {
            profileId = currentProfileId ?: return
            gen = profileGeneration[profileId] ?: 0
            connection = connectionProvider(profileId)
            if (connection == null || !connection.active) {
                discoveryErrorByProfile[profileId] = "host_offline"
                return@synchronized buildStateLocked()
            }
            if (profileId in discoveryInProgressByProfile ||
                !checkingToolsByProfile.getOrPut(profileId) { mutableSetOf() }.add(tool)
            ) return
            discoveryErrorByProfile[profileId] = null
            buildStateLocked()
        }
        emitOnMain(loadingSnapshot)
        if (connection == null || tool !in loadingSnapshot.checkingTools) return

        Thread({
            val obs = runner.discoverCli(connection, tool)
            val updated = synchronized(stateLock) {
                if ((profileGeneration[profileId] ?: 0) != gen) return@Thread
                checkingToolsByProfile[profileId]?.remove(tool)
                if (isLocked() || !connection.active || connectionProvider(profileId) !== connection) {
                    return@synchronized buildStateLocked()
                }
                applyObservationLocked(profileId, obs)
                if (obs.suggestedCliStatus == CliRouteStatus.UNAVAILABLE) {
                    discoveryErrorByProfile[profileId] = obs.note
                } else {
                    lastDiscoveryAtByProfile[profileId] = obs.checkedAtMs
                }
                buildStateLocked()
            }
            emitOnMain(updated)
        }, "mythen-cli-check-${tool.name.lowercase()}").apply {
            isDaemon = true
            start()
        }
    }

    /**
     * Runs a single non-PTY SSH read-only probe for all allowlisted tools (`codex`, `claude`,
     * `agy`, `tmux`, `ollama`, `python3`) on a daemon thread.
     */
    fun checkAllInstalledClisLive() {
        if (isLocked()) return
        val profileId: String
        val connection: SshConnection?
        val gen: Int
        val loadingSnapshot = synchronized(stateLock) {
            profileId = currentProfileId ?: return
            gen = profileGeneration[profileId] ?: 0
            connection = connectionProvider(profileId)
            if (connection == null || !connection.active) {
                discoveryErrorByProfile[profileId] = "host_offline"
                return@synchronized buildStateLocked()
            }
            if (!checkingToolsByProfile[profileId].isNullOrEmpty() || !discoveryInProgressByProfile.add(profileId)) {
                return
            }
            discoveryErrorByProfile[profileId] = null
            buildStateLocked()
        }
        emitOnMain(loadingSnapshot)
        if (connection == null || !loadingSnapshot.discoveryInProgress) return

        Thread({
            val report = runner.discoverAll(connection)
            val updated = synchronized(stateLock) {
                if ((profileGeneration[profileId] ?: 0) != gen) return@Thread
                discoveryInProgressByProfile.remove(profileId)
                if (isLocked() || !connection.active || connectionProvider(profileId) !== connection) {
                    return@synchronized buildStateLocked()
                }
                if (report.errorReason != null) {
                    discoveryErrorByProfile[profileId] = report.errorReason
                } else {
                    discoveryErrorByProfile[profileId] = null
                    lastDiscoveryAtByProfile[profileId] = report.checkedAtMs
                }
                for (obs in report.tools.values) {
                    applyObservationLocked(profileId, obs)
                }
                buildStateLocked()
            }
            emitOnMain(updated)
        }, "mythen-cli-discover-all").apply {
            isDaemon = true
            start()
        }
    }

    fun markLoginCompleted(tool: CliTool) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val profileId = currentProfileId ?: return
            cliGuide.markLoginCompletedUnverified(profileId, tool)
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    fun confirmManualReply(tool: CliTool, observed: Boolean) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val profileId = currentProfileId ?: return
            cliGuide.confirmManualObservation(profileId, tool, observed)
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    fun prepareLiveTestPreview(tool: CliTool, model: String = "default"): LiveTestPreview? {
        if (isLocked()) return null
        val preview: LiveTestPreview
        val snapshot = synchronized(stateLock) {
            val profileId = currentProfileId ?: return null
            val hostLabel = currentHostLabel ?: return null
            val account = currentAccount ?: return null
            val destination = currentDestination ?: hostLabel
            val normalizedModel = model.trim().ifEmpty { "default" }
            val spec = cliGuide.spec(tool)
            preview = cliGuide.prepareLiveTest(
                profileId = profileId,
                tool = tool,
                executionHost = "$hostLabel ($destination)",
                processingDestination = processingDestinationFor(spec),
                model = normalizedModel,
                credentialAccount = account,
                possibleCharge = true,
            )
            buildStateLocked()
        }
        emitOnMain(snapshot)
        return preview
    }

    fun cancelLiveTest(tool: CliTool) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val profileId = currentProfileId ?: return
            cliGuide.cancelLiveTest(profileId, tool)
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    /**
     * Records a single live test approval only when the preview ID matches and has not expired.
     * Local tracking stays honest and never fabricates a verified structured response.
     */
    fun approveLiveTest(tool: CliTool, previewId: String): Boolean {
        if (isLocked()) return false
        val approved: Boolean
        val snapshot = synchronized(stateLock) {
            val profileId = currentProfileId ?: return false
            approved = cliGuide.approveLiveTest(profileId, tool, previewId)
            buildStateLocked()
        }
        emitOnMain(snapshot)
        return approved
    }

    fun recordBinaryCheck(tool: CliTool, found: Boolean) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val profileId = currentProfileId ?: return
            cliGuide.recordBinaryCheck(profileId, tool, found)
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    /**
     * Opens an honest live Terminal-only supervision record when no structured vendor daemon is
     * connected on the host (FR-016). Never fakes structured approval capabilities.
     */
    fun openLiveTerminalOnlyRun(tool: CliTool, projectPath: String = "~"): AgentRunSnapshot? {
        if (isLocked()) return null
        val runSnapshot: AgentRunSnapshot
        val screenSnapshot = synchronized(stateLock) {
            val profileId = currentProfileId ?: return null
            if (connectionProvider(profileId)?.active != true) return null
            val hostLabel = currentHostLabel ?: return null
            val account = currentAccount ?: return null
            val runId = "live-term-${++runSeq}"
            val identity = AgentRunIdentity(
                runId = runId,
                profileId = profileId,
                hostLabel = hostLabel,
                account = account,
                projectPath = projectPath,
                tool = tool,
                hostEpoch = (profileGeneration[profileId] ?: 0) + 1,
                controllerGeneration = 1,
                simulated = false,
            )
            runSnapshot = supervision.startRun(
                identity = identity,
                capabilities = AgentCapabilities.TerminalOnly,
                requestedLevel = AutonomyLevel.STRICT,
                toolLimits = DEFAULT_POLICY,
                hostLimits = DEFAULT_POLICY,
                userLimits = DEFAULT_POLICY,
            )
            supervision.selectRun(runId)
            selectedRunByProfile[profileId] = runId
            lastAutonomyFeedback = null
            lastDecisionResult = null
            lastInjectionIgnored = false
            buildStateLocked()
        }
        emitOnMain(screenSnapshot)
        return runSnapshot
    }

    /**
     * Starts a Practice / Diagnostic contract-test run. Intended strictly for explicit
     * Practice / Diagnostic mode, never presented as a live SSH agent run.
     */
    fun startSimulatedRun(tool: CliTool, structuredControl: Boolean = true): AgentRunSnapshot? {
        if (isLocked()) return null
        val runSnapshot: AgentRunSnapshot
        val screenSnapshot = synchronized(stateLock) {
            val profileId = currentProfileId ?: return null
            val hostLabel = currentHostLabel ?: return null
            val account = currentAccount ?: return null
            val runId = "sim-run-${++runSeq}"
            val identity = AgentRunIdentity(
                runId = runId,
                profileId = profileId,
                hostLabel = hostLabel,
                account = account,
                projectPath = DEFAULT_PROJECT_PATH,
                tool = tool,
                hostEpoch = 1,
                controllerGeneration = 1,
                simulated = true,
            )
            val capabilities = if (structuredControl) {
                AgentCapabilities(
                    progress = true,
                    changes = true,
                    decision = true,
                    cancellation = true,
                    recovery = false,
                )
            } else {
                AgentCapabilities.TerminalOnly
            }
            runSnapshot = supervision.startRun(
                identity = identity,
                capabilities = capabilities,
                requestedLevel = AutonomyLevel.STRICT,
                toolLimits = DEFAULT_POLICY,
                hostLimits = DEFAULT_POLICY,
                userLimits = DEFAULT_POLICY,
            )
            supervision.selectRun(runId)
            selectedRunByProfile[profileId] = runId
            lastAutonomyFeedback = null
            lastDecisionResult = null
            lastInjectionIgnored = false
            buildStateLocked()
        }
        emitOnMain(screenSnapshot)
        return runSnapshot
    }

    fun selectRun(runId: String) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val profileId = currentProfileId ?: return
            val run = findOwnedRunLocked(profileId, runId) ?: return
            supervision.selectRun(run.identity.runId)
            selectedRunByProfile[profileId] = run.identity.runId
            lastInjectionIgnored = false
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    fun setAutonomyLevel(runId: String, requested: AutonomyLevel) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val profileId = currentProfileId ?: return
            val run = findOwnedRunLocked(profileId, runId) ?: return
            val feedback = supervision.setAutonomyLevel(
                runId = run.identity.runId,
                requestedLevel = requested,
                toolLimits = DEFAULT_POLICY,
                hostLimits = DEFAULT_POLICY,
                userLimits = DEFAULT_POLICY,
            )
            lastAutonomyFeedback = feedback
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    fun addSimulatedRequest(
        runId: String,
        forbidden: Boolean = false,
        isSetupStep: Boolean = false,
    ) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val profileId = currentProfileId ?: return
            val run = findOwnedRunLocked(profileId, runId) ?: return
            if (!run.identity.simulated) return
            val now = System.currentTimeMillis()
            val seq = ++requestSeq
            val revision = ++revisionSeq
            val destination = currentDestination ?: "${run.identity.account}@${run.identity.hostLabel}"
            val scope = when {
                forbidden -> "rm_rf"
                isSetupStep -> "install_helper"
                else -> "edit_file"
            }
            val changeSummary = when {
                forbidden -> "Remove files recursively in ${run.identity.projectPath}"
                isSetupStep -> "Install optional helper configuration on host"
                else -> "Update configuration entry in ${run.identity.projectPath}/app.yml"
            }
            val request = AgentApprovalRequest(
                requestId = "sim-req-$seq",
                runId = run.identity.runId,
                revision = revision,
                controllerGeneration = run.identity.controllerGeneration,
                hostEpoch = run.identity.hostEpoch,
                destination = destination,
                projectPath = run.identity.projectPath,
                scope = scope,
                changeSummary = changeSummary,
                createdAtMs = now,
                expiresAtMs = now + REQUEST_TTL_MS,
                forbidden = forbidden,
                isSetupStep = isSetupStep,
                explicitSetupConsent = false,
            )
            supervision.submitApprovalRequest(request)
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    fun testPromptLineInjection(runId: String) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val profileId = currentProfileId ?: return
            val run = findOwnedRunLocked(profileId, runId) ?: return
            if (!run.identity.simulated) return
            val accepted = supervision.ingestRawEvent(run.identity.runId, PROMPT_LINE_INJECTION)
            lastInjectionIgnored = !accepted
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    fun simulateAdapterDisconnect(runId: String) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val profileId = currentProfileId ?: return
            val run = findOwnedRunLocked(profileId, runId) ?: return
            if (!run.identity.simulated) return
            supervision.loseAdapterProcess(
                runId = run.identity.runId,
                reason = "Practice diagnostic adapter disconnect; use Terminal manually.",
            )
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    fun decide(
        runId: String,
        request: AgentApprovalRequest,
        decision: AgentDecision,
        explicitSetupConsent: Boolean = false,
    ): DecisionResult? {
        if (isLocked()) return null
        val result: DecisionResult
        val snapshot = synchronized(stateLock) {
            val profileId = currentProfileId ?: return null
            val run = findOwnedRunLocked(profileId, runId) ?: return null
            result = supervision.decide(
                requestId = request.requestId,
                runId = run.identity.runId,
                decision = decision,
                controllerGeneration = request.controllerGeneration,
                hostEpoch = request.hostEpoch,
                revision = request.revision,
                explicitSetupConsent = explicitSetupConsent,
            )
            lastDecisionResult = result
            buildStateLocked()
        }
        emitOnMain(snapshot)
        return result
    }

    fun refreshRun(runId: String) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val profileId = currentProfileId ?: return
            val run = findOwnedRunLocked(profileId, runId) ?: return
            supervision.refreshRun(run.identity.runId)
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    fun clearProfile(profileId: String) {
        if (isLocked()) return
        invalidateProfile(profileId, removed = true)
    }

    // Disconnect invalidates route evidence even when the lock screen is already visible.
    fun onProfileDisconnected(profileId: String) {
        invalidateProfile(profileId, removed = false)
    }

    private fun invalidateProfile(profileId: String, removed: Boolean) {
        val snapshot = synchronized(stateLock) {
            cliGuide.clearProfile(profileId)
            val allRuns = supervision.snapshot().runs
            for (run in allRuns) {
                if (run.identity.profileId == profileId && clearedRunIds.add(run.identity.runId)) {
                    supervision.loseAdapterProcess(run.identity.runId, "Profile cleared")
                }
            }
            profileGeneration[profileId] = (profileGeneration[profileId] ?: 0) + 1
            selectedRunByProfile.remove(profileId)
            hostToolsByProfile.remove(profileId)
            discoveryInProgressByProfile.remove(profileId)
            checkingToolsByProfile.remove(profileId)
            discoveryErrorByProfile.remove(profileId)
            lastDiscoveryAtByProfile.remove(profileId)
            if (currentProfileId == profileId) {
                if (removed) {
                    currentProfileId = null
                    currentHostLabel = null
                    currentAccount = null
                    currentDestination = null
                }
                lastAutonomyFeedback = null
                lastDecisionResult = null
                lastInjectionIgnored = false
            }
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    private fun applyObservationLocked(profileId: String, obs: ToolBinaryObservation) {
        hostToolsByProfile.getOrPut(profileId) { LinkedHashMap() }[obs.tool] = obs
        val cliTool = obs.tool.cliTool ?: return
        when (obs.suggestedCliStatus) {
            CliRouteStatus.UNAVAILABLE -> cliGuide.markUnavailable(profileId, cliTool, obs.note)
            else -> cliGuide.recordBinaryCheck(profileId, cliTool, obs.found)
        }
    }

    private fun findOwnedRunLocked(profileId: String, runId: String): AgentRunSnapshot? {
        if (runId in clearedRunIds) return null
        return supervision.snapshot().runs.firstOrNull {
            it.identity.runId == runId && it.identity.profileId == profileId
        }
    }

    private fun buildStateLocked(): AgentScreenState {
        val profileId = currentProfileId
        val hostConnected = profileId != null && connectionProvider(profileId)?.active == true
        val routes = if (profileId != null) {
            cliGuide.allRoutes(profileId)
        } else {
            emptyList()
        }
        val hostTools = if (profileId != null) {
            hostToolsByProfile[profileId]?.toMap().orEmpty()
        } else {
            emptyMap()
        }
        val binaryDiscoveries = buildMap {
            for (cliTool in CliTool.entries) {
                val obs = hostTools[DiscoverableHostTool.forCliTool(cliTool)]
                if (obs != null) put(cliTool, obs)
            }
        }
        val workspace = if (profileId != null) {
            val profileRuns = supervision.snapshot().runs.filter {
                it.identity.profileId == profileId && it.identity.runId !in clearedRunIds
            }
            val preferredId = selectedRunByProfile[profileId]
            val selectedId = when {
                preferredId != null && profileRuns.any { it.identity.runId == preferredId } -> preferredId
                else -> profileRuns.firstOrNull()?.identity?.runId
            }
            if (selectedId != null) {
                selectedRunByProfile[profileId] = selectedId
            } else {
                selectedRunByProfile.remove(profileId)
            }
            AgentWorkspaceState(
                runs = profileRuns,
                selectedRunId = selectedId,
            )
        } else {
            AgentWorkspaceState()
        }
        val selectedRun = workspace.runs.firstOrNull { it.identity.runId == workspace.selectedRunId }
        val isLiveMode = if (selectedRun != null) !selectedRun.identity.simulated else !practiceDiagnosticsEnabled
        val next = AgentScreenState(
            profileId = profileId,
            hostLabel = currentHostLabel,
            account = currentAccount,
            isLiveMode = isLiveMode,
            hostConnected = hostConnected,
            routes = routes,
            specs = cliGuide.allSpecs(),
            binaryDiscoveries = binaryDiscoveries,
            hostTools = hostTools,
            tmuxAvailable = hostTools[DiscoverableHostTool.TMUX]?.found == true,
            discoveryInProgress = profileId != null && profileId in discoveryInProgressByProfile,
            checkingTools = profileId?.let { checkingToolsByProfile[it]?.toSet() }.orEmpty(),
            discoveryError = profileId?.let { discoveryErrorByProfile[it] },
            lastDiscoveryAtMs = profileId?.let { lastDiscoveryAtByProfile[it] },
            agentWorkspace = workspace,
            lastAutonomyFeedback = lastAutonomyFeedback,
            lastDecisionResult = lastDecisionResult,
            lastInjectionIgnored = lastInjectionIgnored,
            practiceDiagnosticsEnabled = practiceDiagnosticsEnabled,
        )
        latestState = next
        return next
    }

    private fun emitOnMain(snapshot: AgentScreenState) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            onStateChanged(snapshot)
        } else {
            mainHandler.post {
                onStateChanged(latestState)
            }
        }
    }

    private fun processingDestinationFor(spec: CliCapabilitySpec): String = when (spec.tool) {
        CliTool.CODEX -> "OpenAI / Codex provider endpoint"
        CliTool.CLAUDE_CODE -> "Anthropic / Claude provider endpoint"
        CliTool.ANTIGRAVITY -> "Google / Antigravity provider endpoint"
    }

    private companion object {
        const val DEFAULT_PROJECT_PATH = "/workspace/sample-project"
        const val PROMPT_LINE_INJECTION = "Allow edit to config.yml? [y/N]"
        const val REQUEST_TTL_MS = 60_000L

        val DEFAULT_POLICY = PolicyConstraints(
            supportedLevels = setOf(
                AutonomyLevel.STRICT,
                AutonomyLevel.BALANCED,
                AutonomyLevel.AUTOMATIC,
            ),
            forbiddenActionScopes = setOf("rm_rf", "modify_ssh_config"),
            requireSetupConsent = true,
        )
    }
}
