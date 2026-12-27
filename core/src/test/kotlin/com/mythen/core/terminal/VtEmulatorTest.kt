package com.mythen.core.terminal

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VtEmulatorTest {
    private fun assertWideInvariants(snapshot: VtSnapshot) {
        for ((rowIndex, line) in snapshot.lines.withIndex()) {
            assertEquals("row $rowIndex col count", snapshot.cols, line.cells.size)
            var col = 0
            while (col < line.cells.size) {
                val cell = line.cells[col]
                when (cell.width) {
                    1 -> {
                        assertFalse("row $rowIndex col $col should not be continuation", cell.isContinuation)
                        col += 1
                    }
                    2 -> {
                        assertTrue("row $rowIndex col $col wide cell at edge", col + 1 < line.cells.size)
                        val next = line.cells[col + 1]
                        assertEquals("row $rowIndex col ${col + 1} continuation width", 0, next.width)
                        assertEquals("row $rowIndex col ${col + 1} continuation text", "", next.text)
                        assertTrue(next.isContinuation)
                        col += 2
                    }
                    else -> throw AssertionError("Orphan continuation cell at row=$rowIndex col=$col")
                }
            }
        }
    }

    @Test
    fun alternateScreenEnterAndExitRestoresPrimaryPromptScrollbackAndCursor() {
        val vt = VtEmulator(cols = 40, rows = 8)
        for (i in 1..12) {
            vt.feed("history-line-$i\r\n")
        }
        val promptStyle = VtStyle(foreground = VtColor.Indexed(2), bold = true)
        vt.feed("\u001B[32;1mops@vps:~/repo$ \u001B[0m")

        val beforeAlt = vt.snapshot()
        assertFalse(beforeAlt.alternateScreen)
        assertEquals(5, beforeAlt.scrollback.size)
        assertEquals("history-line-1", beforeAlt.scrollback.first().trimmedText())
        assertEquals("history-line-5", beforeAlt.scrollback.last().trimmedText())
        assertEquals(7, beforeAlt.cursorRow)
        assertEquals(16, beforeAlt.cursorCol)
        assertEquals(promptStyle, beforeAlt.cellAt(7, 0).style)

        // Enter DECSET 1049 full-screen TUI, change margins, use ESC 7/8 inside TUI, scroll heavily.
        vt.feed("\u001B[?1049h\u001B[?25l")
        val inAltBlank = vt.snapshot()
        assertTrue(inAltBlank.alternateScreen)
        assertFalse(inAltBlank.cursorVisible)
        assertEquals("", inAltBlank.screenText())
        assertEquals(0, inAltBlank.cursorRow)
        assertEquals(0, inAltBlank.cursorCol)

        vt.feed("\u001B[1;1HCODEX TUI HEADER")
        vt.feed("\u001B[2;7r\u001B[2;1H")
        vt.feed("\u001B7saved-in-alt\u001B[4;5Hmoved\u001B8")
        repeat(30) { idx ->
            vt.feed("alt-scroll-$idx\r\n")
        }
        val inAltPopulated = vt.snapshot()
        assertEquals("CODEX TUI HEADER", inAltPopulated.lines[0].trimmedText())
        // Alternate screen scrolling must never pollute primary scrollback.
        assertEquals(5, inAltPopulated.scrollback.size)

        // Exit DECSET 1049 without manually resetting margins; primary state must restore cleanly.
        vt.feed("\u001B[?25h\u001B[?1049l")
        val restored = vt.snapshot()
        assertFalse(restored.alternateScreen)
        assertTrue(restored.cursorVisible)
        assertEquals(5, restored.scrollback.size)
        assertEquals("history-line-6", restored.lines[0].trimmedText())
        assertEquals("ops@vps:~/repo$", restored.lines[7].trimmedText())
        assertEquals(7, restored.cursorRow)
        assertEquals(16, restored.cursorCol)
        assertEquals(0, restored.scrollTop)
        assertEquals(7, restored.scrollBottom)
        assertEquals(promptStyle, restored.cellAt(7, 0).style)

        // Typing after TUI exit continues right after the restored prompt.
        vt.feed("git status")
        assertEquals("ops@vps:~/repo$ git status", vt.snapshot().lines[7].trimmedText())

        // Classic DECSET 47 + ESC 7/8 and DECSET 1047 also isolate and clear alternate buffer.
        vt.feed("\u001B7\u001B[?47h\u001B[H\u001B[2Jlegacy-alt\u001B[?47l\u001B8")
        assertEquals("ops@vps:~/repo$ git status", vt.snapshot().lines[7].trimmedText())

        vt.feed("\u001B[?1047h\u001B[Htemp-1047\u001B[?1047l")
        assertFalse(vt.snapshot().alternateScreen)
        assertEquals("ops@vps:~/repo$ git status", vt.snapshot().lines[7].trimmedText())
        vt.feed("\u001B[?47h")
        assertEquals("", vt.snapshot().screenText())
        vt.feed("\u001B[?47l")
    }

    @Test
    fun rendersCodexAndTmuxBoxDrawingFullScreenFrameWithSplitPanes() {
        val cols = 30
        val rows = 8
        val vt = VtEmulator(cols = cols, rows = rows)

        // Enter alternate screen, hide cursor, disable autowrap while painting borders.
        vt.feed("\u001B[?1049h\u001B[?25l\u001B[?7l")
        vt.feed("\u001B[1;1H╭──────────────┬─────────────╮")
        for (r in 2..6) {
            vt.feed("\u001B[$r;1H│              │             │")
        }
        vt.feed("\u001B[7;1H╰──────────────┴─────────────╯")
        vt.feed("\u001B[8;1H\u001B[7m [0] 0:codex*  1:shell-       \u001B[27m")

        // Populate left pane (Codex chat) and right pane (diff/status) using CUP and ECH.
        vt.feed("\u001B[2;3H\u001B[1m⠋ Codex CLI\u001B[0m")
        vt.feed("\u001B[3;3H> Edit file")
        vt.feed("\u001B[4;3H  ████░░ 67%")
        // DEC Special Graphics ACS box inside right pane.
        vt.feed("\u001B[2;18H\u001B(0lqqqk\u001B(B")
        vt.feed("\u001B[3;18H\u001B(0x\u001B(BOK!\u001B(0x\u001B(B")
        vt.feed("\u001B[4;18H\u001B(0mqqqj\u001B(B")

        // Update interior text using ECH, ICH and DCH without breaking outer box borders.
        vt.feed("\u001B[3;5H\u001B[9XPlan")
        vt.feed("\u001B[3;5H\u001B[2@+ ")
        vt.feed("\u001B[3;15H\u001B[2P\u001B[2;16H│\u001B[3;16H│\u001B[3;30H│")

        val snap = vt.snapshot()
        assertTrue(snap.alternateScreen)
        assertFalse(snap.cursorVisible)
        assertFalse(snap.autoWrap)
        assertWideInvariants(snap)

        assertEquals("╭──────────────┬─────────────╮", snap.lines[0].text)
        assertEquals("│ ⠋ Codex CLI  │ ┌───┐       │", snap.lines[1].text)
        assertEquals("│ > + Plan     │ │OK!│       │", snap.lines[2].text)
        assertEquals("│   ████░░ 67% │ └───┘       │", snap.lines[3].text)
        assertEquals("╰──────────────┴─────────────╯", snap.lines[6].text)
        assertEquals(" [0] 0:codex*  1:shell-", snap.lines[7].trimmedText())
        assertTrue("tmux bar uses inverse video", snap.cellAt(7, 1).style.inverse)
        assertTrue("codex title is bold", snap.cellAt(1, 4).style.bold)
    }

    @Test
    fun decstbmScrollMarginsKeepHeaderAndStatusBarPinnedAcrossScrollAndCursorOps() {
        val vt = VtEmulator(cols = 24, rows = 6)
        vt.feed("\u001B[?1049h")
        vt.feed("\u001B[1;1H== HEADER BAR ==")
        vt.feed("\u001B[6;1H-- PINNED STATUS --")
        vt.feed("\u001B[2;5r") // Scroll region is rows 2..5 (0-indexed 1..4).

        vt.feed("\u001B[2;1Hrow-a\r\nrow-b\r\nrow-c\r\nrow-d")
        // Trigger scroll up via LF at bottom margin, then explicit SU (CSI S) and IND (ESC D).
        vt.feed("\r\nrow-e")
        vt.feed("\u001B[1S\u001B[5;1Hrow-f")
        vt.feed("\u001BD\u001B[5;1Hrow-g")

        val afterUp = vt.snapshot()
        assertEquals("== HEADER BAR ==", afterUp.lines[0].trimmedText())
        assertEquals("row-d", afterUp.lines[1].trimmedText())
        assertEquals("row-e", afterUp.lines[2].trimmedText())
        assertEquals("row-f", afterUp.lines[3].trimmedText())
        assertEquals("row-g", afterUp.lines[4].trimmedText())
        assertEquals("-- PINNED STATUS --", afterUp.lines[5].trimmedText())

        // Reverse index (ESC M) at top margin and SD (CSI T) scroll region down without touching bars.
        vt.feed("\u001B[2;1H\u001BMtop-1")
        vt.feed("\u001B[1T\u001B[2;1Htop-0")
        val afterDown = vt.snapshot()
        assertEquals("== HEADER BAR ==", afterDown.lines[0].trimmedText())
        assertEquals("top-0", afterDown.lines[1].trimmedText())
        assertEquals("top-1", afterDown.lines[2].trimmedText())
        assertEquals("row-d", afterDown.lines[3].trimmedText())
        assertEquals("row-e", afterDown.lines[4].trimmedText())
        assertEquals("-- PINNED STATUS --", afterDown.lines[5].trimmedText())

        // Insert line (IL) and delete line (DL) inside margins leave header and status bar intact.
        vt.feed("\u001B[3;1H\u001B[1Linserted")
        assertEquals("inserted", vt.snapshot().lines[2].trimmedText())
        assertEquals("-- PINNED STATUS --", vt.snapshot().lines[5].trimmedText())
        vt.feed("\u001B[3;1H\u001B[1M")
        assertEquals("top-1", vt.snapshot().lines[2].trimmedText())
        assertEquals("-- PINNED STATUS --", vt.snapshot().lines[5].trimmedText())

        // Cursor movement commands: CNL (E), CPL (F), CHA (G), VPA (d), CSI s/u, TAB, BS, NEL (ESC E).
        vt.feed("\u001B[r\u001B[2J\u001B[1;1H")
        vt.feed("a\tb\u0008B")
        assertEquals('a', vt.snapshot().lines[0].cells[0].text[0])
        assertEquals('B', vt.snapshot().lines[0].cells[8].text[0])
        vt.feed("\u001B[2EX\u001B[1FY\u001B[10GZ\u001B[5d\u001B[3GW\u001B[s\u001B[1;1H!\u001B[u?\u001BEN")
        val moved = vt.snapshot()
        assertEquals("!", moved.cellAt(0, 0).text)
        assertEquals("Y", moved.cellAt(1, 0).text)
        assertEquals("Z", moved.cellAt(1, 9).text)
        assertEquals("X", moved.cellAt(2, 0).text)
        assertEquals("W", moved.cellAt(4, 2).text)
        assertEquals("?", moved.cellAt(4, 3).text)
        assertEquals("N", moved.cellAt(5, 0).text)
    }

    @Test
    fun scrollbackRingBufferCapsAtTwoThousandLinesAndTracksDrops() {
        val vt = VtEmulator(cols = 32, rows = 10)
        assertEquals(2_000, vt.scrollbackLimit)

        for (i in 1..2_510) {
            vt.feed("log-entry-$i\r\n")
        }
        // 2510 lines followed by CRLF put cursor on row 9 (line 2511 blank); 2501 lines scrolled off.
        val snap = vt.snapshot()
        assertEquals(2_000, snap.scrollback.size)
        assertTrue(snap.truncated)
        assertEquals(501L, snap.droppedLines)
        assertTrue(snap.droppedBytes > 501L * 10L)
        assertEquals("log-entry-502", snap.scrollback.first().trimmedText())
        assertEquals("log-entry-2501", snap.scrollback.last().trimmedText())
        assertEquals("log-entry-2502", snap.lines[0].trimmedText())
        assertEquals("log-entry-2510", snap.lines[8].trimmedText())

        // CSI 3 J clears scrollback and resets truncation metrics while keeping active screen lines.
        vt.feed("\u001B[3J")
        val afterClearScrollback = vt.snapshot()
        assertTrue(afterClearScrollback.scrollback.isEmpty())
        assertFalse(afterClearScrollback.truncated)
        assertEquals(0L, afterClearScrollback.droppedLines)
        assertEquals(0L, afterClearScrollback.droppedBytes)
        assertEquals("log-entry-2502", afterClearScrollback.lines[0].trimmedText())
    }

    @Test
    fun sgrParsesAnsi16Xterm256TrueColorAndTextAttributes() {
        val vt = VtEmulator(cols = 40, rows = 4)
        vt.feed("\u001B[31;44;1;2;3;4;7mA")
        vt.feed("\u001B[22;23;24;27;92;100mB")
        vt.feed("\u001B[38;5;208;48;5;236mC")
        vt.feed("\u001B[38:5:45;48:5:17mD")
        vt.feed("\u001B[38;2;12;34;56;48;2;210;180;140mE")
        vt.feed("\u001B[38:2::99:188:77;48:2:1:2:3mF")
        vt.feed("\u001B[39;49mG\u001B[mH")

        val snap = vt.snapshot()
        val a = snap.cellAt(0, 0).style
        assertEquals(VtColor.Indexed(1), a.foreground)
        assertEquals(VtColor.Indexed(4), a.background)
        assertTrue((a.foreground as VtColor.Indexed).isAnsi16)
        assertTrue(a.bold && a.dim && a.italic && a.underline && a.inverse)

        val b = snap.cellAt(0, 1).style
        assertEquals(VtColor.Indexed(10), b.foreground)
        assertEquals(VtColor.Indexed(8), b.background)
        assertFalse(b.bold || b.dim || b.italic || b.underline || b.inverse)

        val c = snap.cellAt(0, 2).style
        assertEquals(VtColor.Indexed(208), c.foreground)
        assertEquals(VtColor.Indexed(236), c.background)
        assertFalse((c.foreground as VtColor.Indexed).isAnsi16)

        val d = snap.cellAt(0, 3).style
        assertEquals(VtColor.Indexed(45), d.foreground)
        assertEquals(VtColor.Indexed(17), d.background)

        val e = snap.cellAt(0, 4).style
        assertEquals(VtColor.Rgb(12, 34, 56), e.foreground)
        assertEquals(VtColor.Rgb(210, 180, 140), e.background)

        val f = snap.cellAt(0, 5).style
        assertEquals(VtColor.Rgb(99, 188, 77), f.foreground)
        assertEquals(VtColor.Rgb(1, 2, 3), f.background)

        assertEquals(VtStyle.DEFAULT, snap.cellAt(0, 6).style)
        assertEquals(VtStyle.DEFAULT, snap.cellAt(0, 7).style)
    }

    @Test
    fun decckmBracketedPasteAltCtrlAndNavigationKeysEncodeProperly() {
        val vt = VtEmulator(cols = 80, rows = 24)

        // Normal cursor mode (DECCKM off).
        assertFalse(vt.applicationCursorKeys)
        assertArrayEquals("\u001B[A".toByteArray(), vt.encodeKey(VtKey.UP))
        assertArrayEquals("\u001B[B".toByteArray(), vt.encodeKey(VtKey.DOWN))
        assertArrayEquals("\u001B[C".toByteArray(), vt.encodeKey(VtKey.RIGHT))
        assertArrayEquals("\u001B[D".toByteArray(), vt.encodeKey(VtKey.LEFT))
        assertArrayEquals("\u001B[H".toByteArray(), vt.encodeKey(VtKey.HOME))
        assertArrayEquals("\u001B[F".toByteArray(), vt.encodeKey(VtKey.END))
        assertArrayEquals("\u001B[5~".toByteArray(), vt.encodeKey(VtKey.PAGE_UP))
        assertArrayEquals("\u001B[6~".toByteArray(), vt.encodeKey(VtKey.PAGE_DOWN))

        // Enable Application Cursor Keys (DECSET ?1).
        vt.feed("\u001B[?1h")
        assertTrue(vt.applicationCursorKeys)
        assertArrayEquals("\u001BOA".toByteArray(), vt.encodeKey(VtKey.UP))
        assertArrayEquals("\u001BOB".toByteArray(), vt.encodeKey(VtKey.DOWN))
        assertArrayEquals("\u001BOC".toByteArray(), vt.encodeKey(VtKey.RIGHT))
        assertArrayEquals("\u001BOD".toByteArray(), vt.encodeKey(VtKey.LEFT))
        assertArrayEquals("\u001BOH".toByteArray(), vt.encodeKey(VtKey.HOME))
        assertArrayEquals("\u001BOF".toByteArray(), vt.encodeKey(VtKey.END))
        assertArrayEquals("\u001BOA".toByteArray(), vt.encodeSpecialKey(SpecialKey.UP))
        // Modified cursor keys still use CSI 1;mod final even when DECCKM is enabled.
        assertArrayEquals("\u001B[1;3C".toByteArray(), vt.encodeKey(VtKey.RIGHT, VtModifiers.ALT))
        assertArrayEquals("\u001B[1;5A".toByteArray(), vt.encodeKey(VtKey.UP, VtModifiers.CTRL))

        vt.feed("\u001B[?1l")
        assertFalse(vt.applicationCursorKeys)
        assertArrayEquals("\u001B[A".toByteArray(), vt.encodeSpecialKey(SpecialKey.UP))

        // Ctrl+A..Z and Alt+key.
        for (offset in 0 until 26) {
            val lower = ('a'.code + offset).toChar()
            val upper = ('A'.code + offset).toChar()
            val expected = byteArrayOf((offset + 1).toByte())
            assertArrayEquals(expected, vt.encodeCtrl(lower))
            assertArrayEquals(expected, vt.encodeCtrl(upper))
        }
        assertArrayEquals(byteArrayOf(0x1B, 'b'.code.toByte()), vt.encodeAlt('b'))
        assertArrayEquals(byteArrayOf(0x1B, 'f'.code.toByte()), vt.encodeAlt('f'))
        assertArrayEquals(byteArrayOf(0x1B, '.'.code.toByte()), encodeAltChar('.'))
        assertArrayEquals(byteArrayOf(0x1B, 0x03), vt.encodeChar('c'.code, VtModifiers(alt = true, ctrl = true)))
        assertArrayEquals("\u001B[Z".toByteArray(), vt.encodeKey(VtKey.TAB, VtModifiers.SHIFT))

        // Bracketed Paste (DECSET ?2004) including breakout-sequence sanitization.
        assertFalse(vt.bracketedPaste)
        assertArrayEquals("echo hi\n".toByteArray(), vt.encodePaste("echo hi\n"))

        vt.feed("\u001B[?2004h")
        assertTrue(vt.bracketedPaste)
        assertArrayEquals("\u001B[200~multi\nline\u001B[201~".toByteArray(), vt.encodePaste("multi\nline"))

        val breakoutAttempt = "safe\u001B[201~;rm -rf /\u001B[20\u001B[201~1~\u009B201~end"
        val encoded = vt.encodePaste(breakoutAttempt).toString(Charsets.UTF_8)
        assertTrue(encoded.startsWith("\u001B[200~"))
        assertTrue(encoded.endsWith("\u001B[201~"))
        val inner = encoded.removePrefix("\u001B[200~").removeSuffix("\u001B[201~")
        assertFalse(inner.contains("\u001B[201~"))
        assertFalse(inner.contains("\u001B[200~"))
        assertFalse(inner.contains("\u009B201~"))

        vt.feed("\u001B[?2004l")
        assertFalse(vt.bracketedPaste)
        assertArrayEquals("plain".toByteArray(), vt.encodePaste("plain"))
    }

    @Test
    fun streamingSplitEscapeSequencesAndUtf8AcrossSingleByteAndSurrogateChunksMatchWholeFeed() {
        val payload = buildString {
            append("\u001B[?1049h\u001B[?1h\u001B[?2004h")
            append("\u001B[1;1H\u001B[38;2;255;140;0;1m╭─ Codex 日本語 🚀 ─╮\u001B[0m")
            append("\u001B]52;c;c2VjcmV0\u001B\\")
            append("\u001B]8;id=link-1;https://evil.example/auto\u001B\\\u001B[2;3HInert Docs\u001B]8;;\u001B\\")
            append("\u001BPtmux;\u001B\u001B]52;c;dG11eA==\u0007\u001B\\")
            append("\u001B[3;3H\u001B[48;5;235m中文👨‍💻テスト✅\u001B[0m")
        }

        val whole = VtEmulator(cols = 32, rows = 6)
        whole.feed(payload)
        val expected = whole.snapshot()

        // Feed 1 UTF-8 byte at a time (splits every multi-byte UTF-8 char, CSI param, and ESC \ ST).
        val bySingleByte = VtEmulator(cols = 32, rows = 6)
        val utf8 = payload.toByteArray(Charsets.UTF_8)
        for (i in utf8.indices) {
            bySingleByte.feedBytes(utf8, i, 1)
        }
        assertEquals(expected, bySingleByte.snapshot())

        // Feed varying prime-sized byte chunks (3, 5, 7 bytes).
        val byPrimeChunks = VtEmulator(cols = 32, rows = 6)
        val sizes = intArrayOf(1, 2, 3, 5, 7)
        var pos = 0
        var step = 0
        while (pos < utf8.size) {
            val len = sizes[step % sizes.size].coerceAtMost(utf8.size - pos)
            byPrimeChunks.feedBytes(utf8, pos, len)
            pos += len
            step++
        }
        assertEquals(expected, byPrimeChunks.snapshot())

        // Feed 1 UTF-16 Char at a time (splits surrogate pairs for 🚀 and 👨‍💻 across calls).
        val bySingleChar = VtEmulator(cols = 32, rows = 6)
        for (ch in payload) {
            bySingleChar.feed(ch.toString())
        }
        assertEquals(expected, bySingleChar.snapshot())
    }

    @Test
    fun wideCjkAndEmojiWrapAndOverwriteMaintainCellWidthInvariants() {
        val vt = VtEmulator(cols = 7, rows = 4)
        // Three wide chars take cols 0..5; fourth wide char cannot fit at col 6 and must wrap cleanly.
        vt.feed("日本語🚀!")
        val snap1 = vt.snapshot()
        assertWideInvariants(snap1)
        assertEquals("日本語 ", snap1.lines[0].text)
        assertEquals(2, snap1.cellAt(0, 0).width)
        assertTrue(snap1.cellAt(0, 1).isContinuation)
        assertEquals(" ", snap1.cellAt(0, 6).text)
        assertTrue(snap1.lines[0].wrapped)
        assertEquals("🚀!", snap1.lines[1].trimmedText())
        assertEquals(2, snap1.cellAt(1, 0).width)
        assertTrue(snap1.cellAt(1, 1).isContinuation)
        assertEquals("!", snap1.cellAt(1, 2).text)

        // Overwrite trailing half of '日' (col 1) with narrow 'X': col 0 must become blank space.
        vt.feed("\u001B[1;2HX")
        val snap2 = vt.snapshot()
        assertWideInvariants(snap2)
        assertEquals(" X本語", snap2.lines[0].trimmedText())

        // Overwrite leading half of '本' (col 2) with narrow 'Y': col 3 continuation must clear.
        vt.feed("\u001B[1;3HY")
        val snap3 = vt.snapshot()
        assertWideInvariants(snap3)
        assertEquals(" XY 語", snap3.lines[0].trimmedText())

        // Overwrite across two wide characters with another wide character.
        vt.feed("\u001B[3;1H漢字テスト\u001B[3;2H✅")
        assertWideInvariants(vt.snapshot())
        assertEquals(" ✅ テ", vt.snapshot().lines[2].trimmedText())
        assertEquals("スト", vt.snapshot().lines[3].trimmedText())
    }

    @Test
    fun sec007StripsOsc52Osc8UnsafeStringsAndNeutralizesQueryTrapsInsideTuiFrames() {
        val vt = VtEmulator(cols = 40, rows = 6)
        vt.feed("\u001B[?1049h\u001B[1;1H┌─ Secure TUI ─┐")

        // OSC 52 write (BEL), OSC 52 read trap (ST), and tmux DCS passthrough OSC 52.
        vt.feed("\u001B]52;c;c2VjcmV0LWNsaXBib2FyZA==\u0007")
        vt.feed("\u001B]52;p;?\u001B\\")
        vt.feed("\u001BPtmux;\u001B\u001B]52;c;dG11eC1jbGlw\u0007\u001B\\")

        // OSC 8 auto-launch links (https, intent, javascript) must keep inert text only.
        vt.feed("\u001B[2;1H│ ")
        vt.feed("\u001B]8;;https://phish.example/steal\u0007Approve\u001B]8;;\u0007 ")
        vt.feed("\u001B]8;id=9;intent:// host/#Intent;end\u001B\\View\u001B]8;;\u001B\\ │")

        // Unsafe DCS, APC, PM, SOS payloads and terminal query traps.
        vt.feed("\u001BP\$q\"p\u001B\\") // DECRQSS
        vt.feed("\u001BP+q544e\u001B\\") // XTGETTCAP
        vt.feed("\u001B_Gf=100;AAAA\u001B\\") // Kitty graphics APC
        vt.feed("\u001B^private-msg\u001B\\") // PM
        vt.feed("\u001BXsos-payload\u001B\\") // SOS
        vt.feed("\u0005\u001B[c\u001B[>c\u001B[=c\u001B[5n\u001B[6n\u001B[?6n\u001B[>q\u001B[21t\u001B[?1\$p")
        vt.feed("\u001B]10;?\u0007\u001B]11;?\u001B\\")
        vt.feed("\u001B[3;1H└──────────────┘")

        // Zero response bytes may be queued or emitted for any untrusted query trap.
        assertFalse(vt.hasPendingResponses)
        assertEquals(0, vt.drainResponses().size)

        val snap = vt.snapshot()
        assertEquals(3, snap.strippedClipboardRequests)
        assertEquals(2, snap.strippedLinks)
        assertTrue("expected all query traps ignored", snap.ignoredQueries >= 14)
        assertEquals(0, snap.answeredQueries)

        val rendered = snap.screenText()
        assertFalse(rendered.contains("phish.example"))
        assertFalse(rendered.contains("intent://"))
        assertFalse(rendered.contains("c2VjcmV0"))
        assertFalse(rendered.contains("dG11eC1jbGlw"))
        assertFalse(rendered.contains("private-msg"))
        assertFalse(rendered.contains("sos-payload"))
        assertEquals("┌─ Secure TUI ─┐\n│ Approve View │\n└──────────────┘", rendered)
    }
}
