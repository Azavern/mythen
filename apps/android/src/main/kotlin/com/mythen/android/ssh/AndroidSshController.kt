package com.mythen.android.ssh

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.mythen.core.ProtectedStorage
import com.mythen.core.StorageReadResult
import com.mythen.core.ssh.ChainedSshConnection
import com.mythen.core.ssh.ExecResult
import com.mythen.core.ssh.HostPin
import com.mythen.core.ssh.HostReport
import com.mythen.core.ssh.JschTransport
import com.mythen.core.ssh.KeyBoundaryStatus
import com.mythen.core.ssh.ProfileCatalog
import com.mythen.core.ssh.ProfileStoreResult
import com.mythen.core.ssh.SshAttempt
import com.mythen.core.ssh.SshAuth
import com.mythen.core.ssh.SshConnection
import com.mythen.core.ssh.SshFailure
import com.mythen.core.ssh.SshProblem
import com.mythen.core.ssh.SshProfile
import com.mythen.core.ssh.SshTarget
import com.mythen.core.ssh.SshTransport
import com.mythen.core.ssh.TerminalChannel
import com.mythen.core.ssh.TunnelStreams
import com.mythen.core.ssh.VersionedSshProfileStore
import com.mythen.core.ssh.connectHostChain
import com.mythen.core.ssh.probeHostChain
import com.mythen.core.ssh.resolveHostChain
import com.mythen.core.ssh.validatePrivateKeyBoundary
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.nio.CharBuffer
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import java.security.KeyStoreException
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class LoginMethod { QUICK, DEVICE, FILE, PASSWORD }

enum class ProfileConnectionState {
    DISCONNECTED,
    PROBING,
    NEEDS_VERIFY,
    HOST_CHANGED,
    CONNECTING,
    CONNECTED,
}

data class ProfileView(
    val profile: SshProfile,
    val state: ProfileConnectionState,
    val observedPin: HostPin? = null,
    val busy: Boolean = false,
    val report: HostReport? = null,
    val pendingInspectionExpiresAtMs: Long? = null,
    val hasDeviceKey: Boolean = false,
    val devicePublicKey: String? = null,
    val importedKeyName: String? = null,
    val importedKeyError: KeyBoundaryStatus? = null,
    val problem: SshProblem? = null,
    val copiedPublicKeyNotice: Boolean = false,
)

data class SshScreenState(
    val profiles: List<ProfileView> = emptyList(),
    val selectedProfileId: String? = null,
    val editingProfileId: String? = null,
    val showAddForm: Boolean = false,
    val showVpsGuide: Boolean = false,
    val storageUnavailable: Boolean = false,
    val globalProblem: SshProblem? = null,
)

interface SshActions {
    fun selectProfile(id: String)
    fun backToList()
    fun openAddForm()
    fun closeAddForm()
    fun openEditForm(id: String) = Unit
    fun closeEditForm() = Unit
    fun toggleVpsGuide()
    fun addProfile(
        label: String,
        host: String,
        portText: String,
        account: String,
        jumpProfileId: String? = null,
    )
    fun updateProfile(
        id: String,
        label: String,
        host: String,
        portText: String,
        account: String,
        jumpProfileId: String? = null,
    ) = Unit
    fun deleteProfile(id: String)
    fun probeHost(id: String)
    fun verifyHostPin(id: String, independentFingerprint: String)
    fun generateDeviceKey(id: String)
    fun deleteDeviceKey(id: String)
    fun copyDevicePublicKey(id: String)
    fun requestPickKeyFile(id: String, rememberLocation: Boolean = true)
    fun forgetSavedKey(id: String)
    fun connectDeviceKey(id: String)
    fun connectImportedKey(id: String, passphrase: CharArray?)
    fun connectPassword(id: String, password: CharArray)
    fun disconnect(id: String)
    fun cancelAttempt(id: String)
    fun requestInspectionPreview(id: String)
    fun approveInspection(id: String)
    fun declineInspection(id: String)
}

/**
 * Android Keystore-backed AES-256-GCM storage for SSH profiles and host pins (SEC-002, SEC-005).
 *
 * Uses a dedicated alias and dedicated encrypted files separate from KeystoreProtectedStorage.
 * Blob format: [12-byte GCM IV][ciphertext + 16-byte authentication tag].
 * Never falls back to plaintext storage.
 */
class KeystoreProfileStorage(
    private val context: Context,
) : ProtectedStorage {

    private val lock = Any()

    override fun read(): StorageReadResult = readEncryptedFile(PRIMARY_FILE_NAME)

    override fun writeAtomic(bytes: ByteArray): Boolean =
        writeEncryptedFileAtomic(PRIMARY_FILE_NAME, PRIMARY_TEMP_FILE_NAME, bytes)

    override fun readBackup(): StorageReadResult = readEncryptedFile(BACKUP_FILE_NAME)

    override fun writeBackup(bytes: ByteArray): Boolean =
        writeEncryptedFileAtomic(BACKUP_FILE_NAME, BACKUP_TEMP_FILE_NAME, bytes)

    private fun readEncryptedFile(fileName: String): StorageReadResult = synchronized(lock) {
        val target = File(context.filesDir, fileName)
        if (!target.exists()) {
            return StorageReadResult.Missing
        }
        return try {
            if (!target.isFile) {
                return StorageReadResult.Unavailable("InvalidStorageEntry")
            }
            val blob = target.readBytes()
            val plaintext = decrypt(blob)
            StorageReadResult.Ok(plaintext)
        } catch (_: FileNotFoundException) {
            StorageReadResult.Missing
        } catch (e: Exception) {
            StorageReadResult.Unavailable(e.javaClass.simpleName.ifBlank { "StorageError" })
        }
    }

    private fun writeEncryptedFileAtomic(
        targetFileName: String,
        tempFileName: String,
        plaintext: ByteArray,
    ): Boolean = synchronized(lock) {
        val dir = context.filesDir
        val target = File(dir, targetFileName)
        val temp = File(dir, tempFileName)
        return try {
            if (!dir.exists() && !dir.mkdirs()) {
                return false
            }
            val blob = encrypt(plaintext)
            FileOutputStream(temp, false).use { out ->
                out.write(blob)
                out.flush()
                try {
                    out.fd.sync()
                } catch (_: Exception) {
                    // Best-effort fsync; atomic rename executes below.
                }
            }
            moveAtomically(temp, target)
            true
        } catch (_: Exception) {
            bestEffortDelete(temp)
            false
        }
    }

    private fun encrypt(plaintext: ByteArray): ByteArray {
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        require(iv != null && iv.size == GCM_IV_LENGTH_BYTES) { "Invalid IV length" }
        val ciphertext = cipher.doFinal(plaintext)
        val blob = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, blob, 0, iv.size)
        System.arraycopy(ciphertext, 0, blob, iv.size, ciphertext.size)
        return blob
    }

    private fun decrypt(blob: ByteArray): ByteArray {
        val minSize = GCM_IV_LENGTH_BYTES + GCM_TAG_LENGTH_BYTES
        require(blob.size >= minSize) { "Truncated encrypted blob" }
        val key = getExistingKey()
            ?: throw KeyStoreException("Missing keystore key")
        val iv = blob.copyOfRange(0, GCM_IV_LENGTH_BYTES)
        val ciphertext = blob.copyOfRange(GCM_IV_LENGTH_BYTES, blob.size)
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    private fun getExistingKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        if (!keyStore.containsAlias(KEY_ALIAS)) {
            return null
        }
        val key = keyStore.getKey(KEY_ALIAS, null)
            ?: throw KeyStoreException("Null keystore entry")
        return key as? SecretKey ?: throw KeyStoreException("Unexpected key type")
    }

    private fun getOrCreateKey(): SecretKey {
        getExistingKey()?.let { return it }
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            .setRandomizedEncryptionRequired(true)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            .apply { init(spec) }
            .generateKey()
    }

    private fun moveAtomically(source: File, target: File) {
        val sourcePath = source.toPath()
        val targetPath = target.toPath()
        try {
            Files.move(
                sourcePath,
                targetPath,
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                sourcePath,
                targetPath,
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }

    private fun bestEffortDelete(file: File) {
        try {
            if (file.exists()) {
                file.delete()
            }
        } catch (_: Exception) {
            // Caller receives false.
        }
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "mythen.ssh.profiles.v1"
        private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH_BYTES = 12
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val GCM_TAG_LENGTH_BYTES = GCM_TAG_LENGTH_BITS / 8
        private const val KEY_SIZE_BITS = 256
        private const val PRIMARY_FILE_NAME = "mythen_ssh_profiles_v1.enc"
        private const val PRIMARY_TEMP_FILE_NAME = "mythen_ssh_profiles_v1.tmp"
        private const val BACKUP_FILE_NAME = "mythen_ssh_profiles_v1.bak"
        private const val BACKUP_TEMP_FILE_NAME = "mythen_ssh_profiles_v1.bak.tmp"
    }
}

/**
 * Manages independent SSH profiles, host pinning, transient credentials, device keys,
 * and approved read-only host inspection (FR-005, FR-006, FR-007, FR-008, NFR-004,
 * SEC-002, SEC-004, SEC-005, LRN-002).
 */
class AndroidSshController(
    private val context: Context,
    private val isLocked: () -> Boolean,
    private val transport: SshTransport = JschTransport(),
    private val onCopyPublicKey: (String) -> Unit,
    private val onRequestPickKeyFile: (String, Boolean) -> Unit,
    private val onStateChanged: (SshScreenState) -> Unit,
) : SshActions {

    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val store = VersionedSshProfileStore(KeystoreProfileStorage(context))
    private val threadSeq = AtomicInteger(1)
    private val executor = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "mythen-ssh-${threadSeq.getAndIncrement()}").apply {
            isDaemon = true
        }
    }

    private var catalog = ProfileCatalog()
    private val views = LinkedHashMap<String, ProfileView>()
    private val attempts = HashMap<String, SshAttempt>()
    private val connections = HashMap<String, SshConnection>()
    private val importedKeys = HashMap<String, ByteArray>()

    private var selectedProfileId: String? = null
    private var editingProfileId: String? = null
    private var showAddForm = false
    private var showVpsGuide = false
    private var storageUnavailable = false
    private var globalProblem: SshProblem? = null
    @Volatile private var destroyed = false
    @Volatile var onProfileDisconnected: ((String) -> Unit)? = null

    init {
        val snapshot = synchronized(lock) {
            when (val loaded = store.load()) {
                is ProfileStoreResult.Ok -> {
                    catalog = loaded.catalog
                    storageUnavailable = false
                    loaded.catalog.profiles.forEach { profile ->
                        views[profile.id] = buildInitialView(profile)
                    }
                }
                is ProfileStoreResult.Unavailable -> {
                    storageUnavailable = true
                    globalProblem = SshProblem.STORAGE
                }
            }
            snapshotLocked()
        }
        emit(snapshot)
    }

    fun activeConnection(profileId: String): SshConnection? {
        if (destroyed || isLocked()) return null
        return synchronized(lock) {
            connections[profileId]?.takeIf { it.active }
        }
    }

    override fun selectProfile(id: String) {
        val snapshot = synchronized(lock) {
            val view = views[id] ?: return
            selectedProfileId = id
            editingProfileId = null
            showAddForm = false
            globalProblem = null
            if (!isLocked() && view.devicePublicKey == null) {
                val pubLine = safeDevicePublicLine(id)
                if (pubLine != null) {
                    views[id] = view.copy(hasDeviceKey = true, devicePublicKey = pubLine)
                }
            }
            snapshotLocked()
        }
        emit(snapshot)
    }

    override fun backToList() {
        val snapshot = synchronized(lock) {
            selectedProfileId = null
            editingProfileId = null
            showAddForm = false
            globalProblem = null
            snapshotLocked()
        }
        emit(snapshot)
    }

    override fun openAddForm() {
        val snapshot = synchronized(lock) {
            selectedProfileId = null
            editingProfileId = null
            showAddForm = true
            globalProblem = null
            snapshotLocked()
        }
        emit(snapshot)
    }

    override fun closeAddForm() {
        val snapshot = synchronized(lock) {
            showAddForm = false
            globalProblem = null
            snapshotLocked()
        }
        emit(snapshot)
    }

    override fun openEditForm(id: String) {
        if (destroyed || isLocked()) return
        val snapshot = synchronized(lock) {
            val view = views[id] ?: return
            if (view.busy) return
            selectedProfileId = id
            editingProfileId = id
            showAddForm = false
            globalProblem = null
            views[id] = view.copy(problem = null)
            snapshotLocked()
        }
        emit(snapshot)
    }

    override fun closeEditForm() {
        val snapshot = synchronized(lock) {
            editingProfileId = null
            globalProblem = null
            snapshotLocked()
        }
        emit(snapshot)
    }

    override fun toggleVpsGuide() {
        val snapshot = synchronized(lock) {
            showVpsGuide = !showVpsGuide
            snapshotLocked()
        }
        emit(snapshot)
    }

    /** Commit the entire portable selection in one catalog write without borrowing any existing key alias. */
    fun importInactiveProfiles(profiles: List<SshProfile>): Boolean =
        importInactiveProfilesReturningIds(profiles) != null

    /** Same as [importInactiveProfiles], returning the newly created local IDs for rollback on partial restore failure. */
    fun importInactiveProfilesReturningIds(profiles: List<SshProfile>): List<String>? {
        if (profiles.isEmpty()) return emptyList()
        val addedIds: List<String>
        val snapshot = synchronized(lock) {
            if (destroyed || isLocked() || storageUnavailable) return null
            val additions = profiles.map {
                SshProfile(id = UUID.randomUUID().toString(), label = it.label, target = it.target)
            }
            val next = try {
                catalog.copy(profiles = catalog.profiles + additions)
            } catch (_: IllegalArgumentException) {
                return null
            }
            if (!store.save(next)) return null
            catalog = next
            addedIds = additions.map { it.id }
            additions.forEach { views[it.id] = ProfileView(profile = it, state = ProfileConnectionState.NEEDS_VERIFY) }
            snapshotLocked()
        }
        emit(snapshot)
        return addedIds
    }

    /** Remove only the exact inactive profiles added by a failed multi-store restore batch. */
    fun rollbackImportedProfiles(profileIds: Set<String>): Boolean {
        if (profileIds.isEmpty()) return true
        val snapshot = synchronized(lock) {
            if (destroyed) return false
            val remaining = catalog.profiles.filterNot { it.id in profileIds }
            if (remaining.size == catalog.profiles.size) return true
            val next = try {
                catalog.copy(profiles = remaining)
            } catch (_: IllegalArgumentException) {
                return false
            }
            if (!store.save(next)) return false
            catalog = next
            profileIds.forEach { views.remove(it) }
            snapshotLocked()
        }
        emit(snapshot)
        return true
    }

    override fun addProfile(
        label: String,
        host: String,
        portText: String,
        account: String,
        jumpProfileId: String?,
    ) {
        if (destroyed || isLocked()) return
        val snapshot = synchronized(lock) {
            if (storageUnavailable) {
                globalProblem = SshProblem.STORAGE
                return@synchronized snapshotLocked()
            }
            val port = portText.trim().toIntOrNull()
            if (port == null || port !in 1..65535) {
                globalProblem = SshProblem.INVALID_TARGET
                return@synchronized snapshotLocked()
            }
            val normalizedJumpId = jumpProfileId?.trim()?.ifEmpty { null }
            val profile = try {
                val target = SshTarget(host.trim(), port, account.trim())
                SshProfile(
                    id = UUID.randomUUID().toString(),
                    label = label.trim(),
                    target = target,
                    jumpProfileId = normalizedJumpId,
                )
            } catch (_: IllegalArgumentException) {
                globalProblem = SshProblem.INVALID_TARGET
                return@synchronized snapshotLocked()
            }
            if (catalog.profiles.any { it.target == profile.target }) {
                globalProblem = SshProblem.DUPLICATE
                return@synchronized snapshotLocked()
            }
            val nextCatalog = try {
                catalog.copy(profiles = catalog.profiles + profile).also { candidate ->
                    resolveHostChain(candidate, profile.id)
                }
            } catch (failure: SshFailure) {
                globalProblem = failure.reason
                return@synchronized snapshotLocked()
            } catch (_: IllegalArgumentException) {
                globalProblem = SshProblem.DUPLICATE
                return@synchronized snapshotLocked()
            }
            if (!store.save(nextCatalog)) {
                globalProblem = SshProblem.STORAGE
                return@synchronized snapshotLocked()
            }
            catalog = nextCatalog
            views[profile.id] = ProfileView(
                profile = profile,
                state = ProfileConnectionState.NEEDS_VERIFY,
            )
            showAddForm = false
            editingProfileId = null
            selectedProfileId = profile.id
            globalProblem = null
            snapshotLocked()
        }
        emit(snapshot)
    }

    override fun updateProfile(
        id: String,
        label: String,
        host: String,
        portText: String,
        account: String,
        jumpProfileId: String?,
    ) {
        if (destroyed || isLocked()) return
        var cancelCleanup: (() -> Unit)? = null
        var droppedConns = emptyList<Pair<String, SshConnection>>()
        val snapshot = synchronized(lock) {
            val existing = views[id] ?: return
            if (existing.busy) return
            if (storageUnavailable) {
                globalProblem = SshProblem.STORAGE
                return@synchronized snapshotLocked()
            }
            val port = portText.trim().toIntOrNull()
            if (port == null || port !in 1..65535) {
                globalProblem = SshProblem.INVALID_TARGET
                return@synchronized snapshotLocked()
            }
            val normalizedJumpId = jumpProfileId?.trim()?.ifEmpty { null }
            if (normalizedJumpId == id) {
                globalProblem = SshProblem.INVALID_TARGET
                return@synchronized snapshotLocked()
            }
            val candidateProfile = try {
                existing.profile.withEdit(
                    label = label.trim(),
                    target = SshTarget(host.trim(), port, account.trim()),
                    jumpProfileId = normalizedJumpId,
                )
            } catch (_: IllegalArgumentException) {
                globalProblem = SshProblem.INVALID_TARGET
                return@synchronized snapshotLocked()
            }
            val nextCatalog = try {
                catalog.updateProfile(candidateProfile).also { updatedCatalog ->
                    for (item in updatedCatalog.profiles) {
                        resolveHostChain(updatedCatalog, item.id)
                    }
                }
            } catch (failure: SshFailure) {
                globalProblem = failure.reason
                return@synchronized snapshotLocked()
            } catch (_: IllegalArgumentException) {
                globalProblem = SshProblem.INVALID_TARGET
                return@synchronized snapshotLocked()
            }
            if (!store.save(nextCatalog)) {
                globalProblem = SshProblem.STORAGE
                return@synchronized snapshotLocked()
            }
            val sanitized = nextCatalog.findById(id) ?: candidateProfile
            val endpointChanged =
                existing.profile.target.normalizedHost != sanitized.target.normalizedHost ||
                    existing.profile.target.port != sanitized.target.port
            val routeChanged = endpointChanged ||
                existing.profile.target.account != sanitized.target.account ||
                existing.profile.jumpProfileId != sanitized.jumpProfileId

            catalog = nextCatalog
            if (routeChanged) {
                cancelCleanup = attempts.remove(id)?.cancel()
                val removed = ArrayList<Pair<String, SshConnection>>()
                connections.remove(id)?.let { removed.add(id to it) }
                if (endpointChanged) {
                    removed.addAll(disconnectDependentsLocked(id))
                }
                droppedConns = removed
                val nextObserved = if (endpointChanged) null else existing.observedPin
                val tempView = existing.copy(
                    profile = sanitized,
                    observedPin = nextObserved,
                    busy = false,
                    report = null,
                    pendingInspectionExpiresAtMs = null,
                    problem = null,
                )
                views[id] = tempView.copy(state = idleStateLocked(tempView, nextObserved))
            } else {
                views[id] = existing.copy(profile = sanitized, problem = null)
            }
            editingProfileId = null
            selectedProfileId = id
            globalProblem = null
            snapshotLocked()
        }
        emit(snapshot)
        droppedConns.forEach { (pid, _) -> notifyProfileDisconnected(pid) }
        if (cancelCleanup != null || droppedConns.isNotEmpty()) {
            runCleanupOffMain {
                cancelCleanup?.invoke()
                droppedConns.forEach { (_, conn) -> runCatching { conn.close() } }
            }
        }
    }

    override fun deleteProfile(id: String) {
        if (destroyed || isLocked()) return
        var cancelCleanup: (() -> Unit)? = null
        var activeConn: SshConnection? = null
        var dependentConns = emptyList<Pair<String, SshConnection>>()
        var releaseSavedKeyUri: String? = null
        val snapshot = synchronized(lock) {
            val existing = views[id] ?: return
            if (storageUnavailable) {
                views[id] = existing.copy(problem = SshProblem.STORAGE)
                return@synchronized snapshotLocked()
            }
            dependentConns = disconnectDependentsLocked(id)
            val remainingProfiles = catalog.profiles
                .filterNot { it.id == id }
                .map { p -> if (p.jumpProfileId == id) p.withJumpProfile(null) else p }
            val nextCatalog = catalog.copy(profiles = remainingProfiles)
            if (!store.save(nextCatalog)) {
                views[id] = existing.copy(problem = SshProblem.STORAGE)
                return@synchronized snapshotLocked()
            }
            val deletedUri = existing.profile.savedKeyUri
            if (deletedUri != null && nextCatalog.profiles.none { it.savedKeyUri == deletedUri }) {
                releaseSavedKeyUri = deletedUri
            }
            catalog = nextCatalog
            remainingProfiles.forEach { updated ->
                views[updated.id]?.let { currentView ->
                    if (currentView.profile != updated) {
                        views[updated.id] = currentView.copy(profile = updated)
                    }
                }
            }
            cancelCleanup = attempts.remove(id)?.cancel()
            activeConn = connections.remove(id)
            zeroAndRemoveImportedKeyLocked(id)
            views.remove(id)
            if (selectedProfileId == id) {
                selectedProfileId = null
            }
            if (editingProfileId == id) {
                editingProfileId = null
            }
            globalProblem = null
            snapshotLocked()
        }
        emit(snapshot)
        notifyProfileDisconnected(id)
        dependentConns.forEach { (pid, _) -> notifyProfileDisconnected(pid) }
        runCleanupOffMain {
            cancelCleanup?.invoke()
            activeConn?.close()
            dependentConns.forEach { (_, conn) -> runCatching { conn.close() } }
            releaseSavedKeyUri?.let { bestEffortReleasePersistableReadPermission(it) }
            try {
                DeviceKeys.delete(id)
            } catch (_: Exception) {
                // Local profile is already removed from encrypted catalog.
            }
        }
    }

    override fun probeHost(id: String) {
        if (destroyed || isLocked()) return
        val catalogSnap: ProfileCatalog
        val savedPin: HostPin?
        val attempt = SshAttempt()
        val snapshot = synchronized(lock) {
            val view = views[id] ?: return
            if (view.busy || attempts.containsKey(id)) return
            catalogSnap = catalog
            savedPin = view.profile.pin
            attempts[id] = attempt
            views[id] = view.copy(
                state = ProfileConnectionState.PROBING,
                busy = true,
                problem = null,
                pendingInspectionExpiresAtMs = null,
            )
            snapshotLocked()
        }
        emit(snapshot)

        runOnWorker {
            var observed: HostPin? = null
            var failureReason: SshProblem? = null
            try {
                attempt.check()
                val chain = resolveHostChain(catalogSnap, id)
                if (chain.size == 1) {
                    observed = transport.probe(chain.single().target, attempt)
                } else {
                    val jumpHops = chain.subList(0, chain.lastIndex)
                    if (jumpHops.any { it.pin == null }) {
                        throw SshFailure(SshProblem.WRONG_PIN)
                    }
                    val immediateJump = jumpHops.last()
                    val liveJump = activeVerifiedConnection(immediateJump.id, immediateJump.pin)
                    observed = if (liveJump != null) {
                        transport.probeThroughJump(liveJump, chain.last().target, attempt)
                    } else {
                        probeHostChain(
                            catalog = catalogSnap,
                            targetProfileId = id,
                            transport = transport,
                            authForHop = { hop -> resolveJumpHopAuth(hop) },
                            guard = attempt,
                        )
                    }
                }
                attempt.check()
            } catch (failure: SshFailure) {
                observed = failure.observed
                failureReason = failure.reason
            } catch (_: Exception) {
                failureReason = SshProblem.UNREACHABLE
            }
            val after = synchronized(lock) {
                if (attempts[id] !== attempt) return@synchronized null
                attempts.remove(id)
                val current = views[id] ?: return@synchronized null
                if (failureReason != null) {
                    val nextState = when {
                        failureReason == SshProblem.HOST_CHANGED && observed != null ->
                            ProfileConnectionState.HOST_CHANGED
                        else -> idleStateLocked(current, current.observedPin)
                    }
                    val nextObserved = if (failureReason == SshProblem.HOST_CHANGED && observed != null) {
                        observed
                    } else {
                        current.observedPin
                    }
                    views[id] = current.copy(
                        state = nextState,
                        observedPin = nextObserved,
                        busy = false,
                        problem = if (isLocked() && failureReason == SshProblem.CANCELLED) null else failureReason,
                    )
                } else {
                    val pin = observed ?: return@synchronized null
                    when {
                        savedPin == null -> views[id] = current.copy(
                            state = ProfileConnectionState.NEEDS_VERIFY,
                            observedPin = pin,
                            busy = false,
                            problem = null,
                        )
                        pin != savedPin -> views[id] = current.copy(
                            state = ProfileConnectionState.HOST_CHANGED,
                            observedPin = pin,
                            busy = false,
                            problem = SshProblem.HOST_CHANGED,
                        )
                        else -> views[id] = current.copy(
                            state = ProfileConnectionState.DISCONNECTED,
                            observedPin = pin,
                            busy = false,
                            problem = null,
                        )
                    }
                }
                snapshotLocked()
            }
            if (after != null) emit(after)
        }
    }

    override fun verifyHostPin(id: String, independentFingerprint: String) {
        if (destroyed || isLocked()) return
        val snapshot = synchronized(lock) {
            val view = views[id] ?: return
            if (view.busy) return
            val observed = view.observedPin ?: return
            val verifiedProfile = try {
                view.profile.verify(observed, independentFingerprint)
            } catch (failure: SshFailure) {
                views[id] = view.copy(problem = failure.reason)
                return@synchronized snapshotLocked()
            }
            if (storageUnavailable) {
                views[id] = view.copy(problem = SshProblem.STORAGE)
                return@synchronized snapshotLocked()
            }
            val nextCatalog = catalog.copy(
                profiles = catalog.profiles.map { if (it.id == id) verifiedProfile else it },
            )
            if (!store.save(nextCatalog)) {
                views[id] = view.copy(problem = SshProblem.STORAGE)
                return@synchronized snapshotLocked()
            }
            catalog = nextCatalog
            views[id] = view.copy(
                profile = verifiedProfile,
                state = ProfileConnectionState.DISCONNECTED,
                observedPin = null,
                report = null,
                pendingInspectionExpiresAtMs = null,
                problem = null,
            )
            snapshotLocked()
        }
        emit(snapshot)
    }

    override fun generateDeviceKey(id: String) {
        if (destroyed || isLocked()) return
        val start = synchronized(lock) {
            val view = views[id] ?: return
            if (view.busy) return
            views[id] = view.copy(busy = true, problem = null, copiedPublicKeyNotice = false)
            snapshotLocked()
        }
        emit(start)

        runOnWorker {
            var pubLine: String? = null
            var problem: SshProblem? = null
            try {
                if (isLocked()) {
                    problem = SshProblem.CANCELLED
                } else {
                    pubLine = DeviceKeys.create(id)
                }
            } catch (_: Exception) {
                problem = SshProblem.STORAGE
            }
            val after = synchronized(lock) {
                val current = views[id] ?: return@synchronized null
                if (pubLine != null) {
                    views[id] = current.copy(
                        busy = false,
                        hasDeviceKey = true,
                        devicePublicKey = pubLine,
                        problem = null,
                        copiedPublicKeyNotice = false,
                    )
                } else {
                    val existingPub = safeDevicePublicLine(id)
                    views[id] = current.copy(
                        busy = false,
                        hasDeviceKey = existingPub != null,
                        devicePublicKey = existingPub,
                        problem = if (problem == SshProblem.CANCELLED) null else problem,
                    )
                }
                snapshotLocked()
            }
            if (after != null) emit(after)
        }
    }

    override fun deleteDeviceKey(id: String) {
        if (destroyed || isLocked()) return
        val start = synchronized(lock) {
            val view = views[id] ?: return
            if (view.busy) return
            views[id] = view.copy(busy = true, problem = null, copiedPublicKeyNotice = false)
            snapshotLocked()
        }
        emit(start)

        runOnWorker {
            var problem: SshProblem? = null
            try {
                if (isLocked()) {
                    problem = SshProblem.CANCELLED
                } else {
                    DeviceKeys.delete(id)
                }
            } catch (_: Exception) {
                problem = SshProblem.STORAGE
            }
            val after = synchronized(lock) {
                val current = views[id] ?: return@synchronized null
                views[id] = if (problem == null) {
                    current.copy(
                        busy = false,
                        hasDeviceKey = false,
                        devicePublicKey = null,
                        copiedPublicKeyNotice = false,
                        problem = null,
                    )
                } else {
                    current.copy(
                        busy = false,
                        problem = if (problem == SshProblem.CANCELLED) null else problem,
                    )
                }
                snapshotLocked()
            }
            if (after != null) emit(after)
        }
    }

    override fun copyDevicePublicKey(id: String) {
        if (destroyed || isLocked()) return
        val keyToCopy: String?
        val snapshot = synchronized(lock) {
            val view = views[id] ?: return
            val pub = view.devicePublicKey ?: safeDevicePublicLine(id)
            if (pub == null) {
                keyToCopy = null
                views[id] = view.copy(hasDeviceKey = false, devicePublicKey = null)
            } else {
                keyToCopy = pub
                views[id] = view.copy(
                    hasDeviceKey = true,
                    devicePublicKey = pub,
                    copiedPublicKeyNotice = true,
                )
            }
            snapshotLocked()
        }
        if (keyToCopy != null) {
            onCopyPublicKey(keyToCopy)
        }
        emit(snapshot)
    }

    override fun requestPickKeyFile(id: String, rememberLocation: Boolean) {
        if (destroyed || isLocked()) return
        val exists = synchronized(lock) { views.containsKey(id) }
        if (!exists) return
        onRequestPickKeyFile(id, rememberLocation)
    }

    override fun forgetSavedKey(id: String) {
        if (destroyed || isLocked()) return
        val exists = synchronized(lock) { views.containsKey(id) }
        if (!exists) return

        runOnWorker {
            var oldUriToRelease: String? = null
            val after = synchronized(lock) {
                if (destroyed || isLocked()) return@synchronized null
                val current = views[id] ?: return@synchronized null
                val oldUri = current.profile.savedKeyUri
                if (storageUnavailable) {
                    views[id] = current.copy(problem = SshProblem.STORAGE)
                    return@synchronized snapshotLocked()
                }
                val updated = current.profile.withSavedKey(null, null)
                if (oldUri != null || current.profile.savedKeyName != null) {
                    val nextCatalog = catalog.copy(
                        profiles = catalog.profiles.map { if (it.id == id) updated else it },
                    )
                    if (!store.save(nextCatalog)) {
                        views[id] = current.copy(problem = SshProblem.STORAGE)
                        return@synchronized snapshotLocked()
                    }
                    catalog = nextCatalog
                    if (oldUri != null && nextCatalog.profiles.none { it.savedKeyUri == oldUri }) {
                        oldUriToRelease = oldUri
                    }
                }
                zeroAndRemoveImportedKeyLocked(id)
                views[id] = current.copy(
                    profile = updated,
                    importedKeyName = null,
                    importedKeyError = null,
                    problem = null,
                )
                snapshotLocked()
            }
            oldUriToRelease?.let { bestEffortReleasePersistableReadPermission(it) }
            if (after != null) emit(after)
        }
    }

    /**
     * Reads a user-picked private key document into bounded transient memory and checks
     * OPENSSH/PEM boundary lines before any SSH handshake (LRN-002, SEC-004).
     * When [rememberLocation] is true and validation succeeds, stores only the SAF URI
     * reference and sanitized display name in the encrypted profile catalog.
     */
    fun onKeyFilePicked(profileId: String, uri: Uri, rememberLocation: Boolean = true) {
        if (destroyed || isLocked()) return
        val exists = synchronized(lock) { views.containsKey(profileId) }
        if (!exists) return

        runOnWorker {
            val displayName = readDisplayName(uri)
            val bytes = readBoundedBytes(uri, MAX_KEY_FILE_BYTES)
            val status = if (bytes == null) {
                KeyBoundaryStatus.EMPTY
            } else {
                validatePrivateKeyBoundary(bytes, MAX_KEY_FILE_BYTES)
            }
            if (status != KeyBoundaryStatus.OK || bytes == null) {
                bytes?.fill(0)
                val after = synchronized(lock) {
                    val current = views[profileId]
                    if (destroyed || isLocked() || current == null) {
                        return@synchronized null
                    }
                    zeroAndRemoveImportedKeyLocked(profileId)
                    views[profileId] = current.copy(
                        importedKeyName = null,
                        importedKeyError = status,
                        problem = null,
                    )
                    snapshotLocked()
                }
                if (after != null) emit(after)
                return@runOnWorker
            }

            val uriString = uri.toString()
            val sanitizedName = sanitizeSavedKeyName(displayName)
            val canPersistLocation = rememberLocation && isValidSavedKeyUri(uriString)
            var tookPermission = false
            if (canPersistLocation && !destroyed && !isLocked()) {
                tookPermission = runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                    true
                }.getOrDefault(false)
            }

            var oldUriToRelease: String? = null
            var newUriToRelease: String? = null
            val after = synchronized(lock) {
                val current = views[profileId]
                if (destroyed || isLocked() || current == null) {
                    bytes.fill(0)
                    if (tookPermission && catalog.profiles.none { it.savedKeyUri == uriString }) {
                        newUriToRelease = uriString
                    }
                    return@synchronized null
                }
                zeroAndRemoveImportedKeyLocked(profileId)
                importedKeys[profileId] = bytes

                var updatedProfile = current.profile
                if (canPersistLocation && !storageUnavailable) {
                    val previousUri = current.profile.savedKeyUri
                    if (previousUri != uriString || current.profile.savedKeyName != sanitizedName) {
                        val candidate = current.profile.withSavedKey(uriString, sanitizedName)
                        val nextCatalog = catalog.copy(
                            profiles = catalog.profiles.map { if (it.id == profileId) candidate else it },
                        )
                        if (store.save(nextCatalog)) {
                            catalog = nextCatalog
                            updatedProfile = candidate
                            if (previousUri != null &&
                                previousUri != uriString &&
                                nextCatalog.profiles.none { it.savedKeyUri == previousUri }
                            ) {
                                oldUriToRelease = previousUri
                            }
                        } else if (tookPermission &&
                            previousUri != uriString &&
                            catalog.profiles.none { it.savedKeyUri == uriString }
                        ) {
                            newUriToRelease = uriString
                        }
                    }
                } else if (tookPermission && catalog.profiles.none { it.savedKeyUri == uriString }) {
                    newUriToRelease = uriString
                }

                views[profileId] = current.copy(
                    profile = updatedProfile,
                    importedKeyName = displayName,
                    importedKeyError = null,
                    problem = null,
                )
                snapshotLocked()
            }
            oldUriToRelease?.let { bestEffortReleasePersistableReadPermission(it) }
            newUriToRelease?.let { bestEffortReleasePersistableReadPermission(it) }
            if (after != null) emit(after)
        }
    }

    override fun connectDeviceKey(id: String) {
        if (destroyed || isLocked()) return
        startConnect(id) {
            if (isLocked()) throw SshFailure(SshProblem.CANCELLED)
            val identity = try {
                DeviceKeys.identity(id)
            } catch (_: Exception) {
                throw SshFailure(SshProblem.INVALID_KEY)
            }
            SshAuth.Device(identity)
        }
    }

    override fun connectImportedKey(id: String, passphrase: CharArray?) {
        var keyCopy: ByteArray? = null
        var passBytes: ByteArray? = null
        try {
            if (destroyed || isLocked()) return
            var savedKeyUri: String? = null
            val hasValidTarget = synchronized(lock) {
                val view = views[id] ?: return
                if (!canConnectLocked(view)) return
                val stored = importedKeys[id]
                when {
                    stored != null && stored.isNotEmpty() -> {
                        keyCopy = stored.copyOf()
                        zeroAndRemoveImportedKeyLocked(id)
                        views[id] = view.copy(importedKeyName = null, importedKeyError = null)
                        true
                    }
                    view.profile.savedKeyUri != null -> {
                        savedKeyUri = view.profile.savedKeyUri
                        views[id] = view.copy(importedKeyError = null)
                        true
                    }
                    else -> {
                        views[id] = view.copy(importedKeyError = KeyBoundaryStatus.EMPTY)
                        false
                    }
                }
            }
            if (!hasValidTarget) {
                emit(synchronized(lock) { snapshotLocked() })
                return
            }
            if (passphrase != null && passphrase.isNotEmpty()) {
                passBytes = charArrayToUtf8Bytes(passphrase)
            }
            val preparedKey = keyCopy
            keyCopy = null
            val preparedPass = passBytes
            passBytes = null
            val savedUri = savedKeyUri

            if (preparedKey != null) {
                startConnect(
                    id = id,
                    onAbortBeforeAuth = {
                        preparedKey.fill(0)
                        preparedPass?.fill(0)
                    },
                ) {
                    SshAuth.Imported(preparedKey, preparedPass)
                }
            } else if (savedUri != null) {
                startConnect(
                    id = id,
                    onAbortBeforeAuth = {
                        preparedPass?.fill(0)
                    },
                ) {
                    val uri = try {
                        Uri.parse(savedUri)
                    } catch (_: Exception) {
                        preparedPass?.fill(0)
                        setImportedKeyError(id, KeyBoundaryStatus.EMPTY)
                        throw SshFailure(SshProblem.INVALID_KEY)
                    }
                    val loaded = readBoundedBytes(uri, MAX_KEY_FILE_BYTES)
                    val status = if (loaded == null) {
                        KeyBoundaryStatus.EMPTY
                    } else {
                        validatePrivateKeyBoundary(loaded, MAX_KEY_FILE_BYTES)
                    }
                    if (status != KeyBoundaryStatus.OK || loaded == null) {
                        loaded?.fill(0)
                        preparedPass?.fill(0)
                        setImportedKeyError(id, status)
                        throw SshFailure(SshProblem.INVALID_KEY)
                    }
                    SshAuth.Imported(loaded, preparedPass)
                }
            } else {
                preparedPass?.fill(0)
            }
        } finally {
            passphrase?.fill('\u0000')
            keyCopy?.fill(0)
            passBytes?.fill(0)
        }
    }

    override fun connectPassword(id: String, password: CharArray) {
        var secretBytes: ByteArray? = null
        try {
            if (destroyed || isLocked()) return
            if (password.isEmpty()) {
                val snap = synchronized(lock) {
                    val view = views[id] ?: return
                    views[id] = view.copy(problem = SshProblem.DENIED)
                    snapshotLocked()
                }
                emit(snap)
                return
            }
            secretBytes = charArrayToUtf8Bytes(password)
            val prepared = secretBytes
            secretBytes = null
            startConnect(id) {
                SshAuth.Password(prepared)
            }
        } finally {
            password.fill('\u0000')
            secretBytes?.fill(0)
        }
    }

    override fun disconnect(id: String) {
        var cancelCleanup: (() -> Unit)? = null
        var activeConn: SshConnection? = null
        var dependentConns = emptyList<Pair<String, SshConnection>>()
        val snapshot = synchronized(lock) {
            val view = views[id] ?: return
            cancelCleanup = attempts.remove(id)?.cancel()
            activeConn = connections.remove(id)
            dependentConns = disconnectDependentsLocked(id)
            views[id] = view.copy(
                state = idleStateLocked(view, view.observedPin),
                busy = false,
                report = null,
                pendingInspectionExpiresAtMs = null,
                problem = null,
            )
            snapshotLocked()
        }
        emit(snapshot)
        notifyProfileDisconnected(id)
        dependentConns.forEach { (pid, _) -> notifyProfileDisconnected(pid) }
        runCleanupOffMain {
            cancelCleanup?.invoke()
            activeConn?.close()
            dependentConns.forEach { (_, conn) -> runCatching { conn.close() } }
        }
    }

    override fun cancelAttempt(id: String) {
        var cancelCleanup: (() -> Unit)? = null
        val snapshot = synchronized(lock) {
            val view = views[id] ?: return
            val attempt = attempts.remove(id)
            cancelCleanup = attempt?.cancel()
            val hasLiveConn = connections[id]?.active == true
            val nextState = if (hasLiveConn) {
                ProfileConnectionState.CONNECTED
            } else {
                idleStateLocked(view, view.observedPin)
            }
            views[id] = view.copy(
                state = nextState,
                busy = false,
                pendingInspectionExpiresAtMs = null,
                problem = if (attempt != null) SshProblem.CANCELLED else view.problem,
            )
            snapshotLocked()
        }
        emit(snapshot)
        if (cancelCleanup != null) {
            runCleanupOffMain { cancelCleanup.invoke() }
        }
    }

    override fun requestInspectionPreview(id: String) {
        if (destroyed || isLocked()) return
        val snapshot = synchronized(lock) {
            val view = views[id] ?: return
            val conn = connections[id]
            if (view.busy || view.state != ProfileConnectionState.CONNECTED || conn == null || !conn.active) {
                return
            }
            views[id] = view.copy(
                pendingInspectionExpiresAtMs = System.currentTimeMillis() + INSPECTION_TTL_MS,
                problem = null,
            )
            snapshotLocked()
        }
        emit(snapshot)
    }

    override fun approveInspection(id: String) {
        if (destroyed || isLocked()) return
        var activeTarget: SshConnection? = null
        var droppedBeforeInspect = false
        val start = synchronized(lock) {
            val view = views[id] ?: return
            val expiresAt = view.pendingInspectionExpiresAtMs ?: return
            if (System.currentTimeMillis() > expiresAt) {
                views[id] = view.copy(
                    pendingInspectionExpiresAtMs = null,
                    problem = SshProblem.TIMEOUT,
                )
                return@synchronized snapshotLocked()
            }
            val activeConn = connections[id]
            if (view.busy || view.state != ProfileConnectionState.CONNECTED || activeConn == null || !activeConn.active) {
                if (connections.remove(id) != null) {
                    droppedBeforeInspect = true
                }
                views[id] = view.copy(
                    state = idleStateLocked(view, view.observedPin),
                    busy = false,
                    pendingInspectionExpiresAtMs = null,
                    problem = SshProblem.UNREACHABLE,
                )
                return@synchronized snapshotLocked()
            }
            activeTarget = activeConn
            views[id] = view.copy(
                busy = true,
                pendingInspectionExpiresAtMs = null,
                problem = null,
            )
            snapshotLocked()
        }
        emit(start)
        if (droppedBeforeInspect) {
            notifyProfileDisconnected(id)
        }
        val conn = activeTarget ?: return

        runOnWorker {
            var report: HostReport? = null
            var failureReason: SshProblem? = null
            try {
                if (isLocked()) {
                    failureReason = SshProblem.CANCELLED
                } else {
                    report = conn.inspect()
                }
            } catch (failure: SshFailure) {
                failureReason = failure.reason
            } catch (_: Exception) {
                failureReason = if (conn.active) SshProblem.SHELL_DENIED else SshProblem.UNREACHABLE
            }
            var deadConn: SshConnection? = null
            val after = synchronized(lock) {
                val current = views[id] ?: return@synchronized null
                if (connections[id] !== conn) return@synchronized null
                if (failureReason != null) {
                    val dropped = !conn.active || failureReason == SshProblem.UNREACHABLE
                    if (dropped) {
                        deadConn = connections.remove(id)
                    }
                    views[id] = current.copy(
                        state = if (dropped) idleStateLocked(current, current.observedPin) else current.state,
                        busy = false,
                        problem = if (isLocked() && failureReason == SshProblem.CANCELLED) null else failureReason,
                    )
                } else {
                    views[id] = current.copy(
                        busy = false,
                        report = report,
                        problem = null,
                    )
                }
                snapshotLocked()
            }
            if (deadConn != null) {
                notifyProfileDisconnected(id)
                runCleanupOffMain { deadConn.close() }
            }
            if (after != null) emit(after)
        }
    }

    override fun declineInspection(id: String) {
        val snapshot = synchronized(lock) {
            val view = views[id] ?: return
            views[id] = view.copy(pendingInspectionExpiresAtMs = null)
            snapshotLocked()
        }
        emit(snapshot)
    }

    /**
     * Cancels in-flight attempts, clears pending inspection approvals, zeroes transient
     * imported key bytes, and removes public-key copy notices on lock or background.
     */
    fun onLockOrBackground() {
        val cleanups = ArrayList<() -> Unit>()
        val snapshot = synchronized(lock) {
            attempts.forEach { (profileId, attempt) ->
                attempt.cancel()?.let { cleanups.add(it) }
                val current = views[profileId] ?: return@forEach
                val hasLiveConn = connections[profileId]?.active == true
                views[profileId] = current.copy(
                    state = if (hasLiveConn) ProfileConnectionState.CONNECTED else idleStateLocked(current, current.observedPin),
                    busy = false,
                )
            }
            attempts.clear()

            importedKeys.values.forEach { it.fill(0) }
            importedKeys.clear()

            views.keys.toList().forEach { profileId ->
                val current = views[profileId] ?: return@forEach
                views[profileId] = current.copy(
                    pendingInspectionExpiresAtMs = null,
                    importedKeyName = null,
                    importedKeyError = null,
                    copiedPublicKeyNotice = false,
                )
            }
            snapshotLocked()
        }
        emit(snapshot)
        if (cleanups.isNotEmpty()) {
            runCleanupOffMain {
                cleanups.forEach { it.invoke() }
            }
        }
    }

    /**
     * Releases all active attempts, closes all SSH connections, zeroes transient memory,
     * and shuts down the background executor.
     */
    fun onDestroy() {
        destroyed = true
        onLockOrBackground()
        val (disconnectedIds, liveConnections) = synchronized(lock) {
            val ids = connections.keys.toList()
            val copy = connections.values.toList()
            connections.clear()
            ids to copy
        }
        disconnectedIds.forEach { notifyProfileDisconnected(it) }
        executor.shutdownNow()
        if (liveConnections.isNotEmpty()) {
            Thread({
                liveConnections.forEach { conn ->
                    try {
                        conn.close()
                    } catch (_: Exception) {
                        // Best-effort shutdown cleanup.
                    }
                }
            }, "mythen-ssh-destroy").apply { isDaemon = true }.start()
        }
    }

    private fun startConnect(
        id: String,
        onAbortBeforeAuth: (() -> Unit)? = null,
        authFactory: () -> SshAuth,
    ) {
        val catalogSnap: ProfileCatalog
        val target: SshTarget
        val pin: HostPin
        val attempt = SshAttempt()
        var previousConn: SshConnection? = null
        val start = synchronized(lock) {
            val view = views[id]
            if (view == null || !canConnectLocked(view)) {
                onAbortBeforeAuth?.invoke()
                return
            }
            val savedPin = view.profile.pin
            if (savedPin == null) {
                onAbortBeforeAuth?.invoke()
                return
            }
            catalogSnap = catalog
            target = view.profile.target
            pin = savedPin
            previousConn = connections.remove(id)
            attempts[id] = attempt
            views[id] = view.copy(
                state = ProfileConnectionState.CONNECTING,
                busy = true,
                report = null,
                pendingInspectionExpiresAtMs = null,
                problem = null,
            )
            snapshotLocked()
        }
        emit(start)
        if (previousConn != null) {
            notifyProfileDisconnected(id)
        }

        runOnWorker(onRejected = onAbortBeforeAuth) {
            previousConn?.close()
            var newConn: SshConnection? = null
            var observedMismatch: HostPin? = null
            var failureReason: SshProblem? = null
            var auth: SshAuth? = null
            var authFactoryInvoked = false
            try {
                attempt.check()
                if (isLocked()) throw SshFailure(SshProblem.CANCELLED)
                val chain = resolveHostChain(catalogSnap, id)
                if (chain.any { it.pin == null }) {
                    throw SshFailure(SshProblem.WRONG_PIN)
                }
                authFactoryInvoked = true
                auth = authFactory()
                auth.use { credential ->
                    attempt.check()
                    if (isLocked()) throw SshFailure(SshProblem.CANCELLED)
                    newConn = if (chain.size == 1) {
                        transport.connect(target, pin, credential, attempt)
                    } else {
                        val immediateJump = chain[chain.size - 2]
                        val liveJump = activeVerifiedConnection(immediateJump.id, immediateJump.pin)
                        if (liveJump != null) {
                            val targetConn = transport.connectThroughJump(liveJump, target, pin, credential, attempt)
                            ChainedSshConnection(targetConn, listOf(BorrowedJumpConnection(liveJump)))
                        } else {
                            connectHostChain(
                                catalog = catalogSnap,
                                targetProfileId = id,
                                transport = transport,
                                authForHop = { hop ->
                                    if (hop.id == id) credential else resolveJumpHopAuth(hop)
                                },
                                guard = attempt,
                            )
                        }
                    }
                    attempt.check()
                }
            } catch (failure: SshFailure) {
                observedMismatch = failure.observed
                failureReason = failure.reason
            } catch (_: Exception) {
                failureReason = SshProblem.INVALID_KEY
            } finally {
                if (!authFactoryInvoked) {
                    onAbortBeforeAuth?.invoke()
                }
                auth?.close()
            }

            var discardConn: SshConnection? = null
            val after = synchronized(lock) {
                if (attempts[id] !== attempt || destroyed || isLocked()) {
                    discardConn = newConn
                    if (attempts[id] === attempt) {
                        attempts.remove(id)
                        views[id]?.let { current ->
                            views[id] = current.copy(
                                state = idleStateLocked(current, current.observedPin),
                                busy = false,
                                problem = null,
                            )
                        }
                    }
                    return@synchronized if (destroyed) null else snapshotLocked()
                }
                attempts.remove(id)
                val current = views[id] ?: run {
                    discardConn = newConn
                    return@synchronized null
                }
                if (failureReason != null || newConn == null) {
                    discardConn = newConn
                    val hostChanged = failureReason == SshProblem.HOST_CHANGED && observedMismatch != null
                    views[id] = current.copy(
                        state = if (hostChanged) {
                            ProfileConnectionState.HOST_CHANGED
                        } else {
                            idleStateLocked(current, current.observedPin)
                        },
                        observedPin = if (hostChanged) observedMismatch else current.observedPin,
                        busy = false,
                        problem = failureReason ?: SshProblem.UNREACHABLE,
                    )
                } else {
                    connections[id] = newConn!!
                    views[id] = current.copy(
                        state = ProfileConnectionState.CONNECTED,
                        busy = false,
                        problem = null,
                    )
                }
                snapshotLocked()
            }
            discardConn?.close()
            if (after != null) emit(after)
        }
    }

    private fun canConnectLocked(view: ProfileView): Boolean {
        if (view.busy || attempts.containsKey(view.profile.id)) return false
        val savedPin = view.profile.pin ?: return false
        if (view.state == ProfileConnectionState.HOST_CHANGED) return false
        if (view.observedPin != null && view.observedPin != savedPin) return false
        return true
    }

    private fun idleStateLocked(view: ProfileView, observedPin: HostPin?): ProfileConnectionState {
        val savedPin = view.profile.pin
        return when {
            savedPin == null -> ProfileConnectionState.NEEDS_VERIFY
            observedPin != null && observedPin != savedPin -> ProfileConnectionState.HOST_CHANGED
            else -> ProfileConnectionState.DISCONNECTED
        }
    }

    private fun buildInitialView(profile: SshProfile): ProfileView {
        val pubLine = safeDevicePublicLine(profile.id)
        return ProfileView(
            profile = profile,
            state = if (profile.pin == null) {
                ProfileConnectionState.NEEDS_VERIFY
            } else {
                ProfileConnectionState.DISCONNECTED
            },
            hasDeviceKey = pubLine != null,
            devicePublicKey = pubLine,
        )
    }

    private fun safeDevicePublicLine(profileId: String): String? {
        return try {
            DeviceKeys.publicLine(profileId)
        } catch (_: Exception) {
            null
        }
    }

    private fun zeroAndRemoveImportedKeyLocked(profileId: String) {
        importedKeys.remove(profileId)?.fill(0)
    }

    private class BorrowedJumpConnection(
        private val delegate: SshConnection,
    ) : SshConnection {
        override val active: Boolean
            get() = delegate.active

        override fun inspect(): HostReport = delegate.inspect()

        override fun openTerminal(cols: Int, rows: Int): TerminalChannel =
            delegate.openTerminal(cols, rows)

        override fun execCommand(
            command: String,
            stdin: ByteArray?,
            timeoutMs: Long,
            maxOutputBytes: Int,
        ): ExecResult = delegate.execCommand(command, stdin, timeoutMs, maxOutputBytes)

        override fun openDirectTcpIp(
            remoteHost: String,
            remotePort: Int,
            timeoutMs: Long,
        ): TunnelStreams = delegate.openDirectTcpIp(remoteHost, remotePort, timeoutMs)

        override fun close() {
            // Borrowed parent bastion connection stays owned by its own profile slot.
        }
    }

    private fun activeVerifiedConnection(profileId: String, expectedPin: HostPin?): SshConnection? {
        if (destroyed || isLocked() || expectedPin == null) return null
        return synchronized(lock) {
            val view = views[profileId] ?: return@synchronized null
            if (view.profile.pin != expectedPin) return@synchronized null
            connections[profileId]?.takeIf { it.active }
        }
    }

    private fun resolveJumpHopAuth(hop: SshProfile): SshAuth {
        if (destroyed || isLocked()) throw SshFailure(SshProblem.CANCELLED)
        val savedUri = hop.savedKeyUri
        if (!savedUri.isNullOrBlank()) {
            val uri = try {
                Uri.parse(savedUri)
            } catch (_: Exception) {
                throw SshFailure(SshProblem.INVALID_KEY)
            }
            val loaded = readBoundedBytes(uri, MAX_KEY_FILE_BYTES)
            val status = if (loaded == null) {
                KeyBoundaryStatus.EMPTY
            } else {
                validatePrivateKeyBoundary(loaded, MAX_KEY_FILE_BYTES)
            }
            if (status == KeyBoundaryStatus.OK && loaded != null) {
                return SshAuth.Imported(loaded, null)
            }
            loaded?.fill(0)
        }
        val hasDevice = safeDevicePublicLine(hop.id) != null
        if (hasDevice) {
            val identity = try {
                DeviceKeys.identity(hop.id)
            } catch (_: Exception) {
                throw SshFailure(SshProblem.INVALID_KEY)
            }
            return SshAuth.Device(identity)
        }
        throw SshFailure(SshProblem.DENIED)
    }

    private fun disconnectDependentsLocked(jumpId: String): List<Pair<String, SshConnection>> {
        val disconnected = ArrayList<Pair<String, SshConnection>>()
        for (profile in catalog.profiles) {
            if (profile.id == jumpId) continue
            val dependsOnJump = try {
                resolveHostChain(catalog, profile.id).any { it.id == jumpId }
            } catch (_: Exception) {
                profile.jumpProfileId == jumpId
            }
            if (!dependsOnJump) continue
            val conn = connections.remove(profile.id) ?: continue
            disconnected.add(profile.id to conn)
            views[profile.id]?.let { current ->
                views[profile.id] = current.copy(
                    state = idleStateLocked(current, current.observedPin),
                    busy = false,
                    report = null,
                    pendingInspectionExpiresAtMs = null,
                )
            }
        }
        return disconnected
    }

    private fun snapshotLocked(): SshScreenState {
        return SshScreenState(
            profiles = views.values.toList(),
            selectedProfileId = selectedProfileId,
            editingProfileId = editingProfileId,
            showAddForm = showAddForm,
            showVpsGuide = showVpsGuide,
            storageUnavailable = storageUnavailable,
            globalProblem = globalProblem,
        )
    }

    private fun emit(snapshot: SshScreenState) {
        if (destroyed) return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            onStateChanged(snapshot)
        } else {
            mainHandler.post {
                if (!destroyed) {
                    onStateChanged(snapshot)
                }
            }
        }
    }

    private fun notifyProfileDisconnected(profileId: String) {
        val callback = onProfileDisconnected ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            callback(profileId)
        } else {
            mainHandler.post {
                onProfileDisconnected?.invoke(profileId)
            }
        }
    }

    private fun runOnWorker(onRejected: (() -> Unit)? = null, task: () -> Unit) {
        if (destroyed) {
            onRejected?.invoke()
            return
        }
        try {
            executor.execute(task)
        } catch (_: Exception) {
            // Executor already shut down during destroy.
            onRejected?.invoke()
        }
    }

    private fun setImportedKeyError(profileId: String, status: KeyBoundaryStatus) {
        synchronized(lock) {
            if (destroyed || isLocked()) return
            val current = views[profileId] ?: return
            views[profileId] = current.copy(importedKeyError = status)
        }
    }

    private fun isValidSavedKeyUri(uriString: String): Boolean =
        uriString.isNotBlank() &&
            uriString.length <= MAX_SAVED_KEY_URI_LENGTH &&
            uriString.none { it.isISOControl() }

    private fun sanitizeSavedKeyName(raw: String): String {
        val cleaned = raw
            .filterNot { it.isISOControl() || it.category == CharCategory.FORMAT }
            .trim()
            .take(MAX_SAVED_KEY_NAME_LENGTH)
        return if (cleaned.isNotEmpty()) cleaned else DEFAULT_KEY_DISPLAY_NAME
    }

    private fun bestEffortReleasePersistableReadPermission(uriString: String) {
        runCatching {
            val uri = Uri.parse(uriString)
            context.contentResolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    private fun runCleanupOffMain(task: () -> Unit) {
        if (!executor.isShutdown) {
            try {
                executor.execute(task)
                return
            } catch (_: Exception) {
                // Fall back to direct daemon thread below.
            }
        }
        Thread(task, "mythen-ssh-cleanup").apply { isDaemon = true }.start()
    }

    private fun readDisplayName(uri: Uri): String {
        val fallback = "key"
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val raw = if (idx >= 0) cursor.getString(idx) else null
                    val cleaned = raw
                        ?.filterNot { it.isISOControl() || it.category == CharCategory.FORMAT }
                        ?.trim()
                        ?.take(MAX_DISPLAY_NAME_LENGTH)
                    if (!cleaned.isNullOrEmpty()) cleaned else fallback
                } else {
                    fallback
                }
            } ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }

    private fun readBoundedBytes(uri: Uri, maxBytes: Int): ByteArray? {
        val limit = maxBytes + 1
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val chunk = ByteArray(4096)
                while (out.size() < limit) {
                    val remaining = limit - out.size()
                    val read = input.read(chunk, 0, minOf(chunk.size, remaining))
                    if (read < 0) break
                    out.write(chunk, 0, read)
                }
                chunk.fill(0)
                out.toByteArray()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun charArrayToUtf8Bytes(chars: CharArray): ByteArray {
        val encoder = Charsets.UTF_8.newEncoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPLACE)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPLACE)
        val byteBuffer = encoder.encode(CharBuffer.wrap(chars))
        val out = ByteArray(byteBuffer.remaining())
        byteBuffer.get(out)
        if (byteBuffer.hasArray()) {
            byteBuffer.array().fill(0)
        }
        return out
    }

    companion object {
        private const val MAX_KEY_FILE_BYTES = 32768
        private const val MAX_DISPLAY_NAME_LENGTH = 80
        private const val MAX_SAVED_KEY_URI_LENGTH = 1024
        private const val MAX_SAVED_KEY_NAME_LENGTH = 128
        private const val DEFAULT_KEY_DISPLAY_NAME = "key"
        private const val INSPECTION_TTL_MS = 60_000L
    }
}
