package com.mythen.core.terminal

import com.mythen.core.SessionLayout
import com.mythen.core.ssh.SshProblem
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction

private const val MIN_TERMINAL_COLS = 20
private const val MAX_TERMINAL_COLS = 500
private const val MIN_TERMINAL_ROWS = 5
private const val MAX_TERMINAL_ROWS = 200

enum class SessionLifetime {
    TEMPORARY,
}

enum class TerminalStatus {
    OPENING,
    ACTIVE,
    DISCONNECTED,
    ENDED,
    FAILED,
}

data class TerminalSessionIdentity(
    val sessionId: String,
    val profileId: String,
    val hostLabel: String,
    val destination: String,
    val account: String,
    val taskLabel: String,
    val remoteId: String,
    val hostEpoch: Int = 1,
    val controllerEpoch: Int = 1,
    val mode: String = "terminal",
)

enum class SpecialKey {
    ESC,
    TAB,
    CTRL_C,
    CTRL_D,
    CTRL_Z,
    CTRL_L,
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
    BACKSPACE,
    ENTER;

    fun toBytes(): ByteArray = when (this) {
        ESC -> byteArrayOf(0x1B)
        TAB -> byteArrayOf(0x09)
        CTRL_C -> byteArrayOf(0x03)
        CTRL_D -> byteArrayOf(0x04)
        CTRL_Z -> byteArrayOf(0x1A)
        CTRL_L -> byteArrayOf(0x0C)
        UP -> byteArrayOf(0x1B, '['.code.toByte(), 'A'.code.toByte())
        DOWN -> byteArrayOf(0x1B, '['.code.toByte(), 'B'.code.toByte())
        RIGHT -> byteArrayOf(0x1B, '['.code.toByte(), 'C'.code.toByte())
        LEFT -> byteArrayOf(0x1B, '['.code.toByte(), 'D'.code.toByte())
        HOME -> byteArrayOf(0x1B, '['.code.toByte(), 'H'.code.toByte())
        END -> byteArrayOf(0x1B, '['.code.toByte(), 'F'.code.toByte())
        PAGE_UP -> "\u001B[5~".toByteArray(Charsets.US_ASCII)
        PAGE_DOWN -> "\u001B[6~".toByteArray(Charsets.US_ASCII)
        INSERT -> "\u001B[2~".toByteArray(Charsets.US_ASCII)
        DELETE -> "\u001B[3~".toByteArray(Charsets.US_ASCII)
        BACKSPACE -> byteArrayOf(0x7F)
        ENTER -> byteArrayOf('\r'.code.toByte())
    }
}

fun encodeCtrlChar(ch: Char): ByteArray? = when (ch) {
    in 'a'..'z' -> byteArrayOf((ch.code - 'a'.code + 1).toByte())
    in 'A'..'Z' -> byteArrayOf((ch.code - 'A'.code + 1).toByte())
    '[' -> byteArrayOf(0x1B)
    '\\' -> byteArrayOf(0x1C)
    ']' -> byteArrayOf(0x1D)
    '^' -> byteArrayOf(0x1E)
    '_' -> byteArrayOf(0x1F)
    else -> null
}

fun encodeAltChar(ch: Char): ByteArray = byteArrayOf(0x1B) + ch.toString().toByteArray(Charsets.UTF_8)

data class SanitizedOutput(
    val text: String,
    val strippedClipboardRequests: Int,
    val strippedLinks: Int,
    val strippedControlSequences: Int,
    val clearScreen: Boolean = false,
)

/**
 * Strips untrusted terminal escape and control sequences (SEC-007).
 * Produces inert text only: no clipboard writes, no hyperlink actions or URIs, and no side effects.
 */
fun sanitizeTerminalOutput(raw: String): SanitizedOutput {
    if (raw.isEmpty()) {
        return SanitizedOutput("", 0, 0, 0)
    }
    val out = StringBuilder(raw.length)
    var clipboardRequests = 0
    var links = 0
    var controls = 0
    var clearScreen = false
    var i = 0
    val n = raw.length

    fun skipStringTerminated(startIndex: Int): Int {
        var idx = startIndex
        while (idx < n) {
            val c = raw[idx]
            if (c == '\u0007' || c == '\u009C') {
                return idx + 1
            }
            if (c == '\u001B' && idx + 1 < n && raw[idx + 1] == '\\') {
                return idx + 2
            }
            idx++
        }
        return idx
    }

    fun consumeOsc(startIndex: Int): Int {
        var idx = startIndex
        val payloadEnd: Int
        val nextIndex: Int
        while (true) {
            if (idx >= n) {
                payloadEnd = n
                nextIndex = n
                break
            }
            val c = raw[idx]
            if (c == '\u0007' || c == '\u009C') {
                payloadEnd = idx
                nextIndex = idx + 1
                break
            }
            if (c == '\u001B' && idx + 1 < n && raw[idx + 1] == '\\') {
                payloadEnd = idx
                nextIndex = idx + 2
                break
            }
            idx++
        }
        val payload = raw.substring(startIndex, payloadEnd)
        val firstSemi = payload.indexOf(';')
        val command = if (firstSemi >= 0) payload.substring(0, firstSemi) else payload
        when (command) {
            "52" -> clipboardRequests++
            "8" -> {
                val rest = if (firstSemi >= 0) payload.substring(firstSemi + 1) else ""
                val secondSemi = rest.indexOf(';')
                val uri = if (secondSemi >= 0) rest.substring(secondSemi + 1) else ""
                if (uri.isNotEmpty()) {
                    links++
                } else {
                    controls++
                }
            }
            else -> controls++
        }
        return nextIndex
    }

    fun consumeCsi(startIndex: Int): Int {
        var idx = startIndex
        val paramStart = idx
        while (idx < n && raw[idx].code in 0x30..0x3F) idx++
        val paramEnd = idx
        val intermediateStart = idx
        while (idx < n && raw[idx].code in 0x20..0x2F) idx++
        val intermediateEnd = idx
        val finalByte = if (idx < n && raw[idx].code in 0x40..0x7E) {
            raw[idx].also { idx++ }
        } else {
            null
        }
        if (finalByte == 'J' && intermediateStart == intermediateEnd) {
            val params = raw.substring(paramStart, paramEnd)
            if (params.all { it in '0'..'9' || it == ';' } &&
                params.split(';').any { it == "2" || it == "3" }
            ) {
                clearScreen = true
                out.setLength(0)
            }
        }
        controls++
        return idx
    }

    while (i < n) {
        val ch = raw[i]
        when (ch) {
            '\u001B' -> {
                if (i + 1 >= n) {
                    controls++
                    i++
                } else {
                    when (raw[i + 1]) {
                        ']' -> i = consumeOsc(i + 2)
                        '[' -> i = consumeCsi(i + 2)
                        'c' -> {
                            clearScreen = true
                            out.setLength(0)
                            controls++
                            i += 2
                        }
                        'P', 'X', '^', '_' -> {
                            controls++
                            i = skipStringTerminated(i + 2)
                        }
                        '(', ')', '*', '+', '#', '%' -> {
                            controls++
                            i = (i + 3).coerceAtMost(n)
                        }
                        else -> {
                            controls++
                            val nextCode = raw[i + 1].code
                            i = if (nextCode in 0x20..0x7E) i + 2 else i + 1
                        }
                    }
                }
            }
            '\u009D' -> i = consumeOsc(i + 1)
            '\u009B' -> i = consumeCsi(i + 1)
            '\u0090', '\u0098', '\u009E', '\u009F' -> {
                controls++
                i = skipStringTerminated(i + 1)
            }
            '\r' -> {
                if (i + 1 < n && raw[i + 1] == '\n') {
                    out.append('\n')
                    i += 2
                } else {
                    i++
                }
            }
            '\n', '\t' -> {
                out.append(ch)
                i++
            }
            else -> {
                val code = ch.code
                if (code in 0x00..0x1F || code == 0x7F || code in 0x80..0x9F) {
                    controls++
                } else {
                    out.append(ch)
                }
                i++
            }
        }
    }

    return SanitizedOutput(
        text = out.toString(),
        strippedClipboardRequests = clipboardRequests,
        strippedLinks = links,
        strippedControlSequences = controls,
        clearScreen = clearScreen,
    )
}

data class TerminalBufferSnapshot(
    val text: String,
    val droppedBytes: Long,
    val droppedLines: Long,
    val truncated: Boolean,
    val strippedClipboardRequests: Int,
    val strippedLinks: Int,
    val strippedControlSequences: Int,
)

class BoundedTerminalBuffer(
    val maxBytes: Int = 131_072,
    val maxLines: Int = 1_500,
) {
    init {
        require(maxBytes > 0) { "maxBytes must be positive" }
        require(maxLines > 0) { "maxLines must be positive" }
    }

    private val content = StringBuilder()
    private var byteCount: Int = 0
    private var newlineCount: Int = 0

    var droppedBytes: Long = 0L
        private set

    var droppedLines: Long = 0L
        private set

    var truncated: Boolean = false
        private set

    var strippedClipboardRequests: Int = 0
        private set

    var strippedLinks: Int = 0
        private set

    var strippedControlSequences: Int = 0
        private set

    val text: String
        get() = content.toString()

    fun clearDisplay() {
        content.setLength(0)
        byteCount = 0
        newlineCount = 0
        droppedBytes = 0L
        droppedLines = 0L
        truncated = false
    }

    fun appendRaw(raw: String): SanitizedOutput {
        val sanitized = sanitizeTerminalOutput(raw)
        strippedClipboardRequests += sanitized.strippedClipboardRequests
        strippedLinks += sanitized.strippedLinks
        strippedControlSequences += sanitized.strippedControlSequences

        if (sanitized.clearScreen) {
            clearDisplay()
        }

        val clean = sanitized.text
        if (clean.isNotEmpty()) {
            content.append(clean)
            byteCount += utf8ByteLength(clean, 0, clean.length)
            for (ch in clean) {
                if (ch == '\n') newlineCount++
            }
            trimToBounds()
        }
        return sanitized
    }

    fun snapshot(): TerminalBufferSnapshot = TerminalBufferSnapshot(
        text = content.toString(),
        droppedBytes = droppedBytes,
        droppedLines = droppedLines,
        truncated = truncated,
        strippedClipboardRequests = strippedClipboardRequests,
        strippedLinks = strippedLinks,
        strippedControlSequences = strippedControlSequences,
    )

    private fun currentLineCount(): Int {
        if (content.isEmpty()) return 0
        return newlineCount + if (content[content.length - 1] == '\n') 0 else 1
    }

    private fun trimToBounds() {
        var lineCount = currentLineCount()
        if (lineCount > maxLines) {
            val linesToDrop = lineCount - maxLines
            var droppedNow = 0
            var idx = 0
            while (idx < content.length && droppedNow < linesToDrop) {
                if (content[idx] == '\n') {
                    droppedNow++
                }
                idx++
            }
            if (idx > 0) {
                dropPrefix(idx, droppedNow)
            }
        }

        if (byteCount > maxBytes) {
            val excessBytes = byteCount - maxBytes
            var accumulatedBytes = 0
            var cutIndex = 0
            var nlInCut = 0
            while (cutIndex < content.length && accumulatedBytes < excessBytes) {
                val ch = content[cutIndex]
                val charLen: Int
                val utf8Len: Int
                if (Character.isHighSurrogate(ch) &&
                    cutIndex + 1 < content.length &&
                    Character.isLowSurrogate(content[cutIndex + 1])
                ) {
                    charLen = 2
                    utf8Len = 4
                } else {
                    charLen = 1
                    utf8Len = utf8CharBytes(ch)
                }
                if (ch == '\n') nlInCut++
                accumulatedBytes += utf8Len
                cutIndex += charLen
            }

            if (cutIndex > 0) {
                // Prefer ending the cut on a newline when one exists before the final char.
                var alignedCut = cutIndex
                var alignedNl = nlInCut
                if (content[cutIndex - 1] != '\n') {
                    var scan = cutIndex
                    while (scan < content.length - 1) {
                        if (content[scan] == '\n') {
                            alignedCut = scan + 1
                            alignedNl = nlInCut + 1
                            break
                        }
                        scan++
                    }
                }
                dropPrefix(alignedCut, alignedNl)
            }
        }
    }

    private fun dropPrefix(endExclusive: Int, newlinesRemoved: Int) {
        val removedBytes = utf8ByteLength(content, 0, endExclusive)
        content.delete(0, endExclusive)
        byteCount = (byteCount - removedBytes).coerceAtLeast(0)
        newlineCount = (newlineCount - newlinesRemoved).coerceAtLeast(0)
        droppedBytes += removedBytes.toLong()
        droppedLines += newlinesRemoved.toLong()
        truncated = droppedBytes > 0L || droppedLines > 0L
    }

    private fun utf8ByteLength(seq: CharSequence, start: Int, end: Int): Int {
        var bytes = 0
        var i = start
        while (i < end) {
            val ch = seq[i]
            if (Character.isHighSurrogate(ch) && i + 1 < end && Character.isLowSurrogate(seq[i + 1])) {
                bytes += 4
                i += 2
            } else {
                bytes += utf8CharBytes(ch)
                i++
            }
        }
        return bytes
    }

    private fun utf8CharBytes(ch: Char): Int = when {
        ch.code < 0x80 -> 1
        ch.code < 0x800 -> 2
        else -> 3
    }
}

data class PendingPaste(
    val targetSessionId: String,
    val text: String,
    val lineCount: Int,
    val frozenBySwitch: Boolean,
)

data class TerminalJournalEntry(
    val sessionId: String,
    val id: String,
    val kind: String,
    val text: String,
)

data class TerminalSize(
    val cols: Int,
    val rows: Int,
)

data class TerminalSessionSnapshot(
    val identity: TerminalSessionIdentity,
    val lifetime: SessionLifetime,
    val status: TerminalStatus,
    val buffer: TerminalBufferSnapshot,
    val draft: String,
    val queuedInputBytes: Int,
    val maxQueuedBytes: Int,
    val inputPaused: Boolean,
    val size: TerminalSize,
    val pendingAlertId: String?,
    val lastError: SshProblem?,
    /** Styled VT screen (primary or alternate), scrollback and input modes. Inert display data (SEC-007). */
    val vtSnapshot: VtSnapshot = VtSnapshot.empty(size.cols, size.rows),
)

data class TerminalWorkspaceState(
    val layout: SessionLayout = SessionLayout.GROUPED_PANEL,
    val sessions: List<TerminalSessionSnapshot> = emptyList(),
    val selectedSessionId: String? = null,
    val focusedSessionId: String? = null,
    val pendingPaste: PendingPaste? = null,
    val journal: List<TerminalJournalEntry> = emptyList(),
    val orientation: String = "portrait",
)

sealed interface SendResult {
    data class Accepted(val bytes: ByteArray) : SendResult {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Accepted) return false
            return bytes.contentEquals(other.bytes)
        }

        override fun hashCode(): Int = bytes.contentHashCode()
    }

    data class ReadOnly(val status: TerminalStatus) : SendResult
    data object QueueFull : SendResult
    data object NotFound : SendResult
    data object Empty : SendResult
    data class Refused(val reason: String) : SendResult
}

class TerminalWorkspaceManager(
    private val maxBytesPerSession: Int = 131_072,
    private val maxLinesPerSession: Int = 1_500,
    private val maxQueuedBytesPerSession: Int = 16_384,
    private val scrollbackLinesPerSession: Int = VtEmulator.DEFAULT_SCROLLBACK_LINES,
    private val captureFixtureJournal: Boolean = false,
) {
    init {
        require(maxBytesPerSession > 0) { "maxBytesPerSession must be positive" }
        require(maxLinesPerSession > 0) { "maxLinesPerSession must be positive" }
        require(maxQueuedBytesPerSession > 0) { "maxQueuedBytesPerSession must be positive" }
        require(scrollbackLinesPerSession >= 0) { "scrollbackLinesPerSession must not be negative" }
    }

    private class SessionRecord(
        val identity: TerminalSessionIdentity,
        val lifetime: SessionLifetime,
        var status: TerminalStatus,
        val buffer: BoundedTerminalBuffer,
        val vt: VtEmulator,
        var draft: String,
        var queuedInputBytes: Int,
        var size: TerminalSize,
        var pendingAlertId: String? = null,
        var lastError: SshProblem? = null,
    ) {
        val utf8Decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
        val utf8Carry: ByteBuffer = ByteBuffer.allocate(8)
    }

    private var layout: SessionLayout = SessionLayout.GROUPED_PANEL
    private val sessions = linkedMapOf<String, SessionRecord>()
    private var selectedSessionId: String? = null
    private var focusedSessionId: String? = null
    private var pendingPaste: PendingPaste? = null
    private val journal = mutableListOf<TerminalJournalEntry>()
    private var orientation: String = "portrait"
    private var entrySeq: Long = 0L

    @Synchronized
    fun snapshot(): TerminalWorkspaceState = buildSnapshot()

    @Synchronized
    fun openSession(
        identity: TerminalSessionIdentity,
        initialSize: TerminalSize = TerminalSize(80, 24),
        initialDraft: String = "",
        select: Boolean = true,
    ): TerminalWorkspaceState {
        val boundedSize = TerminalSize(
            cols = initialSize.cols.coerceIn(MIN_TERMINAL_COLS, MAX_TERMINAL_COLS),
            rows = initialSize.rows.coerceIn(MIN_TERMINAL_ROWS, MAX_TERMINAL_ROWS),
        )
        // Reusing a local locator never reauthorizes a previous attachment's pending input.
        if (pendingPaste?.targetSessionId == identity.sessionId) pendingPaste = null
        sessions[identity.sessionId] = SessionRecord(
            identity = identity,
            lifetime = SessionLifetime.TEMPORARY,
            status = TerminalStatus.OPENING,
            buffer = BoundedTerminalBuffer(maxBytesPerSession, maxLinesPerSession),
            vt = VtEmulator(boundedSize.cols, boundedSize.rows, scrollbackLinesPerSession),
            draft = initialDraft,
            queuedInputBytes = 0,
            size = boundedSize,
        )
        if (select) {
            selectedSessionId = identity.sessionId
            focusedSessionId = identity.sessionId
            pendingPaste = pendingPaste?.let { paste ->
                paste.copy(frozenBySwitch = paste.targetSessionId != identity.sessionId)
            }
        }
        return buildSnapshot()
    }

    @Synchronized
    fun isSelectedActive(sessionId: String): Boolean =
        selectedSessionId == sessionId && sessions[sessionId]?.status == TerminalStatus.ACTIVE

    @Synchronized
    fun markActive(sessionId: String): TerminalWorkspaceState {
        val record = sessions[sessionId]
        if (record?.status == TerminalStatus.OPENING) {
            record.status = TerminalStatus.ACTIVE
            record.lastError = null
        }
        return buildSnapshot()
    }

    @Synchronized
    fun markFailed(sessionId: String, problem: SshProblem): TerminalWorkspaceState {
        val record = sessions[sessionId]
        if (record != null) {
            record.status = TerminalStatus.FAILED
            record.lastError = problem
        }
        return buildSnapshot()
    }

    @Synchronized
    fun selectSession(sessionId: String): TerminalWorkspaceState {
        if (!sessions.containsKey(sessionId)) {
            return buildSnapshot()
        }
        selectedSessionId = sessionId
        focusedSessionId = sessionId
        pendingPaste = pendingPaste?.let { paste ->
            paste.copy(frozenBySwitch = paste.targetSessionId != sessionId)
        }
        return buildSnapshot()
    }

    @Synchronized
    fun setLayout(layout: SessionLayout): TerminalWorkspaceState {
        this.layout = layout
        return buildSnapshot()
    }

    @Synchronized
    fun rotate(orientation: String): TerminalWorkspaceState {
        this.orientation = orientation
        return buildSnapshot()
    }

    @Synchronized
    fun updateDraft(sessionId: String, draft: String): TerminalWorkspaceState {
        sessions[sessionId]?.draft = draft
        return buildSnapshot()
    }

    @Synchronized
    fun appendOutput(sessionId: String, raw: String): SanitizedOutput {
        val record = sessions[sessionId] ?: return SanitizedOutput("", 0, 0, 0)
        record.vt.feed(raw)
        return record.buffer.appendRaw(raw)
    }

    /**
     * Streams raw UTF-8 bytes into a session, preserving multi-byte UTF-8 characters and split escape
     * sequences across arbitrary chunk boundaries.
     */
    @Synchronized
    fun appendOutputBytes(
        sessionId: String,
        bytes: ByteArray,
        offset: Int = 0,
        length: Int = bytes.size - offset,
    ): SanitizedOutput {
        require(offset >= 0 && length >= 0 && offset + length <= bytes.size) { "invalid range" }
        val record = sessions[sessionId] ?: return SanitizedOutput("", 0, 0, 0)
        if (length == 0) return SanitizedOutput("", 0, 0, 0)
        record.vt.feedBytes(bytes, offset, length)
        val decoded = decodeUtf8Chunk(record, bytes, offset, length)
        return if (decoded.isEmpty()) SanitizedOutput("", 0, 0, 0) else record.buffer.appendRaw(decoded)
    }

    private fun decodeUtf8Chunk(record: SessionRecord, bytes: ByteArray, offset: Int, length: Int): String {
        val sb = StringBuilder(length)
        val out = CharBuffer.allocate(256)
        var pos = offset
        val end = offset + length
        if (record.utf8Carry.position() > 0) {
            while (pos < end && record.utf8Carry.hasRemaining()) {
                record.utf8Carry.put(bytes[pos++])
                record.utf8Carry.flip()
                out.clear()
                record.utf8Decoder.decode(record.utf8Carry, out, false)
                out.flip()
                if (out.hasRemaining()) {
                    sb.append(out)
                    record.utf8Carry.compact()
                    if (record.utf8Carry.position() == 0) break
                } else {
                    record.utf8Carry.compact()
                }
            }
            if (record.utf8Carry.position() > 0 && pos >= end) {
                return sb.toString()
            }
        }
        val mainIn = ByteBuffer.wrap(bytes, pos, end - pos)
        while (mainIn.hasRemaining()) {
            out.clear()
            val res = record.utf8Decoder.decode(mainIn, out, false)
            out.flip()
            if (out.hasRemaining()) sb.append(out)
            if (!res.isOverflow) break
        }
        if (mainIn.hasRemaining()) {
            record.utf8Carry.put(mainIn)
        }
        return sb.toString()
    }

    @Synchronized
    fun clearBuffer(sessionId: String): TerminalWorkspaceState {
        val record = sessions[sessionId]
        if (record != null) {
            record.buffer.clearDisplay()
            record.vt.clearDisplay()
        }
        return buildSnapshot()
    }

    /**
     * Returns and clears fixed-format terminal replies (DA, DSR, cursor position) queued by the emulator.
     * Replies never contain host data or output-derived text. Sessions that are not ACTIVE drop pending
     * replies so a stale answer is never delivered after a disconnect or to another session.
     */
    @Synchronized
    fun drainTerminalResponses(sessionId: String): ByteArray {
        val record = sessions[sessionId] ?: return ByteArray(0)
        val bytes = record.vt.drainResponses()
        return if (record.status == TerminalStatus.ACTIVE) bytes else ByteArray(0)
    }

    @Synchronized
    fun queueAndSendInput(
        sessionId: String,
        text: String,
        entryId: String? = null,
    ): SendResult {
        val record = sessions[sessionId] ?: return SendResult.NotFound
        if (record.status != TerminalStatus.ACTIVE) return SendResult.ReadOnly(record.status)
        if (text.isEmpty()) return SendResult.Empty
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (record.queuedInputBytes + bytes.size > maxQueuedBytesPerSession) {
            return SendResult.QueueFull
        }
        record.queuedInputBytes += bytes.size
        val id = entryId ?: "send-${++entrySeq}"
        if (captureFixtureJournal) journal.add(TerminalJournalEntry(sessionId = sessionId, id = id, kind = "send", text = text))
        return SendResult.Accepted(bytes)
    }

    @Synchronized
    fun sendSpecialKey(sessionId: String, key: SpecialKey): SendResult {
        val record = sessions[sessionId] ?: return SendResult.NotFound
        if (record.status != TerminalStatus.ACTIVE) return SendResult.ReadOnly(record.status)
        return acceptKeyBytes(record, record.vt.encodeSpecialKey(key), key.name)
    }

    /** Sends an extended key (PgUp, PgDn, Home, End, F1..F12 and modified variants), honouring DECCKM. */
    @Synchronized
    fun sendVtKey(
        sessionId: String,
        key: VtKey,
        modifiers: VtModifiers = VtModifiers.NONE,
    ): SendResult {
        val record = sessions[sessionId] ?: return SendResult.NotFound
        if (record.status != TerminalStatus.ACTIVE) return SendResult.ReadOnly(record.status)
        return acceptKeyBytes(record, record.vt.encodeKey(key, modifiers), modifiers.label() + key.name)
    }

    /** Sends Ctrl+letter or Alt+key combinations. Unsupported Ctrl combinations are refused. */
    @Synchronized
    fun sendModifiedChar(
        sessionId: String,
        codePoint: Int,
        modifiers: VtModifiers,
    ): SendResult {
        val record = sessions[sessionId] ?: return SendResult.NotFound
        if (record.status != TerminalStatus.ACTIVE) return SendResult.ReadOnly(record.status)
        val bytes = record.vt.encodeChar(codePoint, modifiers) ?: return SendResult.Refused("unsupported_key")
        val label = modifiers.label() + String(Character.toChars(codePoint)).uppercase()
        return acceptKeyBytes(record, bytes, label)
    }

    private fun acceptKeyBytes(record: SessionRecord, bytes: ByteArray, label: String): SendResult {
        if (record.queuedInputBytes + bytes.size > maxQueuedBytesPerSession) {
            return SendResult.QueueFull
        }
        record.queuedInputBytes += bytes.size
        if (captureFixtureJournal) journal.add(
            TerminalJournalEntry(
                sessionId = record.identity.sessionId,
                id = "key-${++entrySeq}",
                kind = "key",
                text = label,
            ),
        )
        return SendResult.Accepted(bytes)
    }

    @Synchronized
    fun requestPastePreview(sessionId: String, text: String): TerminalWorkspaceState {
        if (!sessions.containsKey(sessionId)) {
            return buildSnapshot()
        }
        val normalized = text.replace("\r\n", "\n").replace("\r", "\n")
        val lineCount = if (normalized.isEmpty()) 0 else normalized.count { it == '\n' } + 1
        pendingPaste = PendingPaste(
            targetSessionId = sessionId,
            text = text,
            lineCount = lineCount,
            frozenBySwitch = selectedSessionId != sessionId,
        )
        return buildSnapshot()
    }

    @Synchronized
    fun confirmPaste(callerSessionId: String): SendResult {
        val paste = pendingPaste ?: return SendResult.Refused("no_pending_paste")
        if (paste.targetSessionId != callerSessionId) {
            return SendResult.Refused("target_mismatch")
        }
        if (paste.frozenBySwitch) {
            return SendResult.Refused("frozen_by_switch")
        }
        if (selectedSessionId != callerSessionId) {
            return SendResult.Refused("not_selected")
        }
        val record = sessions[callerSessionId] ?: return SendResult.NotFound
        if (record.status != TerminalStatus.ACTIVE) {
            return SendResult.ReadOnly(record.status)
        }
        if (paste.text.isEmpty()) {
            pendingPaste = null
            return SendResult.Empty
        }
        val bytes = record.vt.encodePaste(paste.text)
        if (record.queuedInputBytes + bytes.size > maxQueuedBytesPerSession) {
            return SendResult.QueueFull
        }
        pendingPaste = null
        record.queuedInputBytes += bytes.size
        if (captureFixtureJournal) journal.add(
            TerminalJournalEntry(
                sessionId = callerSessionId,
                id = "paste-${++entrySeq}",
                kind = "paste",
                text = paste.text,
            ),
        )
        return SendResult.Accepted(bytes)
    }

    @Synchronized
    fun cancelPaste(): TerminalWorkspaceState {
        pendingPaste = null
        return buildSnapshot()
    }

    @Synchronized
    fun enqueueBytesForTest(sessionId: String, count: Int) {
        if (count <= 0) return
        val record = sessions[sessionId] ?: return
        record.queuedInputBytes += count
    }

    @Synchronized
    fun markBytesFlushed(sessionId: String, count: Int) {
        if (count <= 0) return
        val record = sessions[sessionId] ?: return
        record.queuedInputBytes = (record.queuedInputBytes - count).coerceAtLeast(0)
    }

    @Synchronized
    fun queueResize(sessionId: String, cols: Int, rows: Int): TerminalSize? {
        val record = sessions[sessionId] ?: return null
        if (record.status != TerminalStatus.ACTIVE) return null
        val bounded = TerminalSize(
            cols = cols.coerceIn(MIN_TERMINAL_COLS, MAX_TERMINAL_COLS),
            rows = rows.coerceIn(MIN_TERMINAL_ROWS, MAX_TERMINAL_ROWS),
        )
        if (bounded == record.size) return null
        record.size = bounded
        record.vt.resize(bounded.cols, bounded.rows)
        return bounded
    }

    @Synchronized
    fun disconnectSession(sessionId: String, ended: Boolean = false): TerminalWorkspaceState {
        if (pendingPaste?.targetSessionId == sessionId) pendingPaste = null
        val record = sessions[sessionId]
        if (record != null) {
            record.status = if (ended) TerminalStatus.ENDED else TerminalStatus.DISCONNECTED
        }
        return buildSnapshot()
    }

    @Synchronized
    fun markProfileDisconnected(profileId: String): List<String> {
        val affected = mutableListOf<String>()
        for (record in sessions.values) {
            if (record.identity.profileId == profileId &&
                record.status != TerminalStatus.ENDED &&
                record.status != TerminalStatus.DISCONNECTED
            ) {
                if (pendingPaste?.targetSessionId == record.identity.sessionId) pendingPaste = null
                record.status = TerminalStatus.DISCONNECTED
                affected.add(record.identity.sessionId)
            }
        }
        return affected
    }

    @Synchronized
    fun recordAlert(sessionId: String, alertId: String): TerminalWorkspaceState {
        sessions[sessionId]?.pendingAlertId = alertId
        return buildSnapshot()
    }

    @Synchronized
    fun dismissAlert(sessionId: String): TerminalWorkspaceState {
        sessions[sessionId]?.pendingAlertId = null
        return buildSnapshot()
    }

    @Synchronized
    fun removeSession(sessionId: String): TerminalWorkspaceState {
        sessions.remove(sessionId)
        if (pendingPaste?.targetSessionId == sessionId) {
            pendingPaste = null
        }
        if (selectedSessionId == sessionId) {
            selectedSessionId = sessions.keys.lastOrNull()
        }
        if (focusedSessionId == sessionId) {
            focusedSessionId = selectedSessionId
        }
        return buildSnapshot()
    }

    private fun buildSnapshot(): TerminalWorkspaceState {
        val sessionSnapshots = sessions.values.map { record ->
            TerminalSessionSnapshot(
                identity = record.identity,
                lifetime = record.lifetime,
                status = record.status,
                buffer = record.buffer.snapshot(),
                draft = record.draft,
                queuedInputBytes = record.queuedInputBytes,
                maxQueuedBytes = maxQueuedBytesPerSession,
                inputPaused = record.queuedInputBytes >= maxQueuedBytesPerSession,
                size = record.size,
                pendingAlertId = record.pendingAlertId,
                lastError = record.lastError,
                vtSnapshot = record.vt.snapshot(),
            )
        }
        return TerminalWorkspaceState(
            layout = layout,
            sessions = sessionSnapshots,
            selectedSessionId = selectedSessionId,
            focusedSessionId = focusedSessionId,
            pendingPaste = pendingPaste,
            journal = journal.toList(),
            orientation = orientation,
        )
    }
}
