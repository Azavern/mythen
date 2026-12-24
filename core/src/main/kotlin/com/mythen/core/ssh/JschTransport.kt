package com.mythen.core.ssh

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.JSchException
import com.jcraft.jsch.Session
import com.jcraft.jsch.UserAuthNone
import com.jcraft.jsch.UserInfo
import java.io.IOException
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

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
        val verifier = HostCheck(null, guard)
        val session = session(JSch(), target, verifier, guard)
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

    override fun connect(
        target: SshTarget,
        pin: HostPin,
        auth: SshAuth,
        guard: SshGuard,
    ): SshConnection {
        val client = JSch()
        val verifier = HostCheck(pin, guard)
        var pending: Session? = null
        try {
            val session = session(client, target, verifier, guard)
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
                    if (validatePrivateKeyBoundary(auth.key) != KeyBoundaryStatus.OK) {
                        throw SshFailure(SshProblem.INVALID_KEY)
                    }
                    val normalizedKey = normalizePrivateKeyPem(auth.key)
                    try {
                        client.addIdentity("profile", normalizedKey, null, auth.passphrase)
                        val identity = client.identityRepository.identities.singleOrNull()
                        if (identity == null || identity.isEncrypted || identity.publicKeyBlob == null) {
                            throw SshFailure(SshProblem.INVALID_KEY)
                        }
                    } catch (failure: SshFailure) {
                        throw failure
                    } catch (_: Exception) {
                        throw SshFailure(SshProblem.INVALID_KEY)
                    } finally {
                        normalizedKey.fill(0)
                    }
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
    ): Session {
        guard.check()
        val session = client.getSession(target.account, target.normalizedHost, target.port)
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
            throw SshFailure(classifyHandshakeFailure(failure, hasHostKey = session.hostKey != null))
        }
    }

    companion object {
        init {
            // Private-key parsing consults JSch's algorithm registry outside the session (LRN-001).
            JSch.setConfig("ssh-ed25519", "com.jcraft.jsch.bc.SignatureEd25519")
            JSch.setConfig("ssh-ed448", "com.jcraft.jsch.bc.SignatureEd448")
            JSch.setConfig("xdh", "com.jcraft.jsch.bc.XDH")
            JSch.setConfig("keypairgen.eddsa", "com.jcraft.jsch.bc.KeyPairGenEdDSA")
            JSch.setConfig("keypairgen_fromprivate.eddsa", "com.jcraft.jsch.bc.KeyPairGenEdDSA")
        }
    }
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

    @Synchronized
    override fun openTerminal(cols: Int, rows: Int): TerminalChannel {
        if (!active) throw SshFailure(SshProblem.UNREACHABLE)
        val safeCols = cols.coerceIn(MIN_PTY_COLS, MAX_PTY_COLS)
        val safeRows = rows.coerceIn(MIN_PTY_ROWS, MAX_PTY_ROWS)
        var channel: ChannelShell? = null
        try {
            val shell = session.openChannel("shell") as ChannelShell
            channel = shell
            shell.setPty(true)
            shell.setPtyType("xterm-256color")
            shell.setPtySize(safeCols, safeRows, 0, 0)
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
                        shell.setPtySize(boundedCols, boundedRows, 0, 0)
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

    private companion object {
        const val MIN_PTY_COLS = 20
        const val MAX_PTY_COLS = 500
        const val MIN_PTY_ROWS = 5
        const val MAX_PTY_ROWS = 200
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
