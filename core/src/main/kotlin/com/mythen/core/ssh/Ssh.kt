package com.mythen.core.ssh

import com.jcraft.jsch.Identity
import com.mythen.core.ProtectedStorage
import com.mythen.core.StorageReadResult
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.util.Locale
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Transient
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

private fun normalizeSshHost(raw: String): String {
    val trimmed = raw.trim()
    val unwrapped = if (trimmed.startsWith('[') && trimmed.endsWith(']') && ':' in trimmed) {
        trimmed.substring(1, trimmed.length - 1).trim()
    } else {
        trimmed
    }
    return unwrapped.lowercase(Locale.ROOT)
}

@Serializable
data class SshTarget(val host: String, val port: Int, val account: String) {
    @Transient
    val normalizedHost: String = normalizeSshHost(host)

    init {
        val literal = ':' in normalizedHost && normalizedHost.count { it == ':' } >= 2 &&
            normalizedHost.matches(Regex("[a-f0-9:.]{2,45}"))
        val dns = normalizedHost.length in 1..253 && normalizedHost.split('.').all {
            it.matches(Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?"))
        }
        require((literal || dns) && port in 1..65535)
        require(account.matches(Regex("[a-zA-Z0-9_][a-zA-Z0-9_.@-]{0,63}")))
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SshTarget) return false
        return normalizedHost == other.normalizedHost && port == other.port && account == other.account
    }

    override fun hashCode(): Int {
        var result = normalizedHost.hashCode()
        result = 31 * result + port
        result = 31 * result + account.hashCode()
        return result
    }
}

@Serializable
data class HostPin(val algorithm: String, val fingerprint: String) {
    init {
        require(algorithm.matches(Regex("[a-zA-Z0-9@._+-]{1,80}")))
        require(fingerprint.matches(Regex("SHA256:[a-zA-Z0-9+/]{43}")))
    }
}

@Serializable
data class SshProfile(
    val id: String,
    val label: String,
    val target: SshTarget,
    val pin: HostPin? = null,
    val savedKeyUri: String? = null,
    val savedKeyName: String? = null,
) {
    init {
        require(UUID.fromString(id).toString() == id)
        require(label.isNotBlank() && label.length <= 64)
        require(label.none { it.isISOControl() || it.category == CharCategory.FORMAT })
        if (savedKeyUri != null) {
            require(savedKeyUri.isNotBlank() && savedKeyUri.length <= 1024)
            require(savedKeyUri.none { it.isISOControl() })
        }
        if (savedKeyName != null) {
            require(savedKeyName.isNotBlank() && savedKeyName.length <= 128)
            require(savedKeyName.none { it.isISOControl() })
        }
    }

    fun verify(observed: HostPin, independent: String): SshProfile {
        if (observed.fingerprint != independent.trim()) throw SshFailure(SshProblem.WRONG_PIN)
        return copy(pin = observed)
    }

    fun withSavedKey(uri: String?, name: String?): SshProfile =
        copy(savedKeyUri = uri, savedKeyName = name)
}

@Serializable
data class ProfileCatalog(val version: Int = 1, val profiles: List<SshProfile> = emptyList()) {
    init {
        require(version == 1 && profiles.distinctBy { it.id }.size == profiles.size)
        require(profiles.distinctBy { it.target }.size == profiles.size)
    }
}

enum class SshProblem {
    UNREACHABLE, HOST_CHANGED, DENIED, INVALID_KEY, SHELL_DENIED, UNSUPPORTED, CANCELLED, STORAGE,
    TIMEOUT, INVALID_TARGET, WRONG_PIN, DUPLICATE,
}

class SshFailure(val reason: SshProblem, val observed: HostPin? = null) : Exception()

data class HostReport(
    val os: String,
    val version: String,
    val arch: String,
    val account: String,
    val sftp: Boolean,
    val shellUsable: Boolean = true,
    val packageReadUsable: Boolean = true,
    val guidedSupported: Boolean = false,
)

enum class KeyBoundaryStatus { OK, EMPTY, TOO_LARGE, MISSING_BOUNDARIES }

private val pemBeginRegex = Regex("-----BEGIN [A-Z0-9 ]*PRIVATE KEY-----")
private val pemEndRegex = Regex("-----END [A-Z0-9 ]*PRIVATE KEY-----")

fun validatePrivateKeyBoundary(rawKey: ByteArray, maxBytes: Int = 32768): KeyBoundaryStatus {
    if (rawKey.size > maxBytes) return KeyBoundaryStatus.TOO_LARGE
    val text = String(rawKey, Charsets.UTF_8)
    if (text.isBlank()) return KeyBoundaryStatus.EMPTY
    val begin = pemBeginRegex.find(text) ?: return KeyBoundaryStatus.MISSING_BOUNDARIES
    val end = pemEndRegex.find(text, startIndex = begin.range.last + 1)
        ?: return KeyBoundaryStatus.MISSING_BOUNDARIES
    if (end.range.first <= begin.range.last) return KeyBoundaryStatus.MISSING_BOUNDARIES
    return KeyBoundaryStatus.OK
}

fun normalizePrivateKeyPem(rawKey: ByteArray): ByteArray {
    val text = String(rawKey, Charsets.UTF_8)
        .replace("\r\n", "\n")
        .replace("\r", "\n")
        .trim()
    return if (text.isEmpty()) ByteArray(0) else "$text\n".toByteArray(Charsets.UTF_8)
}

private val ubuntuLtsVersionRegex = Regex("^(22\\.04|24\\.04|26\\.04)(\\.[0-9]+)*$")
private val debianStableVersionRegex = Regex("^(12|13)(\\.[0-9]+)*$")

fun isGuidedLinux(os: String, version: String): Boolean {
    val id = os.trim().lowercase(Locale.ROOT)
    val ver = version.trim()
    return when (id) {
        "ubuntu" -> ubuntuLtsVersionRegex.matches(ver)
        "debian" -> debianStableVersionRegex.matches(ver)
        else -> false
    }
}

sealed class ProfileStoreResult {
    data class Ok(val catalog: ProfileCatalog) : ProfileStoreResult()
    data class Unavailable(val reason: String) : ProfileStoreResult()
}

class VersionedSshProfileStore(private val storage: ProtectedStorage) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun load(): ProfileStoreResult {
        return when (val primary = storage.read()) {
            is StorageReadResult.Missing -> ProfileStoreResult.Ok(ProfileCatalog())
            is StorageReadResult.Unavailable -> ProfileStoreResult.Unavailable(primary.reason)
            is StorageReadResult.Ok -> {
                decodeCatalog(primary.bytes)?.let { ProfileStoreResult.Ok(it) }
                    ?: restoreFromBackup("corrupt_primary")
            }
        }
    }

    fun save(catalog: ProfileCatalog): Boolean {
        val encoded = try {
            require(catalog.version == 1)
            require(catalog.profiles.distinctBy { it.id }.size == catalog.profiles.size)
            require(catalog.profiles.distinctBy { it.target }.size == catalog.profiles.size)
            json.encodeToString(catalog).toByteArray(Charsets.UTF_8)
        } catch (_: IllegalArgumentException) {
            return false
        } catch (_: SerializationException) {
            return false
        }

        when (val existing = storage.read()) {
            is StorageReadResult.Unavailable -> return false
            is StorageReadResult.Ok -> {
                if (decodeCatalog(existing.bytes) != null) {
                    if (!storage.writeBackup(existing.bytes)) return false
                }
            }
            is StorageReadResult.Missing -> Unit
        }
        return storage.writeAtomic(encoded)
    }

    private fun restoreFromBackup(reason: String): ProfileStoreResult {
        return when (val backup = storage.readBackup()) {
            is StorageReadResult.Unavailable -> ProfileStoreResult.Unavailable("backup_unavailable:${backup.reason}")
            is StorageReadResult.Missing -> ProfileStoreResult.Unavailable("$reason:backup_missing")
            is StorageReadResult.Ok -> {
                val restored = decodeCatalog(backup.bytes)
                    ?: return ProfileStoreResult.Unavailable("$reason:backup_corrupt")
                ProfileStoreResult.Ok(restored)
            }
        }
    }

    private fun decodeCatalog(bytes: ByteArray): ProfileCatalog? {
        val raw = decodeUtf8Strict(bytes) ?: return null
        return try {
            val obj = json.parseToJsonElement(raw) as? JsonObject ?: return null
            val version = (obj["version"] as? JsonPrimitive)?.intOrNull ?: return null
            if (version != 1) return null
            val decoded = json.decodeFromString<ProfileCatalog>(raw)
            if (decoded.version != 1) null else decoded
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: SerializationException) {
            null
        }
    }

    private fun decodeUtf8Strict(bytes: ByteArray): String? {
        if (bytes.isEmpty()) return null
        return try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            null
        }
    }
}

sealed interface SshAuth : Closeable {
    class Password(val secret: ByteArray) : SshAuth {
        override fun close() = secret.fill(0)
    }

    class Imported(val key: ByteArray, val passphrase: ByteArray?) : SshAuth {
        override fun close() {
            key.fill(0)
            passphrase?.fill(0)
        }
    }

    class Device(val identity: Identity) : SshAuth {
        override fun close() = identity.clear()
    }
}

interface TerminalChannel : Closeable {
    val active: Boolean
    fun write(bytes: ByteArray)
    fun resize(cols: Int, rows: Int)
    fun read(buffer: ByteArray): Int
}

interface SshConnection : Closeable {
    val active: Boolean
    fun inspect(): HostReport
    fun openTerminal(cols: Int = 80, rows: Int = 24): TerminalChannel =
        throw SshFailure(SshProblem.UNSUPPORTED)
}

interface SshTransport {
    fun probe(target: SshTarget, guard: SshGuard): HostPin
    fun connect(target: SshTarget, pin: HostPin, auth: SshAuth, guard: SshGuard): SshConnection
}

interface SshGuard {
    fun onCancel(disconnect: () -> Unit)
    fun check()
}

/** Close the authority gate synchronously. The caller can run socket cleanup off the UI thread. */
class SshAttempt : SshGuard {
    @Volatile private var cancelled = false
    private var cleanup: (() -> Unit)? = null

    override fun check() {
        if (cancelled) throw SshFailure(SshProblem.CANCELLED)
    }

    @Synchronized
    override fun onCancel(disconnect: () -> Unit) {
        check()
        cleanup = disconnect
    }

    @Synchronized
    fun cancel(): (() -> Unit)? {
        cancelled = true
        return cleanup.also { cleanup = null }
    }
}
