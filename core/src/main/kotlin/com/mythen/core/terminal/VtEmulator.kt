package com.mythen.core.terminal

/**
 * Cell colour. [Indexed] covers the 16 ANSI colours (0..15) and the xterm 256 colour cube (16..255).
 */
sealed class VtColor {
    data object Default : VtColor()

    data class Indexed(val index: Int) : VtColor() {
        init {
            require(index in 0..255) { "index must be in 0..255" }
        }

        val isAnsi16: Boolean
            get() = index < 16
    }

    data class Rgb(val red: Int, val green: Int, val blue: Int) : VtColor() {
        init {
            require(red in 0..255 && green in 0..255 && blue in 0..255) { "rgb components must be in 0..255" }
        }
    }
}

data class VtStyle(
    val foreground: VtColor = VtColor.Default,
    val background: VtColor = VtColor.Default,
    val bold: Boolean = false,
    val dim: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val inverse: Boolean = false,
    val invisible: Boolean = false,
    val strikethrough: Boolean = false,
) {
    companion object {
        val DEFAULT = VtStyle()
    }
}

/**
 * One screen cell. [width] is 1 for normal glyphs, 2 for the leading half of a wide glyph and 0 for
 * the trailing continuation half of a wide glyph (whose [text] is empty).
 */
data class VtCell(
    val text: String,
    val style: VtStyle = VtStyle.DEFAULT,
    val width: Int = 1,
) {
    val isContinuation: Boolean
        get() = width == 0

    companion object {
        val BLANK = VtCell(" ", VtStyle.DEFAULT, 1)
    }
}

data class VtLine(
    val cells: List<VtCell>,
    val wrapped: Boolean = false,
) {
    val text: String
        get() {
            val sb = StringBuilder(cells.size)
            for (cell in cells) sb.append(cell.text)
            return sb.toString()
        }

    fun trimmedText(): String = text.trimEnd()
}

/**
 * Immutable styled view of a [VtEmulator]. [lines] is the active screen (primary or alternate);
 * [scrollback] holds primary screen history, oldest first. All content is inert display data.
 */
data class VtSnapshot(
    val cols: Int,
    val rows: Int,
    val lines: List<VtLine>,
    val scrollback: List<VtLine>,
    val cursorRow: Int,
    val cursorCol: Int,
    val cursorVisible: Boolean,
    val cursorShape: Int,
    val alternateScreen: Boolean,
    val applicationCursorKeys: Boolean,
    val applicationKeypad: Boolean,
    val bracketedPaste: Boolean,
    val autoWrap: Boolean,
    val originMode: Boolean,
    val insertMode: Boolean,
    val scrollTop: Int,
    val scrollBottom: Int,
    val mouseTracking: Int,
    val mouseEncoding: Int,
    val focusEvents: Boolean,
    val scrollbackLimit: Int,
    val droppedLines: Long,
    val droppedBytes: Long,
    val truncated: Boolean,
    val strippedClipboardRequests: Int,
    val strippedLinks: Int,
    val strippedControlSequences: Int,
    val ignoredQueries: Int,
    val answeredQueries: Int,
    val bellCount: Int,
) {
    /** Visible screen as plain text, trailing spaces trimmed per line, trailing blank lines removed. */
    fun screenText(): String = lines.joinToString("\n") { it.trimmedText() }.trimEnd('\n')

    fun scrollbackText(): String = scrollback.joinToString("\n") { it.trimmedText() }

    fun cellAt(row: Int, col: Int): VtCell = lines[row].cells[col]

    companion object {
        fun empty(cols: Int = 80, rows: Int = 24): VtSnapshot =
            VtEmulator(cols.coerceAtLeast(2), rows.coerceAtLeast(1)).snapshot()
    }
}

enum class VtKey {
    UP,
    DOWN,
    LEFT,
    RIGHT,
    HOME,
    END,
    PAGE_UP,
    PAGE_DOWN,
    INSERT,
    DELETE,
    ESC,
    TAB,
    BACK_TAB,
    ENTER,
    BACKSPACE,
    F1,
    F2,
    F3,
    F4,
    F5,
    F6,
    F7,
    F8,
    F9,
    F10,
    F11,
    F12,
}

data class VtModifiers(
    val shift: Boolean = false,
    val alt: Boolean = false,
    val ctrl: Boolean = false,
) {
    val isNone: Boolean
        get() = !shift && !alt && !ctrl

    /** xterm modifier parameter: 1 + shift(1) + alt(2) + ctrl(4). */
    val xtermParam: Int
        get() = 1 + (if (shift) 1 else 0) + (if (alt) 2 else 0) + (if (ctrl) 4 else 0)

    fun label(): String = buildString {
        if (ctrl) append("CTRL+")
        if (alt) append("ALT+")
        if (shift) append("SHIFT+")
    }

    companion object {
        val NONE = VtModifiers()
        val ALT = VtModifiers(alt = true)
        val CTRL = VtModifiers(ctrl = true)
        val SHIFT = VtModifiers(shift = true)
    }
}

/**
 * Pure Kotlin VT100/xterm screen emulator for full-screen TUIs (SEC-004, SEC-007).
 *
 * Security properties:
 * - OSC 52 clipboard reads and writes are stripped and counted. No clipboard is ever touched.
 * - OSC 8 hyperlink URIs are stripped and counted. Only the inert display text is kept.
 * - DCS, APC, PM and SOS strings are consumed and discarded; their payload never reaches the screen.
 * - Query traps that could leak host or attacker controlled data (title reports, DECRQSS,
 *   XTGETTCAP, DA3 unit id, ENQ answerback, window reports, DECRQCRA, DA/DSR/CPR) are ignored and
 *   counted by default so untrusted output cannot inject bytes back into the remote input stream.
 *   Fixed, host-independent replies (DA1, DA2, DSR status, cursor position) are queued only when
 *   [answerSafeQueries] is explicitly enabled, bounded by [MAX_PENDING_RESPONSE_CHARS].
 * - Every parser buffer is bounded. Partial UTF-8 and partial escape sequences survive chunk boundaries.
 *
 * Not thread safe. Callers serialize access (the workspace manager holds its own lock).
 */
class VtEmulator(
    cols: Int = 80,
    rows: Int = 24,
    val scrollbackLimit: Int = DEFAULT_SCROLLBACK_LINES,
    private val answerSafeQueries: Boolean = false,
) {
    init {
        require(cols >= 2) { "cols must be at least 2" }
        require(rows >= 1) { "rows must be at least 1" }
        require(scrollbackLimit >= 0) { "scrollbackLimit must not be negative" }
    }

    private class Row(var cells: Array<VtCell>) {
        var wrapped: Boolean = false
        private var cache: VtLine? = null

        fun touch() {
            cache = null
        }

        fun toLine(): VtLine = cache ?: VtLine(cells.toList(), wrapped).also { cache = it }
    }

    private data class SavedCursor(
        val row: Int,
        val col: Int,
        val pen: VtStyle,
        val originMode: Boolean,
        val autoWrap: Boolean,
        val wrapPending: Boolean,
        val g0: Int,
        val g1: Int,
        val activeCharset: Int,
    )

    private enum class State {
        GROUND,
        ESCAPE,
        ESCAPE_INTERMEDIATE,
        CSI,
        CSI_IGNORE,
        OSC,
        OSC_ESC,
        STRING,
        STRING_ESC,
    }

    private enum class StringKind { DCS, SOS, PM, APC }

    var cols: Int = cols
        private set
    var rows: Int = rows
        private set

    private var primary = ArrayList<Row>(rows)
    private var alternate = ArrayList<Row>(rows)
    private var usingAlternate = false
    private val screen: ArrayList<Row>
        get() = if (usingAlternate) alternate else primary

    private val scrollback = ArrayDeque<VtLine>()

    var droppedLines: Long = 0L
        private set
    var droppedBytes: Long = 0L
        private set
    var truncated: Boolean = false
        private set

    var cursorRow: Int = 0
        private set
    var cursorCol: Int = 0
        private set
    private var wrapPending = false
    private var pen: VtStyle = VtStyle.DEFAULT
    private var scrollTop = 0
    private var scrollBottom = rows - 1
    private var savedPrimaryScrollTop = 0
    private var savedPrimaryScrollBottom = rows - 1

    var cursorVisible: Boolean = true
        private set
    var applicationCursorKeys: Boolean = false
        private set
    var applicationKeypad: Boolean = false
        private set
    var bracketedPaste: Boolean = false
        private set
    var autoWrap: Boolean = true
        private set
    var originMode: Boolean = false
        private set
    var insertMode: Boolean = false
        private set
    private var newlineMode = false
    private var mouseTracking = 0
    private var mouseEncoding = 0
    private var focusEvents = false
    private var cursorShape = 0

    private var g0 = CHARSET_ASCII
    private var g1 = CHARSET_ASCII
    private var activeCharset = 0

    private var savedPrimary: SavedCursor? = null
    private var savedAlternate: SavedCursor? = null

    private var tabStops = defaultTabStops(cols)

    private var lastCellRow = -1
    private var lastCellCol = -1
    private var lastJoinPending = false
    private var lastPrinted = -1

    var strippedClipboardRequests: Int = 0
        private set
    var strippedLinks: Int = 0
        private set
    var strippedControlSequences: Int = 0
        private set
    var ignoredQueries: Int = 0
        private set
    var answeredQueries: Int = 0
        private set
    var bellCount: Int = 0
        private set

    private var state = State.GROUND
    private var escIntermediate = 0
    private val csiParams = StringBuilder()
    private val csiIntermediates = StringBuilder()
    private var csiPrivate = 0
    private val oscBuffer = StringBuilder()
    private var stringKind = StringKind.DCS
    private val stringPrefix = StringBuilder()

    private var pendingHighSurrogate: Char? = null
    private var utf8Remaining = 0
    private var utf8CodePoint = 0
    private var utf8Min = 0

    private val responses = StringBuilder()
    private var snapshotCache: VtSnapshot? = null
    private var cachedEraseBackground: VtColor = VtColor.Default
    private var cachedEraseCell: VtCell = VtCell.BLANK

    init {
        repeat(rows) {
            primary.add(blankRow(cols, VtCell.BLANK))
            alternate.add(blankRow(cols, VtCell.BLANK))
        }
    }

    val alternateScreenActive: Boolean
        get() = usingAlternate

    val hasPendingResponses: Boolean
        get() = responses.isNotEmpty()

    // ---------------------------------------------------------------- input

    /** Feeds already decoded text. A high surrogate split across calls is preserved. */
    fun feed(text: String) {
        for (ch in text) {
            val high = pendingHighSurrogate
            if (high != null) {
                pendingHighSurrogate = null
                if (Character.isLowSurrogate(ch)) {
                    process(Character.toCodePoint(high, ch))
                    continue
                }
                process(REPLACEMENT)
            }
            when {
                Character.isHighSurrogate(ch) -> pendingHighSurrogate = ch
                Character.isLowSurrogate(ch) -> process(REPLACEMENT)
                else -> process(ch.code)
            }
        }
        snapshotCache = null
    }

    /** Feeds raw UTF-8 bytes. A multi-byte sequence split across calls is preserved. */
    fun feedBytes(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size - offset) {
        require(offset >= 0 && length >= 0 && offset + length <= bytes.size) { "invalid range" }
        var i = offset
        val end = offset + length
        while (i < end) {
            val b = bytes[i].toInt() and 0xFF
            if (utf8Remaining == 0) {
                when (b) {
                    in 0x00..0x7F -> process(b)
                    in 0xC2..0xDF -> {
                        utf8Remaining = 1
                        utf8CodePoint = b and 0x1F
                        utf8Min = 0x80
                    }
                    in 0xE0..0xEF -> {
                        utf8Remaining = 2
                        utf8CodePoint = b and 0x0F
                        utf8Min = 0x800
                    }
                    in 0xF0..0xF4 -> {
                        utf8Remaining = 3
                        utf8CodePoint = b and 0x07
                        utf8Min = 0x10000
                    }
                    else -> process(REPLACEMENT)
                }
                i++
            } else if (b in 0x80..0xBF) {
                utf8CodePoint = (utf8CodePoint shl 6) or (b and 0x3F)
                utf8Remaining--
                if (utf8Remaining == 0) {
                    val cp = utf8CodePoint
                    if (cp < utf8Min || cp > 0x10FFFF || cp in 0xD800..0xDFFF) {
                        process(REPLACEMENT)
                    } else {
                        process(cp)
                    }
                }
                i++
            } else {
                // Truncated sequence: emit a replacement and reprocess this byte as a fresh lead.
                utf8Remaining = 0
                process(REPLACEMENT)
            }
        }
        snapshotCache = null
    }

    /** Returns and clears queued fixed-format replies (DA, DSR, CPR). Never contains output-derived text. */
    fun drainResponses(): ByteArray {
        if (responses.isEmpty()) return ByteArray(0)
        val bytes = responses.toString().toByteArray(Charsets.US_ASCII)
        responses.setLength(0)
        return bytes
    }

    // ---------------------------------------------------------------- encoders

    fun encodeKey(key: VtKey, modifiers: VtModifiers = VtModifiers.NONE): ByteArray {
        val mod = !modifiers.isNone
        val m = modifiers.xtermParam

        fun ascii(s: String): ByteArray = s.toByteArray(Charsets.US_ASCII)
        fun cursor(final: Char): ByteArray = when {
            mod -> ascii("\u001B[1;$m$final")
            applicationCursorKeys -> ascii("\u001BO$final")
            else -> ascii("\u001B[$final")
        }
        fun tilde(code: Int): ByteArray = if (mod) ascii("\u001B[$code;$m~") else ascii("\u001B[$code~")
        fun ss3(final: Char): ByteArray = if (mod) ascii("\u001B[1;$m$final") else ascii("\u001BO$final")
        fun altPrefixed(b: Int): ByteArray =
            if (modifiers.alt) byteArrayOf(0x1B, b.toByte()) else byteArrayOf(b.toByte())

        return when (key) {
            VtKey.UP -> cursor('A')
            VtKey.DOWN -> cursor('B')
            VtKey.RIGHT -> cursor('C')
            VtKey.LEFT -> cursor('D')
            VtKey.HOME -> cursor('H')
            VtKey.END -> cursor('F')
            VtKey.PAGE_UP -> tilde(5)
            VtKey.PAGE_DOWN -> tilde(6)
            VtKey.INSERT -> tilde(2)
            VtKey.DELETE -> tilde(3)
            VtKey.F1 -> ss3('P')
            VtKey.F2 -> ss3('Q')
            VtKey.F3 -> ss3('R')
            VtKey.F4 -> ss3('S')
            VtKey.F5 -> tilde(15)
            VtKey.F6 -> tilde(17)
            VtKey.F7 -> tilde(18)
            VtKey.F8 -> tilde(19)
            VtKey.F9 -> tilde(20)
            VtKey.F10 -> tilde(21)
            VtKey.F11 -> tilde(23)
            VtKey.F12 -> tilde(24)
            VtKey.ESC -> altPrefixed(0x1B)
            VtKey.TAB -> if (modifiers.shift) ascii("\u001B[Z") else altPrefixed(0x09)
            VtKey.BACK_TAB -> ascii("\u001B[Z")
            VtKey.ENTER -> altPrefixed(0x0D)
            VtKey.BACKSPACE -> if (modifiers.ctrl) altPrefixed(0x08) else altPrefixed(0x7F)
        }
    }

    /**
     * Encodes a printable key with Ctrl and/or Alt. Ctrl maps letters to C0 bytes (Ctrl+A is 0x01,
     * Ctrl+Z is 0x1A); Alt prefixes ESC. Returns null for unsupported Ctrl combinations.
     */
    fun encodeChar(codePoint: Int, modifiers: VtModifiers = VtModifiers.NONE): ByteArray? {
        if (!Character.isValidCodePoint(codePoint)) return null
        val base: ByteArray = if (modifiers.ctrl) {
            when {
                codePoint == ' '.code || codePoint == '@'.code || codePoint == '2'.code -> byteArrayOf(0x00)
                codePoint == '?'.code -> byteArrayOf(0x7F)
                codePoint <= 0xFFFF -> encodeCtrlChar(codePoint.toChar()) ?: return null
                else -> return null
            }
        } else {
            String(Character.toChars(codePoint)).toByteArray(Charsets.UTF_8)
        }
        return if (modifiers.alt) byteArrayOf(0x1B) + base else base
    }

    /** Convenience helper for Ctrl+A..Z (0x01..0x1A) and standard C0 control symbols. */
    fun encodeCtrl(ch: Char): ByteArray? = encodeChar(ch.code, VtModifiers.CTRL)

    /** Convenience helper for Alt+character (ESC prefix + UTF-8 character bytes). */
    fun encodeAlt(ch: Char): ByteArray = byteArrayOf(0x1B) + ch.toString().toByteArray(Charsets.UTF_8)

    /** Mode-aware encoding of the [SpecialKey] set (DECCKM switches cursor/home/end keys to SS3). */
    fun encodeSpecialKey(key: SpecialKey): ByteArray = when (key) {
        SpecialKey.UP -> encodeKey(VtKey.UP)
        SpecialKey.DOWN -> encodeKey(VtKey.DOWN)
        SpecialKey.LEFT -> encodeKey(VtKey.LEFT)
        SpecialKey.RIGHT -> encodeKey(VtKey.RIGHT)
        SpecialKey.HOME -> encodeKey(VtKey.HOME)
        SpecialKey.END -> encodeKey(VtKey.END)
        SpecialKey.PAGE_UP -> encodeKey(VtKey.PAGE_UP)
        SpecialKey.PAGE_DOWN -> encodeKey(VtKey.PAGE_DOWN)
        SpecialKey.INSERT -> encodeKey(VtKey.INSERT)
        SpecialKey.DELETE -> encodeKey(VtKey.DELETE)
        SpecialKey.BACKSPACE -> encodeKey(VtKey.BACKSPACE)
        else -> key.toBytes()
    }

    /**
     * Encodes pasted text. With bracketed paste (DECSET 2004) the text is wrapped in ESC[200~ and
     * ESC[201~ after removing any embedded paste markers, so pasted content cannot end the bracket early.
     */
    fun encodePaste(text: String): ByteArray {
        if (!bracketedPaste) return text.toByteArray(Charsets.UTF_8)
        var clean = text
        while (true) {
            val next = clean
                .replace(PASTE_START, "")
                .replace(PASTE_END, "")
                .replace("\u009B200~", "")
                .replace("\u009B201~", "")
            if (next == clean) break
            clean = next
        }
        return (PASTE_START + clean + PASTE_END).toByteArray(Charsets.UTF_8)
    }

    // ---------------------------------------------------------------- control API

    fun resize(newCols: Int, newRows: Int) {
        require(newCols >= 2) { "cols must be at least 2" }
        require(newRows >= 1) { "rows must be at least 1" }
        if (newCols == cols && newRows == rows) return
        val primaryProtect = if (!usingAlternate) cursorRow else savedPrimary?.row ?: -1
        val alternateProtect = if (usingAlternate) cursorRow else savedAlternate?.row ?: -1
        val removedPrimary = resizeLines(primary, newCols, newRows, true, primaryProtect)
        val removedAlternate = resizeLines(alternate, newCols, newRows, false, alternateProtect)
        if (usingAlternate) cursorRow -= removedAlternate else cursorRow -= removedPrimary
        savedPrimary = savedPrimary?.let { it.copy(row = it.row - removedPrimary) }
        savedAlternate = savedAlternate?.let { it.copy(row = it.row - removedAlternate) }
        cols = newCols
        rows = newRows
        tabStops = defaultTabStops(newCols)
        scrollTop = 0
        scrollBottom = rows - 1
        savedPrimaryScrollTop = 0
        savedPrimaryScrollBottom = rows - 1
        cursorRow = cursorRow.coerceIn(0, rows - 1)
        cursorCol = cursorCol.coerceIn(0, cols - 1)
        wrapPending = false
        savedPrimary = savedPrimary?.let { clampSaved(it) }
        savedAlternate = savedAlternate?.let { clampSaved(it) }
        invalidateLastCell()
        snapshotCache = null
    }

    /** Clears scrollback history and resets truncation counters without altering the visible screen. */
    fun clearScrollback() {
        scrollback.clear()
        droppedLines = 0L
        droppedBytes = 0L
        truncated = false
        snapshotCache = null
    }

    /**
     * User-initiated display clear: clears scrollback, resets truncation counters and blanks the primary
     * screen while preserving SEC-007 security audit counters. If an alternate-screen TUI is active,
     * its live alternate frame is kept intact while the underlying primary buffer and scrollback clear.
     */
    fun clearDisplay() {
        clearScrollback()
        for (i in primary.indices) {
            primary[i] = blankRow(cols, VtCell.BLANK)
        }
        savedPrimary = null
        if (!usingAlternate) {
            cursorRow = 0
            cursorCol = 0
            wrapPending = false
            scrollTop = 0
            scrollBottom = rows - 1
        }
        invalidateLastCell()
        snapshotCache = null
    }

    fun snapshot(): VtSnapshot {
        snapshotCache?.let { return it }
        val built = VtSnapshot(
            cols = cols,
            rows = rows,
            lines = screen.map { it.toLine() },
            scrollback = scrollback.toList(),
            cursorRow = cursorRow,
            cursorCol = cursorCol,
            cursorVisible = cursorVisible,
            cursorShape = cursorShape,
            alternateScreen = usingAlternate,
            applicationCursorKeys = applicationCursorKeys,
            applicationKeypad = applicationKeypad,
            bracketedPaste = bracketedPaste,
            autoWrap = autoWrap,
            originMode = originMode,
            insertMode = insertMode,
            scrollTop = scrollTop,
            scrollBottom = scrollBottom,
            mouseTracking = mouseTracking,
            mouseEncoding = mouseEncoding,
            focusEvents = focusEvents,
            scrollbackLimit = scrollbackLimit,
            droppedLines = droppedLines,
            droppedBytes = droppedBytes,
            truncated = truncated,
            strippedClipboardRequests = strippedClipboardRequests,
            strippedLinks = strippedLinks,
            strippedControlSequences = strippedControlSequences,
            ignoredQueries = ignoredQueries,
            answeredQueries = answeredQueries,
            bellCount = bellCount,
        )
        snapshotCache = built
        return built
    }

    // ---------------------------------------------------------------- parser

    private fun process(cp: Int) {
        if (cp == 0x18 || cp == 0x1A) {
            // CAN and SUB abort any sequence in progress.
            if (state != State.GROUND) strippedControlSequences++
            state = State.GROUND
            invalidateLastCell()
            return
        }
        when (state) {
            State.GROUND -> ground(cp)
            State.ESCAPE -> escape(cp)
            State.ESCAPE_INTERMEDIATE -> escapeIntermediate(cp)
            State.CSI, State.CSI_IGNORE -> csi(cp)
            State.OSC -> osc(cp)
            State.OSC_ESC -> oscEsc(cp)
            State.STRING -> string(cp)
            State.STRING_ESC -> stringEsc(cp)
        }
    }

    private fun ground(cp: Int) {
        when {
            cp < 0x20 -> executeC0(cp)
            cp == 0x7F -> Unit
            cp in 0x80..0x9F -> executeC1(cp)
            else -> printCodePoint(cp)
        }
    }

    private fun executeC0(cp: Int) {
        invalidateLastCell()
        when (cp) {
            0x1B -> enterEscape()
            0x07 -> bellCount++
            0x08 -> {
                cursorCol = (cursorCol - 1).coerceAtLeast(0)
                wrapPending = false
            }
            0x09 -> tabForward(1)
            0x0A, 0x0B, 0x0C -> {
                index()
                if (newlineMode) cursorCol = 0
                wrapPending = false
            }
            0x0D -> {
                cursorCol = 0
                wrapPending = false
            }
            0x0E -> activeCharset = 1
            0x0F -> activeCharset = 0
            0x05 -> ignoredQueries++ // ENQ answerback is never sent.
            0x00 -> Unit
            else -> strippedControlSequences++
        }
    }

    private fun executeC1(cp: Int) {
        invalidateLastCell()
        when (cp) {
            0x84 -> index()
            0x85 -> nextLine()
            0x88 -> tabStops[cursorCol] = true
            0x8D -> reverseIndex()
            0x90 -> enterString(StringKind.DCS)
            0x98 -> enterString(StringKind.SOS)
            0x9E -> enterString(StringKind.PM)
            0x9F -> enterString(StringKind.APC)
            0x9B -> enterCsi()
            0x9D -> enterOsc()
            0x9C -> Unit
            else -> strippedControlSequences++
        }
    }

    private fun enterEscape() {
        state = State.ESCAPE
    }

    private fun escape(cp: Int) {
        if (cp < 0x20) {
            executeC0(cp)
            return
        }
        if (cp == 0x7F) return
        state = State.GROUND
        if (cp in 0x80..0x9F) {
            executeC1(cp)
            return
        }
        invalidateLastCell()
        when (cp) {
            '['.code -> enterCsi()
            ']'.code -> enterOsc()
            'P'.code -> enterString(StringKind.DCS)
            'X'.code -> enterString(StringKind.SOS)
            '^'.code -> enterString(StringKind.PM)
            '_'.code -> enterString(StringKind.APC)
            '7'.code -> saveCursor()
            '8'.code -> restoreCursor()
            'D'.code -> index()
            'E'.code -> nextLine()
            'M'.code -> reverseIndex()
            'H'.code -> tabStops[cursorCol] = true
            'c'.code -> fullReset()
            '='.code -> applicationKeypad = true
            '>'.code -> applicationKeypad = false
            '\\'.code, 'N'.code, 'O'.code -> Unit
            in 0x20..0x2F -> {
                escIntermediate = cp
                state = State.ESCAPE_INTERMEDIATE
            }
            else -> strippedControlSequences++
        }
    }

    private fun escapeIntermediate(cp: Int) {
        if (cp < 0x20) {
            executeC0(cp)
            return
        }
        if (cp in 0x20..0x2F || cp == 0x7F) return
        state = State.GROUND
        if (cp !in 0x30..0x7E) {
            strippedControlSequences++
            return
        }
        when (escIntermediate) {
            '('.code -> g0 = charsetFor(cp)
            ')'.code -> g1 = charsetFor(cp)
            '#'.code -> if (cp == '8'.code) screenAlignment()
            else -> Unit
        }
    }

    private fun enterCsi() {
        state = State.CSI
        csiParams.setLength(0)
        csiIntermediates.setLength(0)
        csiPrivate = 0
    }

    private fun csi(cp: Int) {
        when {
            cp == 0x1B -> {
                strippedControlSequences++
                executeC0(cp)
            }
            cp < 0x20 -> executeC0(cp)
            cp == 0x7F -> Unit
            cp in 0x80..0x9F -> {
                strippedControlSequences++
                state = State.GROUND
                executeC1(cp)
            }
            cp > 0x7E -> {
                strippedControlSequences++
                state = State.GROUND
            }
            state == State.CSI_IGNORE -> if (cp in 0x40..0x7E) {
                strippedControlSequences++
                state = State.GROUND
            }
            cp in 0x30..0x3B -> {
                if (csiIntermediates.isNotEmpty() || csiParams.length >= MAX_CSI_PARAM_CHARS) {
                    state = State.CSI_IGNORE
                } else {
                    csiParams.append(cp.toChar())
                }
            }
            cp in 0x3C..0x3F -> {
                if (csiParams.isEmpty() && csiPrivate == 0 && csiIntermediates.isEmpty()) {
                    csiPrivate = cp
                } else {
                    state = State.CSI_IGNORE
                }
            }
            cp in 0x20..0x2F -> {
                if (csiIntermediates.length >= 4) state = State.CSI_IGNORE else csiIntermediates.append(cp.toChar())
            }
            else -> {
                state = State.GROUND
                dispatchCsi(cp.toChar())
            }
        }
    }

    private fun parseParams(): List<IntArray> {
        if (csiParams.isEmpty()) return emptyList()
        val groups = ArrayList<IntArray>()
        for (part in csiParams.split(';')) {
            val subs = part.split(':')
            groups.add(IntArray(subs.size) { idx -> parseNumber(subs[idx]) })
        }
        return groups
    }

    private fun parseNumber(s: String): Int {
        if (s.isEmpty()) return -1
        var v = 0
        for (c in s) {
            if (c !in '0'..'9') return -1
            v = (v * 10 + (c - '0')).coerceAtMost(MAX_PARAM_VALUE)
        }
        return v
    }

    /** Count style parameter: missing or zero means [default]. */
    private fun count(params: List<IntArray>, index: Int, default: Int): Int {
        val v = params.getOrNull(index)?.getOrNull(0) ?: -1
        return if (v <= 0) default else v
    }

    /** Selective parameter: only missing means [default]. */
    private fun raw(params: List<IntArray>, index: Int, default: Int): Int {
        val v = params.getOrNull(index)?.getOrNull(0) ?: -1
        return if (v < 0) default else v
    }

    private fun dispatchCsi(final: Char) {
        invalidateLastCell()
        val params = parseParams()
        val intermediates = csiIntermediates.toString()
        if (intermediates.isNotEmpty()) {
            dispatchCsiWithIntermediates(intermediates, final, params)
            return
        }
        when (csiPrivate) {
            0 -> dispatchCsiPlain(final, params)
            '?'.code -> dispatchCsiDec(final, params)
            '>'.code -> when (final) {
                'c' -> if (raw(params, 0, 0) == 0) respond(DA2_RESPONSE) else ignoredQueries++
                'q' -> ignoredQueries++ // XTVERSION is never answered.
                else -> Unit
            }
            '='.code -> if (final == 'c') ignoredQueries++ // DA3 unit id is never answered.
            else -> strippedControlSequences++
        }
    }

    private fun dispatchCsiPlain(final: Char, p: List<IntArray>) {
        when (final) {
            '@' -> insertChars(count(p, 0, 1))
            'A' -> cursorUp(count(p, 0, 1))
            'B', 'e' -> cursorDown(count(p, 0, 1))
            'C', 'a' -> cursorForward(count(p, 0, 1))
            'D' -> cursorBack(count(p, 0, 1))
            'E' -> {
                cursorDown(count(p, 0, 1))
                cursorCol = 0
            }
            'F' -> {
                cursorUp(count(p, 0, 1))
                cursorCol = 0
            }
            'G', '`' -> {
                cursorCol = (count(p, 0, 1) - 1).coerceIn(0, cols - 1)
                wrapPending = false
            }
            'H', 'f' -> cursorPosition(count(p, 0, 1), count(p, 1, 1))
            'I' -> tabForward(count(p, 0, 1))
            'Z' -> tabBackward(count(p, 0, 1))
            'J' -> eraseDisplay(raw(p, 0, 0))
            'K' -> eraseLine(raw(p, 0, 0))
            'L' -> insertLines(count(p, 0, 1))
            'M' -> deleteLines(count(p, 0, 1))
            'P' -> deleteChars(count(p, 0, 1))
            'S' -> scrollUp(count(p, 0, 1))
            'T' -> if (p.size <= 1) scrollDown(count(p, 0, 1))
            'X' -> eraseChars(count(p, 0, 1))
            'b' -> repeatLast(count(p, 0, 1))
            'c' -> if (raw(p, 0, 0) == 0) respond(DA1_RESPONSE) else ignoredQueries++
            'd' -> lineAbsolute(count(p, 0, 1))
            'g' -> when (raw(p, 0, 0)) {
                0 -> tabStops[cursorCol] = false
                3 -> tabStops.fill(false)
                else -> Unit
            }
            'h' -> setAnsiModes(p, true)
            'l' -> setAnsiModes(p, false)
            'm' -> selectGraphicRendition(p)
            'n' -> deviceStatus(raw(p, 0, 0), decPrivate = false)
            'r' -> setMargins(count(p, 0, 1), count(p, 1, rows))
            's' -> saveCursor()
            'u' -> restoreCursor()
            't' -> windowOperation(raw(p, 0, 0))
            'q' -> Unit
            else -> strippedControlSequences++
        }
    }

    private fun dispatchCsiDec(final: Char, p: List<IntArray>) {
        when (final) {
            'h' -> setDecModes(p, true)
            'l' -> setDecModes(p, false)
            'J' -> eraseDisplay(raw(p, 0, 0))
            'K' -> eraseLine(raw(p, 0, 0))
            'n' -> deviceStatus(raw(p, 0, 0), decPrivate = true)
            'u' -> ignoredQueries++ // Keyboard protocol query is never answered.
            else -> Unit
        }
    }

    private fun dispatchCsiWithIntermediates(intermediates: String, final: Char, p: List<IntArray>) {
        when {
            intermediates == "!" && final == 'p' -> softReset()
            intermediates == " " && final == 'q' -> cursorShape = raw(p, 0, 0).coerceIn(0, 6)
            intermediates == "$" && final == 'p' -> ignoredQueries++ // DECRQM
            final == 'w' || final == 'y' || final == 'u' -> ignoredQueries++ // DECRQPSR, DECRQCRA, DECRQTSR
            else -> Unit
        }
    }

    private fun windowOperation(op: Int) {
        // Window manipulation is never performed and reports (including title reports) are never sent.
        if (op in setOf(11, 13, 14, 15, 16, 18, 19, 20, 21)) ignoredQueries++
    }

    private fun deviceStatus(code: Int, decPrivate: Boolean) {
        when (code) {
            5 -> if (!decPrivate) respond("\u001B[0n") else ignoredQueries++
            6 -> {
                val r = (if (originMode) cursorRow - scrollTop else cursorRow) + 1
                val c = cursorCol + 1
                respond(if (decPrivate) "\u001B[?$r;${c}R" else "\u001B[$r;${c}R")
            }
            else -> ignoredQueries++
        }
    }

    private fun respond(reply: String) {
        if (!answerSafeQueries || responses.length + reply.length > MAX_PENDING_RESPONSE_CHARS) {
            ignoredQueries++
            return
        }
        responses.append(reply)
        answeredQueries++
    }

    private fun setAnsiModes(p: List<IntArray>, on: Boolean) {
        for (group in p) {
            when (group[0]) {
                4 -> insertMode = on
                20 -> newlineMode = on
                else -> Unit
            }
        }
    }

    private fun setDecModes(p: List<IntArray>, on: Boolean) {
        for (group in p) {
            when (val mode = group[0]) {
                1 -> applicationCursorKeys = on
                6 -> {
                    originMode = on
                    cursorPosition(1, 1)
                }
                7 -> {
                    autoWrap = on
                    if (!on) wrapPending = false
                }
                25 -> cursorVisible = on
                47 -> if (on) enterAlternate(clear = false) else exitAlternate(clearFirst = false)
                66 -> applicationKeypad = on
                1047 -> if (on) enterAlternate(clear = false) else exitAlternate(clearFirst = true)
                1048 -> if (on) saveCursor() else restoreCursor()
                1049 -> if (on) {
                    if (!usingAlternate) {
                        savedPrimary = currentCursor()
                        enterAlternate(clear = true)
                    }
                } else if (usingAlternate) {
                    exitAlternate(clearFirst = true)
                    applySaved(savedPrimary)
                }
                9, 1000, 1001, 1002, 1003 -> mouseTracking = if (on) mode else 0
                1004 -> focusEvents = on
                1005, 1006, 1015, 1016 -> mouseEncoding = if (on) mode else 0
                2004 -> bracketedPaste = on
                else -> Unit
            }
        }
    }

    private fun selectGraphicRendition(params: List<IntArray>) {
        if (params.isEmpty()) {
            pen = VtStyle.DEFAULT
            return
        }
        var s = pen
        var i = 0
        while (i < params.size) {
            val group = params[i]
            when (val code = if (group[0] < 0) 0 else group[0]) {
                0 -> s = VtStyle.DEFAULT
                1 -> s = s.copy(bold = true)
                2 -> s = s.copy(dim = true)
                3 -> s = s.copy(italic = true)
                4 -> s = s.copy(underline = group.size < 2 || group[1] != 0)
                7 -> s = s.copy(inverse = true)
                8 -> s = s.copy(invisible = true)
                9 -> s = s.copy(strikethrough = true)
                21 -> s = s.copy(underline = true)
                22 -> s = s.copy(bold = false, dim = false)
                23 -> s = s.copy(italic = false)
                24 -> s = s.copy(underline = false)
                27 -> s = s.copy(inverse = false)
                28 -> s = s.copy(invisible = false)
                29 -> s = s.copy(strikethrough = false)
                in 30..37 -> s = s.copy(foreground = VtColor.Indexed(code - 30))
                39 -> s = s.copy(foreground = VtColor.Default)
                in 40..47 -> s = s.copy(background = VtColor.Indexed(code - 40))
                49 -> s = s.copy(background = VtColor.Default)
                in 90..97 -> s = s.copy(foreground = VtColor.Indexed(code - 90 + 8))
                in 100..107 -> s = s.copy(background = VtColor.Indexed(code - 100 + 8))
                38, 48, 58 -> {
                    val (color, consumed) = parseExtendedColor(params, i)
                    if (color != null) {
                        if (code == 38) s = s.copy(foreground = color)
                        if (code == 48) s = s.copy(background = color)
                    }
                    i += consumed
                }
                else -> Unit
            }
            i++
        }
        pen = s
    }

    private fun parseExtendedColor(params: List<IntArray>, index: Int): Pair<VtColor?, Int> {
        val group = params[index]
        if (group.size > 1) {
            return when (group[1]) {
                5 -> (if (group.size >= 3 && group[2] in 0..255) VtColor.Indexed(group[2]) else null) to 0
                2 -> {
                    val off = if (group.size >= 6) 3 else 2
                    (if (group.size >= off + 3) rgb(group[off], group[off + 1], group[off + 2]) else null) to 0
                }
                else -> null to 0
            }
        }
        val mode = params.getOrNull(index + 1)?.getOrNull(0) ?: return null to 0
        return when (mode) {
            5 -> {
                val idx = params.getOrNull(index + 2)?.getOrNull(0) ?: return null to 1
                (if (idx in 0..255) VtColor.Indexed(idx) else null) to 2
            }
            2 -> {
                val r = params.getOrNull(index + 2)?.getOrNull(0)
                val g = params.getOrNull(index + 3)?.getOrNull(0)
                val b = params.getOrNull(index + 4)?.getOrNull(0)
                if (r == null || g == null || b == null) {
                    null to (params.size - index - 1)
                } else {
                    rgb(r, g, b) to 4
                }
            }
            else -> null to 1
        }
    }

    private fun rgb(r: Int, g: Int, b: Int): VtColor =
        VtColor.Rgb(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))

    // OSC: only parsed to classify and count. Nothing in an OSC payload is ever executed or displayed.

    private fun enterOsc() {
        state = State.OSC
        oscBuffer.setLength(0)
    }

    private fun osc(cp: Int) {
        when {
            cp == 0x07 || cp == 0x9C -> {
                state = State.GROUND
                dispatchOsc()
            }
            cp == 0x1B -> state = State.OSC_ESC
            cp < 0x20 -> Unit
            else -> if (oscBuffer.length < MAX_OSC_PAYLOAD) oscBuffer.appendCodePoint(cp)
        }
    }

    private fun oscEsc(cp: Int) {
        if (cp == '\\'.code) {
            state = State.GROUND
            dispatchOsc()
        } else {
            // An ESC that is not ST aborts the OSC (payload discarded) and starts a new escape.
            strippedControlSequences++
            oscBuffer.setLength(0)
            state = State.ESCAPE
            escape(cp)
        }
    }

    private fun dispatchOsc() {
        val payload = oscBuffer.toString()
        oscBuffer.setLength(0)
        val semi = payload.indexOf(';')
        val command = if (semi >= 0) payload.substring(0, semi) else payload
        when (command) {
            "52" -> strippedClipboardRequests++
            "8" -> {
                val rest = if (semi >= 0) payload.substring(semi + 1) else ""
                val second = rest.indexOf(';')
                val uri = if (second >= 0) rest.substring(second + 1) else ""
                if (uri.isNotEmpty()) strippedLinks++ else strippedControlSequences++
            }
            else -> {
                if (payload.contains('?')) ignoredQueries++
                strippedControlSequences++
            }
        }
    }

    private fun enterString(kind: StringKind) {
        state = State.STRING
        stringKind = kind
        stringPrefix.setLength(0)
    }

    private fun string(cp: Int) {
        when {
            cp == 0x9C -> finishString()
            cp == 0x1B -> state = State.STRING_ESC
            cp < 0x20 -> Unit
            else -> if (stringPrefix.length < STRING_PREFIX_LIMIT) stringPrefix.appendCodePoint(cp)
        }
    }

    private fun stringEsc(cp: Int) {
        when (cp) {
            '\\'.code -> finishString()
            0x1B -> {
                // Doubled ESC (tmux passthrough) stays inside the discarded string.
                if (stringPrefix.length < STRING_PREFIX_LIMIT) stringPrefix.append('\u001B')
                state = State.STRING
            }
            else -> {
                strippedControlSequences++
                state = State.ESCAPE
                escape(cp)
            }
        }
    }

    private fun finishString() {
        state = State.GROUND
        strippedControlSequences++
        if (stringKind == StringKind.DCS) {
            val prefix = stringPrefix.toString()
            if (prefix.startsWith("\$q") || prefix.startsWith("+q")) ignoredQueries++
            if (prefix.startsWith("tmux;") && prefix.contains("]52;")) strippedClipboardRequests++
        }
        stringPrefix.setLength(0)
    }

    // ---------------------------------------------------------------- printing

    private fun printCodePoint(raw: Int) {
        val charset = if (activeCharset == 0) g0 else g1
        val cp = if (charset == CHARSET_DEC_SPECIAL && raw in 0x5F..0x7E) DEC_SPECIAL_GRAPHICS[raw - 0x5F] else raw
        val width = codePointWidth(cp)
        if (width == 0 || (lastJoinPending && lastCellRow >= 0 && cp >= 0x2000)) {
            appendToLastCell(cp)
            return
        }
        lastJoinPending = false
        if (wrapPending) {
            if (autoWrap) wrapToNextLine()
            wrapPending = false
        }
        if (width == 2 && cursorCol == cols - 1) {
            if (autoWrap) {
                val r = screen[cursorRow]
                r.cells[cursorCol] = eraseCell()
                r.touch()
                wrapToNextLine()
            } else {
                cursorCol = cols - 2
            }
        }
        val row = screen[cursorRow]
        val c = row.cells
        if (insertMode) {
            for (i in cols - 1 downTo cursorCol + width) c[i] = c[i - width]
        }
        if (c[cursorCol].width == 0 && cursorCol > 0) c[cursorCol - 1] = blankLike(c[cursorCol - 1])
        val endCol = cursorCol + width
        if (endCol < cols && c[endCol].width == 0) c[endCol] = blankLike(c[endCol])
        c[cursorCol] = makeCell(cp, width)
        if (width == 2) c[cursorCol + 1] = VtCell("", pen, 0)
        if (insertMode) normalizeWide(row)
        row.touch()
        lastCellRow = cursorRow
        lastCellCol = cursorCol
        lastPrinted = cp
        cursorCol += width
        if (cursorCol >= cols) {
            cursorCol = cols - 1
            wrapPending = autoWrap
        }
    }

    private fun wrapToNextLine() {
        val r = screen[cursorRow]
        r.wrapped = true
        r.touch()
        cursorCol = 0
        index()
    }

    private fun appendToLastCell(cp: Int) {
        if (lastCellRow !in 0 until rows || lastCellCol !in 0 until cols) return
        val row = screen[lastCellRow]
        val cell = row.cells[lastCellCol]
        if (cell.width == 0 || cell.text.length >= MAX_CELL_TEXT) return
        row.cells[lastCellCol] = cell.copy(text = cell.text + codePointText(cp))
        row.touch()
        lastJoinPending = cp == 0x200D
    }

    private fun repeatLast(n: Int) {
        val cp = lastPrinted
        if (cp < 0x20) return
        val times = n.coerceAtMost(rows * cols)
        val savedG0 = g0
        val savedG1 = g1
        g0 = CHARSET_ASCII
        g1 = CHARSET_ASCII
        repeat(times) { printCodePoint(cp) }
        g0 = savedG0
        g1 = savedG1
    }

    private fun makeCell(cp: Int, width: Int): VtCell =
        if (cp < 0x80 && width == 1 && pen == VtStyle.DEFAULT) ASCII_CELLS[cp] else VtCell(codePointText(cp), pen, width)

    private fun eraseCell(): VtCell {
        val bg = pen.background
        if (bg == VtColor.Default) return VtCell.BLANK
        if (bg != cachedEraseBackground) {
            cachedEraseBackground = bg
            cachedEraseCell = VtCell(" ", VtStyle(background = bg), 1)
        }
        return cachedEraseCell
    }

    private fun blankLike(cell: VtCell): VtCell =
        if (cell.style.background == VtColor.Default) VtCell.BLANK else VtCell(" ", VtStyle(background = cell.style.background), 1)

    private fun normalizeWide(row: Row) {
        val c = row.cells
        for (i in c.indices) {
            val cell = c[i]
            if (cell.width == 2 && (i + 1 >= c.size || c[i + 1].width != 0)) {
                c[i] = blankLike(cell)
            } else if (cell.width == 0 && (i == 0 || c[i - 1].width != 2)) {
                c[i] = blankLike(cell)
            }
        }
        row.touch()
    }

    private fun invalidateLastCell() {
        lastCellRow = -1
        lastCellCol = -1
        lastJoinPending = false
    }

    // ---------------------------------------------------------------- cursor

    private fun cursorPosition(row1: Int, col1: Int) {
        val top = if (originMode) scrollTop else 0
        val bottom = if (originMode) scrollBottom else rows - 1
        cursorRow = (top + row1 - 1).coerceIn(top, bottom)
        cursorCol = (col1 - 1).coerceIn(0, cols - 1)
        wrapPending = false
    }

    private fun lineAbsolute(row1: Int) {
        val top = if (originMode) scrollTop else 0
        val bottom = if (originMode) scrollBottom else rows - 1
        cursorRow = (top + row1 - 1).coerceIn(top, bottom)
        wrapPending = false
    }

    private fun cursorUp(n: Int) {
        val top = if (cursorRow >= scrollTop) scrollTop else 0
        cursorRow = (cursorRow - n).coerceAtLeast(top)
        wrapPending = false
    }

    private fun cursorDown(n: Int) {
        val bottom = if (cursorRow <= scrollBottom) scrollBottom else rows - 1
        cursorRow = (cursorRow + n).coerceAtMost(bottom)
        wrapPending = false
    }

    private fun cursorForward(n: Int) {
        cursorCol = (cursorCol + n).coerceAtMost(cols - 1)
        wrapPending = false
    }

    private fun cursorBack(n: Int) {
        cursorCol = (cursorCol - n).coerceAtLeast(0)
        wrapPending = false
    }

    private fun tabForward(n: Int) {
        repeat(n.coerceAtMost(cols)) {
            var c = cursorCol + 1
            while (c < cols - 1 && !tabStops[c]) c++
            cursorCol = c.coerceAtMost(cols - 1)
        }
        wrapPending = false
    }

    private fun tabBackward(n: Int) {
        repeat(n.coerceAtMost(cols)) {
            var c = cursorCol - 1
            while (c > 0 && !tabStops[c]) c--
            cursorCol = c.coerceAtLeast(0)
        }
        wrapPending = false
    }

    private fun index() {
        if (cursorRow == scrollBottom) {
            scrollUp(1)
        } else if (cursorRow < rows - 1) {
            cursorRow++
        }
        wrapPending = false
    }

    private fun reverseIndex() {
        if (cursorRow == scrollTop) {
            scrollDown(1)
        } else if (cursorRow > 0) {
            cursorRow--
        }
        wrapPending = false
    }

    private fun nextLine() {
        index()
        cursorCol = 0
        wrapPending = false
    }

    private fun setMargins(top1: Int, bottom1: Int) {
        val top = top1 - 1
        val bottom = bottom1.coerceAtMost(rows) - 1
        if (top in 0 until bottom) {
            scrollTop = top
            scrollBottom = bottom
            cursorPosition(1, 1)
        } else if (rows == 1 && top == 0 && bottom == 0) {
            scrollTop = 0
            scrollBottom = 0
            cursorPosition(1, 1)
        }
    }

    private fun currentCursor(): SavedCursor = SavedCursor(
        row = cursorRow,
        col = cursorCol,
        pen = pen,
        originMode = originMode,
        autoWrap = autoWrap,
        wrapPending = wrapPending,
        g0 = g0,
        g1 = g1,
        activeCharset = activeCharset,
    )

    private fun saveCursor() {
        if (usingAlternate) savedAlternate = currentCursor() else savedPrimary = currentCursor()
    }

    private fun restoreCursor() {
        applySaved(if (usingAlternate) savedAlternate else savedPrimary)
    }

    private fun applySaved(saved: SavedCursor?) {
        if (saved == null) {
            cursorRow = 0
            cursorCol = 0
            pen = VtStyle.DEFAULT
            originMode = false
            wrapPending = false
            g0 = CHARSET_ASCII
            g1 = CHARSET_ASCII
            activeCharset = 0
            return
        }
        cursorRow = saved.row.coerceIn(0, rows - 1)
        cursorCol = saved.col.coerceIn(0, cols - 1)
        pen = saved.pen
        originMode = saved.originMode
        autoWrap = saved.autoWrap
        wrapPending = saved.wrapPending && autoWrap
        g0 = saved.g0
        g1 = saved.g1
        activeCharset = saved.activeCharset
    }

    private fun clampSaved(saved: SavedCursor): SavedCursor =
        saved.copy(row = saved.row.coerceIn(0, rows - 1), col = saved.col.coerceIn(0, cols - 1), wrapPending = false)

    // ---------------------------------------------------------------- screen edits

    private fun blankRow(width: Int, cell: VtCell): Row = Row(Array(width) { cell })

    private fun newRow(): Row = blankRow(cols, eraseCell())

    private fun scrollUp(n: Int) {
        val lines = screen
        val amount = n.coerceAtMost(scrollBottom - scrollTop + 1)
        repeat(amount) {
            val removed = lines.removeAt(scrollTop)
            if (scrollTop == 0 && !usingAlternate) pushScrollback(removed)
            lines.add(scrollBottom, newRow())
        }
    }

    private fun scrollDown(n: Int) {
        val lines = screen
        val amount = n.coerceAtMost(scrollBottom - scrollTop + 1)
        repeat(amount) {
            lines.removeAt(scrollBottom)
            lines.add(scrollTop, newRow())
        }
    }

    private fun insertLines(n: Int) {
        if (cursorRow !in scrollTop..scrollBottom) return
        val lines = screen
        repeat(n.coerceAtMost(scrollBottom - cursorRow + 1)) {
            lines.removeAt(scrollBottom)
            lines.add(cursorRow, newRow())
        }
        cursorCol = 0
        wrapPending = false
    }

    private fun deleteLines(n: Int) {
        if (cursorRow !in scrollTop..scrollBottom) return
        val lines = screen
        repeat(n.coerceAtMost(scrollBottom - cursorRow + 1)) {
            lines.removeAt(cursorRow)
            lines.add(scrollBottom, newRow())
        }
        cursorCol = 0
        wrapPending = false
    }

    private fun insertChars(n: Int) {
        val row = screen[cursorRow]
        val c = row.cells
        val amount = n.coerceAtMost(cols - cursorCol)
        for (i in cols - 1 downTo cursorCol + amount) c[i] = c[i - amount]
        val blank = eraseCell()
        for (i in cursorCol until cursorCol + amount) c[i] = blank
        normalizeWide(row)
        wrapPending = false
    }

    private fun deleteChars(n: Int) {
        val row = screen[cursorRow]
        val c = row.cells
        val amount = n.coerceAtMost(cols - cursorCol)
        for (i in cursorCol until cols - amount) c[i] = c[i + amount]
        val blank = eraseCell()
        for (i in cols - amount until cols) c[i] = blank
        normalizeWide(row)
        wrapPending = false
    }

    private fun eraseChars(n: Int) {
        eraseInRow(screen[cursorRow], cursorCol, (cursorCol + n).coerceAtMost(cols))
        wrapPending = false
    }

    private fun eraseInRow(row: Row, from: Int, toExclusive: Int) {
        if (from >= toExclusive) return
        val blank = eraseCell()
        for (i in from until toExclusive) row.cells[i] = blank
        if (toExclusive >= cols) row.wrapped = false
        normalizeWide(row)
    }

    private fun eraseLine(mode: Int) {
        val row = screen[cursorRow]
        when (mode) {
            0 -> eraseInRow(row, cursorCol, cols)
            1 -> eraseInRow(row, 0, cursorCol + 1)
            2 -> eraseInRow(row, 0, cols)
            else -> Unit
        }
        wrapPending = false
    }

    private fun eraseDisplay(mode: Int) {
        val lines = screen
        when (mode) {
            0 -> {
                eraseInRow(lines[cursorRow], cursorCol, cols)
                for (r in cursorRow + 1 until rows) eraseInRow(lines[r], 0, cols)
            }
            1 -> {
                for (r in 0 until cursorRow) eraseInRow(lines[r], 0, cols)
                eraseInRow(lines[cursorRow], 0, cursorCol + 1)
            }
            2 -> for (r in 0 until rows) eraseInRow(lines[r], 0, cols)
            3 -> clearScrollback()
            else -> Unit
        }
        wrapPending = false
    }

    private fun screenAlignment() {
        val e = ASCII_CELLS['E'.code]
        for (row in screen) {
            row.cells.fill(e)
            row.wrapped = false
            row.touch()
        }
        scrollTop = 0
        scrollBottom = rows - 1
        cursorRow = 0
        cursorCol = 0
        wrapPending = false
    }

    private fun enterAlternate(clear: Boolean) {
        if (!usingAlternate) {
            savedPrimaryScrollTop = scrollTop
            savedPrimaryScrollBottom = scrollBottom
            usingAlternate = true
        }
        scrollTop = 0
        scrollBottom = rows - 1
        if (clear) {
            for (i in alternate.indices) alternate[i] = newRow()
            cursorRow = 0
            cursorCol = 0
            originMode = false
        }
        wrapPending = false
    }

    private fun exitAlternate(clearFirst: Boolean) {
        if (!usingAlternate) return
        if (clearFirst) {
            for (i in alternate.indices) alternate[i] = blankRow(cols, VtCell.BLANK)
        }
        usingAlternate = false
        if (rows >= 2) {
            scrollTop = savedPrimaryScrollTop.coerceIn(0, rows - 2)
            scrollBottom = savedPrimaryScrollBottom.coerceIn(scrollTop + 1, rows - 1)
        } else {
            scrollTop = 0
            scrollBottom = 0
        }
        wrapPending = false
    }

    private fun pushScrollback(row: Row) {
        if (scrollbackLimit == 0) {
            recordDropped(row.toLine())
            return
        }
        val cells = row.cells
        var end = cells.size
        while (end > 0 && isDefaultBlank(cells[end - 1])) end--
        scrollback.addLast(VtLine(cells.copyOfRange(0, end).asList(), row.wrapped))
        while (scrollback.size > scrollbackLimit) {
            recordDropped(scrollback.removeFirst())
        }
    }

    private fun recordDropped(line: VtLine) {
        droppedLines++
        droppedBytes += utf8Length(line.trimmedText()) + 1L
        truncated = true
    }

    private fun resizeLines(lines: ArrayList<Row>, newCols: Int, newRows: Int, isPrimary: Boolean, protectRow: Int): Int {
        if (newCols != cols) {
            for (row in lines) {
                val old = row.cells
                row.cells = Array(newCols) { i -> if (i < old.size) old[i] else VtCell.BLANK }
                normalizeWide(row)
            }
        }
        var removedTop = 0
        if (newRows < lines.size) {
            var excess = lines.size - newRows
            while (excess > 0 && lines.size - 1 > protectRow && isBlankRow(lines[lines.size - 1])) {
                lines.removeAt(lines.size - 1)
                excess--
            }
            repeat(excess) {
                val removed = lines.removeAt(0)
                if (isPrimary) pushScrollback(removed)
                removedTop++
            }
        } else {
            while (lines.size < newRows) lines.add(blankRow(newCols, VtCell.BLANK))
        }
        return removedTop
    }

    private fun isBlankRow(row: Row): Boolean = row.cells.all { isDefaultBlank(it) }

    private fun isDefaultBlank(cell: VtCell): Boolean =
        cell === VtCell.BLANK || (cell.width == 1 && cell.text == " " && cell.style == VtStyle.DEFAULT)

    private fun softReset() {
        cursorVisible = true
        insertMode = false
        originMode = false
        autoWrap = true
        applicationCursorKeys = false
        applicationKeypad = false
        scrollTop = 0
        scrollBottom = rows - 1
        pen = VtStyle.DEFAULT
        g0 = CHARSET_ASCII
        g1 = CHARSET_ASCII
        activeCharset = 0
        wrapPending = false
        if (usingAlternate) savedAlternate = null else savedPrimary = null
    }

    private fun fullReset() {
        usingAlternate = false
        for (i in primary.indices) primary[i] = blankRow(cols, VtCell.BLANK)
        for (i in alternate.indices) alternate[i] = blankRow(cols, VtCell.BLANK)
        softReset()
        savedPrimary = null
        savedAlternate = null
        savedPrimaryScrollTop = 0
        savedPrimaryScrollBottom = rows - 1
        cursorRow = 0
        cursorCol = 0
        newlineMode = false
        bracketedPaste = false
        mouseTracking = 0
        mouseEncoding = 0
        focusEvents = false
        cursorShape = 0
        tabStops = defaultTabStops(cols)
        lastPrinted = -1
    }

    companion object {
        const val DEFAULT_SCROLLBACK_LINES = 2_000
        const val MAX_OSC_PAYLOAD = 8_192
        const val MAX_CSI_PARAM_CHARS = 256
        const val MAX_PENDING_RESPONSE_CHARS = 1_024
        const val MAX_PARAM_VALUE = 65_535
        const val MAX_CELL_TEXT = 32
        private const val STRING_PREFIX_LIMIT = 256
        private const val REPLACEMENT = 0xFFFD
        private const val CHARSET_ASCII = 0
        private const val CHARSET_DEC_SPECIAL = 1

        const val PASTE_START = "\u001B[200~"
        const val PASTE_END = "\u001B[201~"

        /** Fixed DA1 reply: VT220 class with ANSI colour. Contains no host data. */
        const val DA1_RESPONSE = "\u001B[?62;22c"

        /** Fixed DA2 reply. Contains no host or version data. */
        const val DA2_RESPONSE = "\u001B[>1;10;0c"

        private val ASCII_CELLS = Array(128) { VtCell(it.toChar().toString(), VtStyle.DEFAULT, 1) }

        /** DEC Special Graphics for 0x5F..0x7E (line drawing used by ncurses ACS). */
        private val DEC_SPECIAL_GRAPHICS = intArrayOf(
            0x00A0, 0x25C6, 0x2592, 0x2409, 0x240C, 0x240D, 0x240A, 0x00B0,
            0x00B1, 0x2424, 0x240B, 0x2518, 0x2510, 0x250C, 0x2514, 0x253C,
            0x23BA, 0x23BB, 0x2500, 0x23BC, 0x23BD, 0x251C, 0x2524, 0x2534,
            0x252C, 0x2502, 0x2264, 0x2265, 0x03C0, 0x2260, 0x00A3, 0x00B7,
        )

        /** Sorted inclusive ranges of East Asian Wide/Fullwidth and emoji presentation code points. */
        private val WIDE_RANGES = intArrayOf(
            0x1100, 0x115F, 0x231A, 0x231B, 0x2329, 0x232A, 0x23E9, 0x23EC,
            0x23F0, 0x23F0, 0x23F3, 0x23F3, 0x25FD, 0x25FE, 0x2614, 0x2615,
            0x2648, 0x2653, 0x267F, 0x267F, 0x2693, 0x2693, 0x26A1, 0x26A1,
            0x26AA, 0x26AB, 0x26BD, 0x26BE, 0x26C4, 0x26C5, 0x26CE, 0x26CE,
            0x26D4, 0x26D4, 0x26EA, 0x26EA, 0x26F2, 0x26F3, 0x26F5, 0x26F5,
            0x26FA, 0x26FA, 0x26FD, 0x26FD, 0x2705, 0x2705, 0x270A, 0x270B,
            0x2728, 0x2728, 0x274C, 0x274C, 0x274E, 0x274E, 0x2753, 0x2755,
            0x2757, 0x2757, 0x2795, 0x2797, 0x27B0, 0x27B0, 0x27BF, 0x27BF,
            0x2B1B, 0x2B1C, 0x2B50, 0x2B50, 0x2B55, 0x2B55, 0x2E80, 0x303E,
            0x3041, 0x33FF, 0x3400, 0x4DBF, 0x4E00, 0x9FFF, 0xA000, 0xA4CF,
            0xA960, 0xA97F, 0xAC00, 0xD7A3, 0xF900, 0xFAFF, 0xFE10, 0xFE19,
            0xFE30, 0xFE6F, 0xFF00, 0xFF60, 0xFFE0, 0xFFE6, 0x16FE0, 0x16FE4,
            0x17000, 0x18AFF, 0x1B000, 0x1B2FF, 0x1F004, 0x1F004, 0x1F0CF, 0x1F0CF,
            0x1F18E, 0x1F18E, 0x1F191, 0x1F19A, 0x1F200, 0x1F251, 0x1F300, 0x1F64F,
            0x1F680, 0x1F6FF, 0x1F7E0, 0x1F7EB, 0x1F90C, 0x1F9FF, 0x1FA70, 0x1FAFF,
            0x20000, 0x2FFFD, 0x30000, 0x3FFFD,
        )

        private fun defaultTabStops(cols: Int): BooleanArray = BooleanArray(cols) { it > 0 && it % 8 == 0 }

        private fun charsetFor(cp: Int): Int = if (cp == '0'.code) CHARSET_DEC_SPECIAL else CHARSET_ASCII

        private fun codePointText(cp: Int): String =
            if (cp < 0x80) ASCII_CELLS[cp].text else String(Character.toChars(cp))

        /** Terminal column width of a printable code point: 0 (combining), 1 or 2 (wide). */
        fun codePointWidth(cp: Int): Int {
            if (cp < 0x300) return 1
            if (cp == 0x200D || cp in 0xFE00..0xFE0F || cp in 0x1F3FB..0x1F3FF ||
                cp in 0xE0100..0xE01EF || cp in 0x1160..0x11FF
            ) {
                return 0
            }
            val type = Character.getType(cp)
            if (type == Character.NON_SPACING_MARK.toInt() ||
                type == Character.ENCLOSING_MARK.toInt() ||
                type == Character.FORMAT.toInt()
            ) {
                return 0
            }
            var i = 0
            while (i < WIDE_RANGES.size) {
                if (cp < WIDE_RANGES[i]) return 1
                if (cp <= WIDE_RANGES[i + 1]) return 2
                i += 2
            }
            return 1
        }

        private fun utf8Length(s: String): Int {
            var bytes = 0
            var i = 0
            while (i < s.length) {
                val ch = s[i]
                if (Character.isHighSurrogate(ch) && i + 1 < s.length && Character.isLowSurrogate(s[i + 1])) {
                    bytes += 4
                    i += 2
                } else {
                    bytes += when {
                        ch.code < 0x80 -> 1
                        ch.code < 0x800 -> 2
                        else -> 3
                    }
                    i++
                }
            }
            return bytes
        }
    }
}
