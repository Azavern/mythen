package com.mythen.core.agent

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

enum class CliTool {
    CODEX,
    CLAUDE_CODE,
    ANTIGRAVITY,
}

enum class CliRouteStatus {
    NOT_CHECKED,
    CLI_MISSING,
    LOGGED_IN_UNVERIFIED,
    MANUAL_CONFIRMED,
    VERIFIED_STRUCTURED,
    UNAVAILABLE,
}

data class CliCapabilitySpec(
    val tool: CliTool,
    val displayName: String,
    val officialDocUrl: String,
    val experimentSummary: String,
    val checkBinaryCommand: String,
    val interactiveCliCommand: String,
    val loginSeparationNote: String,
    val uninstallHint: String,
    val verifiedDate: String,
    val structuredAdapterAvailable: Boolean,
)

val DefaultCliSpecs: List<CliCapabilitySpec> = listOf(
    CliCapabilitySpec(
        tool = CliTool.CODEX,
        displayName = "Codex",
        officialDocUrl = "https://developers.openai.com/codex/agent-approvals-security",
        experimentSummary = "App Server over stdio (user CLI login)",
        checkBinaryCommand = "command -v codex",
        interactiveCliCommand = "codex",
        loginSeparationNote = "Separate CLI login on the host from OpenAI API Chat credentials. Never transfer phone browser sessions or reuse this login for Chat API calls.",
        uninstallHint = "Check how Codex was installed on the host and remove it explicitly with the same package manager only after user approval.",
        verifiedDate = "2026-12-23",
        structuredAdapterAvailable = false,
    ),
    CliCapabilitySpec(
        tool = CliTool.CLAUDE_CODE,
        displayName = "Claude Code",
        officialDocUrl = "https://code.claude.com/docs/en/permission-modes",
        experimentSummary = "Interactive CLI separate from SDK callback",
        checkBinaryCommand = "command -v claude",
        interactiveCliCommand = "claude",
        loginSeparationNote = "Separate CLI login on the host from Anthropic API Chat credentials. Never capture CLI tokens or reuse this login for Chat API calls.",
        uninstallHint = "Check how Claude Code was installed on the host and remove it explicitly with its installer or package manager only after user approval.",
        verifiedDate = "2026-12-23",
        structuredAdapterAvailable = false,
    ),
    CliCapabilitySpec(
        tool = CliTool.ANTIGRAVITY,
        displayName = "Antigravity",
        officialDocUrl = "https://antigravity.google/docs/ide/extensions/acp/",
        experimentSummary = "Interactive CLI separate from ACP session",
        checkBinaryCommand = "command -v agy",
        interactiveCliCommand = "agy",
        loginSeparationNote = "Separate Antigravity login on the host from Gemini API Chat credentials. Keep account login distinct from API keys.",
        uninstallHint = "Check how Antigravity CLI was installed on the host and remove it explicitly with its installer or package manager only after user approval.",
        verifiedDate = "2026-12-23",
        structuredAdapterAvailable = false,
    ),
)

data class LiveTestPreview(
    val previewId: String,
    val tool: CliTool,
    val executionHost: String,
    val processingDestination: String,
    val model: String,
    val credentialAccount: String,
    val possibleCharge: Boolean,
    val promptSummary: String,
    val createdAtMs: Long,
    val expiresAtMs: Long,
)

data class CliRouteState(
    val tool: CliTool,
    val profileId: String,
    val status: CliRouteStatus,
    val cliBinaryDetected: Boolean?,
    val pendingTest: LiveTestPreview?,
    val lastTestRequestCount: Int,
    val manualObservationConfirmed: Boolean,
    val lastCheckedAtMs: Long?,
    val note: String?,
)

/**
 * Tracks per-profile CLI setup, manual observation, and live test transparency (FR-019, FR-026, SEC-003, SEC-010).
 * Sign-in alone never marks a tool ready, and a manual observation never promotes to structured verification.
 */
class CliGuideManager(
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val specsByTool: Map<CliTool, CliCapabilitySpec> = DefaultCliSpecs.associateBy { it.tool }
    private val routes = mutableMapOf<Pair<String, CliTool>, CliRouteState>()
    private var previewSeq: Long = 0L

    fun spec(tool: CliTool): CliCapabilitySpec =
        specsByTool.getValue(tool)

    fun allSpecs(): List<CliCapabilitySpec> =
        DefaultCliSpecs

    @Synchronized
    fun routeState(profileId: String, tool: CliTool): CliRouteState =
        routes[profileId to tool] ?: defaultRoute(profileId, tool)

    @Synchronized
    fun allRoutes(profileId: String): List<CliRouteState> =
        CliTool.entries.map { tool -> routeState(profileId, tool) }

    @Synchronized
    fun recordBinaryCheck(profileId: String, tool: CliTool, found: Boolean): CliRouteState {
        val current = routeState(profileId, tool)
        val now = clock()
        val updated = if (!found) {
            current.copy(
                status = CliRouteStatus.CLI_MISSING,
                cliBinaryDetected = false,
                pendingTest = null,
                manualObservationConfirmed = false,
                lastCheckedAtMs = now,
                note = "CLI binary not found on host",
            )
        } else {
            val nextStatus = when (current.status) {
                CliRouteStatus.CLI_MISSING,
                CliRouteStatus.UNAVAILABLE,
                CliRouteStatus.NOT_CHECKED,
                -> CliRouteStatus.NOT_CHECKED
                CliRouteStatus.LOGGED_IN_UNVERIFIED -> CliRouteStatus.LOGGED_IN_UNVERIFIED
                CliRouteStatus.MANUAL_CONFIRMED -> CliRouteStatus.MANUAL_CONFIRMED
                CliRouteStatus.VERIFIED_STRUCTURED -> CliRouteStatus.VERIFIED_STRUCTURED
            }
            current.copy(
                status = nextStatus,
                cliBinaryDetected = true,
                lastCheckedAtMs = now,
                note = "CLI binary detected; login and reply remain separate checks",
            )
        }
        routes[profileId to tool] = updated
        return updated
    }

    @Synchronized
    fun markLoginCompletedUnverified(profileId: String, tool: CliTool): CliRouteState {
        val current = routeState(profileId, tool)
        val updated = current.copy(
            status = CliRouteStatus.LOGGED_IN_UNVERIFIED,
            manualObservationConfirmed = false,
            lastCheckedAtMs = clock(),
            note = "Signed in, reply not yet verified",
        )
        routes[profileId to tool] = updated
        return updated
    }

    @Synchronized
    fun confirmManualObservation(profileId: String, tool: CliTool, observedReply: Boolean): CliRouteState {
        val current = routeState(profileId, tool)
        val now = clock()
        val updated = if (observedReply) {
            current.copy(
                status = CliRouteStatus.MANUAL_CONFIRMED,
                manualObservationConfirmed = true,
                lastCheckedAtMs = now,
                note = "Manual reply observed; structured agent control unverified",
            )
        } else {
            val nextStatus = if (current.status == CliRouteStatus.MANUAL_CONFIRMED) {
                CliRouteStatus.LOGGED_IN_UNVERIFIED
            } else {
                current.status
            }
            current.copy(
                status = nextStatus,
                manualObservationConfirmed = false,
                lastCheckedAtMs = now,
                note = "Manual reply was not observed",
            )
        }
        routes[profileId to tool] = updated
        return updated
    }

    @Synchronized
    fun recordStructuredVerified(profileId: String, tool: CliTool, matchingReply: Boolean): CliRouteState {
        val current = routeState(profileId, tool)
        val now = clock()
        val updated = if (matchingReply) {
            current.copy(
                status = CliRouteStatus.VERIFIED_STRUCTURED,
                lastCheckedAtMs = now,
                note = "Structured reply verified",
            )
        } else {
            val nextStatus = if (current.status == CliRouteStatus.VERIFIED_STRUCTURED) {
                CliRouteStatus.LOGGED_IN_UNVERIFIED
            } else {
                current.status
            }
            current.copy(
                status = nextStatus,
                lastCheckedAtMs = now,
                note = "Structured reply did not match expectation",
            )
        }
        routes[profileId to tool] = updated
        return updated
    }

    @Synchronized
    fun markUnavailable(profileId: String, tool: CliTool, reason: String): CliRouteState {
        val current = routeState(profileId, tool)
        val updated = current.copy(
            status = CliRouteStatus.UNAVAILABLE,
            pendingTest = null,
            lastCheckedAtMs = clock(),
            note = reason,
        )
        routes[profileId to tool] = updated
        return updated
    }

    @Synchronized
    fun prepareLiveTest(
        profileId: String,
        tool: CliTool,
        executionHost: String,
        processingDestination: String,
        model: String,
        credentialAccount: String,
        possibleCharge: Boolean,
        ttlMs: Long = 60_000L,
    ): LiveTestPreview {
        val now = clock()
        val safeTtl = ttlMs.coerceAtLeast(1L)
        val preview = LiveTestPreview(
            previewId = "cli-test-${++previewSeq}",
            tool = tool,
            executionHost = executionHost,
            processingDestination = processingDestination,
            model = model,
            credentialAccount = credentialAccount,
            possibleCharge = possibleCharge,
            promptSummary = "Send one harmless reply check with no files or conversation history attached",
            createdAtMs = now,
            expiresAtMs = now + safeTtl,
        )
        val current = routeState(profileId, tool)
        routes[profileId to tool] = current.copy(pendingTest = preview)
        return preview
    }

    @Synchronized
    fun cancelLiveTest(profileId: String, tool: CliTool): CliRouteState {
        val current = routeState(profileId, tool)
        val updated = current.copy(
            pendingTest = null,
            note = "Live test cancelled; zero requests sent",
        )
        routes[profileId to tool] = updated
        return updated
    }

    @Synchronized
    fun approveLiveTest(profileId: String, tool: CliTool, previewId: String): Boolean {
        val current = routeState(profileId, tool)
        val pending = current.pendingTest ?: return false
        if (pending.previewId != previewId) {
            return false
        }
        val now = clock()
        if (now >= pending.expiresAtMs) {
            routes[profileId to tool] = current.copy(
                pendingTest = null,
                lastCheckedAtMs = now,
                note = "Live test preview expired; zero requests sent",
            )
            return false
        }
        routes[profileId to tool] = current.copy(
            pendingTest = null,
            lastTestRequestCount = current.lastTestRequestCount + 1,
            lastCheckedAtMs = now,
            note = "Single live test approved",
        )
        return true
    }

    @Synchronized
    fun clearProfile(profileId: String) {
        routes.keys.removeAll { it.first == profileId }
    }

    private fun defaultRoute(profileId: String, tool: CliTool): CliRouteState = CliRouteState(
        tool = tool,
        profileId = profileId,
        status = CliRouteStatus.NOT_CHECKED,
        cliBinaryDetected = null,
        pendingTest = null,
        lastTestRequestCount = 0,
        manualObservationConfirmed = false,
        lastCheckedAtMs = null,
        note = null,
    )
}

enum class AutonomyLevel {
    STRICT,
    BALANCED,
    AUTOMATIC,
}

data class PolicyConstraints(
    val supportedLevels: Set<AutonomyLevel>,
    val forbiddenActionScopes: Set<String> = emptySet(),
    val requireSetupConsent: Boolean = true,
)

data class EffectiveAutonomy(
    val requested: AutonomyLevel,
    val effective: AutonomyLevel?,
    val allowed: Boolean,
    val reason: String?,
)

/**
 * Resolves effective autonomy by intersecting tool, host, and user supported levels (FR-017, SEC-009).
 * Never silently widens permissions beyond the intersection.
 */
fun resolveAutonomy(
    requested: AutonomyLevel,
    toolLimits: PolicyConstraints,
    hostLimits: PolicyConstraints,
    userLimits: PolicyConstraints,
): EffectiveAutonomy {
    val intersection = toolLimits.supportedLevels intersect hostLimits.supportedLevels intersect userLimits.supportedLevels
    if (intersection.isEmpty()) {
        return EffectiveAutonomy(
            requested = requested,
            effective = null,
            allowed = false,
            reason = "No autonomy level is supported across tool, host, and user limits",
        )
    }
    if (requested in intersection) {
        return EffectiveAutonomy(
            requested = requested,
            effective = requested,
            allowed = true,
            reason = null,
        )
    }
    val strictest = intersection.minBy { it.ordinal }
    return EffectiveAutonomy(
        requested = requested,
        effective = strictest,
        allowed = false,
        reason = "Requested level ${requested.name} is outside verified limits; strictest available is ${strictest.name}",
    )
}

data class AgentCapabilities(
    val progress: Boolean,
    val changes: Boolean,
    val decision: Boolean,
    val cancellation: Boolean,
    val recovery: Boolean,
) {
    val hasStructuredControl: Boolean
        get() = decision

    companion object {
        val TerminalOnly = AgentCapabilities(
            progress = false,
            changes = false,
            decision = false,
            cancellation = false,
            recovery = false,
        )
    }
}

data class AgentRunIdentity(
    val runId: String,
    val profileId: String,
    val hostLabel: String,
    val account: String,
    val projectPath: String,
    val tool: CliTool,
    val hostEpoch: Int = 1,
    val controllerGeneration: Int = 1,
    val simulated: Boolean = false,
)

enum class AgentDecision {
    ALLOW,
    DENY,
}

enum class DecisionStatus {
    ACKNOWLEDGED,
    COMPLETED,
    DENIED,
    EXPIRED,
    REJECTED_STALE,
    BLOCKED_POLICY,
    CONFLICTING_REUSE,
    NOT_FOUND,
}

data class AgentApprovalRequest(
    val requestId: String,
    val runId: String,
    val revision: Int,
    val controllerGeneration: Int,
    val hostEpoch: Int,
    val destination: String,
    val projectPath: String,
    val scope: String,
    val changeSummary: String,
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val forbidden: Boolean = false,
    val isSetupStep: Boolean = false,
    val explicitSetupConsent: Boolean = false,
)

sealed interface AgentEvent {
    data class Progress(
        val runId: String,
        val message: String,
        val atMs: Long,
    ) : AgentEvent

    data class FileChange(
        val runId: String,
        val path: String,
        val summary: String,
        val atMs: Long,
    ) : AgentEvent

    data class ApprovalNeeded(
        val request: AgentApprovalRequest,
    ) : AgentEvent

    data class DecisionAck(
        val requestId: String,
        val runId: String,
        val status: DecisionStatus,
        val atMs: Long,
    ) : AgentEvent

    data class Completed(
        val runId: String,
        val summary: String,
        val atMs: Long,
    ) : AgentEvent

    data class FallbackRequired(
        val runId: String,
        val reason: String,
        val atMs: Long,
    ) : AgentEvent
}

data class DecisionResult(
    val requestId: String,
    val status: DecisionStatus,
    val effectCount: Int,
    val reason: String,
)

private val strictAgentJson = Json {
    ignoreUnknownKeys = true
    isLenient = false
}

/**
 * Strictly parses a structured JSON agent event line (FR-016, SEC-007, SEC-008).
 * Prompt-like terminal text, malformed JSON, mismatched runId, missing fields, or unknown types return null.
 */
fun parseStructuredAgentEvent(
    rawLine: String,
    expectedRunId: String,
    atMs: Long,
): AgentEvent? {
    val trimmed = rawLine.trim()
    if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) {
        return null
    }
    val element: JsonElement = try {
        strictAgentJson.parseToJsonElement(trimmed)
    } catch (_: Exception) {
        return null
    }
    val obj = element as? JsonObject ?: return null
    val type = obj.requiredString("type") ?: return null
    val runId = obj.requiredString("runId") ?: return null
    if (runId != expectedRunId) {
        return null
    }

    return when (type) {
        "progress" -> {
            val message = obj.requiredString("message") ?: return null
            AgentEvent.Progress(runId = runId, message = message, atMs = atMs)
        }
        "file_change" -> {
            val path = obj.requiredString("path") ?: return null
            val summary = obj.requiredString("summary") ?: return null
            AgentEvent.FileChange(runId = runId, path = path, summary = summary, atMs = atMs)
        }
        "approval_request" -> {
            val requestId = obj.requiredString("requestId") ?: return null
            val revision = obj.requiredInt("revision") ?: return null
            val controllerGeneration = obj.requiredInt("controllerGeneration") ?: return null
            val hostEpoch = obj.requiredInt("hostEpoch") ?: return null
            val destination = obj.requiredString("destination") ?: return null
            val projectPath = obj.requiredString("projectPath") ?: return null
            val scope = obj.requiredString("scope") ?: return null
            val changeSummary = obj.requiredString("changeSummary") ?: return null
            val expiresAtMs = obj.requiredLong("expiresAtMs") ?: return null
            val createdAtMs = obj.optionalLong("createdAtMs", atMs) ?: return null
            val forbidden = obj.optionalBoolean("forbidden", false) ?: return null
            val isSetupStep = obj.optionalBoolean("isSetupStep", false) ?: return null
            val explicitSetupConsent = obj.optionalBoolean("explicitSetupConsent", false) ?: return null
            AgentEvent.ApprovalNeeded(
                AgentApprovalRequest(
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
                ),
            )
        }
        "completed" -> {
            val summary = obj.requiredString("summary") ?: return null
            AgentEvent.Completed(runId = runId, summary = summary, atMs = atMs)
        }
        else -> null
    }
}

private fun JsonObject.requiredString(key: String): String? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    if (!primitive.isString) return null
    val value = primitive.content
    return value.takeIf { it.isNotBlank() }
}

private fun JsonObject.requiredInt(key: String): Int? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    if (primitive.isString) return null
    return primitive.intOrNull
}

private fun JsonObject.requiredLong(key: String): Long? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    if (primitive.isString) return null
    return primitive.longOrNull
}

private fun JsonObject.optionalLong(key: String, defaultValue: Long): Long? {
    val element = this[key] ?: return defaultValue
    val primitive = element as? JsonPrimitive ?: return null
    if (primitive.isString) return null
    return primitive.longOrNull
}

private fun JsonObject.optionalBoolean(key: String, defaultValue: Boolean): Boolean? {
    val element = this[key] ?: return defaultValue
    val primitive = element as? JsonPrimitive ?: return null
    if (primitive.isString) return null
    return primitive.booleanOrNull
}

data class AgentRunSnapshot(
    val identity: AgentRunIdentity,
    val capabilities: AgentCapabilities,
    val effectiveAutonomy: AutonomyLevel,
    val policy: PolicyConstraints,
    val events: List<AgentEvent>,
    val pendingRequests: List<AgentApprovalRequest>,
    val decisionLog: List<DecisionResult>,
    val effectsApplied: Int,
    val active: Boolean,
    val fallbackReason: String?,
)

data class AgentWorkspaceState(
    val runs: List<AgentRunSnapshot> = emptyList(),
    val selectedRunId: String? = null,
)

/**
 * Thread-safe supervision controller for structured agent runs (FR-016, FR-017, SEC-007, SEC-008, SEC-009).
 * Binds every decision to runId, controllerGeneration, hostEpoch, revision, expiry, and enforceable policy.
 */
class AgentSupervisionController(
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private class RunRecord(
        val identity: AgentRunIdentity,
        val capabilities: AgentCapabilities,
        var effectiveAutonomy: AutonomyLevel,
        var policy: PolicyConstraints,
        val events: MutableList<AgentEvent> = mutableListOf(),
        val pendingRequests: LinkedHashMap<String, AgentApprovalRequest> = linkedMapOf(),
        val decidedRequests: MutableMap<String, DecisionStatus> = mutableMapOf(),
        val decisionLog: MutableList<DecisionResult> = mutableListOf(),
        var effectsApplied: Int = 0,
        var active: Boolean = true,
        var fallbackReason: String? = null,
    ) {
        fun toSnapshot(): AgentRunSnapshot = AgentRunSnapshot(
            identity = identity,
            capabilities = capabilities,
            effectiveAutonomy = effectiveAutonomy,
            policy = policy,
            events = events.toList(),
            pendingRequests = pendingRequests.values.toList(),
            decisionLog = decisionLog.toList(),
            effectsApplied = effectsApplied,
            active = active,
            fallbackReason = fallbackReason,
        )
    }

    private val runs = linkedMapOf<String, RunRecord>()
    private val seenRequests = mutableMapOf<String, AgentApprovalRequest>()
    private var selectedRunId: String? = null

    @Synchronized
    fun startRun(
        identity: AgentRunIdentity,
        capabilities: AgentCapabilities,
        requestedLevel: AutonomyLevel,
        toolLimits: PolicyConstraints,
        hostLimits: PolicyConstraints,
        userLimits: PolicyConstraints,
    ): AgentRunSnapshot {
        val combinedPolicy = combinePolicy(toolLimits, hostLimits, userLimits)
        val resolved = resolveAutonomy(requestedLevel, toolLimits, hostLimits, userLimits)
        val effective = resolved.effective ?: AutonomyLevel.STRICT
        val active = resolved.effective != null
        val fallbackReason = when {
            resolved.effective == null -> resolved.reason
            !capabilities.hasStructuredControl -> "Structured decision interface unavailable; use Terminal manually."
            else -> null
        }

        val record = RunRecord(
            identity = identity,
            capabilities = capabilities,
            effectiveAutonomy = effective,
            policy = combinedPolicy,
            active = active,
            fallbackReason = fallbackReason,
        )
        if (fallbackReason != null) {
            record.events.add(AgentEvent.FallbackRequired(identity.runId, fallbackReason, clock()))
        }
        runs[identity.runId] = record
        if (selectedRunId == null) {
            selectedRunId = identity.runId
        }
        return record.toSnapshot()
    }

    @Synchronized
    fun setAutonomyLevel(
        runId: String,
        requestedLevel: AutonomyLevel,
        toolLimits: PolicyConstraints,
        hostLimits: PolicyConstraints,
        userLimits: PolicyConstraints,
    ): EffectiveAutonomy {
        val record = runs[runId] ?: return EffectiveAutonomy(
            requested = requestedLevel,
            effective = null,
            allowed = false,
            reason = "Run not found",
        )
        val combinedPolicy = combinePolicy(toolLimits, hostLimits, userLimits)
        val resolved = resolveAutonomy(requestedLevel, toolLimits, hostLimits, userLimits)
        record.policy = combinedPolicy
        if (resolved.effective != null) {
            record.effectiveAutonomy = resolved.effective
        }
        // Changing autonomy never answers pending requests and never affects sibling runs.
        return resolved
    }

    @Synchronized
    fun ingestRawEvent(runId: String, rawLine: String): Boolean {
        val record = runs[runId] ?: return false
        val event = parseStructuredAgentEvent(rawLine, expectedRunId = runId, atMs = clock()) ?: return false
        return when (event) {
            is AgentEvent.ApprovalNeeded -> submitApprovalRequest(event.request)
            else -> {
                if (!record.active) return false
                record.events.add(event)
                true
            }
        }
    }

    @Synchronized
    fun submitApprovalRequest(request: AgentApprovalRequest): Boolean {
        val record = runs[request.runId] ?: return false
        if (!record.active || !record.capabilities.hasStructuredControl) {
            return false
        }
        val existing = seenRequests[request.requestId]
        if (existing != null) {
            if (existing != request) {
                record.decisionLog.add(
                    DecisionResult(
                        requestId = request.requestId,
                        status = DecisionStatus.CONFLICTING_REUSE,
                        effectCount = 0,
                        reason = "Conflicting reuse of existing requestId",
                    ),
                )
            }
            return false
        }
        if (request.controllerGeneration != record.identity.controllerGeneration ||
            request.hostEpoch != record.identity.hostEpoch
        ) {
            record.decisionLog.add(
                DecisionResult(
                    requestId = request.requestId,
                    status = DecisionStatus.REJECTED_STALE,
                    effectCount = 0,
                    reason = "Approval request does not match active controller generation or host epoch",
                ),
            )
            return false
        }
        seenRequests[request.requestId] = request
        record.pendingRequests[request.requestId] = request
        record.events.add(AgentEvent.ApprovalNeeded(request))
        return true
    }

    @Synchronized
    fun decide(
        requestId: String,
        runId: String,
        decision: AgentDecision,
        controllerGeneration: Int,
        hostEpoch: Int,
        revision: Int,
        explicitSetupConsent: Boolean = false,
    ): DecisionResult {
        val record = runs[runId] ?: return DecisionResult(
            requestId = requestId,
            status = DecisionStatus.NOT_FOUND,
            effectCount = 0,
            reason = "Run not found",
        )
        val now = clock()

        if (record.decidedRequests.containsKey(requestId)) {
            val replayResult = DecisionResult(
                requestId = requestId,
                status = DecisionStatus.REJECTED_STALE,
                effectCount = 0,
                reason = "Duplicate decision replay rejected",
            )
            record.decisionLog.add(replayResult)
            return replayResult
        }

        if (!record.active) {
            val status = if (record.pendingRequests.containsKey(requestId) || seenRequests[requestId]?.runId == runId) {
                DecisionStatus.REJECTED_STALE
            } else {
                DecisionStatus.NOT_FOUND
            }
            val result = DecisionResult(
                requestId = requestId,
                status = status,
                effectCount = 0,
                reason = "Agent run is inactive; saved conversation cannot answer prior requests",
            )
            record.decisionLog.add(result)
            return result
        }

        val request = record.pendingRequests[requestId] ?: return DecisionResult(
            requestId = requestId,
            status = DecisionStatus.NOT_FOUND,
            effectCount = 0,
            reason = "Pending approval request not found",
        )

        if (controllerGeneration != request.controllerGeneration ||
            controllerGeneration != record.identity.controllerGeneration ||
            hostEpoch != request.hostEpoch ||
            hostEpoch != record.identity.hostEpoch ||
            revision != request.revision
        ) {
            val staleResult = DecisionResult(
                requestId = requestId,
                status = DecisionStatus.REJECTED_STALE,
                effectCount = 0,
                reason = "Stale controller generation, host epoch, or revision",
            )
            record.decisionLog.add(staleResult)
            return staleResult
        }

        if (now >= request.expiresAtMs) {
            record.pendingRequests.remove(requestId)
            record.decidedRequests[requestId] = DecisionStatus.EXPIRED
            val expiredResult = DecisionResult(
                requestId = requestId,
                status = DecisionStatus.EXPIRED,
                effectCount = 0,
                reason = "Approval request expired",
            )
            record.events.add(AgentEvent.DecisionAck(requestId, runId, DecisionStatus.EXPIRED, now))
            record.decisionLog.add(expiredResult)
            return expiredResult
        }

        if (decision == AgentDecision.DENY) {
            record.pendingRequests.remove(requestId)
            record.decidedRequests[requestId] = DecisionStatus.DENIED
            val deniedResult = DecisionResult(
                requestId = requestId,
                status = DecisionStatus.DENIED,
                effectCount = 0,
                reason = "Action denied",
            )
            record.events.add(AgentEvent.DecisionAck(requestId, runId, DecisionStatus.DENIED, now))
            record.decisionLog.add(deniedResult)
            return deniedResult
        }

        if (request.forbidden || request.scope in record.policy.forbiddenActionScopes) {
            val blockedResult = DecisionResult(
                requestId = requestId,
                status = DecisionStatus.BLOCKED_POLICY,
                effectCount = 0,
                reason = "Action scope is forbidden by policy",
            )
            record.events.add(AgentEvent.DecisionAck(requestId, runId, DecisionStatus.BLOCKED_POLICY, now))
            record.decisionLog.add(blockedResult)
            return blockedResult
        }

        if (request.isSetupStep && record.policy.requireSetupConsent && !explicitSetupConsent) {
            val blockedResult = DecisionResult(
                requestId = requestId,
                status = DecisionStatus.BLOCKED_POLICY,
                effectCount = 0,
                reason = "Setup step requires explicit consent",
            )
            record.events.add(AgentEvent.DecisionAck(requestId, runId, DecisionStatus.BLOCKED_POLICY, now))
            record.decisionLog.add(blockedResult)
            return blockedResult
        }

        record.pendingRequests.remove(requestId)
        record.decidedRequests[requestId] = DecisionStatus.ACKNOWLEDGED
        record.effectsApplied += 1
        val ackResult = DecisionResult(
            requestId = requestId,
            status = DecisionStatus.ACKNOWLEDGED,
            effectCount = 1,
            reason = "Decision acknowledged; awaiting completion",
        )
        record.events.add(AgentEvent.DecisionAck(requestId, runId, DecisionStatus.ACKNOWLEDGED, now))
        record.decisionLog.add(ackResult)
        return ackResult
    }

    @Synchronized
    fun markDecisionCompleted(runId: String, requestId: String): Boolean {
        val record = runs[runId] ?: return false
        if (record.decidedRequests[requestId] != DecisionStatus.ACKNOWLEDGED) {
            return false
        }
        val now = clock()
        record.decidedRequests[requestId] = DecisionStatus.COMPLETED
        record.events.add(AgentEvent.DecisionAck(requestId, runId, DecisionStatus.COMPLETED, now))
        record.decisionLog.add(
            DecisionResult(
                requestId = requestId,
                status = DecisionStatus.COMPLETED,
                effectCount = 0,
                reason = "Acknowledged decision completed",
            ),
        )
        return true
    }

    @Synchronized
    fun loseAdapterProcess(runId: String, reason: String) {
        val record = runs[runId] ?: return
        record.active = false
        record.fallbackReason = reason
        record.events.add(AgentEvent.FallbackRequired(runId, reason, clock()))
    }

    @Synchronized
    fun expireStaleRequests(runId: String): List<String> {
        val record = runs[runId] ?: return emptyList()
        val now = clock()
        val expiredIds = record.pendingRequests.values
            .filter { now >= it.expiresAtMs }
            .map { it.requestId }
        for (id in expiredIds) {
            record.pendingRequests.remove(id)
            record.decidedRequests[id] = DecisionStatus.EXPIRED
            record.events.add(AgentEvent.DecisionAck(id, runId, DecisionStatus.EXPIRED, now))
            record.decisionLog.add(
                DecisionResult(
                    requestId = id,
                    status = DecisionStatus.EXPIRED,
                    effectCount = 0,
                    reason = "Approval request expired",
                ),
            )
        }
        return expiredIds
    }

    @Synchronized
    fun refreshRun(runId: String): AgentRunSnapshot? {
        expireStaleRequests(runId)
        return runs[runId]?.toSnapshot()
    }

    @Synchronized
    fun selectRun(runId: String): AgentWorkspaceState {
        if (runs.containsKey(runId)) {
            selectedRunId = runId
        }
        return snapshot()
    }

    @Synchronized
    fun snapshot(): AgentWorkspaceState = AgentWorkspaceState(
        runs = runs.values.map { it.toSnapshot() },
        selectedRunId = selectedRunId,
    )

    private fun combinePolicy(
        toolLimits: PolicyConstraints,
        hostLimits: PolicyConstraints,
        userLimits: PolicyConstraints,
    ): PolicyConstraints = PolicyConstraints(
        supportedLevels = toolLimits.supportedLevels intersect hostLimits.supportedLevels intersect userLimits.supportedLevels,
        forbiddenActionScopes = toolLimits.forbiddenActionScopes union hostLimits.forbiddenActionScopes union userLimits.forbiddenActionScopes,
        requireSetupConsent = toolLimits.requireSetupConsent || hostLimits.requireSetupConsent || userLimits.requireSetupConsent,
    )
}
