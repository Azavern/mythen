package com.mythen.android.terminal

import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.mythen.core.SessionLayout
import com.mythen.core.ssh.SshConnection
import com.mythen.core.ssh.SshFailure
import com.mythen.core.ssh.SshProblem
import com.mythen.core.ssh.SshProfile
import com.mythen.core.ssh.TerminalChannel
import com.mythen.core.terminal.SendResult
import com.mythen.core.terminal.SpecialKey
import com.mythen.core.terminal.TerminalSize
import com.mythen.core.terminal.TerminalStatus
import com.mythen.core.terminal.TerminalSessionIdentity
import com.mythen.core.terminal.TerminalWorkspaceManager
import com.mythen.core.terminal.TerminalWorkspaceState
import com.mythen.core.terminal.encodeCtrlChar
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Bridges active SSH connections and [TerminalWorkspaceManager] for Phase 04 temporary
 * terminal sessions (FR-011, FR-012, SEC-004, SEC-007).
 *
 * Isolates per-session PTY I/O onto dedicated daemon threads/executors, decodes UTF-8
 * safely across read boundaries, throttles output-driven UI updates, and ensures no
 * session content or credentials are ever logged.
 */
class AndroidTerminalController(
    private val context: Context,
    private val connectionProvider: (String) -> SshConnection?,
    private val isLocked: () -> Boolean,
    private val onStateChanged: (TerminalWorkspaceState) -> Unit,
    private val onClipboardEmpty: () -> Unit = {},
    initialLayout: SessionLayout = SessionLayout.GROUPED_PANEL,
) {
    private val manager = TerminalWorkspaceManager()
    private val channels = ConcurrentHashMap<String, TerminalChannel>()
    private val writerExecutors = ConcurrentHashMap<String, ExecutorService>()
    private val readerThreads = ConcurrentHashMap<String, Thread>()
    private val openThreads = ConcurrentHashMap<String, Thread>()
    private val profileCounters = ConcurrentHashMap<String, AtomicInteger>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val destroyed = AtomicBoolean(false)

    private val throttleLock = Any()
    private var lastEmitMs = 0L
    private var outputEmitScheduled = false

    @Volatile
    private var latestState: TerminalWorkspaceState = manager.setLayout(initialLayout)

    val state: TerminalWorkspaceState
        get() = latestState

    private val outputEmitRunnable = Runnable {
        if (destroyed.get()) return@Runnable
        val snapshot = synchronized(throttleLock) {
            outputEmitScheduled = false
            lastEmitMs = monotonicMs()
            manager.snapshot().also { latestState = it }
        }
        onStateChanged(snapshot)
    }

    fun openTerminalForProfile(
        profile: SshProfile,
        taskLabel: String? = null,
        cols: Int = DEFAULT_COLS,
        rows: Int = DEFAULT_ROWS,
    ): String? {
        if (destroyed.get() || isLocked()) return null

        val resolvedTaskLabel = if (taskLabel.isNullOrBlank()) {
            val n = profileCounters.computeIfAbsent(profile.id) { AtomicInteger(0) }.incrementAndGet()
            "Terminal #$n"
        } else {
            taskLabel
        }

        val sessionId = UUID.randomUUID().toString()
        val identity = TerminalSessionIdentity(
            sessionId = sessionId,
            profileId = profile.id,
            hostLabel = profile.label,
            destination = "${profile.target.account}@${profile.target.normalizedHost}:${profile.target.port}",
            account = profile.target.account,
            taskLabel = resolvedTaskLabel,
            remoteId = "pty-${sessionId.take(8)}",
        )

        val openingState = manager.openSession(
            identity = identity,
            initialSize = TerminalSize(cols, rows),
        )
        emitImmediate(openingState)

        val openThread = Thread({
            try {
                if (destroyed.get() || isLocked() || !isSessionOpening(sessionId)) {
                    failOrDisconnectIfOpening(sessionId, problem = null)
                    return@Thread
                }

                val connection = connectionProvider(profile.id)
                if (connection == null || !connection.active) {
                    failOrDisconnectIfOpening(sessionId, problem = SshProblem.UNREACHABLE)
                    return@Thread
                }

                val channel = try {
                    connection.openTerminal(cols, rows)
                } catch (failure: SshFailure) {
                    val problem = when (failure.reason) {
                        SshProblem.SHELL_DENIED -> SshProblem.SHELL_DENIED
                        SshProblem.UNSUPPORTED -> SshProblem.UNSUPPORTED
                        else -> SshProblem.UNREACHABLE
                    }
                    failOrDisconnectIfOpening(sessionId, problem = problem)
                    return@Thread
                } catch (_: Exception) {
                    val problem = if (connection.active) {
                        SshProblem.SHELL_DENIED
                    } else {
                        SshProblem.UNREACHABLE
                    }
                    failOrDisconnectIfOpening(sessionId, problem = problem)
                    return@Thread
                }

                if (destroyed.get() || isLocked() || !isSessionOpening(sessionId)) {
                    closeQuietly(channel)
                    failOrDisconnectIfOpening(sessionId, problem = null)
                    return@Thread
                }

                val writer = createWriterExecutor(sessionId)
                channels[sessionId] = channel
                writerExecutors[sessionId] = writer

                if (destroyed.get() || isLocked() || !isSessionOpening(sessionId)) {
                    releaseSessionResources(sessionId)
                    failOrDisconnectIfOpening(sessionId, problem = null)
                    return@Thread
                }

                val activeSnapshot = manager.markActive(sessionId)
                emitImmediate(activeSnapshot)
                startReaderThread(sessionId, channel)
            } finally {
                openThreads.remove(sessionId)
            }
        }, "mythen-term-open-${sessionId.take(8)}").apply {
            isDaemon = true
        }

        openThreads[sessionId] = openThread
        openThread.start()
        return sessionId
    }

    fun selectSession(sessionId: String) {
        if (destroyed.get()) return
        emitImmediate(manager.selectSession(sessionId))
    }

    fun setLayout(layout: SessionLayout) {
        if (destroyed.get()) return
        emitImmediate(manager.setLayout(layout))
    }

    fun rotate(orientation: String) {
        if (destroyed.get()) return
        emitImmediate(manager.rotate(orientation))
    }

    fun updateDraft(sessionId: String, draft: String) {
        if (destroyed.get()) return
        emitImmediate(manager.updateDraft(sessionId, draft))
    }

    fun sendDraft(sessionId: String, appendNewline: Boolean = true): Boolean {
        if (destroyed.get() || isLocked()) return false
        val session = manager.snapshot().sessions.find { it.identity.sessionId == sessionId }
            ?: return false
        val payload = if (appendNewline) "${session.draft}\r" else session.draft
        val result = manager.queueAndSendInput(sessionId, payload)
        if (result !is SendResult.Accepted) {
            emitImmediate(manager.snapshot())
            return false
        }
        emitImmediate(manager.updateDraft(sessionId, ""))
        enqueueWrite(sessionId, result.bytes)
        return true
    }

    fun sendSpecialKey(sessionId: String, key: SpecialKey): Boolean {
        if (destroyed.get() || isLocked()) return false
        val result = manager.sendSpecialKey(sessionId, key)
        if (result !is SendResult.Accepted) {
            emitImmediate(manager.snapshot())
            return false
        }
        emitImmediate(manager.snapshot())
        enqueueWrite(sessionId, result.bytes)
        return true
    }

    fun sendCtrlChar(sessionId: String, ch: Char): Boolean {
        if (destroyed.get() || isLocked()) return false
        val encoded = encodeCtrlChar(ch) ?: return false
        val text = String(encoded, Charsets.US_ASCII)
        val result = manager.queueAndSendInput(sessionId, text, entryId = null)
        if (result !is SendResult.Accepted) {
            emitImmediate(manager.snapshot())
            return false
        }
        emitImmediate(manager.snapshot())
        enqueueWrite(sessionId, result.bytes)
        return true
    }

    fun requestPasteFromClipboard(sessionId: String) {
        if (destroyed.get() || isLocked()) return
        val text = readClipboardPlainText()
        if (text.isNullOrEmpty()) {
            onClipboardEmpty()
            return
        }
        emitImmediate(manager.requestPastePreview(sessionId, text))
    }

    fun requestPastePreview(sessionId: String, text: String) {
        if (destroyed.get() || isLocked()) return
        emitImmediate(manager.requestPastePreview(sessionId, text))
    }

    fun confirmPaste(callerSessionId: String): Boolean {
        if (destroyed.get() || isLocked()) return false
        val result = manager.confirmPaste(callerSessionId)
        emitImmediate(manager.snapshot())
        if (result !is SendResult.Accepted) {
            return false
        }
        enqueueWrite(callerSessionId, result.bytes)
        return true
    }

    fun cancelPaste() {
        if (destroyed.get()) return
        emitImmediate(manager.cancelPaste())
    }

    fun clearTerminal(sessionId: String) {
        if (destroyed.get()) return
        val cleared = manager.clearBuffer(sessionId)
        emitImmediate(cleared)
        if (isLocked()) return
        val session = cleared.sessions.find { it.identity.sessionId == sessionId } ?: return
        if (session.status != TerminalStatus.ACTIVE) return
        val result = manager.sendSpecialKey(sessionId, SpecialKey.CTRL_L)
        if (result is SendResult.Accepted) {
            emitImmediate(manager.snapshot())
            enqueueWrite(sessionId, result.bytes)
        }
    }

    fun resizeSession(sessionId: String, cols: Int, rows: Int) {
        if (destroyed.get() || isLocked()) return
        val nextSize = manager.queueResize(sessionId, cols, rows) ?: return
        emitImmediate(manager.snapshot())
        val channel = channels[sessionId] ?: return
        val writer = writerExecutors[sessionId] ?: return
        if (writer.isShutdown) return
        try {
            writer.execute {
                if (destroyed.get() || isLocked() || !channel.active) return@execute
                try {
                    channel.resize(nextSize.cols, nextSize.rows)
                } catch (_: Exception) {
                    // Best-effort resize; dropped channels are handled by reader/write errors.
                }
            }
        } catch (_: RejectedExecutionException) {
            // Session writer executor already shutting down.
        }
    }

    fun disconnectSession(sessionId: String, ended: Boolean = false) {
        if (destroyed.get()) return
        val snapshot = manager.disconnectSession(sessionId, ended = ended)
        emitImmediate(snapshot)
        releaseSessionResourcesOffMain(sessionId)
    }

    fun onProfileDisconnected(profileId: String) {
        if (destroyed.get()) return
        val affectedIds = manager.markProfileDisconnected(profileId)
        emitImmediate(manager.snapshot())
        if (affectedIds.isNotEmpty()) {
            runCleanupOffMain {
                affectedIds.forEach { releaseSessionResources(it) }
            }
        }
    }

    fun recordAlert(sessionId: String, alertId: String) {
        if (destroyed.get()) return
        emitImmediate(manager.recordAlert(sessionId, alertId))
    }

    fun dismissAlert(sessionId: String) {
        if (destroyed.get()) return
        emitImmediate(manager.dismissAlert(sessionId))
    }

    fun removeSession(sessionId: String) {
        if (destroyed.get()) return
        releaseSessionResourcesOffMain(sessionId)
        emitImmediate(manager.removeSession(sessionId))
    }

    fun closeAll() {
        if (!destroyed.compareAndSet(false, true)) return

        synchronized(throttleLock) {
            mainHandler.removeCallbacks(outputEmitRunnable)
            outputEmitScheduled = false
        }

        val toInterrupt = ArrayList<Thread>()
        toInterrupt.addAll(openThreads.values)
        openThreads.clear()
        toInterrupt.addAll(readerThreads.values)
        readerThreads.clear()

        val channelsToClose = channels.values.toList()
        channels.clear()

        val writersToStop = writerExecutors.values.toList()
        writerExecutors.clear()

        val current = manager.snapshot()
        current.sessions.forEach { session ->
            if (session.status == TerminalStatus.OPENING || session.status == TerminalStatus.ACTIVE) {
                manager.disconnectSession(session.identity.sessionId, ended = false)
            }
        }
        latestState = manager.snapshot()

        runCleanupOffMain {
            toInterrupt.forEach { thread ->
                try {
                    thread.interrupt()
                } catch (_: Exception) {
                    // Best-effort shutdown cleanup.
                }
            }
            writersToStop.forEach { writer ->
                try {
                    writer.shutdownNow()
                } catch (_: Exception) {
                    // Best-effort shutdown cleanup.
                }
            }
            channelsToClose.forEach { channel ->
                closeQuietly(channel)
            }
        }
    }

    private fun startReaderThread(sessionId: String, channel: TerminalChannel) {
        val readerThread = Thread({
            val rawChunk = ByteArray(READ_BUFFER_BYTES)
            val inBuf = ByteBuffer.allocate(READ_BUFFER_BYTES + UTF8_SCRATCH_MARGIN)
            val outBuf = CharBuffer.allocate(READ_BUFFER_BYTES + UTF8_SCRATCH_MARGIN)
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE)
                .onUnmappableCharacter(CodingErrorAction.REPLACE)

            try {
                while (!destroyed.get() && !Thread.currentThread().isInterrupted && channel.active) {
                    val count = try {
                        channel.read(rawChunk)
                    } catch (_: Exception) {
                        -1
                    }
                    if (count < 0) {
                        break
                    }
                    if (count == 0) {
                        continue
                    }

                    var offset = 0
                    var producedOutput = false
                    while (offset < count) {
                        val toCopy = minOf(inBuf.remaining(), count - offset)
                        inBuf.put(rawChunk, offset, toCopy)
                        offset += toCopy
                        inBuf.flip()
                        while (true) {
                            outBuf.clear()
                            val result = decoder.decode(inBuf, outBuf, false)
                            outBuf.flip()
                            if (outBuf.hasRemaining()) {
                                manager.appendOutput(sessionId, outBuf.toString())
                                producedOutput = true
                            }
                            if (!result.isOverflow) {
                                break
                            }
                        }
                        inBuf.compact()
                    }
                    if (producedOutput) {
                        scheduleThrottledEmit()
                    }
                }

                // Flush trailing partial UTF-8 bytes on stream close.
                inBuf.flip()
                while (true) {
                    outBuf.clear()
                    val result = decoder.decode(inBuf, outBuf, true)
                    outBuf.flip()
                    if (outBuf.hasRemaining()) {
                        manager.appendOutput(sessionId, outBuf.toString())
                    }
                    if (!result.isOverflow) {
                        break
                    }
                }
                while (true) {
                    outBuf.clear()
                    val flushResult = decoder.flush(outBuf)
                    outBuf.flip()
                    if (outBuf.hasRemaining()) {
                        manager.appendOutput(sessionId, outBuf.toString())
                    }
                    if (!flushResult.isOverflow) {
                        break
                    }
                }
            } finally {
                rawChunk.fill(0)
                readerThreads.remove(sessionId)
                handleChannelDropped(sessionId, channel)
            }
        }, "mythen-term-read-${sessionId.take(8)}").apply {
            isDaemon = true
        }

        readerThreads[sessionId] = readerThread
        readerThread.start()
    }

    private fun enqueueWrite(sessionId: String, bytes: ByteArray) {
        val channel = channels[sessionId]
        val writer = writerExecutors[sessionId]
        if (channel == null || writer == null || writer.isShutdown) {
            manager.markBytesFlushed(sessionId, bytes.size)
            if (channel != null) {
                handleChannelDropped(sessionId, channel)
            } else {
                emitImmediate(manager.disconnectSession(sessionId, ended = false))
            }
            return
        }

        try {
            writer.execute {
                try {
                    if (destroyed.get() || isLocked() || !channel.active) {
                        manager.markBytesFlushed(sessionId, bytes.size)
                        if (!channel.active) {
                            handleChannelDropped(sessionId, channel)
                        } else {
                            emitImmediate(manager.snapshot())
                        }
                        return@execute
                    }
                    channel.write(bytes)
                    manager.markBytesFlushed(sessionId, bytes.size)
                    emitImmediate(manager.snapshot())
                } catch (_: Exception) {
                    manager.markBytesFlushed(sessionId, bytes.size)
                    handleChannelDropped(sessionId, channel)
                }
            }
        } catch (_: RejectedExecutionException) {
            manager.markBytesFlushed(sessionId, bytes.size)
            handleChannelDropped(sessionId, channel)
        }
    }

    private fun handleChannelDropped(sessionId: String, channel: TerminalChannel) {
        val removed = channels.remove(sessionId, channel)
        if (removed) {
            closeQuietly(channel)
            shutdownWriter(sessionId)
        }
        if (destroyed.get()) return
        val session = manager.snapshot().sessions.find { it.identity.sessionId == sessionId }
        if (session != null &&
            (session.status == TerminalStatus.OPENING || session.status == TerminalStatus.ACTIVE)
        ) {
            emitImmediate(manager.disconnectSession(sessionId, ended = false))
        } else if (removed) {
            emitImmediate(manager.snapshot())
        }
    }

    private fun failOrDisconnectIfOpening(sessionId: String, problem: SshProblem?) {
        if (destroyed.get()) return
        val session = manager.snapshot().sessions.find { it.identity.sessionId == sessionId }
            ?: return
        if (session.status != TerminalStatus.OPENING) return
        val nextState = if (problem != null) {
            manager.markFailed(sessionId, problem)
        } else {
            manager.disconnectSession(sessionId, ended = false)
        }
        emitImmediate(nextState)
    }

    private fun isSessionOpening(sessionId: String): Boolean {
        val session = manager.snapshot().sessions.find { it.identity.sessionId == sessionId }
            ?: return false
        return session.status == TerminalStatus.OPENING
    }

    private fun releaseSessionResourcesOffMain(sessionId: String) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runCleanupOffMain { releaseSessionResources(sessionId) }
        } else {
            releaseSessionResources(sessionId)
        }
    }

    private fun releaseSessionResources(sessionId: String) {
        openThreads.remove(sessionId)?.let { thread ->
            if (thread !== Thread.currentThread()) {
                runCatching { thread.interrupt() }
            }
        }
        readerThreads.remove(sessionId)?.let { thread ->
            if (thread !== Thread.currentThread()) {
                runCatching { thread.interrupt() }
            }
        }
        val channel = channels.remove(sessionId)
        if (channel != null) {
            closeQuietly(channel)
        }
        shutdownWriter(sessionId)
    }

    private fun shutdownWriter(sessionId: String) {
        writerExecutors.remove(sessionId)?.let { writer ->
            try {
                writer.shutdownNow()
            } catch (_: Exception) {
                // Best-effort cleanup.
            }
        }
    }

    private fun createWriterExecutor(sessionId: String): ExecutorService {
        val tag = sessionId.take(8)
        return Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "mythen-term-write-$tag").apply {
                isDaemon = true
            }
        }
    }

    private fun readClipboardPlainText(): String? {
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return null
            val clip = clipboard.primaryClip ?: return null
            if (clip.itemCount <= 0) return null
            clip.getItemAt(0)?.coerceToText(context)?.toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun scheduleThrottledEmit() {
        if (destroyed.get()) return
        synchronized(throttleLock) {
            if (outputEmitScheduled) return
            val elapsed = monotonicMs() - lastEmitMs
            val delay = if (elapsed >= OUTPUT_EMIT_INTERVAL_MS) {
                0L
            } else {
                OUTPUT_EMIT_INTERVAL_MS - elapsed
            }
            outputEmitScheduled = true
            if (delay == 0L) {
                mainHandler.post(outputEmitRunnable)
            } else {
                mainHandler.postDelayed(outputEmitRunnable, delay)
            }
        }
    }

    private fun emitImmediate(snapshot: TerminalWorkspaceState) {
        if (destroyed.get()) return
        synchronized(throttleLock) {
            latestState = snapshot
            mainHandler.removeCallbacks(outputEmitRunnable)
            outputEmitScheduled = false
            lastEmitMs = monotonicMs()
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            onStateChanged(snapshot)
        } else {
            mainHandler.post {
                if (!destroyed.get()) {
                    onStateChanged(latestState)
                }
            }
        }
    }

    private fun runCleanupOffMain(task: () -> Unit) {
        Thread(task, "mythen-term-cleanup").apply { isDaemon = true }.start()
    }

    private fun closeQuietly(channel: TerminalChannel) {
        try {
            channel.close()
        } catch (_: Exception) {
            // Best-effort channel close.
        }
    }

    private fun monotonicMs(): Long = System.nanoTime() / 1_000_000L

    private companion object {
        const val DEFAULT_COLS = 80
        const val DEFAULT_ROWS = 24
        const val READ_BUFFER_BYTES = 4096
        const val UTF8_SCRATCH_MARGIN = 16
        const val OUTPUT_EMIT_INTERVAL_MS = 55L
    }
}
