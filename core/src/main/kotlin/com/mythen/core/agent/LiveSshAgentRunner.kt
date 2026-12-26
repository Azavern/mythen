package com.mythen.core.agent

import com.mythen.core.ssh.SshConnection
import com.mythen.core.ssh.SshFailure
import com.mythen.core.terminal.sanitizeTerminalOutput
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * Fixed allowlist of host tools inspected via non-PTY read-only SSH probes (FR-016, FR-019, SEC-007).
 * No untrusted user input is ever interpolated into discovery commands.
 */
enum class DiscoverableHostTool(
    val binaryName: String,
    val versionArg: String,
    val cliTool: CliTool? = null,
) {
    CODEX("codex", "--version", CliTool.CODEX),
    CLAUDE("claude", "--version", CliTool.CLAUDE_CODE),
    AGY("agy", "--version", CliTool.ANTIGRAVITY),
    TMUX("tmux", "-V", null),
    OLLAMA("ollama", "--version", null),
    PYTHON3("python3", "--version", null);

    companion object {
        fun forCliTool(tool: CliTool): DiscoverableHostTool = when (tool) {
            CliTool.CODEX -> CODEX
            CliTool.CLAUDE_CODE -> CLAUDE
            CliTool.ANTIGRAVITY -> AGY
        }

        fun fromBinaryName(name: String): DiscoverableHostTool? =
            entries.firstOrNull { it.binaryName == name }
    }
}

data class ToolBinaryObservation(
    val tool: DiscoverableHostTool,
    val found: Boolean,
    val resolvedPath: String?,
    val version: String?,
    val suggestedCliStatus: CliRouteStatus,
    val structuredAdapterVerified: Boolean = false,
    val checkedAtMs: Long,
    val note: String,
)

data class HostToolDiscoveryReport(
    val tools: Map<DiscoverableHostTool, ToolBinaryObservation>,
    val checkedAtMs: Long,
    val errorReason: String? = null,
) {
    fun observation(tool: DiscoverableHostTool): ToolBinaryObservation? = tools[tool]

    fun observationForCli(cliTool: CliTool): ToolBinaryObservation? =
        tools[DiscoverableHostTool.forCliTool(cliTool)]

    val tmuxAvailable: Boolean
        get() = tools[DiscoverableHostTool.TMUX]?.found == true

    val ollamaAvailable: Boolean
        get() = tools[DiscoverableHostTool.OLLAMA]?.found == true

    val python3Available: Boolean
        get() = tools[DiscoverableHostTool.PYTHON3]?.found == true
}

/**
 * Runs fixed, read-only non-PTY SSH binary discovery for supported AI CLIs and host runtimes
 * (FR-016, FR-019, SEC-007, SEC-010). Binary presence never claims login or structured control.
 */
class LiveSshAgentRunner(
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    fun buildSingleToolDiscoveryCommand(tool: DiscoverableHostTool): String =
        buildDiscoveryCommand(listOf(tool))

    fun buildAllToolsDiscoveryCommand(
        tools: Collection<DiscoverableHostTool> = DiscoverableHostTool.entries,
    ): String {
        require(tools.isNotEmpty()) { "tools must not be empty" }
        return buildDiscoveryCommand(tools.distinct())
    }

    fun discoverCli(
        connection: SshConnection,
        tool: CliTool,
        timeoutMs: Long = DEFAULT_PROBE_TIMEOUT_MS,
    ): ToolBinaryObservation = discoverTool(connection, DiscoverableHostTool.forCliTool(tool), timeoutMs)

    fun discoverTool(
        connection: SshConnection,
        tool: DiscoverableHostTool,
        timeoutMs: Long = DEFAULT_PROBE_TIMEOUT_MS,
    ): ToolBinaryObservation {
        val report = discoverTools(connection, listOf(tool), timeoutMs)
        return report.observation(tool) ?: ToolBinaryObservation(
            tool = tool,
            found = false,
            resolvedPath = null,
            version = null,
            suggestedCliStatus = CliRouteStatus.UNAVAILABLE,
            structuredAdapterVerified = false,
            checkedAtMs = report.checkedAtMs,
            note = report.errorReason ?: "probe_unavailable",
        )
    }

    fun discoverAll(
        connection: SshConnection,
        timeoutMs: Long = DEFAULT_PROBE_TIMEOUT_MS,
    ): HostToolDiscoveryReport = discoverTools(connection, DiscoverableHostTool.entries, timeoutMs)

    fun discoverTools(
        connection: SshConnection,
        tools: Collection<DiscoverableHostTool>,
        timeoutMs: Long = DEFAULT_PROBE_TIMEOUT_MS,
    ): HostToolDiscoveryReport {
        val requested = tools.distinct()
        require(requested.isNotEmpty()) { "tools must not be empty" }
        val now = clock()
        if (!connection.active) {
            return unavailableReport(requested, now, "host_disconnected")
        }
        val command = buildDiscoveryCommand(requested)
        val execResult = try {
            connection.execCommand(
                command = command,
                stdin = null,
                timeoutMs = timeoutMs,
                maxOutputBytes = MAX_PROBE_OUTPUT_BYTES,
            )
        } catch (failure: SshFailure) {
            return unavailableReport(requested, now, "ssh_${failure.reason.name.lowercase()}")
        } catch (_: Exception) {
            return unavailableReport(requested, now, "probe_error")
        }

        if (execResult.exitCode != 0) {
            return unavailableReport(requested, now, "probe_exit_${execResult.exitCode}")
        }
        val rawStdout = String(execResult.stdout, Charsets.UTF_8)
        val parsed = parseDiscoveryOutput(rawStdout, requested, now)
        return HostToolDiscoveryReport(
            tools = parsed,
            checkedAtMs = now,
            errorReason = null,
        )
    }

    internal fun parseDiscoveryOutput(
        rawStdout: String,
        requested: List<DiscoverableHostTool>,
        checkedAtMs: Long,
    ): Map<DiscoverableHostTool, ToolBinaryObservation> {
        val observed = LinkedHashMap<DiscoverableHostTool, ToolBinaryObservation>()
        val lines = rawStdout
            .replace("\r\n", "\n")
            .replace("\r", "")
            .split('\n')
        for (line in lines) {
            if (!line.startsWith("TOOL\t")) continue
            val parts = line.split('\t')
            if (parts.size < 3) continue
            val tool = DiscoverableHostTool.fromBinaryName(parts[1].trim()) ?: continue
            if (tool !in requested) continue
            val status = parts[2].trim()
            when (status) {
                "FOUND" -> {
                    val path = sanitizeToken(parts.getOrNull(3), MAX_PATH_LEN)
                    val version = sanitizeToken(parts.getOrNull(4), MAX_VERSION_LEN)
                    val note = buildString {
                        append("Binary found")
                        if (version != null) {
                            append(" (")
                            append(version)
                            append(')')
                        }
                        if (tool.cliTool != null) {
                            append("; terminal-only until login and reply are verified.")
                        }
                    }
                    observed[tool] = ToolBinaryObservation(
                        tool = tool,
                        found = true,
                        resolvedPath = path,
                        version = version,
                        suggestedCliStatus = CliRouteStatus.NOT_CHECKED,
                        structuredAdapterVerified = false,
                        checkedAtMs = checkedAtMs,
                        note = note,
                    )
                }
                "MISSING" -> {
                    observed[tool] = ToolBinaryObservation(
                        tool = tool,
                        found = false,
                        resolvedPath = null,
                        version = null,
                        suggestedCliStatus = CliRouteStatus.CLI_MISSING,
                        structuredAdapterVerified = false,
                        checkedAtMs = checkedAtMs,
                        note = "${tool.binaryName} binary not found on host.",
                    )
                }
            }
        }
        // Any requested tool absent from structured probe output is reported honestly as unavailable.
        for (tool in requested) {
            if (!observed.containsKey(tool)) {
                observed[tool] = ToolBinaryObservation(
                    tool = tool,
                    found = false,
                    resolvedPath = null,
                    version = null,
                    suggestedCliStatus = CliRouteStatus.UNAVAILABLE,
                    structuredAdapterVerified = false,
                    checkedAtMs = checkedAtMs,
                    note = "Probe produced no status for ${tool.binaryName}.",
                )
            }
        }
        return observed
    }

    private fun buildDiscoveryCommand(tools: List<DiscoverableHostTool>): String {
        return tools.joinToString("; ") { tool ->
            val bin = tool.binaryName
            val verArg = tool.versionArg
            "p=\"\$(command -v $bin 2>/dev/null || true)\"; " +
                "if [ -n \"\$p\" ]; then " +
                "v=\"\$($bin $verArg 2>/dev/null | sed -n '1p' || true)\"; " +
                "printf 'TOOL\\t$bin\\tFOUND\\t%s\\t%s\\n' \"\$p\" \"\$v\"; " +
                "else printf 'TOOL\\t$bin\\tMISSING\\t\\t\\n'; fi"
        }
    }

    private fun unavailableReport(
        requested: List<DiscoverableHostTool>,
        checkedAtMs: Long,
        reason: String,
    ): HostToolDiscoveryReport {
        val map = LinkedHashMap<DiscoverableHostTool, ToolBinaryObservation>(requested.size)
        for (tool in requested) {
            map[tool] = ToolBinaryObservation(
                tool = tool,
                found = false,
                resolvedPath = null,
                version = null,
                suggestedCliStatus = CliRouteStatus.UNAVAILABLE,
                structuredAdapterVerified = false,
                checkedAtMs = checkedAtMs,
                note = reason,
            )
        }
        return HostToolDiscoveryReport(
            tools = map,
            checkedAtMs = checkedAtMs,
            errorReason = reason,
        )
    }

    private fun sanitizeToken(raw: String?, maxLength: Int): String? {
        if (raw == null) return null
        val inert = sanitizeTerminalOutput(raw).text
        val cleaned = buildString(inert.length.coerceAtMost(maxLength)) {
            for (ch in inert.trim()) {
                if (length >= maxLength) break
                if (ch.isISOControl() || ch == '\u007F') continue
                append(ch)
            }
        }.trim()
        return cleaned.ifEmpty { null }
    }

    companion object {
        const val DEFAULT_PROBE_TIMEOUT_MS = 10_000L
        const val MAX_PROBE_OUTPUT_BYTES = 16_384
        private const val MAX_PATH_LEN = 256
        private const val MAX_VERSION_LEN = 96
    }
}

/**
 * Bidirectional JSONL line transport for a verified structured agent adapter (FR-016, SEC-007, SEC-008).
 */
interface LiveAgentTransport : Closeable {
    val active: Boolean
    fun readLine(): String?
    fun writeLine(jsonLine: String)
}

/**
 * Bounded UTF-8 line transport over raw non-PTY adapter stdin/stdout streams.
 * Rejects oversized frames (> [maxLineBytes]) to protect client memory (SEC-004).
 */
class StreamLiveAgentTransport(
    private val input: InputStream,
    private val output: OutputStream,
    private val activeCheck: () -> Boolean = { true },
    private val onClose: () -> Unit = {},
    private val maxLineBytes: Int = 65_536,
) : LiveAgentTransport {
    init {
        require(maxLineBytes >= 64) { "maxLineBytes must be at least 64" }
    }

    private val closed = AtomicBoolean(false)
    private val writeLock = Any()

    override val active: Boolean
        get() = !closed.get() && activeCheck()

    override fun readLine(): String? {
        if (!active) return null
        val buffer = ByteArrayOutputStream()
        var oversized = false
        while (true) {
            val next = input.read()
            if (next < 0) {
                if (buffer.size() == 0 && !oversized) return null
                break
            }
            if (next == '\n'.code) break
            if (next == '\r'.code) continue
            if (buffer.size() < maxLineBytes) {
                buffer.write(next)
            } else {
                oversized = true
            }
        }
        // Oversized frames are dropped as malformed rather than parsed as trusted events.
        if (oversized) return ""
        return buffer.toString(Charsets.UTF_8.name())
    }

    override fun writeLine(jsonLine: String) {
        if (!active) throw IOException("Live agent transport is closed")
        require(!jsonLine.contains('\n') && !jsonLine.contains('\r') && !jsonLine.contains('\u0000')) {
            "JSONL frame must be single-line without control separators"
        }
        val bytes = "$jsonLine\n".toByteArray(Charsets.UTF_8)
        synchronized(writeLock) {
            if (!active) throw IOException("Live agent transport is closed")
            output.write(bytes)
            output.flush()
        }
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            runCatching { output.close() }
            runCatching { input.close() }
            runCatching { onClose() }
        }
    }
}

sealed interface LivePollResult {
    data class Observed(val event: AgentEvent) : LivePollResult
    data object IgnoredUntrustedLine : LivePollResult
    data class Disconnected(val reason: String) : LivePollResult
}

/**
 * Encodes a strict structured JSONL decision envelope without string interpolation (SEC-008).
 */
fun encodeStructuredDecisionFrame(
    runId: String,
    requestId: String,
    revision: Int,
    controllerGeneration: Int,
    hostEpoch: Int,
    decision: AgentDecision,
    explicitSetupConsent: Boolean = false,
): String {
    val obj = buildJsonObject {
        put("kind", JsonPrimitive("approval.respond"))
        put("version", JsonPrimitive(1))
        put("runId", JsonPrimitive(runId))
        put("requestId", JsonPrimitive(requestId))
        put("revision", JsonPrimitive(revision))
        put("controllerGeneration", JsonPrimitive(controllerGeneration))
        put("hostEpoch", JsonPrimitive(hostEpoch))
        put("decision", JsonPrimitive(if (decision == AgentDecision.ALLOW) "allow" else "deny"))
        put("explicitSetupConsent", JsonPrimitive(explicitSetupConsent))
    }
    return obj.toString()
}

/**
 * Real structured JSONL stdin/stdout supervisor channel bridging a live adapter to
 * [AgentSupervisionController] (FR-016, FR-017, SEC-007, SEC-008, SEC-009).
 *
 * - Parses incoming lines strictly via [parseStructuredAgentEvent]; prompt-like terminal text is
 *   rejected without creating approvals or side effects.
 * - Forwards ALLOW/DENY decisions ONLY after [AgentSupervisionController.decide] confirms exact
 *   `(runId, requestId, revision, controllerGeneration, hostEpoch)`, expiry, and policy checks.
 * - On transport EOF/error, invokes [AgentSupervisionController.loseAdapterProcess] cleanly with
 *   [AgentEvent.FallbackRequired] so the user falls back honestly to Terminal.
 */
class LiveAgentChannel(
    val identity: AgentRunIdentity,
    val capabilities: AgentCapabilities,
    private val controller: AgentSupervisionController,
    private val transport: LiveAgentTransport,
    requestedLevel: AutonomyLevel = AutonomyLevel.STRICT,
    toolLimits: PolicyConstraints = DEFAULT_LIVE_POLICY,
    hostLimits: PolicyConstraints = DEFAULT_LIVE_POLICY,
    userLimits: PolicyConstraints = DEFAULT_LIVE_POLICY,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : Closeable {
    private val disconnected = AtomicBoolean(false)
    private val ignoredLinesCount = AtomicInteger(0)
    private val forwardedCount = AtomicInteger(0)

    val ignoredUntrustedLines: Int
        get() = ignoredLinesCount.get()

    val forwardedDecisions: Int
        get() = forwardedCount.get()

    val connected: Boolean
        get() = !disconnected.get() && transport.active

    init {
        require(!identity.simulated) { "LiveAgentChannel requires a non-simulated AgentRunIdentity" }
        controller.startRun(
            identity = identity,
            capabilities = capabilities,
            requestedLevel = requestedLevel,
            toolLimits = toolLimits,
            hostLimits = hostLimits,
            userLimits = userLimits,
        )
    }

    fun pollNextEvent(): LivePollResult {
        if (!connected) {
            return LivePollResult.Disconnected("adapter_already_disconnected")
        }
        val rawLine = try {
            transport.readLine()
        } catch (_: Exception) {
            val reason = "Structured adapter stream failed; use Terminal manually."
            handleDisconnect(reason)
            return LivePollResult.Disconnected(reason)
        }
        if (rawLine == null) {
            val reason = "Structured adapter disconnected; use Terminal manually."
            handleDisconnect(reason)
            return LivePollResult.Disconnected(reason)
        }

        val parsed = parseStructuredAgentEvent(
            rawLine = rawLine,
            expectedRunId = identity.runId,
            atMs = clock(),
        )
        if (parsed == null) {
            ignoredLinesCount.incrementAndGet()
            return LivePollResult.IgnoredUntrustedLine
        }

        val accepted = when (parsed) {
            is AgentEvent.ApprovalNeeded -> controller.submitApprovalRequest(parsed.request)
            else -> controller.ingestRawEvent(identity.runId, rawLine)
        }
        if (!accepted) {
            ignoredLinesCount.incrementAndGet()
            return LivePollResult.IgnoredUntrustedLine
        }
        return LivePollResult.Observed(parsed)
    }

    fun submitDecision(
        request: AgentApprovalRequest,
        decision: AgentDecision,
        explicitSetupConsent: Boolean = false,
    ): DecisionResult {
        if (!connected) {
            handleDisconnect("Structured adapter unavailable; decision not sent.")
            return DecisionResult(
                requestId = request.requestId,
                status = DecisionStatus.REJECTED_STALE,
                effectCount = 0,
                reason = "Adapter disconnected; decision not sent",
            )
        }
        val result = controller.decide(
            requestId = request.requestId,
            runId = identity.runId,
            decision = decision,
            controllerGeneration = request.controllerGeneration,
            hostEpoch = request.hostEpoch,
            revision = request.revision,
            explicitSetupConsent = explicitSetupConsent,
        )
        if (result.status != DecisionStatus.ACKNOWLEDGED && result.status != DecisionStatus.DENIED) {
            return result
        }
        val frame = encodeStructuredDecisionFrame(
            runId = identity.runId,
            requestId = request.requestId,
            revision = request.revision,
            controllerGeneration = request.controllerGeneration,
            hostEpoch = request.hostEpoch,
            decision = decision,
            explicitSetupConsent = explicitSetupConsent,
        )
        return try {
            transport.writeLine(frame)
            forwardedCount.incrementAndGet()
            result
        } catch (_: Exception) {
            handleDisconnect("Structured adapter disconnected while forwarding decision; inspect host before retrying.")
            DecisionResult(
                requestId = request.requestId,
                status = DecisionStatus.REJECTED_STALE,
                effectCount = 0,
                reason = "Adapter disconnected during write; outcome unknown, inspect host before retrying",
            )
        }
    }

    fun handleDisconnect(reason: String) {
        if (disconnected.compareAndSet(false, true)) {
            runCatching { transport.close() }
            controller.loseAdapterProcess(identity.runId, reason)
        }
    }

    override fun close() {
        handleDisconnect("Structured adapter closed by user.")
    }

    companion object {
        val DEFAULT_LIVE_POLICY = PolicyConstraints(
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
