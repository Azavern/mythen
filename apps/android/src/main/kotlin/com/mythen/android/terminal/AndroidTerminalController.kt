package com.mythen.android.terminal

import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.mythen.core.ProtectedStorage
import com.mythen.core.SessionLayout
import com.mythen.core.StorageReadResult
import com.mythen.core.continuity.ContinuityRestoreResult
import com.mythen.core.continuity.ContinuitySessionIdentity
import com.mythen.core.continuity.ControllerRole
import com.mythen.core.continuity.PersistedContinuityCatalog
import com.mythen.core.continuity.PersistedContinuityRecord
import com.mythen.core.continuity.ProcessLifetimeMode
import com.mythen.core.continuity.SessionContinuityCoordinator
import com.mythen.core.continuity.SessionKind
import com.mythen.core.continuity.TmuxAttachmentBinding
import com.mythen.core.continuity.TmuxContinuityManager
import com.mythen.core.continuity.TmuxCreateResult
import com.mythen.core.continuity.TmuxEndResult
import com.mythen.core.continuity.TmuxProbeReport
import com.mythen.core.continuity.TmuxReattachCheck
import com.mythen.core.continuity.VersionedContinuityStore
import com.mythen.core.ssh.SshConnection
import com.mythen.core.ssh.SshFailure
import com.mythen.core.ssh.SshProblem
import com.mythen.core.ssh.SshProfile
import com.mythen.core.ssh.TerminalChannel
import com.mythen.core.terminal.SendResult
import com.mythen.core.terminal.SpecialKey
import com.mythen.core.terminal.TerminalSessionIdentity
import com.mythen.core.terminal.TerminalSize
import com.mythen.core.terminal.TerminalStatus
import com.mythen.core.terminal.TerminalWorkspaceManager
import com.mythen.core.terminal.TerminalWorkspaceState
import com.mythen.core.terminal.VtKey
import com.mythen.core.terminal.VtModifiers
import com.mythen.core.terminal.encodeCtrlChar
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.lang.ref.WeakReference
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import java.security.KeyStoreException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Android Keystore-backed AES-256-GCM storage for persistent tmux session locators (FR-015, SEC-005).
 *
 * Uses dedicated Keystore alias `mythen.continuity.v1` and dedicated encrypted files, separate from
 * app settings and SSH profile catalogs. Never falls back to plaintext storage.
 */
class KeystoreContinuityStorage(
    private val context: Context,
) : ProtectedStorage {

    private val lock = Any()

    override fun read(): StorageReadResult = readEncryptedFile(PRIMARY_FILE_NAME)

    override fun writeAtomic(bytes: ByteArray): Boolean =
        writeEncryptedFileAtomic(PRIMARY_FILE_NAME, PRIMARY_TEMP_FILE_NAME, bytes)

    override fun readBackup(): StorageReadResult = readEncryptedFile(BACKUP_FILE_NAME)

    override fun writeBackup(bytes: ByteArray): Boolean =
        writeEncryptedFileAtomic(BACKUP_FILE_NAME, BACKUP_TEMP_FILE_NAME, bytes)

    /**
     * Loads or generates an opaque random per-install controller UUID encrypted under the same
     * Keystore key. Never reads hardware or OS device identifiers.
     */
    fun loadOrCreateControllerId(): String = synchronized(lock) {
        when (val existing = readEncryptedFile(CONTROLLER_ID_FILE_NAME)) {
            is StorageReadResult.Ok -> {
                val text = runCatching { String(existing.bytes, Charsets.UTF_8).trim() }.getOrNull()
                if (!text.isNullOrBlank() && text.length <= 64 && text.none { it.isISOControl() }) {
                    return text
                }
            }
            is StorageReadResult.Missing,
            is StorageReadResult.Unavailable,
            -> Unit
        }
        val generated = "ctrl-${UUID.randomUUID()}"
        writeEncryptedFileAtomic(
            CONTROLLER_ID_FILE_NAME,
            CONTROLLER_ID_TEMP_FILE_NAME,
            generated.toByteArray(Charsets.UTF_8),
        )
        generated
    }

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
                runCatching { out.fd.sync() }
            }
            moveAtomically(temp, target)
            true
        } catch (_: Exception) {
            runCatching { if (temp.exists()) temp.delete() }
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
        val key = getExistingKey() ?: throw KeyStoreException("Missing keystore key")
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
        val key = keyStore.getKey(KEY_ALIAS, null) ?: throw KeyStoreException("Null keystore entry")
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
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        const val KEY_ALIAS = "mythen.continuity.v1"
        private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH_BYTES = 12
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val GCM_TAG_LENGTH_BYTES = GCM_TAG_LENGTH_BITS / 8
        private const val KEY_SIZE_BITS = 256
        private const val PRIMARY_FILE_NAME = "mythen_continuity_v1.enc"
        private const val PRIMARY_TEMP_FILE_NAME = "mythen_continuity_v1.tmp"
        private const val BACKUP_FILE_NAME = "mythen_continuity_v1.bak"
        private const val BACKUP_TEMP_FILE_NAME = "mythen_continuity_v1.bak.tmp"
        private const val CONTROLLER_ID_FILE_NAME = "mythen_controller_id_v1.enc"
        private const val CONTROLLER_ID_TEMP_FILE_NAME = "mythen_controller_id_v1.tmp"
    }
}

data class SessionContinuityMeta(
    val sessionId: String,
    val profileId: String,
    val lifetimeMode: ProcessLifetimeMode,
    val controllerRole: ControllerRole = ControllerRole.WRITER,
    val tmuxSessionName: String? = null,
    val tmuxBinding: TmuxAttachmentBinding? = null,
    val hadUncertainDelivery: Boolean = false,
)

data class PendingLaunchChoice(
    val profile: SshProfile,
    val probe: TmuxProbeReport?,
    val probing: Boolean,
    val taskLabel: String = "",
    val cols: Int = 80,
    val rows: Int = 24,
)

data class PendingTemporaryFallback(
    val sessionId: String,
    val profile: SshProfile,
    val taskLabel: String,
    val cols: Int,
    val rows: Int,
    val reason: String,
    val tmuxAvailable: Boolean,
)

enum class ContinuityNoticeKind {
    REATTACHED_READ_ONLY,
    REATTACHED_UNCERTAIN_NOT_REPLAYED,
    REATTACH_REBOOTED,
    REATTACH_PIN_MISMATCH,
    REATTACH_IDENTITY_MISMATCH,
    REATTACH_ENDED,
    REATTACH_UNREACHABLE,
    STOP_CONFIRMED,
    STOP_UNKNOWN,
    STOP_REFUSED_READ_ONLY,
    STOP_REFUSED_REBOOTED,
    STOP_FAILED,
    CONTROLLER_CLAIMED,
    CONTROLLER_RELEASED,
    CONTROLLER_REFUSED_BUSY,
}

data class ContinuityBannerNotice(
    val kind: ContinuityNoticeKind,
    val hostLabel: String,
    val taskLabel: String,
)

data class TerminalContinuityUiState(
    val sessionsById: Map<String, SessionContinuityMeta> = emptyMap(),
    val survivingRecords: List<PersistedContinuityRecord> = emptyList(),
    val probesByProfile: Map<String, TmuxProbeReport> = emptyMap(),
    val pendingLaunch: PendingLaunchChoice? = null,
    val pendingFallback: PendingTemporaryFallback? = null,
    val busyRecordIds: Set<String> = emptySet(),
    val notice: ContinuityBannerNotice? = null,
    val storageUnavailable: Boolean = false,
)

interface TerminalContinuityActions {
    val continuityComposeState: State<TerminalContinuityUiState>
    fun requestLaunchChoice(profile: SshProfile, taskLabel: String = "")
    fun cancelLaunchChoice()
    fun launchWithLifetime(profile: SshProfile, mode: ProcessLifetimeMode, taskLabel: String? = null): String?
    fun confirmTemporaryFallback(sessionId: String)
    fun cancelTemporaryFallback(sessionId: String)
    fun probeProfileContinuity(profile: SshProfile)
    fun reattachSurvivingSession(
        profile: SshProfile,
        persistedSessionId: String,
        onOpened: ((String) -> Unit)? = null,
    )
    fun reattachSurvivingForProfile(profile: SshProfile)
    fun dismissSurvivingRecord(persistedSessionId: String)
    fun detachPersistentSession(sessionId: String, removeCard: Boolean = false)
    fun endRemoteSession(sessionId: String, removeCard: Boolean = false)
    fun releaseController(sessionId: String)
    fun claimController(sessionId: String, profile: SshProfile?)
    fun dismissContinuityNotice()
    fun sendVtKey(sessionId: String, key: VtKey, modifiers: VtModifiers = VtModifiers.NONE): Boolean
    fun sendModifiedChar(sessionId: String, codePoint: Int, modifiers: VtModifiers): Boolean
}

/**
 * Bridges active SSH connections, [TerminalWorkspaceManager], [TmuxContinuityManager], and
 * [VersionedContinuityStore] for persistent (`tmux`) and temporary PTY terminal sessions
 * (FR-011, FR-012, FR-014, FR-015, FR-045..FR-047, SEC-004, SEC-005, SEC-007, SEC-008, SEC-020).
 */
class AndroidTerminalController(
    private val context: Context,
    private val connectionProvider: (String) -> SshConnection?,
    private val isLocked: () -> Boolean,
    private val onStateChanged: (TerminalWorkspaceState) -> Unit,
    private val onClipboardEmpty: () -> Unit = {},
    initialLayout: SessionLayout = SessionLayout.GROUPED_PANEL,
    private val onContinuityStateChanged: (TerminalContinuityUiState) -> Unit = {},
) : TerminalContinuityActions {

    private val manager = TerminalWorkspaceManager()
    private val tmuxManager = TmuxContinuityManager()
    private val continuityStorage = KeystoreContinuityStorage(context)
    private val continuityStore = VersionedContinuityStore(continuityStorage)
    private val continuityCoordinator = SessionContinuityCoordinator()
    private val localControllerId: String = runCatching {
        continuityStorage.loadOrCreateControllerId()
    }.getOrElse { "ctrl-${UUID.randomUUID()}" }

    private val channels = ConcurrentHashMap<String, TerminalChannel>()
    private val writerExecutors = ConcurrentHashMap<String, ExecutorService>()
    private val readerThreads = ConcurrentHashMap<String, Thread>()
    private val openThreads = ConcurrentHashMap<String, Thread>()
    private val profileCounters = ConcurrentHashMap<String, AtomicInteger>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val destroyed = AtomicBoolean(false)

    private val continuityLock = Any()
    private val sessionMeta = LinkedHashMap<String, SessionContinuityMeta>()
    private val persistedRecords = LinkedHashMap<String, PersistedContinuityRecord>()
    private val probesByProfile = HashMap<String, TmuxProbeReport>()
    private var pendingLaunch: PendingLaunchChoice? = null
    private var pendingFallback: PendingTemporaryFallback? = null
    private val busyRecordIds = HashSet<String>()
    private var activeNotice: ContinuityBannerNotice? = null
    private var continuityStorageUnavailable = false

    private val _continuityComposeState = mutableStateOf(TerminalContinuityUiState())
    override val continuityComposeState: State<TerminalContinuityUiState>
        get() = _continuityComposeState

    private val throttleLock = Any()
    private var lastEmitMs = 0L
    private var outputEmitScheduled = false

    @Volatile
    private var latestState: TerminalWorkspaceState = manager.setLayout(initialLayout)

    @Volatile
    private var latestContinuityState: TerminalContinuityUiState = TerminalContinuityUiState()

    val state: TerminalWorkspaceState
        get() = latestState

    val continuityState: TerminalContinuityUiState
        get() = latestContinuityState

    init {
        latestActiveRef = WeakReference(this)
        val initialContinuity = synchronized(continuityLock) {
            when (continuityCoordinator.restoreAfterProcessDeath(continuityStore)) {
                is ContinuityRestoreResult.Restored -> {
                    val loaded = continuityStore.load()
                    if (loaded is com.mythen.core.continuity.ContinuityStoreResult.Ok) {
                        loaded.catalog.records.forEach { rec ->
                            persistedRecords[rec.identity.sessionId] = rec
                        }
                    }
                    continuityStorageUnavailable = false
                }
                is ContinuityRestoreResult.Unavailable -> {
                    continuityStorageUnavailable = true
                }
            }
            buildContinuityStateLocked()
        }
        latestContinuityState = initialContinuity
        _continuityComposeState.value = initialContinuity
    }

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
        requestedMode: ProcessLifetimeMode? = null,
        confirmTemporary: Boolean = false,
    ): String? {
        if (destroyed.get() || isLocked()) return null

        val resolvedTaskLabel = if (taskLabel.isNullOrBlank()) {
            val n = profileCounters.computeIfAbsent(profile.id) { AtomicInteger(0) }.incrementAndGet()
            "Terminal #$n"
        } else {
            taskLabel.trim().take(64)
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

        synchronized(continuityLock) {
            sessionMeta[sessionId] = SessionContinuityMeta(
                sessionId = sessionId,
                profileId = profile.id,
                lifetimeMode = requestedMode ?: ProcessLifetimeMode.TEMPORARY,
                controllerRole = ControllerRole.WRITER,
            )
        }
        val openingState = manager.openSession(
            identity = identity,
            initialSize = TerminalSize(cols, rows),
        )
        emitImmediate(openingState)
        emitContinuityImmediate()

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

                if (requestedMode == ProcessLifetimeMode.TEMPORARY) {
                    attachTemporaryPty(sessionId, connection, cols, rows)
                    return@Thread
                }

                val probe = tmuxManager.probeHost(connection)
                synchronized(continuityLock) {
                    probesByProfile[profile.id] = probe
                }
                emitContinuityImmediate()

                if (destroyed.get() || isLocked() || !isSessionOpening(sessionId)) {
                    failOrDisconnectIfOpening(sessionId, problem = null)
                    return@Thread
                }

                val decision = tmuxManager.decideLaunchLifetime(probe, requestedMode)
                val hostFingerprint = profile.pin?.fingerprint
                val verifiedBootId = probe.bootId
                if (decision.effectiveMode == ProcessLifetimeMode.PERSISTENT &&
                    verifiedBootId != null &&
                    hostFingerprint != null
                ) {
                    val tmuxName = buildTmuxSessionName(sessionId)
                    when (val created = tmuxManager.createSession(connection, tmuxName, verifiedBootId)) {
                        is TmuxCreateResult.Created -> {
                            attachPersistentTmuxPty(
                                sessionId = sessionId,
                                profile = profile,
                                hostFingerprint = hostFingerprint,
                                taskLabel = resolvedTaskLabel,
                                connection = connection,
                                binding = created.binding,
                                cols = cols,
                                rows = rows,
                                role = ControllerRole.WRITER,
                                hadUncertainDelivery = false,
                            )
                        }
                        is TmuxCreateResult.UnknownCreate,
                        is TmuxCreateResult.Failed,
                        -> {
                            failOrDisconnectIfOpening(sessionId, problem = SshProblem.SHELL_DENIED)
                        }
                    }
                    return@Thread
                }

                // FR-046: When tmux persistence is unavailable, never auto-install or silently pretend
                // persistence. Require explicit confirmation before opening a temporary shell.
                if (confirmTemporary) {
                    attachTemporaryPty(sessionId, connection, cols, rows)
                } else {
                    synchronized(continuityLock) {
                        pendingFallback = PendingTemporaryFallback(
                            sessionId = sessionId,
                            profile = profile,
                            taskLabel = resolvedTaskLabel,
                            cols = cols,
                            rows = rows,
                            reason = decision.reason,
                            tmuxAvailable = probe.tmuxAvailable,
                        )
                    }
                    emitContinuityImmediate()
                }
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

    override fun requestLaunchChoice(profile: SshProfile, taskLabel: String) {
        if (destroyed.get() || isLocked()) return
        val cachedProbe = synchronized(continuityLock) {
            val cached = probesByProfile[profile.id]
            pendingLaunch = PendingLaunchChoice(
                profile = profile,
                probe = cached,
                probing = true,
                taskLabel = taskLabel,
            )
            cached
        }
        emitContinuityImmediate()
        Thread({
            val conn = connectionProvider(profile.id)
            val freshProbe = if (conn != null && conn.active && !isLocked()) {
                tmuxManager.probeHost(conn)
            } else {
                cachedProbe ?: TmuxProbeReport(
                    tmuxAvailable = false,
                    tmuxVersion = null,
                    bootId = null,
                    persistentSupported = false,
                    fallbackReason = "unreachable",
                )
            }
            synchronized(continuityLock) {
                probesByProfile[profile.id] = freshProbe
                val current = pendingLaunch
                if (current != null && current.profile.id == profile.id) {
                    pendingLaunch = current.copy(probe = freshProbe, probing = false)
                }
            }
            emitContinuityImmediate()
        }, "mythen-tmux-probe-${profile.id.take(8)}").apply { isDaemon = true }.start()
    }

    override fun cancelLaunchChoice() {
        synchronized(continuityLock) {
            pendingLaunch = null
        }
        emitContinuityImmediate()
    }

    override fun launchWithLifetime(
        profile: SshProfile,
        mode: ProcessLifetimeMode,
        taskLabel: String?,
    ): String? {
        if (destroyed.get() || isLocked()) return null
        val chosenLabel = synchronized(continuityLock) {
            val fallbackLabel = pendingLaunch?.taskLabel?.takeIf { it.isNotBlank() }
            pendingLaunch = null
            taskLabel?.takeIf { it.isNotBlank() } ?: fallbackLabel
        }
        emitContinuityImmediate()
        return openTerminalForProfile(
            profile = profile,
            taskLabel = chosenLabel,
            requestedMode = mode,
            confirmTemporary = mode == ProcessLifetimeMode.TEMPORARY,
        )
    }

    override fun confirmTemporaryFallback(sessionId: String) {
        if (destroyed.get() || isLocked()) return
        val fallback = synchronized(continuityLock) {
            val current = pendingFallback ?: return
            if (current.sessionId != sessionId) return
            pendingFallback = null
            sessionMeta[sessionId] = SessionContinuityMeta(
                sessionId = sessionId,
                profileId = current.profile.id,
                lifetimeMode = ProcessLifetimeMode.TEMPORARY,
                controllerRole = ControllerRole.WRITER,
            )
            current
        }
        emitContinuityImmediate()

        val resumeThread = Thread({
            try {
                if (destroyed.get() || isLocked() || !isSessionOpening(sessionId)) {
                    failOrDisconnectIfOpening(sessionId, problem = null)
                    return@Thread
                }
                val connection = connectionProvider(fallback.profile.id)
                if (connection == null || !connection.active) {
                    failOrDisconnectIfOpening(sessionId, problem = SshProblem.UNREACHABLE)
                    return@Thread
                }
                attachTemporaryPty(sessionId, connection, fallback.cols, fallback.rows)
            } finally {
                openThreads.remove(sessionId)
            }
        }, "mythen-term-temp-${sessionId.take(8)}").apply { isDaemon = true }
        openThreads[sessionId] = resumeThread
        resumeThread.start()
    }

    override fun cancelTemporaryFallback(sessionId: String) {
        synchronized(continuityLock) {
            if (pendingFallback?.sessionId == sessionId) {
                pendingFallback = null
            }
            sessionMeta.remove(sessionId)
        }
        releaseSessionResourcesOffMain(sessionId)
        emitImmediate(manager.removeSession(sessionId))
        emitContinuityImmediate()
    }

    override fun probeProfileContinuity(profile: SshProfile) {
        if (destroyed.get() || isLocked()) return
        Thread({
            val conn = connectionProvider(profile.id) ?: return@Thread
            if (!conn.active || isLocked()) return@Thread
            val probe = tmuxManager.probeHost(conn)
            synchronized(continuityLock) {
                probesByProfile[profile.id] = probe
            }
            emitContinuityImmediate()
        }, "mythen-tmux-check-${profile.id.take(8)}").apply { isDaemon = true }.start()
    }

    override fun reattachSurvivingForProfile(profile: SshProfile) {
        val candidateIds = synchronized(continuityLock) {
            survivingUnattachedLocked()
                .filter { it.identity.profileId == profile.id }
                .map { it.identity.sessionId }
        }
        candidateIds.forEach { recordId ->
            reattachSurvivingSession(profile, recordId)
        }
    }

    override fun reattachSurvivingSession(
        profile: SshProfile,
        persistedSessionId: String,
        onOpened: ((String) -> Unit)?,
    ) {
        if (destroyed.get() || isLocked()) return
        val record = synchronized(continuityLock) {
            val found = persistedRecords[persistedSessionId] ?: return
            if (persistedSessionId in busyRecordIds) return
            val alreadyLive = latestState.sessions.any {
                it.identity.sessionId == persistedSessionId &&
                    (it.status == TerminalStatus.ACTIVE || it.status == TerminalStatus.OPENING)
            }
            if (alreadyLive) return
            busyRecordIds.add(persistedSessionId)
            found
        }
        emitContinuityImmediate()

        Thread({
            try {
                if (destroyed.get() || isLocked()) return@Thread
                val savedPin = profile.pin
                if (savedPin == null || savedPin.fingerprint != record.identity.hostFingerprint) {
                    synchronized(continuityLock) {
                        activeNotice = ContinuityBannerNotice(
                            kind = ContinuityNoticeKind.REATTACH_PIN_MISMATCH,
                            hostLabel = record.identity.hostLabel,
                            taskLabel = record.identity.displayLabel,
                        )
                    }
                    return@Thread
                }
                if (profile.id != record.identity.profileId ||
                    profile.target.account != record.identity.account
                ) {
                    synchronized(continuityLock) {
                        activeNotice = ContinuityBannerNotice(
                            kind = ContinuityNoticeKind.REATTACH_IDENTITY_MISMATCH,
                            hostLabel = record.identity.hostLabel,
                            taskLabel = record.identity.displayLabel,
                        )
                    }
                    return@Thread
                }
                val binding = record.tmuxBinding ?: run {
                    removePersistedRecord(persistedSessionId)
                    return@Thread
                }
                val connection = connectionProvider(profile.id)
                if (connection == null || !connection.active) {
                    synchronized(continuityLock) {
                        activeNotice = ContinuityBannerNotice(
                            kind = ContinuityNoticeKind.REATTACH_UNREACHABLE,
                            hostLabel = record.identity.hostLabel,
                            taskLabel = record.identity.displayLabel,
                        )
                    }
                    return@Thread
                }

                when (val verified = tmuxManager.verifyForReattach(connection, binding)) {
                    is TmuxReattachCheck.RebootDetected -> {
                        removePersistedRecord(persistedSessionId)
                        synchronized(continuityLock) {
                            activeNotice = ContinuityBannerNotice(
                                kind = ContinuityNoticeKind.REATTACH_REBOOTED,
                                hostLabel = record.identity.hostLabel,
                                taskLabel = record.identity.displayLabel,
                            )
                        }
                    }
                    is TmuxReattachCheck.ReusedNameMismatch -> {
                        removePersistedRecord(persistedSessionId)
                        synchronized(continuityLock) {
                            activeNotice = ContinuityBannerNotice(
                                kind = ContinuityNoticeKind.REATTACH_IDENTITY_MISMATCH,
                                hostLabel = record.identity.hostLabel,
                                taskLabel = record.identity.displayLabel,
                            )
                        }
                    }
                    TmuxReattachCheck.SessionEnded -> {
                        removePersistedRecord(persistedSessionId)
                        synchronized(continuityLock) {
                            activeNotice = ContinuityBannerNotice(
                                kind = ContinuityNoticeKind.REATTACH_ENDED,
                                hostLabel = record.identity.hostLabel,
                                taskLabel = record.identity.displayLabel,
                            )
                        }
                    }
                    is TmuxReattachCheck.Unreachable -> {
                        synchronized(continuityLock) {
                            activeNotice = ContinuityBannerNotice(
                                kind = ContinuityNoticeKind.REATTACH_UNREACHABLE,
                                hostLabel = record.identity.hostLabel,
                                taskLabel = record.identity.displayLabel,
                            )
                        }
                    }
                    is TmuxReattachCheck.Verified -> {
                        if (destroyed.get() || isLocked()) return@Thread
                        // FR-014: If another controller is attached or controllerId differs, open strictly read-only.
                        val role = if (verified.attachedClients == 0 &&
                            record.identity.controllerId == localControllerId
                        ) {
                            ControllerRole.WRITER
                        } else {
                            ControllerRole.READ_ONLY
                        }
                        val hadUncertain = record.uncertainAttemptIds.isNotEmpty()
                        val identity = TerminalSessionIdentity(
                            sessionId = persistedSessionId,
                            profileId = profile.id,
                            hostLabel = profile.label,
                            destination = "${profile.target.account}@${profile.target.normalizedHost}:${profile.target.port}",
                            account = profile.target.account,
                            taskLabel = record.identity.displayLabel,
                            remoteId = binding.sessionName,
                        )
                        synchronized(continuityLock) {
                            sessionMeta[persistedSessionId] = SessionContinuityMeta(
                                sessionId = persistedSessionId,
                                profileId = profile.id,
                                lifetimeMode = ProcessLifetimeMode.PERSISTENT,
                                controllerRole = role,
                                tmuxSessionName = binding.sessionName,
                                tmuxBinding = binding,
                                hadUncertainDelivery = hadUncertain,
                            )
                        }
                        emitImmediate(manager.openSession(identity, TerminalSize(DEFAULT_COLS, DEFAULT_ROWS)))
                        if (onOpened != null) {
                            mainHandler.post {
                                if (!destroyed.get()) onOpened(persistedSessionId)
                            }
                        }
                        attachPersistentTmuxPty(
                            sessionId = persistedSessionId,
                            profile = profile,
                            hostFingerprint = savedPin.fingerprint,
                            taskLabel = record.identity.displayLabel,
                            connection = connection,
                            binding = binding,
                            cols = DEFAULT_COLS,
                            rows = DEFAULT_ROWS,
                            role = role,
                            hadUncertainDelivery = hadUncertain,
                        )
                        synchronized(continuityLock) {
                            if (role == ControllerRole.READ_ONLY) {
                                activeNotice = ContinuityBannerNotice(
                                    kind = ContinuityNoticeKind.REATTACHED_READ_ONLY,
                                    hostLabel = profile.label,
                                    taskLabel = record.identity.displayLabel,
                                )
                            } else if (hadUncertain) {
                                activeNotice = ContinuityBannerNotice(
                                    kind = ContinuityNoticeKind.REATTACHED_UNCERTAIN_NOT_REPLAYED,
                                    hostLabel = profile.label,
                                    taskLabel = record.identity.displayLabel,
                                )
                            }
                        }
                    }
                }
            } finally {
                synchronized(continuityLock) {
                    busyRecordIds.remove(persistedSessionId)
                }
                emitContinuityImmediate()
            }
        }, "mythen-tmux-reattach-${persistedSessionId.take(8)}").apply { isDaemon = true }.start()
    }

    override fun dismissSurvivingRecord(persistedSessionId: String) {
        if (destroyed.get() || isLocked()) return
        removePersistedRecord(persistedSessionId)
        emitContinuityImmediate()
    }

    override fun detachPersistentSession(sessionId: String, removeCard: Boolean) {
        if (destroyed.get()) return
        val meta = synchronized(continuityLock) { sessionMeta[sessionId] }
        val snapshot = manager.disconnectSession(sessionId, ended = false)
        emitImmediate(snapshot)
        if (removeCard) {
            synchronized(continuityLock) {
                if (meta?.lifetimeMode != ProcessLifetimeMode.PERSISTENT) {
                    sessionMeta.remove(sessionId)
                }
            }
            emitImmediate(manager.removeSession(sessionId))
        }
        emitContinuityImmediate()
        runCleanupOffMain {
            if (meta?.lifetimeMode == ProcessLifetimeMode.PERSISTENT && meta.tmuxSessionName != null) {
                val conn = connectionProvider(meta.profileId)
                tmuxManager.disconnectSession(conn, meta.tmuxSessionName)
            }
            releaseSessionResources(sessionId)
        }
    }

    override fun endRemoteSession(sessionId: String, removeCard: Boolean) {
        if (destroyed.get() || isLocked()) return
        val sessionSnap = manager.snapshot().sessions.firstOrNull { it.identity.sessionId == sessionId }
            ?: return
        val meta = synchronized(continuityLock) { sessionMeta[sessionId] }
        if (meta == null || meta.lifetimeMode != ProcessLifetimeMode.PERSISTENT || meta.tmuxBinding == null) {
            disconnectSession(sessionId, ended = true)
            if (removeCard) {
                removeSession(sessionId)
            }
            return
        }
        if (meta.controllerRole != ControllerRole.WRITER) {
            synchronized(continuityLock) {
                activeNotice = ContinuityBannerNotice(
                    kind = ContinuityNoticeKind.STOP_REFUSED_READ_ONLY,
                    hostLabel = sessionSnap.identity.hostLabel,
                    taskLabel = sessionSnap.identity.taskLabel,
                )
            }
            emitContinuityImmediate()
            return
        }
        synchronized(continuityLock) {
            busyRecordIds.add(sessionId)
        }
        emitContinuityImmediate()

        Thread({
            try {
                val connection = connectionProvider(meta.profileId)
                if (connection == null || !connection.active) {
                    // FR-047: Dropped transport before kill confirmation means UNKNOWN_STOP, never fake ended.
                    releaseSessionResources(sessionId)
                    emitImmediate(manager.disconnectSession(sessionId, ended = false))
                    synchronized(continuityLock) {
                        activeNotice = ContinuityBannerNotice(
                            kind = ContinuityNoticeKind.STOP_UNKNOWN,
                            hostLabel = sessionSnap.identity.hostLabel,
                            taskLabel = sessionSnap.identity.taskLabel,
                        )
                    }
                    return@Thread
                }
                when (tmuxManager.endSession(connection, meta.tmuxBinding)) {
                    is TmuxEndResult.ConfirmedStopped,
                    TmuxEndResult.AlreadyEnded,
                    -> {
                        removePersistedRecord(sessionId)
                        releaseSessionResources(sessionId)
                        emitImmediate(manager.disconnectSession(sessionId, ended = true))
                        if (removeCard) {
                            synchronized(continuityLock) { sessionMeta.remove(sessionId) }
                            emitImmediate(manager.removeSession(sessionId))
                        }
                        synchronized(continuityLock) {
                            activeNotice = ContinuityBannerNotice(
                                kind = ContinuityNoticeKind.STOP_CONFIRMED,
                                hostLabel = sessionSnap.identity.hostLabel,
                                taskLabel = sessionSnap.identity.taskLabel,
                            )
                        }
                    }
                    is TmuxEndResult.UnknownStop -> {
                        releaseSessionResources(sessionId)
                        emitImmediate(manager.disconnectSession(sessionId, ended = false))
                        synchronized(continuityLock) {
                            activeNotice = ContinuityBannerNotice(
                                kind = ContinuityNoticeKind.STOP_UNKNOWN,
                                hostLabel = sessionSnap.identity.hostLabel,
                                taskLabel = sessionSnap.identity.taskLabel,
                            )
                        }
                    }
                    is TmuxEndResult.RefusedRebooted -> {
                        removePersistedRecord(sessionId)
                        releaseSessionResources(sessionId)
                        emitImmediate(manager.disconnectSession(sessionId, ended = true))
                        synchronized(continuityLock) {
                            activeNotice = ContinuityBannerNotice(
                                kind = ContinuityNoticeKind.STOP_REFUSED_REBOOTED,
                                hostLabel = sessionSnap.identity.hostLabel,
                                taskLabel = sessionSnap.identity.taskLabel,
                            )
                        }
                    }
                    is TmuxEndResult.RefusedMismatch,
                    is TmuxEndResult.Failed,
                    -> {
                        synchronized(continuityLock) {
                            activeNotice = ContinuityBannerNotice(
                                kind = ContinuityNoticeKind.STOP_FAILED,
                                hostLabel = sessionSnap.identity.hostLabel,
                                taskLabel = sessionSnap.identity.taskLabel,
                            )
                        }
                    }
                }
            } finally {
                synchronized(continuityLock) {
                    busyRecordIds.remove(sessionId)
                }
                emitContinuityImmediate()
            }
        }, "mythen-tmux-end-${sessionId.take(8)}").apply { isDaemon = true }.start()
    }

    override fun releaseController(sessionId: String) {
        if (destroyed.get() || isLocked()) return
        val sessionSnap = manager.snapshot().sessions.firstOrNull { it.identity.sessionId == sessionId }
            ?: return
        synchronized(continuityLock) {
            val current = sessionMeta[sessionId] ?: return
            if (current.controllerRole != ControllerRole.WRITER) return
            sessionMeta[sessionId] = current.copy(controllerRole = ControllerRole.RELINQUISHED)
            activeNotice = ContinuityBannerNotice(
                kind = ContinuityNoticeKind.CONTROLLER_RELEASED,
                hostLabel = sessionSnap.identity.hostLabel,
                taskLabel = sessionSnap.identity.taskLabel,
            )
        }
        emitContinuityImmediate()
    }

    override fun claimController(sessionId: String, profile: SshProfile?) {
        if (destroyed.get() || isLocked()) return
        val sessionSnap = manager.snapshot().sessions.firstOrNull { it.identity.sessionId == sessionId }
            ?: return
        if (sessionSnap.queuedInputBytes > 0 || sessionSnap.pendingAlertId != null) {
            synchronized(continuityLock) {
                activeNotice = ContinuityBannerNotice(
                    kind = ContinuityNoticeKind.CONTROLLER_REFUSED_BUSY,
                    hostLabel = sessionSnap.identity.hostLabel,
                    taskLabel = sessionSnap.identity.taskLabel,
                )
            }
            emitContinuityImmediate()
            return
        }
        val meta = synchronized(continuityLock) { sessionMeta[sessionId] } ?: return
        val binding = meta.tmuxBinding ?: return
        Thread({
            val conn = connectionProvider(meta.profileId)
            if (conn == null || !conn.active || isLocked()) return@Thread
            val check = tmuxManager.verifyForReattach(conn, binding)
            if (check is TmuxReattachCheck.Verified && check.attachedClients <= 1) {
                synchronized(continuityLock) {
                    val latestMeta = sessionMeta[sessionId] ?: return@synchronized
                    sessionMeta[sessionId] = latestMeta.copy(controllerRole = ControllerRole.WRITER)
                    persistedRecords[sessionId]?.let { rec ->
                        persistedRecords[sessionId] = rec.copy(
                            identity = rec.identity.copy(
                                controllerId = localControllerId,
                                controllerEpoch = rec.identity.controllerEpoch + 1,
                            ),
                        )
                        savePersistedRecordsLocked()
                    }
                    activeNotice = ContinuityBannerNotice(
                        kind = ContinuityNoticeKind.CONTROLLER_CLAIMED,
                        hostLabel = sessionSnap.identity.hostLabel,
                        taskLabel = sessionSnap.identity.taskLabel,
                    )
                }
                if (profile != null && sessionSnap.status == TerminalStatus.ACTIVE) {
                    // Re-open PTY without `-r` so the server-side tmux client also gains write permission.
                    detachPersistentSession(sessionId, removeCard = false)
                    reattachSurvivingSession(profile, sessionId)
                }
            } else {
                synchronized(continuityLock) {
                    activeNotice = ContinuityBannerNotice(
                        kind = ContinuityNoticeKind.CONTROLLER_REFUSED_BUSY,
                        hostLabel = sessionSnap.identity.hostLabel,
                        taskLabel = sessionSnap.identity.taskLabel,
                    )
                }
            }
            emitContinuityImmediate()
        }, "mythen-tmux-claim-${sessionId.take(8)}").apply { isDaemon = true }.start()
    }

    override fun dismissContinuityNotice() {
        synchronized(continuityLock) {
            activeNotice = null
        }
        emitContinuityImmediate()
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
        if (destroyed.get() || isLocked() || !isSessionWritable(sessionId)) return false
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
        if (destroyed.get() || isLocked() || !isSessionWritable(sessionId)) return false
        val result = manager.sendSpecialKey(sessionId, key)
        if (result !is SendResult.Accepted) {
            emitImmediate(manager.snapshot())
            return false
        }
        emitImmediate(manager.snapshot())
        enqueueWrite(sessionId, result.bytes)
        return true
    }

    override fun sendVtKey(sessionId: String, key: VtKey, modifiers: VtModifiers): Boolean {
        if (destroyed.get() || isLocked() || !isSessionWritable(sessionId)) return false
        val result = manager.sendVtKey(sessionId, key, modifiers)
        if (result !is SendResult.Accepted) {
            emitImmediate(manager.snapshot())
            return false
        }
        emitImmediate(manager.snapshot())
        enqueueWrite(sessionId, result.bytes)
        return true
    }

    override fun sendModifiedChar(sessionId: String, codePoint: Int, modifiers: VtModifiers): Boolean {
        if (destroyed.get() || isLocked() || !isSessionWritable(sessionId)) return false
        val result = manager.sendModifiedChar(sessionId, codePoint, modifiers)
        if (result !is SendResult.Accepted) {
            emitImmediate(manager.snapshot())
            return false
        }
        emitImmediate(manager.snapshot())
        enqueueWrite(sessionId, result.bytes)
        return true
    }

    fun sendCtrlChar(sessionId: String, ch: Char): Boolean {
        if (destroyed.get() || isLocked() || !isSessionWritable(sessionId)) return false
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
        if (destroyed.get() || isLocked() || !isSessionWritable(sessionId)) return
        val text = readClipboardPlainText()
        if (text.isNullOrEmpty()) {
            onClipboardEmpty()
            return
        }
        emitImmediate(manager.requestPastePreview(sessionId, text))
    }

    fun requestPastePreview(sessionId: String, text: String) {
        if (destroyed.get() || isLocked() || !isSessionWritable(sessionId)) return
        emitImmediate(manager.requestPastePreview(sessionId, text))
    }

    fun confirmPaste(callerSessionId: String): Boolean {
        if (destroyed.get() || isLocked() || !isSessionWritable(callerSessionId)) return false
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
        if (isLocked() || !isSessionWritable(sessionId)) return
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
        if (!isSessionWritable(sessionId)) return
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

    /**
     * Detaches the phone view from [sessionId] (FR-047). For persistent tmux sessions this sends
     * `tmux detach-client` and zero termination signals, keeping the remote process running and its
     * persisted locator available for reattachment.
     */
    fun disconnectSession(sessionId: String, ended: Boolean = false) {
        if (destroyed.get()) return
        val meta = synchronized(continuityLock) { sessionMeta[sessionId] }
        val snapshot = manager.disconnectSession(sessionId, ended = ended)
        emitImmediate(snapshot)
        emitContinuityImmediate()
        runCleanupOffMain {
            if (!ended &&
                meta?.lifetimeMode == ProcessLifetimeMode.PERSISTENT &&
                meta.tmuxSessionName != null
            ) {
                val conn = connectionProvider(meta.profileId)
                tmuxManager.disconnectSession(conn, meta.tmuxSessionName)
            }
            releaseSessionResources(sessionId)
        }
    }

    fun onProfileDisconnected(profileId: String) {
        if (destroyed.get()) return
        val affectedIds = manager.markProfileDisconnected(profileId)
        synchronized(continuityLock) {
            if (pendingLaunch?.profile?.id == profileId) {
                pendingLaunch = null
            }
            if (pendingFallback?.profile?.id == profileId) {
                pendingFallback = null
            }
        }
        emitImmediate(manager.snapshot())
        emitContinuityImmediate()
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
        synchronized(continuityLock) {
            val meta = sessionMeta[sessionId]
            if (meta?.lifetimeMode != ProcessLifetimeMode.PERSISTENT) {
                sessionMeta.remove(sessionId)
            }
            if (pendingFallback?.sessionId == sessionId) {
                pendingFallback = null
            }
        }
        releaseSessionResourcesOffMain(sessionId)
        emitImmediate(manager.removeSession(sessionId))
        emitContinuityImmediate()
    }

    fun closeAll() {
        if (!destroyed.compareAndSet(false, true)) return
        if (latestActiveRef?.get() === this) {
            latestActiveRef = null
        }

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
                runCatching { thread.interrupt() }
            }
            writersToStop.forEach { writer ->
                runCatching { writer.shutdownNow() }
            }
            channelsToClose.forEach { channel ->
                closeQuietly(channel)
            }
        }
    }

    private fun attachTemporaryPty(
        sessionId: String,
        connection: SshConnection,
        cols: Int,
        rows: Int,
    ) {
        val channel = openPtyOrFail(sessionId, connection, cols, rows) ?: return
        synchronized(continuityLock) {
            val current = sessionMeta[sessionId]
            sessionMeta[sessionId] = SessionContinuityMeta(
                sessionId = sessionId,
                profileId = current?.profileId.orEmpty(),
                lifetimeMode = ProcessLifetimeMode.TEMPORARY,
                controllerRole = ControllerRole.WRITER,
            )
        }
        activatePtyChannel(sessionId, channel, attachBootstrap = null)
        emitContinuityImmediate()
    }

    private fun attachPersistentTmuxPty(
        sessionId: String,
        profile: SshProfile,
        hostFingerprint: String,
        taskLabel: String,
        connection: SshConnection,
        binding: TmuxAttachmentBinding,
        cols: Int,
        rows: Int,
        role: ControllerRole,
        hadUncertainDelivery: Boolean,
    ) {
        val channel = openPtyOrFail(sessionId, connection, cols, rows) ?: return
        val attachCmd = if (role == ControllerRole.WRITER) {
            "exec ${tmuxManager.buildAttachCommand(binding.sessionName)}\r"
        } else {
            val quoted = tmuxManager.shellQuote("=${binding.sessionName}")
            "exec tmux attach-session -r -t $quoted\r"
        }

        val now = System.currentTimeMillis()
        val continuityIdentity = ContinuitySessionIdentity(
            sessionId = sessionId,
            profileId = profile.id,
            hostLabel = profile.label,
            hostFingerprint = hostFingerprint,
            account = profile.target.account,
            workspace = "~",
            principal = "${profile.target.account}@${profile.target.normalizedHost}",
            remoteInstanceId = "${binding.tmuxSessionId}:${binding.sessionCreated}",
            hostBootId = binding.bootId,
            controllerId = localControllerId,
            kind = SessionKind.TERMINAL,
            displayLabel = taskLabel,
            supportsControllerTransfer = true,
        )
        synchronized(continuityLock) {
            sessionMeta[sessionId] = SessionContinuityMeta(
                sessionId = sessionId,
                profileId = profile.id,
                lifetimeMode = ProcessLifetimeMode.PERSISTENT,
                controllerRole = role,
                tmuxSessionName = binding.sessionName,
                tmuxBinding = binding,
                hadUncertainDelivery = hadUncertainDelivery,
            )
            if (continuityCoordinator.snapshot(sessionId) == null) {
                runCatching {
                    continuityCoordinator.registerSession(
                        identity = continuityIdentity,
                        lifetimeMode = ProcessLifetimeMode.PERSISTENT,
                        tmuxBinding = binding,
                    )
                }
            }
            val existingUncertain = persistedRecords[sessionId]?.uncertainAttemptIds.orEmpty()
            persistedRecords[sessionId] = PersistedContinuityRecord(
                identity = continuityIdentity,
                lifetimeMode = ProcessLifetimeMode.PERSISTENT,
                lastObservedAtMs = now,
                tmuxBinding = binding,
                uncertainAttemptIds = existingUncertain,
            )
            savePersistedRecordsLocked()
        }
        activatePtyChannel(sessionId, channel, attachBootstrap = attachCmd.toByteArray(Charsets.UTF_8))
        emitContinuityImmediate()
    }

    private fun openPtyOrFail(
        sessionId: String,
        connection: SshConnection,
        cols: Int,
        rows: Int,
    ): TerminalChannel? {
        return try {
            connection.openTerminal(cols, rows)
        } catch (failure: SshFailure) {
            val problem = when (failure.reason) {
                SshProblem.SHELL_DENIED -> SshProblem.SHELL_DENIED
                SshProblem.UNSUPPORTED -> SshProblem.UNSUPPORTED
                else -> SshProblem.UNREACHABLE
            }
            failOrDisconnectIfOpening(sessionId, problem = problem)
            null
        } catch (_: Exception) {
            val problem = if (connection.active) SshProblem.SHELL_DENIED else SshProblem.UNREACHABLE
            failOrDisconnectIfOpening(sessionId, problem = problem)
            null
        }
    }

    private fun activatePtyChannel(
        sessionId: String,
        channel: TerminalChannel,
        attachBootstrap: ByteArray?,
    ) {
        if (destroyed.get() || isLocked() || !isSessionOpening(sessionId)) {
            closeQuietly(channel)
            failOrDisconnectIfOpening(sessionId, problem = null)
            return
        }
        if (attachBootstrap != null) {
            try {
                channel.write(attachBootstrap)
            } catch (_: Exception) {
                closeQuietly(channel)
                failOrDisconnectIfOpening(sessionId, problem = SshProblem.UNREACHABLE)
                return
            }
        }
        val writer = createWriterExecutor(sessionId)
        channels[sessionId] = channel
        writerExecutors[sessionId] = writer

        if (destroyed.get() || isLocked() || !isSessionOpening(sessionId)) {
            releaseSessionResources(sessionId)
            failOrDisconnectIfOpening(sessionId, problem = null)
            return
        }

        val activeSnapshot = manager.markActive(sessionId)
        emitImmediate(activeSnapshot)
        startReaderThread(sessionId, channel)
    }

    private fun isSessionWritable(sessionId: String): Boolean {
        return synchronized(continuityLock) {
            val meta = sessionMeta[sessionId] ?: return@synchronized true
            meta.controllerRole == ControllerRole.WRITER
        }
    }

    private fun removePersistedRecord(sessionId: String) {
        synchronized(continuityLock) {
            if (persistedRecords.remove(sessionId) != null) {
                savePersistedRecordsLocked()
            }
        }
    }

    private fun savePersistedRecordsLocked() {
        val catalog = runCatching {
            PersistedContinuityCatalog(records = persistedRecords.values.toList())
        }.getOrNull() ?: return
        if (!continuityStore.save(catalog)) {
            continuityStorageUnavailable = true
        }
    }

    private fun survivingUnattachedLocked(): List<PersistedContinuityRecord> {
        val liveIds = latestState.sessions
            .filter { it.status == TerminalStatus.ACTIVE || it.status == TerminalStatus.OPENING }
            .map { it.identity.sessionId }
            .toSet()
        return persistedRecords.values.filter { it.identity.sessionId !in liveIds }
    }

    private fun buildContinuityStateLocked(): TerminalContinuityUiState {
        return TerminalContinuityUiState(
            sessionsById = sessionMeta.toMap(),
            survivingRecords = survivingUnattachedLocked(),
            probesByProfile = probesByProfile.toMap(),
            pendingLaunch = pendingLaunch,
            pendingFallback = pendingFallback,
            busyRecordIds = busyRecordIds.toSet(),
            notice = activeNotice,
            storageUnavailable = continuityStorageUnavailable,
        )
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
                    // FR-015: Record uncertain dispatch without replaying bytes on reconnect.
                    recordUncertainWriteOnDrop(sessionId)
                    manager.markBytesFlushed(sessionId, bytes.size)
                    handleChannelDropped(sessionId, channel)
                }
            }
        } catch (_: RejectedExecutionException) {
            manager.markBytesFlushed(sessionId, bytes.size)
            handleChannelDropped(sessionId, channel)
        }
    }

    private fun recordUncertainWriteOnDrop(sessionId: String) {
        synchronized(continuityLock) {
            val current = persistedRecords[sessionId] ?: return@synchronized
            val attemptTag = "uncertain-${System.currentTimeMillis()}"
            val updatedIds = (current.uncertainAttemptIds + attemptTag).takeLast(16)
            persistedRecords[sessionId] = current.copy(uncertainAttemptIds = updatedIds)
            sessionMeta[sessionId]?.let { meta ->
                sessionMeta[sessionId] = meta.copy(hadUncertainDelivery = true)
            }
            savePersistedRecordsLocked()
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
            emitContinuityImmediate()
        } else if (removed) {
            emitImmediate(manager.snapshot())
            emitContinuityImmediate()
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
        emitContinuityImmediate()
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
            runCatching { writer.shutdownNow() }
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

    private fun emitContinuityImmediate() {
        if (destroyed.get()) return
        val built = synchronized(continuityLock) {
            buildContinuityStateLocked().also { latestContinuityState = it }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            _continuityComposeState.value = built
            onContinuityStateChanged(built)
        } else {
            mainHandler.post {
                if (!destroyed.get()) {
                    val latest = latestContinuityState
                    _continuityComposeState.value = latest
                    onContinuityStateChanged(latest)
                }
            }
        }
    }

    private fun buildTmuxSessionName(sessionId: String): String {
        val clean = sessionId.filter { it.isLetterOrDigit() }.take(16).ifEmpty { "term" }
        return "mythen_$clean"
    }

    private fun runCleanupOffMain(task: () -> Unit) {
        Thread(task, "mythen-term-cleanup").apply { isDaemon = true }.start()
    }

    private fun closeQuietly(channel: TerminalChannel) {
        runCatching { channel.close() }
    }

    private fun monotonicMs(): Long = System.nanoTime() / 1_000_000L

    companion object {
        private const val DEFAULT_COLS = 80
        private const val DEFAULT_ROWS = 24
        private const val READ_BUFFER_BYTES = 4096
        private const val UTF8_SCRATCH_MARGIN = 16
        private const val OUTPUT_EMIT_INTERVAL_MS = 45L

        @Volatile
        private var latestActiveRef: WeakReference<AndroidTerminalController>? = null

        internal fun currentActions(): TerminalContinuityActions? =
            latestActiveRef?.get()?.takeIf { !it.destroyed.get() }
    }
}
