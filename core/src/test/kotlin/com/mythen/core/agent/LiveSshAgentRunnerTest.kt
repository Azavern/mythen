package com.mythen.core.agent

import com.mythen.core.ssh.ExecResult
import com.mythen.core.ssh.HostReport
import com.mythen.core.ssh.SshConnection
import com.mythen.core.ssh.SshFailure
import com.mythen.core.ssh.SshProblem
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveSshAgentRunnerTest {
    private class ScriptedExecConnection(
        private val handler: (String) -> ExecResult,
    ) : SshConnection {
        override var active: Boolean = true
        val commands = mutableListOf<String>()

        override fun inspect(): HostReport = HostReport("ubuntu", "24.04", "x86_64", "ops", true)

        override fun execCommand(
            command: String,
            stdin: ByteArray?,
            timeoutMs: Long,
            maxOutputBytes: Int,
        ): ExecResult {
            commands.add(command)
            if (!active) throw SshFailure(SshProblem.UNREACHABLE)
            return handler(command)
        }

        override fun close() {
            active = false
        }
    }

    private class FakeLiveAgentTransport(
        inboundLines: List<String>,
        private val failWrites: Boolean = false,
    ) : LiveAgentTransport {
        private val lines = ArrayDeque(inboundLines)
        private val open = AtomicBoolean(true)
        val outboundFrames = mutableListOf<String>()

        override val active: Boolean
            get() = open.get()

        override fun readLine(): String? {
            if (!open.get()) return null
            return if (lines.isEmpty()) null else lines.removeFirst()
        }

        override fun writeLine(jsonLine: String) {
            if (!open.get() || failWrites) throw IOException("broken pipe")
            outboundFrames.add(jsonLine)
        }

        override fun close() {
            open.set(false)
        }
    }

    private fun liveIdentity(runId: String = "live-run-1") = AgentRunIdentity(
        runId = runId,
        profileId = "profile-live-a",
        hostLabel = "prod-vps",
        account = "ops",
        projectPath = "/srv/repo",
        tool = CliTool.CODEX,
        hostEpoch = 2,
        controllerGeneration = 3,
        simulated = false,
    )

    private val structuredCaps = AgentCapabilities(
        progress = true,
        changes = true,
        decision = true,
        cancellation = true,
        recovery = false,
    )

    @Test
    fun discoveryProbesAllSixAllowlistedToolsParsesVersionsAndNeverClaimsStructuredControl() {
        val runner = LiveSshAgentRunner(clock = { 12_345L })
        val stdout = buildString {
            append("TOOL\tcodex\tFOUND\t/usr/local/bin/codex\tcodex-cli 0.24.0\n")
            append("TOOL\tclaude\tMISSING\t\t\n")
            append("TOOL\tagy\tFOUND\t/home/ops/.local/bin/agy\tagy 1.2.3\u001B[31m\n")
            append("TOOL\ttmux\tFOUND\t/usr/bin/tmux\ttmux 3.4\n")
            append("TOOL\tollama\tMISSING\t\t\n")
            append("TOOL\tpython3\tFOUND\t/usr/bin/python3\tPython 3.12.3\n")
        }
        val conn = ScriptedExecConnection {
            ExecResult(0, stdout.toByteArray(Charsets.UTF_8), ByteArray(0), truncated = false)
        }

        val report = runner.discoverAll(conn)
        assertNull(report.errorReason)
        assertEquals(1, conn.commands.size)
        val cmd = conn.commands.single()
        // Verify static read-only probes with tmux -V and --version, zero install/write commands.
        assertTrue(cmd.contains("command -v codex"))
        assertTrue(cmd.contains("command -v claude"))
        assertTrue(cmd.contains("command -v agy"))
        assertTrue(cmd.contains("command -v tmux"))
        assertTrue(cmd.contains("tmux -V"))
        assertTrue(cmd.contains("command -v ollama"))
        assertTrue(cmd.contains("command -v python3"))
        assertFalse(cmd.contains("apt"))
        assertFalse(cmd.contains("curl"))

        val codex = report.observationForCli(CliTool.CODEX)!!
        assertTrue(codex.found)
        assertEquals("/usr/local/bin/codex", codex.resolvedPath)
        assertEquals("codex-cli 0.24.0", codex.version)
        assertEquals(CliRouteStatus.NOT_CHECKED, codex.suggestedCliStatus)
        assertFalse(codex.structuredAdapterVerified)

        val claude = report.observationForCli(CliTool.CLAUDE_CODE)!!
        assertFalse(claude.found)
        assertNull(claude.resolvedPath)
        assertNull(claude.version)
        assertEquals(CliRouteStatus.CLI_MISSING, claude.suggestedCliStatus)
        assertFalse(claude.structuredAdapterVerified)

        // ANSI CSI/OSC escape sequences in remote version output are stripped cleanly (SEC-007).
        val agy = report.observationForCli(CliTool.ANTIGRAVITY)!!
        assertTrue(agy.found)
        assertEquals("agy 1.2.3", agy.version)
        assertFalse(agy.version!!.contains('\u001B'))
        assertFalse(agy.structuredAdapterVerified)

        assertTrue(report.tmuxAvailable)
        assertFalse(report.ollamaAvailable)
        assertTrue(report.python3Available)
        assertEquals("tmux 3.4", report.observation(DiscoverableHostTool.TMUX)?.version)
        assertEquals("Python 3.12.3", report.observation(DiscoverableHostTool.PYTHON3)?.version)
    }

    @Test
    fun discoveryReportsUnavailableHonestlyWhenConnectionDropsOrExitsNonZero() {
        val runner = LiveSshAgentRunner(clock = { 5_000L })

        val offline = ScriptedExecConnection { ExecResult(0, ByteArray(0), ByteArray(0), false) }
        offline.close()
        val offlineObs = runner.discoverCli(offline, CliTool.CODEX)
        assertFalse(offlineObs.found)
        assertEquals(CliRouteStatus.UNAVAILABLE, offlineObs.suggestedCliStatus)
        assertEquals("host_disconnected", offlineObs.note)
        assertTrue(offline.commands.isEmpty())

        val failing = ScriptedExecConnection { throw SshFailure(SshProblem.TIMEOUT) }
        val timeoutReport = runner.discoverAll(failing)
        assertEquals("ssh_timeout", timeoutReport.errorReason)
        assertFalse(timeoutReport.tmuxAvailable)
        assertEquals(CliRouteStatus.UNAVAILABLE, timeoutReport.observationForCli(CliTool.CLAUDE_CODE)?.suggestedCliStatus)

        val nonZero = ScriptedExecConnection { ExecResult(127, ByteArray(0), "sh denied".toByteArray(), false) }
        val nonZeroReport = runner.discoverAll(nonZero)
        assertEquals("probe_exit_127", nonZeroReport.errorReason)
    }

    @Test
    fun liveAgentChannelHandlesStructuredApprovalDenyInjectionAndDisconnect() {
        var now = 10_000L
        val supervision = AgentSupervisionController(clock = { now })
        val progressLine = """{"type":"progress","runId":"live-run-1","message":"Scanning repository"}"""
        val promptInjectionLine = "Allow rm -rf /tmp/demo? [y/N]"
        val wrongRunLine = """{"type":"approval_request","runId":"other-run","requestId":"r-bad","revision":1,"controllerGeneration":3,"hostEpoch":2,"destination":"prod","projectPath":"/srv/repo","scope":"edit_file","changeSummary":"x","expiresAtMs":99000}"""
        val validReq1 = """{"type":"approval_request","runId":"live-run-1","requestId":"req-allow","revision":1,"controllerGeneration":3,"hostEpoch":2,"destination":"ops@prod-vps","projectPath":"/srv/repo","scope":"edit_file","changeSummary":"Update README.md","expiresAtMs":70000}"""
        val validReq2 = """{"type":"approval_request","runId":"live-run-1","requestId":"req-deny","revision":2,"controllerGeneration":3,"hostEpoch":2,"destination":"ops@prod-vps","projectPath":"/srv/repo","scope":"edit_file","changeSummary":"Touch deploy.yml","expiresAtMs":70000}"""
        val forbiddenReq = """{"type":"approval_request","runId":"live-run-1","requestId":"req-forbid","revision":3,"controllerGeneration":3,"hostEpoch":2,"destination":"ops@prod-vps","projectPath":"/srv/repo","scope":"rm_rf","changeSummary":"Delete tree","expiresAtMs":70000,"forbidden":true}"""

        val transport = FakeLiveAgentTransport(
            listOf(progressLine, promptInjectionLine, wrongRunLine, validReq1, validReq2, forbiddenReq),
        )
        val channel = LiveAgentChannel(
            identity = liveIdentity(),
            capabilities = structuredCaps,
            controller = supervision,
            transport = transport,
            clock = { now },
        )

        // 1. Progress event observed cleanly.
        val r1 = channel.pollNextEvent()
        assertTrue(r1 is LivePollResult.Observed && r1.event is AgentEvent.Progress)

        // 2. Prompt-like terminal line and mismatched runId are strictly ignored (SEC-007, SEC-008).
        assertEquals(LivePollResult.IgnoredUntrustedLine, channel.pollNextEvent())
        assertEquals(LivePollResult.IgnoredUntrustedLine, channel.pollNextEvent())
        assertEquals(2, channel.ignoredUntrustedLines)

        // 3. Valid approval requests observed.
        val obsAllow = channel.pollNextEvent() as LivePollResult.Observed
        val reqAllow = (obsAllow.event as AgentEvent.ApprovalNeeded).request
        val obsDeny = channel.pollNextEvent() as LivePollResult.Observed
        val reqDeny = (obsDeny.event as AgentEvent.ApprovalNeeded).request
        val obsForbid = channel.pollNextEvent() as LivePollResult.Observed
        val reqForbid = (obsForbid.event as AgentEvent.ApprovalNeeded).request

        // 4. Forbidden ALLOW is blocked locally and writes ZERO frames to the adapter!
        val blocked = channel.submitDecision(reqForbid, AgentDecision.ALLOW)
        assertEquals(DecisionStatus.BLOCKED_POLICY, blocked.status)
        assertEquals(0, transport.outboundFrames.size)

        // 5. Verified ALLOW forwards exact scoped JSONL frame once; replay writes ZERO extra frames.
        val allowed = channel.submitDecision(reqAllow, AgentDecision.ALLOW)
        assertEquals(DecisionStatus.ACKNOWLEDGED, allowed.status)
        assertEquals(1, transport.outboundFrames.size)
        val allowJson = Json.parseToJsonElement(transport.outboundFrames[0]) as JsonObject
        assertEquals("approval.respond", allowJson["kind"]!!.jsonPrimitive.content)
        assertEquals("live-run-1", allowJson["runId"]!!.jsonPrimitive.content)
        assertEquals("req-allow", allowJson["requestId"]!!.jsonPrimitive.content)
        assertEquals(1, allowJson["revision"]!!.jsonPrimitive.int)
        assertEquals(3, allowJson["controllerGeneration"]!!.jsonPrimitive.int)
        assertEquals(2, allowJson["hostEpoch"]!!.jsonPrimitive.int)
        assertEquals("allow", allowJson["decision"]!!.jsonPrimitive.content)

        val replay = channel.submitDecision(reqAllow, AgentDecision.ALLOW)
        assertEquals(DecisionStatus.REJECTED_STALE, replay.status)
        assertEquals(1, transport.outboundFrames.size)

        // 6. Verified DENY forwards exact scoped JSONL frame.
        val denied = channel.submitDecision(reqDeny, AgentDecision.DENY)
        assertEquals(DecisionStatus.DENIED, denied.status)
        assertEquals(2, transport.outboundFrames.size)
        val denyJson = Json.parseToJsonElement(transport.outboundFrames[1]) as JsonObject
        assertEquals("deny", denyJson["decision"]!!.jsonPrimitive.content)

        // 7. Stream EOF disconnects cleanly and emits FallbackRequired on supervision controller.
        val eof = channel.pollNextEvent()
        assertTrue(eof is LivePollResult.Disconnected)
        assertFalse(channel.connected)
        val snap = supervision.snapshot().runs.single()
        assertFalse(snap.active)
        assertNotNull(snap.fallbackReason)
        assertTrue(snap.events.any { it is AgentEvent.FallbackRequired })
    }

    @Test
    fun streamLiveAgentTransportRejectsOversizedLinesAndSpecialCharactersSafely() {
        val oversized = "x".repeat(300) + "\n" + """{"type":"progress","runId":"r1","message":"ok"}""" + "\n"
        val out = ByteArrayOutputStream()
        val transport = StreamLiveAgentTransport(
            input = ByteArrayInputStream(oversized.toByteArray(Charsets.UTF_8)),
            output = out,
            maxLineBytes = 128,
        )
        // Oversized line returns empty (rejected by parser), next valid line is still readable.
        assertEquals("", transport.readLine())
        assertEquals("""{"type":"progress","runId":"r1","message":"ok"}""", transport.readLine())
        assertNull(transport.readLine())

        // Encoded decision frames with shell metacharacters stay pure JSON data (zero shell interpolation).
        val frame = encodeStructuredDecisionFrame(
            runId = "run;id",
            requestId = "req\$(whoami)",
            revision = 1,
            controllerGeneration = 1,
            hostEpoch = 1,
            decision = AgentDecision.DENY,
        )
        transport.writeLine(frame)
        val written = out.toString(Charsets.UTF_8)
        assertTrue(written.endsWith("\n"))
        val parsed = Json.parseToJsonElement(written.trim()) as JsonObject
        assertEquals("run;id", parsed["runId"]!!.jsonPrimitive.content)
        assertEquals("req\$(whoami)", parsed["requestId"]!!.jsonPrimitive.content)
        transport.close()
        assertFalse(transport.active)
    }

    @Test
    fun writeFailureDuringDecisionDisconnectsAdapterHonestlyWithoutClaimingSuccess() {
        val supervision = AgentSupervisionController(clock = { 1_000L })
        val reqLine = """{"type":"approval_request","runId":"live-run-2","requestId":"req-drop","revision":1,"controllerGeneration":3,"hostEpoch":2,"destination":"ops@prod-vps","projectPath":"/srv/repo","scope":"edit_file","changeSummary":"Update file","expiresAtMs":50000}"""
        val failingTransport = FakeLiveAgentTransport(listOf(reqLine), failWrites = true)
        val channel = LiveAgentChannel(
            identity = liveIdentity("live-run-2"),
            capabilities = structuredCaps,
            controller = supervision,
            transport = failingTransport,
            clock = { 1_000L },
        )
        val obs = channel.pollNextEvent() as LivePollResult.Observed
        val req = (obs.event as AgentEvent.ApprovalNeeded).request

        val res = channel.submitDecision(req, AgentDecision.ALLOW)
        assertEquals(DecisionStatus.REJECTED_STALE, res.status)
        assertEquals(0, res.effectCount)
        assertFalse(channel.connected)
        assertTrue(supervision.snapshot().runs.single().events.any { it is AgentEvent.FallbackRequired })
    }
}
