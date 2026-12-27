package com.mythen.core.ssh

import com.jcraft.jsch.ChannelDirectTCPIP
import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.Identity
import com.jcraft.jsch.JSch
import com.jcraft.jsch.JSchException
import com.jcraft.jsch.Session
import com.jcraft.jsch.SocketFactory
import com.jcraft.jsch.UserAuthNone
import com.jcraft.jsch.UserInfo
import com.mythen.core.agent.LiveAgentTransport
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

// JSch instantiates this class reflectively to discover the server's auth methods.
// A server accepting that request did not authenticate the selected credential.
internal class RequireCredential : UserAuthNone() {
    override fun start(session: Session): Boolean {
        if (super.start(session)) throw JSchException("Credential required")
        return false
    }
}

private class HostCheck(
    private val expected: HostPin?,
    private val guard: SshGuard,
) : HostKeyRepository {
    var observed: HostPin? = null
        private set

    override fun check(host: String, key: ByteArray): Int {
        guard.check()
        val digest = MessageDigest.getInstance("SHA-256").digest(key)
        val fingerprint = "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(digest)
        observed = HostPin(HostKey(host, key).type, fingerprint)
        // A probe always stops here, before the client requests the authentication service.
        return when {
            expected == null -> HostKeyRepository.NOT_INCLUDED
            expected == observed -> HostKeyRepository.OK
            else -> HostKeyRepository.CHANGED
        }
    }

    override fun getKnownHostsRepositoryID() = "profile"
    override fun getHostKey() = emptyArray<HostKey>()
    override fun getHostKey(host: String?, type: String?) = emptyArray<HostKey>()
    override fun add(hostkey: HostKey?, ui: UserInfo?) = Unit
    override fun remove(host: String?, type: String?) = Unit
    override fun remove(host: String?, type: String?, key: ByteArray?) = Unit
}

class JschTransport : SshTransport {
    override fun probe(target: SshTarget, guard: SshGuard): HostPin {
        return probeInternal(target, guard, socketFactory = null)
    }

    override fun probeThroughJump(
        jumpConnection: SshConnection,
        target: SshTarget,
        guard: SshGuard,
    ): HostPin {
        guard.check()
        if (!jumpConnection.active) throw SshFailure(SshProblem.UNREACHABLE)
        val socketFactory = DirectTcpIpSocketFactory(jumpConnection)
        return probeInternal(target, guard, socketFactory = socketFactory)
    }

    override fun connect(
        target: SshTarget,
        pin: HostPin,
        auth: SshAuth,
        guard: SshGuard,
    ): SshConnection {
        return connectInternal(target, pin, auth, guard, socketFactory = null)
    }

    override fun connectThroughJump(
        jumpConnection: SshConnection,
        target: SshTarget,
        pin: HostPin,
        auth: SshAuth,
        guard: SshGuard,
    ): SshConnection {
        if (!jumpConnection.active) {
            auth.close()
            guard.check()
            throw SshFailure(SshProblem.UNREACHABLE)
        }
        val socketFactory = DirectTcpIpSocketFactory(jumpConnection)
        return connectInternal(target, pin, auth, guard, socketFactory = socketFactory)
    }

    private fun probeInternal(
        target: SshTarget,
        guard: SshGuard,
        socketFactory: SocketFactory?,
    ): HostPin {
        val verifier = HostCheck(null, guard)
        val session = session(JSch(), target, verifier, guard, socketFactory)
        try {
            session.setConfig("PreferredAuthentications", "none")
            handshake(session, guard)
        } catch (failure: SshFailure) {
            guard.check()
            return verifier.observed ?: throw failure
        } finally {
            session.disconnect()
        }
        throw SshFailure(SshProblem.UNSUPPORTED)
    }

    private fun connectInternal(
        target: SshTarget,
        pin: HostPin,
        auth: SshAuth,
        guard: SshGuard,
        socketFactory: SocketFactory?,
    ): SshConnection {
        val client = JSch()
        val verifier = HostCheck(pin, guard)
        var pending: Session? = null
        try {
            val session = session(client, target, verifier, guard, socketFactory)
            pending = session
            // Prepend the pinned algorithm so multi-key servers negotiate the pinned host key.
            val configuredAlgorithms = session.getConfig("server_host_key")
                ?: JSch.getConfig("server_host_key")
                .orEmpty()
            val orderedAlgorithms = buildList {
                add(pin.algorithm)
                configuredAlgorithms.split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && it != pin.algorithm }
                    .forEach(::add)
            }.joinToString(",")
            session.setConfig("server_host_key", orderedAlgorithms)

            when (auth) {
                is SshAuth.Password -> {
                    if (auth.secret.isEmpty()) throw SshFailure(SshProblem.DENIED)
                    session.setConfig("PreferredAuthentications", "password")
                    session.setPassword(auth.secret)
                }
                is SshAuth.Device -> {
                    session.setConfig("PreferredAuthentications", "publickey")
                    try {
                        client.addIdentity(auth.identity, null)
                    } catch (failure: SshFailure) {
                        throw failure
                    } catch (_: Exception) {
                        throw SshFailure(SshProblem.INVALID_KEY)
                    }
                }
                is SshAuth.Imported -> {
                    session.setConfig("PreferredAuthentications", "publickey")
                    loadImportedIdentity(client, auth.key, auth.passphrase)
                }
            }
            handshake(session, guard)
            if (verifier.observed != pin) throw SshFailure(SshProblem.HOST_CHANGED, verifier.observed)
            return VerifiedConnection(session, target.account).also { pending = null }
        } catch (failure: Exception) {
            guard.check()
            val seen = verifier.observed
            if (seen != null && seen != pin) throw SshFailure(SshProblem.HOST_CHANGED, seen)
            if (failure is SshFailure) throw failure
            failure.findSshFailure()?.let { throw it }
            throw SshFailure(SshProblem.UNREACHABLE)
        } finally {
            try {
                auth.close()
            } finally {
                pending?.disconnect()
                client.removeAllIdentity()
            }
        }
    }

    private fun session(
        client: JSch,
        target: SshTarget,
        verifier: HostCheck,
        guard: SshGuard,
        socketFactory: SocketFactory?,
    ): Session {
        guard.check()
        val session = client.getSession(target.account, target.normalizedHost, target.port)
        if (socketFactory != null) {
            session.setSocketFactory(socketFactory)
        }
        guard.onCancel { session.disconnect() }
        guard.check()
        session.setHostKeyRepository(verifier)
        session.setConfig("StrictHostKeyChecking", "yes")
        session.setConfig("MaxAuthTries", "1")
        session.setConfig("userauth.none", RequireCredential::class.java.name)
        session.setServerAliveInterval(30_000)
        session.setServerAliveCountMax(2)
        return session
    }

    private fun handshake(session: Session, guard: SshGuard) {
        guard.check()
        try {
            session.withDeadline {
                session.connect(10_000)
                guard.check()
            }
        } catch (failure: SshFailure) {
            guard.check()
            throw failure
        } catch (failure: Exception) {
            guard.check()
            failure.findSshFailure()?.let { throw it }
            throw SshFailure(classifyHandshakeFailure(failure, hasHostKey = session.hostKey != null))
        }
    }

    companion object {
        init {
            ensureBouncyCastleKeyConfig()
        }

        internal fun ensureBouncyCastleKeyConfig() {
            // Private-key parsing consults JSch's algorithm registry outside the session (LRN-001).
            JSch.setConfig("ssh-ed25519", "com.jcraft.jsch.bc.SignatureEd25519")
            JSch.setConfig("ssh-ed448", "com.jcraft.jsch.bc.SignatureEd448")
            JSch.setConfig("xdh", "com.jcraft.jsch.bc.XDH")
            JSch.setConfig("keypairgen.eddsa", "com.jcraft.jsch.bc.KeyPairGenEdDSA")
            JSch.setConfig("keypairgen_fromprivate.eddsa", "com.jcraft.jsch.bc.KeyPairGenEdDSA")
        }
    }
}

/**
 * Loads and decrypts an imported OpenSSH/PEM private key into [client], rejecting malformed keys,
 * missing passphrases, or wrong passphrases with [SshProblem.INVALID_KEY] and zeroing temporary
 * key and passphrase copies before returning.
 */
internal fun loadImportedIdentity(
    client: JSch,
    rawKey: ByteArray,
    passphrase: ByteArray?,
): Identity {
    JschTransport.ensureBouncyCastleKeyConfig()
    if (validatePrivateKeyBoundary(rawKey) != KeyBoundaryStatus.OK) {
        throw SshFailure(SshProblem.INVALID_KEY)
    }
    val normalizedKey = normalizePrivateKeyPem(rawKey)
    val passphraseCopy = passphrase?.copyOf()
    try {
        client.addIdentity("profile", normalizedKey, null, passphraseCopy)
        val identity = client.identityRepository.identities.singleOrNull()
        if (identity == null || identity.isEncrypted || identity.publicKeyBlob == null) {
            client.removeAllIdentity()
            throw SshFailure(SshProblem.INVALID_KEY)
        }
        return identity
    } catch (failure: SshFailure) {
        throw failure
    } catch (_: Exception) {
        client.removeAllIdentity()
        throw SshFailure(SshProblem.INVALID_KEY)
    } finally {
        normalizedKey.fill(0)
        passphraseCopy?.fill(0)
    }
}

private fun Throwable.findSshFailure(): SshFailure? {
    var current: Throwable? = this
    val visited = mutableSetOf<Throwable>()
    while (current != null && visited.add(current)) {
        if (current is SshFailure) return current
        current = current.cause
    }
    return null
}

private fun Throwable.hasCause(predicate: (Throwable) -> Boolean): Boolean {
    var current: Throwable? = this
    val visited = mutableSetOf<Throwable>()
    while (current != null && visited.add(current)) {
        if (predicate(current)) return true
        current = current.cause
    }
    return false
}

internal fun classifyHandshakeFailure(failure: Throwable, hasHostKey: Boolean): SshProblem {
    if (failure.hasCause { it is SocketTimeoutException }) return SshProblem.TIMEOUT
    if (failure is IOException || failure.hasCause { it is IOException }) return SshProblem.UNREACHABLE
    if (failure is JSchException && hasHostKey) {
        val message = failure.message.orEmpty()
        if (message.contains("Auth fail", ignoreCase = true) ||
            message.contains("Auth cancel", ignoreCase = true) ||
            message.contains("Credential required", ignoreCase = true)
        ) {
            return SshProblem.DENIED
        }
        if (message.contains("Packet corrupt", ignoreCase = true) ||
            message.contains("connection is closed", ignoreCase = true) ||
            message.contains("Session.connect:", ignoreCase = true)
        ) {
            return SshProblem.UNREACHABLE
        }
        return SshProblem.DENIED
    }
    return SshProblem.UNREACHABLE
}

// Per-call daemon watchdog avoids head-of-line blocking when another host hangs on disconnect.
internal inline fun <T> runWithDeadline(
    timeoutMs: Long,
    crossinline onTimeout: () -> Unit,
    block: () -> T,
): T {
    val done = CountDownLatch(1)
    val timedOut = AtomicBoolean(false)
    val watchdog = Thread({
        try {
            if (!done.await(timeoutMs, TimeUnit.MILLISECONDS)) {
                timedOut.set(true)
                runCatching { onTimeout() }
            }
        } catch (_: InterruptedException) {
            // Cancelled normally when block finished.
        }
    }, "ssh-deadline").apply {
        isDaemon = true
        start()
    }
    try {
        val result = block()
        if (timedOut.get()) throw SshFailure(SshProblem.TIMEOUT)
        return result
    } catch (failure: SshFailure) {
        if (failure.reason == SshProblem.CANCELLED || failure.reason == SshProblem.HOST_CHANGED) {
            throw failure
        }
        if (timedOut.get()) throw SshFailure(SshProblem.TIMEOUT)
        throw failure
    } catch (failure: Exception) {
        if (timedOut.get()) throw SshFailure(SshProblem.TIMEOUT)
        throw failure
    } finally {
        done.countDown()
        watchdog.interrupt()
    }
}

private inline fun <T> Session.withDeadline(block: () -> T): T {
    return runWithDeadline(timeoutMs = 15_000L, onTimeout = { disconnect() }, block = block)
}

private class VerifiedConnection(
    private val session: Session,
    private val account: String,
) : SshConnection {
    override val active: Boolean get() = session.isConnected

    override fun close() = session.disconnect()

    @Synchronized
    override fun inspect(): HostReport {
        if (!active) throw SshFailure(SshProblem.UNREACHABLE)
        try {
            return session.withDeadline {
                val report = readReport()
                val files = session.openChannel("sftp")
                val available = try {
                    files.connect(4_000)
                    files.isConnected
                } catch (_: JSchException) {
                    false
                } finally {
                    files.disconnect()
                }
                if (!active) throw SshFailure(SshProblem.UNREACHABLE)
                report.copy(sftp = available)
            }
        } catch (failure: SshFailure) {
            throw failure
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            throw SshFailure(SshProblem.CANCELLED)
        } catch (_: Exception) {
            throw SshFailure(if (active) SshProblem.SHELL_DENIED else SshProblem.UNREACHABLE)
        }
    }

    private fun readReport(): HostReport {
        val exec = session.openChannel("exec") as ChannelExec
        try {
            // Never source os-release. Neither UI input nor server output becomes shell syntax.
            // Keep checks non-destructive and read-only without changing packages or firewall rules.
            exec.setCommand(
                """printf '%s\n' "$(sed -n 's/^ID=//p' /etc/os-release 2>/dev/null)" """ +
                    """"$(sed -n 's/^VERSION_ID=//p' /etc/os-release 2>/dev/null)" """ +
                    """"$(uname -m)" "$(id -un)" """ +
                    """"$(command -v sh >/dev/null 2>&1 && echo ok || echo no)" """ +
                    """"$(command -v apt-get >/dev/null 2>&1 && command -v dpkg >/dev/null 2>&1 && echo ok || echo no)"""",
            )
            val stdout = exec.inputStream
            exec.connect(5_000)
            val bytes = ByteArray(1025)
            var size = 0
            while (size < bytes.size) {
                val count = stdout.read(bytes, size, bytes.size - size)
                if (count < 0) break
                size += count
            }
            if (size == bytes.size) throw SshFailure(SshProblem.UNSUPPORTED)
            while (active && !exec.isClosed && exec.exitStatus < 0) Thread.sleep(20)
            if (exec.exitStatus != 0) throw SshFailure(SshProblem.SHELL_DENIED)
            return decodeInspection(String(bytes, 0, size, Charsets.US_ASCII), account)
        } finally {
            exec.disconnect()
        }
    }

    override fun openTerminal(cols: Int, rows: Int): TerminalChannel = openPty(null, cols, rows)

    override fun openPtyCommand(command: String, cols: Int, rows: Int): TerminalChannel =
        openPty(command, cols, rows)

    @Synchronized
    private fun openPty(command: String?, cols: Int, rows: Int): TerminalChannel {
        if (!active) throw SshFailure(SshProblem.UNREACHABLE)
        val safeCols = cols.coerceIn(MIN_PTY_COLS, MAX_PTY_COLS)
        val safeRows = rows.coerceIn(MIN_PTY_ROWS, MAX_PTY_ROWS)
        var channel: com.jcraft.jsch.Channel? = null
        try {
            val shell = session.openChannel(if (command == null) "shell" else "exec")
            channel = shell
            when (shell) {
                is ChannelShell -> {
                    shell.setPty(true)
                    shell.setPtyType("xterm-256color")
                    shell.setPtySize(safeCols, safeRows, 0, 0)
                }
                is ChannelExec -> {
                    shell.setCommand(requireNotNull(command))
                    shell.setPty(true)
                    shell.setPtyType("xterm-256color")
                    shell.setPtySize(safeCols, safeRows, 0, 0)
                }
                else -> throw SshFailure(SshProblem.UNSUPPORTED)
            }
            val stdout = shell.inputStream
            val stdin = shell.outputStream
            shell.connect(5_000)
            if (!active || !shell.isConnected) {
                shell.disconnect()
                throw SshFailure(if (active) SshProblem.SHELL_DENIED else SshProblem.UNREACHABLE)
            }
            return object : TerminalChannel {
                private val writeLock = Any()

                @Volatile
                private var closed = false

                override val active: Boolean
                    get() = !closed && session.isConnected && shell.isConnected

                override fun write(bytes: ByteArray) {
                    if (!active) throw SshFailure(SshProblem.UNREACHABLE)
                    try {
                        synchronized(writeLock) {
                            if (!active) throw SshFailure(SshProblem.UNREACHABLE)
                            stdin.write(bytes)
                            stdin.flush()
                        }
                    } catch (failure: SshFailure) {
                        throw failure
                    } catch (_: IOException) {
                        throw SshFailure(SshProblem.UNREACHABLE)
                    } catch (_: Exception) {
                        throw SshFailure(SshProblem.UNREACHABLE)
                    }
                }

                override fun resize(cols: Int, rows: Int) {
                    if (!active) return
                    val boundedCols = cols.coerceIn(MIN_PTY_COLS, MAX_PTY_COLS)
                    val boundedRows = rows.coerceIn(MIN_PTY_ROWS, MAX_PTY_ROWS)
                    try {
                        when (shell) {
                            is ChannelShell -> shell.setPtySize(boundedCols, boundedRows, 0, 0)
                            is ChannelExec -> shell.setPtySize(boundedCols, boundedRows, 0, 0)
                        }
                    } catch (_: Exception) {
                        // Channel may have closed concurrently while resizing.
                    }
                }

                override fun read(buffer: ByteArray): Int {
                    if (closed || !session.isConnected) return -1
                    return try {
                        val count = stdout.read(buffer)
                        if (count < 0) -1 else count
                    } catch (_: IOException) {
                        -1
                    }
                }

                override fun close() {
                    closed = true
                    runCatching { shell.disconnect() }
                }
            }
        } catch (failure: SshFailure) {
            channel?.disconnect()
            throw failure
        } catch (_: Exception) {
            channel?.disconnect()
            throw SshFailure(if (active) SshProblem.SHELL_DENIED else SshProblem.UNREACHABLE)
        }
    }

    override fun openCodexChannel(): LiveAgentTransport {
        if (!active) throw SshFailure(SshProblem.UNREACHABLE)
        var pending: ChannelExec? = null
        try {
            val exec = session.openChannel("exec") as ChannelExec
            pending = exec
            exec.setCommand("codex app-server --listen stdio://")
            exec.setPty(false)
            exec.setInputStream(null)
            // stderr must never share the decision stream or wait for a diagnostics consumer.
            exec.setErrStream(object : OutputStream() {
                override fun write(b: Int) = Unit
                override fun write(b: ByteArray, off: Int, len: Int) = Unit
            }, true)
            val stream = CodexStdio(
                stdin = exec.outputStream,
                connected = { active && exec.isConnected && !exec.isClosed },
                disconnect = { exec.disconnect() },
            )
            exec.setOutputStream(stream.stdout)
            runWithDeadline(10_000L, { exec.disconnect() }) { exec.connect(10_000) }
            if (!stream.active) throw SshFailure(SshProblem.UNREACHABLE)
            pending = null
            return stream
        } catch (failure: SshFailure) {
            throw failure
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            throw SshFailure(SshProblem.CANCELLED)
        } catch (_: Exception) {
            throw SshFailure(if (active) SshProblem.SHELL_DENIED else SshProblem.UNREACHABLE)
        } finally {
            runCatching { pending?.disconnect() }
        }
    }

    override fun execCommand(
        command: String,
        stdin: ByteArray?,
        timeoutMs: Long,
        maxOutputBytes: Int,
    ): ExecResult {
        require(command.isNotBlank()) { "command must not be blank" }
        require(timeoutMs > 0L) { "timeoutMs must be positive" }
        require(maxOutputBytes > 0) { "maxOutputBytes must be positive" }
        if (!active) throw SshFailure(SshProblem.UNREACHABLE)

        var channel: ChannelExec? = null
        try {
            val exec = session.openChannel("exec") as ChannelExec
            channel = exec
            // Non-PTY execution channel: caller passes fixed command with zero untrusted interpolation.
            exec.setPty(false)
            exec.setCommand(command)
            exec.setInputStream(null)

            val stdoutStream = exec.inputStream
            val stderrStream = exec.errStream
            val stdinStream = exec.outputStream

            return runWithDeadline(
                timeoutMs = timeoutMs,
                onTimeout = { runCatching { exec.disconnect() } },
            ) {
                val connectTimeout = timeoutMs.coerceAtMost(10_000L).toInt().coerceAtLeast(1)
                exec.connect(connectTimeout)
                if (!active) throw SshFailure(SshProblem.UNREACHABLE)

                val stdinError = AtomicReference<Throwable?>(null)
                val stdinThread = if (stdin != null && stdin.isNotEmpty()) {
                    Thread({
                        try {
                            stdinStream.write(stdin)
                            stdinStream.flush()
                        } catch (error: Throwable) {
                            stdinError.set(error)
                        } finally {
                            runCatching { stdinStream.close() }
                        }
                    }, "ssh-exec-stdin").apply {
                        isDaemon = true
                        start()
                    }
                } else {
                    runCatching { stdinStream.close() }
                    null
                }

                val captured = collectBoundedStreams(stdoutStream, stderrStream, maxOutputBytes)
                stdinThread?.join(timeoutMs.coerceAtMost(5_000L))
                stdinError.get()?.let { error ->
                    if (!active) throw SshFailure(SshProblem.UNREACHABLE)
                    if (error is IOException && !exec.isClosed && exec.exitStatus < 0) {
                        throw SshFailure(SshProblem.UNREACHABLE)
                    }
                }

                while (active && !exec.isClosed && exec.exitStatus < 0) {
                    Thread.sleep(10)
                }
                if (!active && !exec.isClosed && exec.exitStatus < 0) {
                    throw SshFailure(SshProblem.UNREACHABLE)
                }
                ExecResult(
                    exitCode = exec.exitStatus,
                    stdout = captured.stdout,
                    stderr = captured.stderr,
                    truncated = captured.truncated,
                )
            }
        } catch (failure: SshFailure) {
            throw failure
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            throw SshFailure(SshProblem.CANCELLED)
        } catch (_: Exception) {
            throw SshFailure(if (active) SshProblem.SHELL_DENIED else SshProblem.UNREACHABLE)
        } finally {
            runCatching { channel?.disconnect() }
        }
    }

    override fun openDirectTcpIp(
        remoteHost: String,
        remotePort: Int,
        timeoutMs: Long,
    ): TunnelStreams {
        require(timeoutMs > 0L) { "timeoutMs must be positive" }
        val normalizedHost = normalizeSshHost(remoteHost)
        if (!isValidSshHost(normalizedHost) || remotePort !in 1..65535) {
            throw SshFailure(SshProblem.INVALID_TARGET)
        }
        if (!active) throw SshFailure(SshProblem.UNREACHABLE)

        var channel: ChannelDirectTCPIP? = null
        try {
            val direct = session.openChannel("direct-tcpip") as ChannelDirectTCPIP
            channel = direct
            direct.setHost(normalizedHost)
            direct.setPort(remotePort)
            direct.setOrgIPAddress("127.0.0.1")
            direct.setOrgPort(0)
            // Retrieve channel streams before connect() so ChannelDirectTCPIP opens synchronously.
            val input = direct.inputStream
            val output = direct.outputStream

            runWithDeadline(
                timeoutMs = timeoutMs,
                onTimeout = { runCatching { direct.disconnect() } },
            ) {
                val connectTimeout = timeoutMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt().coerceAtLeast(1)
                direct.connect(connectTimeout)
            }
            if (!active || !direct.isConnected) {
                direct.disconnect()
                throw SshFailure(SshProblem.UNREACHABLE)
            }
            channel = null
            return DirectTcpIpStreams(session, direct, input, output)
        } catch (failure: SshFailure) {
            runCatching { channel?.disconnect() }
            throw failure
        } catch (_: Exception) {
            runCatching { channel?.disconnect() }
            throw SshFailure(SshProblem.UNREACHABLE)
        }
    }

    private companion object {
        const val MIN_PTY_COLS = 20
        const val MAX_PTY_COLS = 500
        const val MIN_PTY_ROWS = 5
        const val MAX_PTY_ROWS = 200
    }
}

/**
 * JSch delivers stdout on the shared SSH session reader. Never wait there for a consumer:
 * overload terminates this run instead of blocking other channels or silently dropping a decision.
 * A single protocol reader validates JSON and the current thread, turn and request above this layer.
 */
internal class CodexStdio(
    private val stdin: OutputStream,
    private val connected: () -> Boolean,
    private val disconnect: () -> Unit,
) : LiveAgentTransport {
    private val closed = AtomicBoolean()
    private val writer = Any()
    private val eof = ByteArray(0)
    private val frames = ArrayBlockingQueue<ByteArray>(1025) // one slot reserved for EOF
    private val queuedBytes = AtomicInteger()
    @Volatile private var ended = false
    @Volatile private var invalid = false
    override val active: Boolean get() = !closed.get() && !ended && connected()

    val stdout: OutputStream = object : OutputStream() {
        private val line = ByteArrayOutputStream()
        private var cr = false

        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

        @Synchronized
        override fun write(b: ByteArray, off: Int, len: Int) {
            if (closed.get() || ended) return
            for (i in off until off + len) {
                val byte = b[i].toInt() and 255
                when {
                    byte == 10 -> {
                        cr = false
                        if (line.size() == 0 || frames.remainingCapacity() <= 1 ||
                            queuedBytes.addAndGet(line.size()) > 2 * MAX_FRAME
                        ) return fail()
                        frames.offer(line.toByteArray())
                        line.reset()
                    }
                    cr -> return fail()
                    byte == 13 -> cr = true
                    (byte < 32 && byte != 9) || line.size() == MAX_FRAME -> return fail()
                    else -> line.write(byte)
                }
            }
        }

        private fun fail() {
            invalid = true
            ended = true
            frames.clear()
            frames.offer(eof)
        }

        @Synchronized
        override fun close() {
            if (ended) return
            if (line.size() > 0 || cr) return fail()
            ended = true
            frames.offer(eof)
        }
    }

    override fun readLine(): String? {
        if (closed.get()) return null
        try {
            val frame = frames.take()
            if (invalid) throw IOException()
            if (frame === eof || closed.get()) {
                close()
                return null
            }
            queuedBytes.addAndGet(-frame.size)
            return frame.decodeToString(throwOnInvalidSequence = true)
        } catch (failure: Exception) {
            if (failure is InterruptedException) Thread.currentThread().interrupt()
            close()
            throw IOException("Invalid or interrupted Codex frame")
        }
    }

    override fun writeLine(jsonLine: String) = synchronized(writer) {
        try {
            if (!active || jsonLine.length !in 1..MAX_FRAME ||
                jsonLine.any { it < ' ' && it != '\t' }
            ) throw IOException()
            val bytes = jsonLine.encodeToByteArray(throwOnInvalidSequence = true)
            if (bytes.size > MAX_FRAME) throw IOException()
            runWithDeadline(15_000L, { close() }) {
                if (!active) throw IOException()
                stdin.write(bytes)
                stdin.write(10)
                stdin.flush()
            }
        } catch (_: Exception) {
            // The peer might already have received bytes. Nothing here retries or reattaches.
            close()
            throw IOException("Codex write unconfirmed")
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        synchronized(stdout) {
            frames.clear()
            frames.offer(eof)
        }
        runCatching { disconnect() }
    }

    private companion object {
        const val MAX_FRAME = 1024 * 1024
    }
}

private class DirectTcpIpStreams(
    private val session: Session,
    private val channel: ChannelDirectTCPIP,
    override val inputStream: InputStream,
    override val outputStream: OutputStream,
) : TunnelStreams {
    @Volatile
    private var closed = false

    override val active: Boolean
        get() = !closed && session.isConnected && channel.isConnected

    override fun close() {
        closed = true
        runCatching { outputStream.close() }
        runCatching { inputStream.close() }
        runCatching { channel.disconnect() }
    }
}

internal data class CapturedStreams(
    val stdout: ByteArray,
    val stderr: ByteArray,
    val truncated: Boolean,
)

/**
 * Concurrently drains [stdoutStream] and [stderrStream] while enforcing a shared [maxOutputBytes]
 * retention ceiling across both streams to avoid channel window deadlocks and unbounded memory use.
 */
internal fun collectBoundedStreams(
    stdoutStream: InputStream,
    stderrStream: InputStream,
    maxOutputBytes: Int,
): CapturedStreams {
    require(maxOutputBytes > 0) { "maxOutputBytes must be positive" }
    val remaining = AtomicInteger(maxOutputBytes)
    val truncated = AtomicBoolean(false)
    val stdoutBuf = ByteArrayOutputStream()
    val stderrBuf = ByteArrayOutputStream()

    fun drain(stream: InputStream, dest: ByteArrayOutputStream) {
        val scratch = ByteArray(4096)
        while (true) {
            val count = try {
                stream.read(scratch)
            } catch (_: IOException) {
                -1
            }
            if (count < 0) break
            if (count == 0) continue
            val allowed = reserveBudget(remaining, count)
            if (allowed > 0) {
                dest.write(scratch, 0, allowed)
            }
            if (allowed < count) {
                truncated.set(true)
            }
        }
    }

    val stderrThread = Thread({ drain(stderrStream, stderrBuf) }, "ssh-exec-stderr").apply {
        isDaemon = true
        start()
    }
    try {
        drain(stdoutStream, stdoutBuf)
    } finally {
        stderrThread.join()
    }
    return CapturedStreams(
        stdout = stdoutBuf.toByteArray(),
        stderr = stderrBuf.toByteArray(),
        truncated = truncated.get(),
    )
}

private fun reserveBudget(remaining: AtomicInteger, requested: Int): Int {
    while (true) {
        val current = remaining.get()
        if (current <= 0) return 0
        val take = minOf(current, requested)
        if (remaining.compareAndSet(current, current - take)) return take
    }
}

private val safeField = Regex("[A-Za-z0-9._+-]{1,64}")

internal fun decodeInspection(output: String, account: String): HostReport {
    val normalized = output.replace("\r\n", "\n").replace("\r", "")
    val fields = normalized.removeSuffix("\n").split('\n')
    if (fields.size != 4 && fields.size != 6) throw SshFailure(SshProblem.UNSUPPORTED)
    if (fields[3] != account) throw SshFailure(SshProblem.DENIED)
    fun value(index: Int): String {
        val field = fields[index].removeSurrounding("\"").removeSurrounding("'")
        if (field.isEmpty()) return "unknown"
        if (!safeField.matches(field)) throw SshFailure(SshProblem.UNSUPPORTED)
        return field
    }
    fun flag(index: Int): Boolean {
        return when (fields[index].trim()) {
            "ok", "true", "yes", "1" -> true
            "no", "false", "0", "" -> false
            else -> throw SshFailure(SshProblem.UNSUPPORTED)
        }
    }
    val os = value(0)
    val version = value(1)
    val arch = value(2)
    val shellUsable = if (fields.size == 6) flag(4) else true
    val packageReadUsable = if (fields.size == 6) flag(5) else true
    return HostReport(
        os = os,
        version = version,
        arch = arch,
        account = account,
        sftp = false,
        shellUsable = shellUsable,
        packageReadUsable = packageReadUsable,
        guidedSupported = isGuidedLinux(os, version),
    )
}
