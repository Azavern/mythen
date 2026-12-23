package local.mythen.trial.kotlinapp

import android.util.Base64
import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.UserInfo
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.security.MessageDigest
import java.util.Arrays
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

internal data class HostProbe(
    val host: String,
    val port: Int,
    val algorithm: String,
    val sha256: String,
    val rawKey: ByteArray
)

internal data class ExecResult(
    val exitCode: Int,
    val output: String
)

private fun hostKeyFingerprint(rawKey: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(rawKey)
    return "SHA256:" + Base64.encodeToString(digest, Base64.NO_PADDING or Base64.NO_WRAP)
}

/**
 * Forces JSch to use BouncyCastle lightweight implementations for Ed25519/Ed448/X25519
 * on Android runtimes where Java 15+ EdDSA/XDH JCE APIs are absent.
 */
private fun configureBcAlgorithms(session: Session) {
    ensureBcDefaults()
    session.setConfig("ssh-ed25519", "com.jcraft.jsch.bc.SignatureEd25519")
    session.setConfig("ssh-ed448", "com.jcraft.jsch.bc.SignatureEd448")
    session.setConfig("xdh", "com.jcraft.jsch.bc.XDH")
    session.setConfig("keypairgen.eddsa", "com.jcraft.jsch.bc.KeyPairGenEdDSA")
    session.setConfig("keypairgen_fromprivate.eddsa", "com.jcraft.jsch.bc.KeyPairGenEdDSA")
}

private fun ensureBcDefaults() {
    JSch.setConfig("ssh-ed25519", "com.jcraft.jsch.bc.SignatureEd25519")
    JSch.setConfig("ssh-ed448", "com.jcraft.jsch.bc.SignatureEd448")
    JSch.setConfig("xdh", "com.jcraft.jsch.bc.XDH")
    JSch.setConfig("keypairgen.eddsa", "com.jcraft.jsch.bc.KeyPairGenEdDSA")
    JSch.setConfig("keypairgen_fromprivate.eddsa", "com.jcraft.jsch.bc.KeyPairGenEdDSA")
}

private fun normalizeKeyPem(raw: ByteArray): ByteArray {
    val normalized = String(raw, Charsets.UTF_8)
        .replace("\r\n", "\n")
        .replace("\r", "\n")
        .trim() + "\n"
    return normalized.toByteArray(Charsets.UTF_8)
}

/** Returns a sanitized category + class name without echoing host, user, or secret text. */
internal fun safeErrorSummary(err: Throwable): String {
    val msg = (err.message ?: "").lowercase()
    val cause = err.cause
    val cls = (cause ?: err).javaClass.simpleName.ifEmpty { "Error" }
    val category = when {
        "auth fail" in msg || "auth cancel" in msg -> "Auth rejected"
        "hostkey has been changed" in msg || "host key" in msg -> "Host key mismatch"
        "algorithm negotiation fail" in msg -> "Algorithm negotiation failed"
        "invalid privatekey" in msg -> "Invalid private key format"
        "timeout" in msg || "timed out" in msg -> "Connection timed out"
        "connection refused" in msg || "econnrefused" in msg -> "Connection refused"
        "network is unreachable" in msg || "enetunreach" in msg -> "Network unreachable"
        "unable to resolve host" in msg || "unknownhost" in cls.lowercase() -> "DNS lookup failed"
        "java15" in msg || "ed25519" in msg || "eddsa" in msg -> "Ed25519 crypto unavailable"
        "chacha" in msg -> "ChaCha20 crypto unavailable"
        "decryption" in msg || "passphrase" in msg -> "Wrong passphrase or encrypted key"
        "noclassdef" in cls.lowercase() || "classnotfound" in cls.lowercase() -> "Missing crypto class"
        else -> "Connection/SSH error"
    }
    return "$category ($cls)"
}

/**
 * Connects with StrictHostKeyChecking=yes and PreferredAuthentications=none so the
 * server host key can be inspected before any password or private key is ever sent.
 */
internal fun probeHostKey(host: String, port: Int, username: String): HostProbe {
    var capturedBytes: ByteArray? = null
    var capturedAlgo: String? = null
    val client = JSch()
    client.setHostKeyRepository(object : HostKeyRepository {
        override fun check(h: String?, key: ByteArray?): Int {
            if (key != null) {
                capturedBytes = key.copyOf()
                capturedAlgo = runCatching { HostKey(h ?: host, key).type }.getOrDefault("unknown")
            }
            return HostKeyRepository.NOT_INCLUDED
        }
        override fun add(hostkey: HostKey?, ui: UserInfo?) = Unit
        override fun remove(h: String?, type: String?) = Unit
        override fun remove(h: String?, type: String?, key: ByteArray?) = Unit
        override fun getKnownHostsRepositoryID(): String = "probe-only"
        override fun getHostKey(): Array<HostKey> = emptyArray()
        override fun getHostKey(h: String?, type: String?): Array<HostKey> = emptyArray()
    })
    val session = client.getSession(username, host, port)
    configureBcAlgorithms(session)
    session.setConfig("StrictHostKeyChecking", "yes")
    session.setConfig("PreferredAuthentications", "none")
    var connectError: Throwable? = null
    try {
        session.connect(8000)
    } catch (t: Throwable) {
        connectError = t
    } finally {
        runCatching { session.disconnect() }
    }
    val raw = capturedBytes ?: throw (connectError ?: IllegalStateException("Host key unavailable."))
    return HostProbe(host, port, capturedAlgo ?: "unknown", hostKeyFingerprint(raw), raw)
}

/**
 * Single-session SSH client pinned strictly to one verified host key byte array.
 * Credentials are kept in memory only for connection and zeroed in finally blocks.
 */
internal class VpsLink(
    val host: String,
    val port: Int,
    val username: String,
    private val pinnedKey: ByteArray
) : Closeable {
    private val closed = AtomicBoolean(false)
    @Volatile private var session: Session? = null
    val fingerprintPrefix: String = hostKeyFingerprint(pinnedKey).take(22) + "..."

    private fun newPinnedClient(): JSch {
        ensureBcDefaults()
        val client = JSch()
        client.setHostKeyRepository(object : HostKeyRepository {
            override fun check(h: String?, key: ByteArray?): Int {
                return if (key != null && MessageDigest.isEqual(key, pinnedKey)) {
                    HostKeyRepository.OK
                } else {
                    HostKeyRepository.CHANGED
                }
            }
            override fun add(hostkey: HostKey?, ui: UserInfo?) = Unit
            override fun remove(h: String?, type: String?) = Unit
            override fun remove(h: String?, type: String?, key: ByteArray?) = Unit
            override fun getKnownHostsRepositoryID(): String = "pinned-session"
            override fun getHostKey(): Array<HostKey> = emptyArray()
            override fun getHostKey(h: String?, type: String?): Array<HostKey> = emptyArray()
        })
        return client
    }

    fun connectWithPassword(passwordChars: CharArray) {
        val passwordString = String(passwordChars)
        val passwordBytes = passwordString.toByteArray(Charsets.UTF_8)
        try {
            check(!closed.get())
            val client = newPinnedClient()
            val s = client.getSession(username, host, port)
            configureBcAlgorithms(s)
            s.setConfig("StrictHostKeyChecking", "yes")
            s.setConfig("PreferredAuthentications", "password,keyboard-interactive")
            s.setPassword(passwordBytes)
            s.userInfo = object : UserInfo {
                override fun getPassphrase(): String? = null
                override fun getPassword(): String = passwordString
                override fun promptPassword(message: String?): Boolean = true
                override fun promptPassphrase(message: String?): Boolean = false
                override fun promptYesNo(message: String?): Boolean = false
                override fun showMessage(message: String?) = Unit
            }
            session = s
            s.connect(10000)
            if (closed.get()) {
                s.disconnect()
                error("closed")
            }
        } finally {
            Arrays.fill(passwordChars, '\u0000')
            Arrays.fill(passwordBytes, 0.toByte())
        }
    }

    fun connectWithKey(privateKeyPem: ByteArray, passphrase: ByteArray?) {
        val normalized = normalizeKeyPem(privateKeyPem)
        try {
            check(!closed.get())
            val client = newPinnedClient()
            client.addIdentity("mem-key", normalized, null, passphrase)
            val s = client.getSession(username, host, port)
            configureBcAlgorithms(s)
            s.setConfig("StrictHostKeyChecking", "yes")
            s.setConfig("PreferredAuthentications", "publickey")
            s.userInfo = object : UserInfo {
                override fun getPassphrase(): String? = null
                override fun getPassword(): String? = null
                override fun promptPassword(message: String?): Boolean = false
                override fun promptPassphrase(message: String?): Boolean = false
                override fun promptYesNo(message: String?): Boolean = false
                override fun showMessage(message: String?) = Unit
            }
            session = s
            s.connect(10000)
            if (closed.get()) {
                s.disconnect()
                error("closed")
            }
        } finally {
            Arrays.fill(privateKeyPem, 0.toByte())
            Arrays.fill(normalized, 0.toByte())
            if (passphrase != null) Arrays.fill(passphrase, 0.toByte())
        }
    }

    fun exec(command: String): ExecResult {
        val trimmed = command.trim()
        require(trimmed.isNotEmpty() && trimmed.length <= 512)
        val s = session ?: error("not connected")
        check(s.isConnected && !closed.get())
        val ch = s.openChannel("exec") as ChannelExec
        val out = ByteArrayOutputStream()
        val deadline = timer.schedule({ runCatching { ch.disconnect() } }, 15, TimeUnit.SECONDS)
        try {
            ch.setCommand(trimmed)
            ch.inputStream = null
            val stdout = ch.inputStream
            val stderr = ch.errStream
            ch.connect(8000)
            val buffer = ByteArray(1024)
            val maxBytes = 16384
            var truncated = false
            while (true) {
                check(!closed.get())
                while (stdout.available() > 0) {
                    val read = stdout.read(buffer)
                    if (read <= 0) break
                    val room = maxBytes - out.size()
                    if (room > 0) out.write(buffer, 0, minOf(read, room))
                    if (read > room) truncated = true
                }
                while (stderr.available() > 0) {
                    val read = stderr.read(buffer)
                    if (read <= 0) break
                    val room = maxBytes - out.size()
                    if (room > 0) out.write(buffer, 0, minOf(read, room))
                    if (read > room) truncated = true
                }
                if (ch.isClosed) {
                    if (stdout.available() == 0 && stderr.available() == 0) break
                }
                Thread.sleep(50)
            }
            var text = out.toString(Charsets.UTF_8.name()).trimEnd()
            if (truncated) text += "\n[output truncated at 16384 bytes]"
            return ExecResult(ch.exitStatus, text)
        } finally {
            deadline.cancel(false)
            runCatching { ch.disconnect() }
        }
    }

    fun cancel() {
        closed.set(true)
    }

    override fun close() {
        cancel()
        runCatching { session?.disconnect() }
        session = null
    }

    companion object {
        private val timer = Executors.newSingleThreadScheduledExecutor { job ->
            Thread(job, "vps-deadline").apply { isDaemon = true }
        }
    }
}
