package com.mythen.core.terminal

import com.mythen.core.SessionLayout
import com.mythen.core.ssh.SshProblem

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
) {
    init {
        require(maxBytesPerSession > 0) { "maxBytesPerSession must be positive" }
        require(maxLinesPerSession > 0) { "maxLinesPerSession must be positive" }
        require(maxQueuedBytesPerSession > 0) { "maxQueuedBytesPerSession must be positive" }
    }

    private class SessionRecord(
        val identity: TerminalSessionIdentity,
        val lifetime: SessionLifetime,
        var status: TerminalStatus,
        val buffer: BoundedTerminalBuffer,
        var draft: String,
        var queuedInputBytes: Int,
        var size: TerminalSize,
        var pendingAlertId: String? = null,
        var lastError: SshProblem? = null,
    )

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
        sessions[identity.sessionId] = SessionRecord(
            identity = identity,
            lifetime = SessionLifetime.TEMPORARY,
            status = TerminalStatus.OPENING,
            buffer = BoundedTerminalBuffer(maxBytesPerSession, maxLinesPerSession),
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
    fun markActive(sessionId: String): TerminalWorkspaceState {
        val record = sessions[sessionId]
        if (record != null) {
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
        return record.buffer.appendRaw(raw)
    }

    @Synchronized
    fun clearBuffer(sessionId: String): TerminalWorkspaceState {
        sessions[sessionId]?.buffer?.clearDisplay()
        return buildSnapshot()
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
        journal.add(TerminalJournalEntry(sessionId = sessionId, id = id, kind = "send", text = text))
        return SendResult.Accepted(bytes)
    }

    @Synchronized
    fun sendSpecialKey(sessionId: String, key: SpecialKey): SendResult {
        val record = sessions[sessionId] ?: return SendResult.NotFound
        if (record.status != TerminalStatus.ACTIVE) return SendResult.ReadOnly(record.status)
        val bytes = key.toBytes()
        if (record.queuedInputBytes + bytes.size > maxQueuedBytesPerSession) {
            return SendResult.QueueFull
        }
        record.queuedInputBytes += bytes.size
        journal.add(TerminalJournalEntry(sessionId = sessionId, id = "key-${++entrySeq}", kind = "key", text = key.name))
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
        val bytes = paste.text.toByteArray(Charsets.UTF_8)
        if (record.queuedInputBytes + bytes.size > maxQueuedBytesPerSession) {
            return SendResult.QueueFull
        }
        pendingPaste = null
        record.queuedInputBytes += bytes.size
        journal.add(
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
        return bounded
    }

    @Synchronized
    fun disconnectSession(sessionId: String, ended: Boolean = false): TerminalWorkspaceState {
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
