package com.mythen.core.terminal

import com.mythen.core.ConsentRequest
import com.mythen.core.MythenController
import com.mythen.core.PersistedAppState
import com.mythen.core.ProtectedStorage
import com.mythen.core.SessionLayout
import com.mythen.core.StorageReadResult
import com.mythen.core.VersionedAppStore
import com.mythen.core.ssh.HostReport
import com.mythen.core.ssh.SshConnection
import com.mythen.core.ssh.SshFailure
import com.mythen.core.ssh.SshProblem
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class TerminalContractTest {
    private val lenientJson = Json { ignoreUnknownKeys = true }
    private class FakeProtectedStorage : ProtectedStorage {
        var primary: ByteArray? = null
        var backup: ByteArray? = null

        override fun read(): StorageReadResult =
            primary?.let { StorageReadResult.Ok(it.copyOf()) } ?: StorageReadResult.Missing

        override fun writeAtomic(bytes: ByteArray): Boolean {
            primary = bytes.copyOf()
            return true
        }

        override fun readBackup(): StorageReadResult =
            backup?.let { StorageReadResult.Ok(it.copyOf()) } ?: StorageReadResult.Missing

        override fun writeBackup(bytes: ByteArray): Boolean {
            backup = bytes.copyOf()
            return true
        }
    }

    private fun fixtureFile(name: String): File {
        val candidates = listOf(
            File("../tests/fixtures/$name"),
            File("tests/fixtures/$name"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate fixture $name from ${File(".").absolutePath}")
    }

    private fun identity(
        sessionId: String,
        profileId: String,
        hostLabel: String,
        taskLabel: String,
        destination: String = "$profileId.example.invalid",
        account: String = "ops",
    ) = TerminalSessionIdentity(
        sessionId = sessionId,
        profileId = profileId,
        hostLabel = hostLabel,
        destination = destination,
        account = account,
        taskLabel = taskLabel,
        remoteId = "run-$sessionId",
    )

    @Test
    fun switchDuringPasteFixtureMatchesExpectedAcrossAllLayouts() {
        val json = Json { ignoreUnknownKeys = true }
        val root = json.parseToJsonElement(fixtureFile("switch_during_paste.json").readText()).jsonObject
        val sessionsJson = root["sessions"]!!.jsonArray
        val initialSelected = root["selected"]!!.jsonPrimitive.content
        val steps = root["steps"]!!.jsonArray
        val expected = root["expected"]!!.jsonObject

        for (layout in SessionLayout.entries) {
            val manager = TerminalWorkspaceManager(captureFixtureJournal = true)
            manager.setLayout(layout)

            for (item in sessionsJson) {
                val obj = item.jsonObject
                val id = obj["id"]!!.jsonPrimitive.content
                val host = obj["host"]!!.jsonPrimitive.content
                val address = obj["address"]!!.jsonPrimitive.content
                val account = obj["account"]!!.jsonPrimitive.content
                val remoteId = obj["remoteId"]!!.jsonPrimitive.content
                val hostEpoch = obj["hostEpoch"]!!.jsonPrimitive.int
                val controllerEpoch = obj["controllerEpoch"]!!.jsonPrimitive.int
                val mode = obj["mode"]!!.jsonPrimitive.content
                val label = obj["label"]!!.jsonPrimitive.content
                val draft = obj["draft"]!!.jsonPrimitive.content

                manager.openSession(
                    identity = TerminalSessionIdentity(
                        sessionId = id,
                        profileId = "profile-$host",
                        hostLabel = host,
                        destination = address,
                        account = account,
                        taskLabel = label,
                        remoteId = remoteId,
                        hostEpoch = hostEpoch,
                        controllerEpoch = controllerEpoch,
                        mode = mode,
                    ),
                    initialDraft = draft,
                    select = false,
                )
                manager.markActive(id)
            }

            manager.selectSession(initialSelected)

            for (stepEl in steps) {
                val step: JsonObject = stepEl.jsonObject
                when (val op = step["op"]!!.jsonPrimitive.content) {
                    "send" -> {
                        val current = manager.snapshot().selectedSessionId!!
                        val res = manager.queueAndSendInput(
                            sessionId = current,
                            text = step["text"]!!.jsonPrimitive.content,
                            entryId = step["id"]!!.jsonPrimitive.content,
                        )
                        assertTrue("Expected Accepted for send in layout $layout", res is SendResult.Accepted)
                    }
                    "preview" -> {
                        val current = manager.snapshot().selectedSessionId!!
                        manager.requestPastePreview(current, step["text"]!!.jsonPrimitive.content)
                    }
                    "request" -> {
                        manager.recordAlert(
                            sessionId = step["session"]!!.jsonPrimitive.content,
                            alertId = step["id"]!!.jsonPrimitive.content,
                        )
                    }
                    "rotate" -> {
                        manager.rotate("landscape")
                    }
                    "cancel" -> {
                        manager.cancelPaste()
                    }
                    else -> fail("Unsupported fixture op: $op")
                }
            }

            val finalState = manager.snapshot()
            assertEquals("layout=$layout", layout, finalState.layout)
            assertEquals("layout=$layout", expected["selected"]!!.jsonPrimitive.content, finalState.selectedSessionId)
            assertEquals("layout=$layout", expected["focus"]!!.jsonPrimitive.content, finalState.focusedSessionId)
            assertNull("layout=$layout preview should be null", finalState.pendingPaste)

            val expectedDrafts = expected["drafts"]!!.jsonObject.mapValues { it.value.jsonPrimitive.content }
            val actualDrafts = finalState.sessions.associate { it.identity.sessionId to it.draft }
            assertEquals("layout=$layout", expectedDrafts, actualDrafts)

            val expectedPending = expected["pending"]!!.jsonObject.mapValues { it.value.jsonPrimitive.content }
            val actualPending = finalState.sessions
                .filter { it.pendingAlertId != null }
                .associate { it.identity.sessionId to it.pendingAlertId!! }
            assertEquals("layout=$layout", expectedPending, actualPending)

            val expectedJournal = expected["journal"]!!.jsonArray.map { entry ->
                val obj = entry.jsonObject
                TerminalJournalEntry(
                    sessionId = obj["session"]!!.jsonPrimitive.content,
                    id = obj["id"]!!.jsonPrimitive.content,
                    kind = obj["kind"]!!.jsonPrimitive.content,
                    text = obj["text"]!!.jsonPrimitive.content,
                )
            }
            assertEquals("layout=$layout", expectedJournal, finalState.journal)
        }
    }

    @Test
    fun duplicateLabelsAndSameHostTerminalsRemainStrictlyIsolated() {
        val manager = TerminalWorkspaceManager()
        val hostABuild1 = identity("A1", "prof-a", "Host A", "Build", destination = "a.example.invalid")
        val hostABuild2 = identity("A2", "prof-a", "Host A", "Build", destination = "a.example.invalid")
        val hostBBuild = identity("B1", "prof-b", "Host B", "Build", destination = "b.example.invalid")

        manager.openSession(hostABuild1, initialDraft = "draft-a1")
        manager.openSession(hostABuild2, initialDraft = "draft-a2")
        manager.openSession(hostBBuild, initialDraft = "draft-b1")
        manager.markActive("A1")
        manager.markActive("A2")
        manager.markActive("B1")

        manager.appendOutput("A1", "alpha-one\n")
        manager.appendOutput("A2", "alpha-two\n")
        manager.appendOutput("B1", "bravo-one\n")
        manager.updateDraft("A1", "edited-a1")
        manager.recordAlert("A2", "alert-a2")

        val state = manager.snapshot()
        val sA1 = state.sessions.first { it.identity.sessionId == "A1" }
        val sA2 = state.sessions.first { it.identity.sessionId == "A2" }
        val sB1 = state.sessions.first { it.identity.sessionId == "B1" }

        assertEquals("Build", sA1.identity.taskLabel)
        assertEquals("Build", sA2.identity.taskLabel)
        assertEquals("Build", sB1.identity.taskLabel)

        assertEquals("alpha-one\n", sA1.buffer.text)
        assertEquals("alpha-two\n", sA2.buffer.text)
        assertEquals("bravo-one\n", sB1.buffer.text)

        assertEquals("edited-a1", sA1.draft)
        assertEquals("draft-a2", sA2.draft)
        assertEquals("draft-b1", sB1.draft)

        assertEquals("B1", state.selectedSessionId)
        assertEquals("alert-a2", sA2.pendingAlertId)
        assertNull(sA1.pendingAlertId)
        assertNull(sB1.pendingAlertId)

        val affected = manager.markProfileDisconnected("prof-a")
        assertEquals(setOf("A1", "A2"), affected.toSet())
        val afterDisconnect = manager.snapshot()
        assertEquals(TerminalStatus.DISCONNECTED, afterDisconnect.sessions.first { it.identity.sessionId == "A1" }.status)
        assertEquals(TerminalStatus.DISCONNECTED, afterDisconnect.sessions.first { it.identity.sessionId == "A2" }.status)
        assertEquals(TerminalStatus.ACTIVE, afterDisconnect.sessions.first { it.identity.sessionId == "B1" }.status)
    }

    @Test
    fun outputFloodOnHostATruncatesWithoutAffectingHostB() {
        val maxBytes = 131_072
        val manager = TerminalWorkspaceManager(maxBytesPerSession = maxBytes, maxLinesPerSession = 1_500)
        manager.openSession(identity("A1", "prof-a", "Host A", "Logs"))
        manager.openSession(identity("B1", "prof-b", "Host B", "Shell"))
        manager.markActive("A1")
        manager.markActive("B1")

        manager.appendOutput("B1", "clean-host-b-line\n")

        val line = "A".repeat(120) + "\n"
        repeat(4_500) {
            manager.appendOutput("A1", line)
        }
        // Total fed: 4500 * 121 = 544,500 bytes (> 512 KiB).

        val state = manager.snapshot()
        val sA1 = state.sessions.first { it.identity.sessionId == "A1" }
        val sB1 = state.sessions.first { it.identity.sessionId == "B1" }

        assertTrue(sA1.buffer.truncated)
        assertTrue(sA1.buffer.droppedBytes > 0L)
        assertTrue(sA1.buffer.droppedLines > 0L)
        assertTrue(sA1.buffer.text.toByteArray(Charsets.UTF_8).size <= maxBytes)

        assertFalse(sB1.buffer.truncated)
        assertEquals(0L, sB1.buffer.droppedBytes)
        assertEquals(0L, sB1.buffer.droppedLines)
        assertEquals("clean-host-b-line\n", sB1.buffer.text)
    }

    @Test
    fun sanitizeTerminalOutputStripsUntrustedOscDcsCsiAndControlSequences() {
        val osc52Bel = "\u001B]52;c;c2VjcmV0\u0007"
        val osc52St = "\u001B]52;p;?\u001B\\"
        val osc8Bel = "\u001B]8;;https://evil.example/click\u0007Safe Label\u001B]8;;\u0007"
        val osc8St = "\u001B]8;id=42;https://phish.example/x\u001B\\Docs\u001B]8;;\u001B\\"
        val csi = "\u001B[31;1mred\u001B[0m"
        val dcs = "\u001BP+q544e\u001B\\"
        val apc = "\u001B_payload\u001B\\"
        val raw = "start\r\n" +
            osc52Bel + osc52St +
            osc8Bel + " " + osc8St + "\n" +
            csi + "\t" + dcs + apc +
            "bare\rreturn\u0000\u0008end"

        val result = sanitizeTerminalOutput(raw)
        assertEquals(2, result.strippedClipboardRequests)
        assertEquals(2, result.strippedLinks)
        assertTrue(result.strippedControlSequences >= 7)

        assertFalse(result.text.contains("evil.example"))
        assertFalse(result.text.contains("phish.example"))
        assertFalse(result.text.contains("c2VjcmV0"))
        assertFalse(result.text.contains('\u001B'))
        assertFalse(result.text.contains('\u0007'))
        assertFalse(result.text.contains('\r'))
        assertEquals("start\nSafe Label Docs\nred\tbarereturnend", result.text)
    }

    @Test
    fun specialKeysAndEncodeCtrlCharProduceStandardAnsiBytes() {
        assertArrayEquals(byteArrayOf(0x09), SpecialKey.TAB.toBytes())
        assertArrayEquals(byteArrayOf(0x03), SpecialKey.CTRL_C.toBytes())
        assertArrayEquals(byteArrayOf(0x04), SpecialKey.CTRL_D.toBytes())
        assertArrayEquals(byteArrayOf(0x1A), SpecialKey.CTRL_Z.toBytes())
        assertArrayEquals(byteArrayOf(0x0C), SpecialKey.CTRL_L.toBytes())
        assertArrayEquals(byteArrayOf(0x1B), SpecialKey.ESC.toBytes())
        assertArrayEquals(byteArrayOf(0x1B, '['.code.toByte(), 'A'.code.toByte()), SpecialKey.UP.toBytes())
        assertArrayEquals(byteArrayOf(0x1B, '['.code.toByte(), 'B'.code.toByte()), SpecialKey.DOWN.toBytes())
        assertArrayEquals(byteArrayOf(0x1B, '['.code.toByte(), 'C'.code.toByte()), SpecialKey.RIGHT.toBytes())
        assertArrayEquals(byteArrayOf(0x1B, '['.code.toByte(), 'D'.code.toByte()), SpecialKey.LEFT.toBytes())
        assertArrayEquals(byteArrayOf(0x1B, '['.code.toByte(), 'H'.code.toByte()), SpecialKey.HOME.toBytes())
        assertArrayEquals(byteArrayOf(0x1B, '['.code.toByte(), 'F'.code.toByte()), SpecialKey.END.toBytes())
        assertArrayEquals(byteArrayOf('\r'.code.toByte()), SpecialKey.ENTER.toBytes())

        assertArrayEquals(byteArrayOf(0x01), encodeCtrlChar('a'))
        assertArrayEquals(byteArrayOf(0x03), encodeCtrlChar('C'))
        assertArrayEquals(byteArrayOf(0x1A), encodeCtrlChar('z'))
        assertArrayEquals(byteArrayOf(0x1B), encodeCtrlChar('['))
        assertArrayEquals(byteArrayOf(0x1C), encodeCtrlChar('\\'))
        assertArrayEquals(byteArrayOf(0x1D), encodeCtrlChar(']'))
        assertArrayEquals(byteArrayOf(0x1E), encodeCtrlChar('^'))
        assertArrayEquals(byteArrayOf(0x1F), encodeCtrlChar('_'))
        assertNull(encodeCtrlChar('1'))
        assertNull(encodeCtrlChar(' '))
    }

    @Test
    fun inputAuthorityAndPendingPasteCannotSurviveDetach() {
        val manager = TerminalWorkspaceManager()
        val target = identity("A1", "prof-a", "Host A", "Build")
        manager.openSession(target)
        manager.markActive("A1")
        assertTrue(manager.isSelectedActive("A1"))
        assertTrue(manager.queueAndSendInput("A1", "synthetic-secret") is SendResult.Accepted)
        assertTrue(manager.snapshot().journal.isEmpty())
        manager.requestPastePreview("A1", "another-secret")
        manager.disconnectSession("A1")
        manager.markActive("A1")
        assertFalse(manager.isSelectedActive("A1"))
        manager.openSession(target)
        manager.markActive("A1")
        assertTrue(manager.confirmPaste("A1") is SendResult.Refused)
        manager.openSession(identity("B1", "prof-b", "Host B", "Build"))
        assertFalse(manager.isSelectedActive("A1"))
    }

    @Test
    fun resizeBackpressureFrozenPasteAndReadOnlyRules() {
        val manager = TerminalWorkspaceManager(maxQueuedBytesPerSession = 100, captureFixtureJournal = true)
        manager.openSession(identity("A1", "prof-a", "Host A", "One"))
        manager.openSession(identity("B1", "prof-b", "Host B", "Two"))
        manager.markActive("A1")
        manager.markActive("B1")

        // Resize coalescing and clamping.
        assertNull(manager.queueResize("missing", 100, 40))
        assertNull(manager.queueResize("B1", 80, 24))
        assertEquals(TerminalSize(500, 200), manager.queueResize("B1", 999, 999))
        assertNull(manager.queueResize("B1", 999, 999))
        assertEquals(TerminalSize(20, 5), manager.queueResize("B1", 1, 1))

        // Backpressure and flush recovery.
        manager.enqueueBytesForTest("B1", 100)
        assertTrue(manager.snapshot().sessions.first { it.identity.sessionId == "B1" }.inputPaused)
        assertEquals(SendResult.QueueFull, manager.queueAndSendInput("B1", "x"))
        assertEquals(SendResult.QueueFull, manager.sendSpecialKey("B1", SpecialKey.CTRL_C))
        manager.markBytesFlushed("B1", 100)
        assertFalse(manager.snapshot().sessions.first { it.identity.sessionId == "B1" }.inputPaused)
        assertTrue(manager.sendSpecialKey("B1", SpecialKey.CTRL_C) is SendResult.Accepted)
        manager.markBytesFlushed("B1", 1)

        // Frozen paste refusal when switching away or calling from another session.
        manager.selectSession("B1")
        manager.requestPastePreview("B1", "line1\nline2")
        assertFalse(manager.snapshot().pendingPaste!!.frozenBySwitch)

        // Calling confirmPaste with wrong session refuses and leaves pendingPaste intact.
        assertTrue(manager.confirmPaste("A1") is SendResult.Refused)
        assertNotNull(manager.snapshot().pendingPaste)

        // Switching to A1 freezes the pending paste targeting B1.
        manager.selectSession("A1")
        assertTrue(manager.snapshot().pendingPaste!!.frozenBySwitch)
        assertTrue(manager.confirmPaste("B1") is SendResult.Refused)
        assertTrue(manager.confirmPaste("A1") is SendResult.Refused)

        // Switching back unfreezes and allows confirming on the original target.
        manager.selectSession("B1")
        assertFalse(manager.snapshot().pendingPaste!!.frozenBySwitch)
        val pasteResult = manager.confirmPaste("B1")
        assertEquals(SendResult.Accepted("line1\nline2".toByteArray(Charsets.UTF_8)), pasteResult)
        assertNull(manager.snapshot().pendingPaste)
        assertEquals("paste", manager.snapshot().journal.last().kind)

        // Read-only refusal when disconnected or ended (no auto-replay).
        manager.disconnectSession("B1", ended = false)
        assertEquals(SendResult.ReadOnly(TerminalStatus.DISCONNECTED), manager.queueAndSendInput("B1", "ls\n"))
        assertEquals(SendResult.ReadOnly(TerminalStatus.DISCONNECTED), manager.sendSpecialKey("B1", SpecialKey.ENTER))
        assertNull(manager.queueResize("B1", 120, 40))

        manager.disconnectSession("A1", ended = true)
        assertEquals(SendResult.ReadOnly(TerminalStatus.ENDED), manager.queueAndSendInput("A1", "pwd\n"))
    }

    @Test
    fun persistedAppStateBackwardCompatibleAndSetSessionLayoutPreservesLiveState() {
        // Legacy v1 payload missing sessionLayout must deserialize cleanly to GROUPED_PANEL.
        val legacyJson = """
            {"schemaVersion":1,"tutorialCompletedOrDismissed":true,"locale":"EN","lockEnabled":false,"lockTimeout":"OFF","completedSetupSteps":["s1"]}
        """.trimIndent()
        val decoded = lenientJson.decodeFromString<PersistedAppState>(legacyJson)
        assertEquals("GROUPED_PANEL", decoded.sessionLayout)

        // Unknown sessionLayout value falls back to GROUPED_PANEL on load.
        val storage = FakeProtectedStorage()
        storage.primary = """
            {"schemaVersion":1,"tutorialCompletedOrDismissed":true,"locale":"EN","lockEnabled":false,"lockTimeout":"OFF","completedSetupSteps":[],"sessionLayout":"UNKNOWN_MODE"}
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val controller = MythenController(VersionedAppStore(storage), clockMs = { 1_000L })
        controller.startFreshOrReopen()
        assertEquals(SessionLayout.GROUPED_PANEL, controller.state.sessionLayout)

        // Live draft and active consent must remain untouched when changing layout.
        controller.updateLiveDraft("keep-this-draft")
        val req = ConsentRequest(
            requestId = "req-1",
            host = "host-a.example.invalid",
            account = "ops",
            destination = "host-a.example.invalid:22",
            operation = "inspect",
            expectedEffect = "Read-only check",
            privilege = "user",
            costNotice = "free",
            maskedArguments = "none",
            recoveryHint = "retry",
            createdAtMs = 1_000L,
            expiresAtMs = 60_000L,
        )
        controller.openConsentPreview(req)
        controller.setSessionLayout(SessionLayout.QUICK_TABS)

        assertEquals(SessionLayout.QUICK_TABS, controller.state.sessionLayout)
        assertEquals("keep-this-draft", controller.state.liveSession.draftText)
        assertEquals("req-1", controller.state.activeConsent?.requestId)

        // Reopen must restore persisted QUICK_TABS.
        val reopened = MythenController(VersionedAppStore(storage), clockMs = { 2_000L })
        reopened.startFreshOrReopen()
        assertEquals(SessionLayout.QUICK_TABS, reopened.state.sessionLayout)
    }

    @Test
    fun defaultOpenTerminalThrowsUnsupportedForLegacyConnections() {
        val fake = object : SshConnection {
            override val active: Boolean = true
            override fun inspect(): HostReport = HostReport("ubuntu", "24.04", "x86_64", "ops", false)
            override fun close() = Unit
        }
        try {
            fake.openTerminal()
            fail("Expected SshFailure(UNSUPPORTED)")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.UNSUPPORTED, failure.reason)
        }
    }

    @Test
    fun clearScreenSequencesResetBufferBoundsAndPreserveCountersAndPostClearPrompt() {
        val cases = listOf(
            "ESC[2J" to "\u001B[2J",
            "ESC[3J" to "\u001B[3J",
            "ESC[H+ESC[2J" to "\u001B[H\u001B[2J",
            "ESC c" to "\u001Bc",
            "C1 CSI 2J" to "\u009B2J",
            "ESC[0;2J" to "\u001B[0;2J",
        )

        for ((name, seq) in cases) {
            val buffer = BoundedTerminalBuffer(maxBytes = 64, maxLines = 3)
            buffer.appendRaw(
                "\u001B]52;c;abcd\u0007" +
                    "\u001B]8;;https://example.invalid\u0007link\u001B]8;;\u0007" +
                    "line1\nline2\nline3\nline4\nline5\n",
            )
            val snapBefore = buffer.snapshot()
            assertTrue("$name expected truncated before clear", snapBefore.truncated)
            assertTrue("$name expected droppedBytes before clear", snapBefore.droppedBytes > 0L)
            assertTrue("$name expected droppedLines before clear", snapBefore.droppedLines > 0L)
            val controlsBefore = snapBefore.strippedControlSequences

            val sanitized = buffer.appendRaw("discarded${seq}prompt$ ")
            assertTrue("$name expected clearScreen=true", sanitized.clearScreen)
            assertEquals("$name expected post-clear prompt only", "prompt$ ", sanitized.text)

            val snapAfter = buffer.snapshot()
            assertEquals("$name buffer text", "prompt$ ", snapAfter.text)
            assertFalse("$name truncated should reset", snapAfter.truncated)
            assertEquals("$name droppedBytes should reset", 0L, snapAfter.droppedBytes)
            assertEquals("$name droppedLines should reset", 0L, snapAfter.droppedLines)
            assertEquals("$name clipboard counter preserved", 1, snapAfter.strippedClipboardRequests)
            assertEquals("$name link counter preserved", 1, snapAfter.strippedLinks)
            assertTrue(
                "$name control counter preserved and incremented",
                snapAfter.strippedControlSequences > controlsBefore,
            )
        }

        // Non-full erase sequences must not trigger clearScreen.
        val partial = sanitizeTerminalOutput("before\u001B[0Jmid\u001B[1Jafter\u001B[?2Jend")
        assertFalse(partial.clearScreen)
        assertEquals("beforemidafterend", partial.text)
    }

    @Test
    fun clearBufferClearsOnlyTargetSession() {
        val manager = TerminalWorkspaceManager(maxBytesPerSession = 64, maxLinesPerSession = 3)
        manager.openSession(identity("A1", "prof-a", "Host A", "One"))
        manager.openSession(identity("B1", "prof-b", "Host B", "Two"))
        manager.markActive("A1")
        manager.markActive("B1")

        manager.appendOutput("A1", "\u001B]52;c;abcd\u0007l1\nl2\nl3\nl4\nl5\n")
        manager.appendOutput("B1", "keep-me\n")

        val stateBefore = manager.snapshot()
        assertTrue(stateBefore.sessions.first { it.identity.sessionId == "A1" }.buffer.truncated)
        assertEquals("keep-me\n", stateBefore.sessions.first { it.identity.sessionId == "B1" }.buffer.text)

        val stateAfter = manager.clearBuffer("A1")
        val a1 = stateAfter.sessions.first { it.identity.sessionId == "A1" }
        val b1 = stateAfter.sessions.first { it.identity.sessionId == "B1" }

        assertEquals("", a1.buffer.text)
        assertFalse(a1.buffer.truncated)
        assertEquals(0L, a1.buffer.droppedBytes)
        assertEquals(0L, a1.buffer.droppedLines)
        assertEquals(1, a1.buffer.strippedClipboardRequests)

        assertEquals("keep-me\n", b1.buffer.text)

        // Missing session id is a safe no-op.
        val unchanged = manager.clearBuffer("missing")
        assertEquals("keep-me\n", unchanged.sessions.first { it.identity.sessionId == "B1" }.buffer.text)
    }

    @Test
    fun vtEmulatorIntegratesWithWorkspaceManagerForTuiModesPasteResizeAndIsolation() {
        val manager = TerminalWorkspaceManager()
        manager.openSession(identity("A1", "prof-a", "Host A", "Codex"), initialSize = TerminalSize(40, 10))
        manager.openSession(identity("B1", "prof-b", "Host B", "Shell"), initialSize = TerminalSize(40, 10))
        manager.markActive("A1")
        manager.markActive("B1")

        manager.appendOutput("A1", "ops@host-a:~$ ")
        manager.appendOutput("B1", "ops@host-b:~$ ")

        // Enter full-screen TUI with DECCKM (?1) and bracketed paste (?2004) on A1 only.
        manager.appendOutput(
            "A1",
            "\u001B[?1049h\u001B[?1h\u001B[?2004h\u001B[1;1H\u001B[36;1m╭─ Codex ─╮\u001B[0m" +
                "\u001B]52;c;c2VjcmV0\u0007\u001B[6n",
        )
        // Stream multi-byte UTF-8 box/emoji bytes split across calls on A1.
        val utf8Bytes = "\u001B[2;1H│ 🚀 Ready │".toByteArray(Charsets.UTF_8)
        manager.appendOutputBytes("A1", utf8Bytes, 0, 7)
        manager.appendOutputBytes("A1", utf8Bytes, 7, utf8Bytes.size - 7)

        // Query traps produce zero outbound response bytes.
        assertEquals(0, manager.drainTerminalResponses("A1").size)

        // SpecialKey.UP honours DECCKM on A1 (ESC O A) while B1 stays normal CSI (ESC [ A).
        assertEquals(
            SendResult.Accepted("\u001BOA".toByteArray(Charsets.US_ASCII)),
            manager.sendSpecialKey("A1", SpecialKey.UP),
        )
        assertEquals(
            SendResult.Accepted("\u001B[A".toByteArray(Charsets.US_ASCII)),
            manager.sendSpecialKey("B1", SpecialKey.UP),
        )

        // Extended TUI keys (PgUp, PgDn, Alt+key, Ctrl+A..Z).
        assertEquals(
            SendResult.Accepted("\u001B[5~".toByteArray(Charsets.US_ASCII)),
            manager.sendVtKey("A1", VtKey.PAGE_UP),
        )
        assertEquals(
            SendResult.Accepted(byteArrayOf(0x1B, 'x'.code.toByte())),
            manager.sendModifiedChar("A1", 'x'.code, VtModifiers.ALT),
        )
        assertEquals(
            SendResult.Accepted(byteArrayOf(0x01)),
            manager.sendModifiedChar("A1", 'a'.code, VtModifiers.CTRL),
        )

        // Confirming paste on A1 wraps in bracketed paste markers and strips embedded ESC[201~.
        manager.selectSession("A1")
        manager.requestPastePreview("A1", "first\u001B[201~\nsecond")
        assertEquals(
            SendResult.Accepted("\u001B[200~first\nsecond\u001B[201~".toByteArray(Charsets.UTF_8)),
            manager.confirmPaste("A1"),
        )

        val snapDuringTui = manager.snapshot()
        val a1Tui = snapDuringTui.sessions.first { it.identity.sessionId == "A1" }
        val b1Shell = snapDuringTui.sessions.first { it.identity.sessionId == "B1" }
        assertTrue(a1Tui.vtSnapshot.alternateScreen)
        assertTrue(a1Tui.vtSnapshot.applicationCursorKeys)
        assertTrue(a1Tui.vtSnapshot.bracketedPaste)
        assertEquals(1, a1Tui.vtSnapshot.strippedClipboardRequests)
        assertEquals("╭─ Codex ─╮\n│ 🚀 Ready │", a1Tui.vtSnapshot.screenText())
        assertFalse(b1Shell.vtSnapshot.alternateScreen)
        assertEquals("ops@host-b:~$", b1Shell.vtSnapshot.screenText())

        // Resize updates VtEmulator dimensions; exiting alternate screen restores primary prompt.
        assertEquals(TerminalSize(60, 18), manager.queueResize("A1", 60, 18))
        manager.appendOutput("A1", "\u001B[?2004l\u001B[?1l\u001B[?1049l")
        val afterExit = manager.snapshot().sessions.first { it.identity.sessionId == "A1" }.vtSnapshot
        assertEquals(60, afterExit.cols)
        assertEquals(18, afterExit.rows)
        assertFalse(afterExit.alternateScreen)
        assertEquals("ops@host-a:~$", afterExit.screenText())

        // clearBuffer blanks primary vtSnapshot and preserves SEC-007 clipboard counters.
        val afterClear = manager.clearBuffer("A1").sessions.first { it.identity.sessionId == "A1" }.vtSnapshot
        assertEquals("", afterClear.screenText())
        assertEquals(1, afterClear.strippedClipboardRequests)
    }
}
