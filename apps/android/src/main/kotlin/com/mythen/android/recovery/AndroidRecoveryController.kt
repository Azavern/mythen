package com.mythen.android.recovery

import android.content.ContentResolver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.mythen.core.recovery.ArchiveError
import com.mythen.core.recovery.ArchiveExportResult
import com.mythen.core.recovery.BackupCategory
import com.mythen.core.recovery.BackupDeviceStore
import com.mythen.core.recovery.BackupExportInput
import com.mythen.core.recovery.BackupManifest
import com.mythen.core.recovery.CleanupCommitResult
import com.mythen.core.recovery.CleanupCommitStatus
import com.mythen.core.recovery.CleanupDeleteExecutor
import com.mythen.core.recovery.CleanupPreviewToken
import com.mythen.core.recovery.CleanupScope
import com.mythen.core.recovery.DeletionOutcome
import com.mythen.core.recovery.ExportChatCandidate
import com.mythen.core.recovery.MythenArchiveCodec
import com.mythen.core.recovery.PersonalRetentionManager
import com.mythen.core.recovery.PortableChatThread
import com.mythen.core.recovery.RestoreCommitResult
import com.mythen.core.recovery.RestoreConflictPolicy
import com.mythen.core.recovery.RestorePreview
import com.mythen.core.recovery.RestorePreviewResult
import com.mythen.core.recovery.RetentionCandidate
import com.mythen.core.recovery.RetentionPolicy
import com.mythen.core.recovery.validateRetentionLimits
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors

sealed class SafReadResult {
    data class Ok(val bytes: ByteArray) : SafReadResult() {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Ok) return false
            return bytes.contentEquals(other.bytes)
        }

        override fun hashCode(): Int = bytes.contentHashCode()
    }

    data object TooLarge : SafReadResult()
    data class Failed(val reasonKey: String) : SafReadResult()
}

data class RecoveryUiState(
    val principal: String = "personal-owner",
    val workspace: String = "personal-workspace",
    val availableStores: List<String> = listOf("device-store"),
    val selectedStoreId: String = "device-store",
    val policy: RetentionPolicy = RetentionPolicy(storeId = "device-store"),
    val ageLimitEnabled: Boolean = false,
    val sizeLimitEnabled: Boolean = false,
    val ageDaysInput: String = "",
    val sizeMbInput: String = "",
    val autoGrantActive: Boolean = false,
    val hostConnected: Boolean = true,
    val multiClientActivityVerified: Boolean = true,
    val candidates: List<RetentionCandidate> = emptyList(),
    val cleanupPreview: CleanupPreviewToken? = null,
    val lastCleanupResult: CleanupCommitResult? = null,
    val retentionErrorKey: String? = null,
    val retentionStatusKey: String? = null,
    // Local chats start unchecked by default (DESIGN.md section 6.5).
    val selectedExportCategories: Set<BackupCategory> = setOf(
        BackupCategory.SETTINGS,
        BackupCategory.SSH_PROFILES,
    ),
    val exportChats: List<ExportChatCandidate> = emptyList(),
    val conflictPolicy: RestoreConflictPolicy = RestoreConflictPolicy.KEEP_EXISTING,
    val currentStore: BackupDeviceStore = BackupDeviceStore(),
    val restorePreview: RestorePreview? = null,
    val restoreRequestedCategories: Set<BackupCategory> = emptySet(),
    val lastExportManifest: BackupManifest? = null,
    val lastRestoreResult: RestoreCommitResult? = null,
    val busy: Boolean = false,
    val backupErrorKey: String? = null,
    val backupStatusKey: String? = null,
    val partialFileMayExist: Boolean = false,
    val lastArchiveError: ArchiveError? = null,
) {
    val activeStoreChatsCount: Int
        get() = currentStore.deviceChats.size

    val activeStoreProfilesCount: Int
        get() = currentStore.sshProfiles.size

    val hasSettingsToExport: Boolean
        get() = currentStore.settings != null
}

/**
 * Android controller bridging [PersonalRetentionManager] and [MythenArchiveCodec] to Compose UI.
 *
 * Security invariants:
 * - Every mutation checks [isLocked] before running.
 * - Uses bounded streaming SAF reads; never stages plaintext exports to disk.
 * - Zeroes passphrase [CharArray] buffers in finally blocks.
 * - Never logs secrets, passphrases, archive contents, or device identifiers.
 * - Invalidates pending automatic cleanup grants after any committed restore.
 */
class AndroidRecoveryController(
    private val isLocked: () -> Boolean,
    private val onStateChanged: (RecoveryUiState) -> Unit,
    private val policyPreferences: android.content.SharedPreferences,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val deleteExecutorProvider: (storeId: String) -> CleanupDeleteExecutor? = { null },
) {
    private val retentionManager = PersonalRetentionManager(clock = clock)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val cryptoExecutor = Executors.newSingleThreadExecutor()
    private val stateLock = Any()

    private val policiesByStore = mutableMapOf<String, RetentionPolicy>()
    @Volatile private var operation = 0L
    @Volatile private var unavailable = false
    private var previewStore: BackupDeviceStore? = null

    // Store numeric limits only. No trust, credentials or automatic cleanup permission survives restart.
    private fun policyKey(id: String) = java.util.UUID.nameUUIDFromBytes(id.toByteArray()).toString()

    private fun loadPolicy(id: String): RetentionPolicy = policiesByStore.getOrPut(id) {
        val key = policyKey(id)
        RetentionPolicy(
            storeId = id,
            maxAgeDays = policyPreferences.getInt("age.$key", 0).takeIf { it > 0 },
            maxTotalBytes = policyPreferences.getLong("bytes.$key", 0).takeIf { it > 0 },
        )
    }

    private fun savePolicy(policy: RetentionPolicy): Boolean {
        val key = policyKey(policy.storeId)
        return policyPreferences.edit().putInt("age.$key", policy.maxAgeDays ?: 0)
            .putLong("bytes.$key", policy.maxTotalBytes ?: 0L).commit()
    }

    fun portableLimits(stores: List<String>): List<RetentionPolicy> = synchronized(stateLock) {
        stores.map { loadPolicy(it).copy(autoCleanupEnabled = false) }
    }

    fun invalidateUnavailableStore() {
        unavailable = true
        clearSensitiveDrafts()
        publishError(ArchiveError.WRITE_FAILED, "device_store_unavailable", partial = false)
    }

    @Volatile
    private var latestState: RecoveryUiState = RecoveryUiState()

    val state: RecoveryUiState
        get() = latestState

    fun configureContext(
        principal: String,
        workspace: String,
        stores: List<String>,
        store: BackupDeviceStore,
        candidates: List<RetentionCandidate> = emptyList(),
        exportChats: List<ExportChatCandidate> = emptyList(),
    ) {
        if (isLocked()) return
        val normalizedStores = stores.filter { it.isNotBlank() }.distinct().ifEmpty { listOf("device-store") }
        val snapshot = synchronized(stateLock) {
            val activeStoreId = if (latestState.selectedStoreId in normalizedStores) {
                latestState.selectedStoreId
            } else {
                normalizedStores.first()
            }
            unavailable = false
            val policy = loadPolicy(activeStoreId)
            val grant = retentionManager.activeAutoGrant(principal, workspace, activeStoreId)
            latestState.copy(
                principal = principal,
                workspace = workspace,
                availableStores = normalizedStores,
                selectedStoreId = activeStoreId,
                policy = policy,
                ageLimitEnabled = policy.maxAgeDays != null,
                sizeLimitEnabled = policy.maxTotalBytes != null,
                ageDaysInput = policy.maxAgeDays?.toString().orEmpty(),
                sizeMbInput = policy.maxTotalBytes?.let { (it / BYTES_PER_MB).toString() }.orEmpty(),
                multiClientActivityVerified = activeStoreId == "device-store",
                autoGrantActive = grant != null && grant.active,
                currentStore = store,
                candidates = candidates,
                exportChats = exportChats,
                cleanupPreview = null,
            )
        }
        publish(snapshot)
    }

    fun selectStore(storeId: String) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            if (storeId !in latestState.availableStores) return
            val policy = loadPolicy(storeId)
            val grant = retentionManager.activeAutoGrant(latestState.principal, latestState.workspace, storeId)
            latestState.copy(
                selectedStoreId = storeId,
                multiClientActivityVerified = storeId == "device-store",
                policy = policy,
                ageLimitEnabled = policy.maxAgeDays != null,
                sizeLimitEnabled = policy.maxTotalBytes != null,
                ageDaysInput = policy.maxAgeDays?.toString().orEmpty(),
                sizeMbInput = policy.maxTotalBytes?.let { (it / BYTES_PER_MB).toString() }.orEmpty(),
                autoGrantActive = grant != null && grant.active,
                cleanupPreview = null,
                retentionErrorKey = null,
                retentionStatusKey = null,
            )
        }
        publish(snapshot)
    }

    fun setHostConnected(connected: Boolean) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            latestState.copy(
                hostConnected = connected,
                cleanupPreview = null,
                retentionStatusKey = if (connected) null else "host_offline_stale",
            )
        }
        publish(snapshot)
    }

    fun updateAgeLimitDraft(enabled: Boolean, daysText: String) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            latestState.copy(
                ageLimitEnabled = enabled,
                ageDaysInput = daysText,
                cleanupPreview = null,
                retentionErrorKey = null,
            )
        }
        publish(snapshot)
    }

    fun updateSizeLimitDraft(enabled: Boolean, mbText: String) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            latestState.copy(
                sizeLimitEnabled = enabled,
                sizeMbInput = mbText,
                cleanupPreview = null,
                retentionErrorKey = null,
            )
        }
        publish(snapshot)
    }

    fun applyRetentionLimits(): Boolean {
        if (isLocked()) return false
        var applied = false
        val snapshot = synchronized(stateLock) {
            val parsedDays = if (latestState.ageLimitEnabled) {
                latestState.ageDaysInput.toIntOrNull()
                    ?: return@synchronized latestState.copy(retentionErrorKey = "invalid_age_limit")
            } else {
                null
            }
            val parsedMb = if (latestState.sizeLimitEnabled) {
                latestState.sizeMbInput.toLongOrNull()
                    ?: return@synchronized latestState.copy(retentionErrorKey = "invalid_size_limit")
            } else {
                null
            }
            val parsedBytes = if (parsedMb != null) {
                if (parsedMb <= 0L || parsedMb > Long.MAX_VALUE / BYTES_PER_MB) {
                    return@synchronized latestState.copy(retentionErrorKey = "invalid_size_limit")
                }
                parsedMb * BYTES_PER_MB
            } else {
                null
            }
            val validationError = validateRetentionLimits(parsedDays, parsedBytes)
            if (validationError != null) {
                return@synchronized latestState.copy(retentionErrorKey = validationError)
            }

            // Updating limits increments policyRevision and clears any prior automatic grant.
            val current = latestState.policy
            val next = current.copy(
                maxAgeDays = parsedDays,
                maxTotalBytes = parsedBytes,
                autoCleanupEnabled = false,
                policyRevision = current.policyRevision + 1,
            )
            if (!savePolicy(next)) return@synchronized latestState.copy(retentionErrorKey = "limit_write_failed")
            policiesByStore[next.storeId] = next
            retentionManager.revokeAutoCleanup(latestState.principal, latestState.workspace, next.storeId)
            applied = true
            latestState.copy(
                policy = next,
                autoGrantActive = false,
                cleanupPreview = null,
                retentionErrorKey = null,
                retentionStatusKey = "limits_saved",
            )
        }
        publish(snapshot)
        return applied
    }

    fun setAutoCleanupEnabled(enabled: Boolean) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val current = latestState.policy
            if (!enabled) {
                retentionManager.revokeAutoCleanup(latestState.principal, latestState.workspace, current.storeId)
                val updated = current.withAutoCleanup(false)
                policiesByStore[updated.storeId] = updated
                latestState.copy(
                    policy = updated,
                    autoGrantActive = false,
                    cleanupPreview = null,
                    retentionErrorKey = null,
                    retentionStatusKey = "auto_cleanup_revoked",
                )
            } else {
                if (current.maxAgeDays == null && current.maxTotalBytes == null) {
                    return@synchronized latestState.copy(
                        retentionErrorKey = "enable_limit_before_auto",
                    )
                }
                val updated = current.withAutoCleanup(true)
                policiesByStore[updated.storeId] = updated
                retentionManager.enableAutoCleanup(
                    principal = latestState.principal,
                    workspace = latestState.workspace,
                    storeId = updated.storeId,
                    policy = updated,
                )
                latestState.copy(
                    policy = updated,
                    autoGrantActive = true,
                    cleanupPreview = null,
                    retentionErrorKey = null,
                    retentionStatusKey = "auto_cleanup_enabled",
                )
            }
        }
        publish(snapshot)
    }

    fun previewCleanup() {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val scope = CleanupScope(
                principal = latestState.principal,
                workspace = latestState.workspace,
                storeId = latestState.selectedStoreId,
                hostConnected = latestState.hostConnected,
                multiClientActivityVerified = latestState.multiClientActivityVerified,
            )
            val token = retentionManager.previewCleanup(
                policy = latestState.policy,
                scope = scope,
                candidates = latestState.candidates,
            )
            latestState.copy(
                cleanupPreview = token,
                retentionErrorKey = null,
                retentionStatusKey = when {
                    token.uncertaintyReason != null -> "preview_unreliable"
                    token.selected.isEmpty() -> "preview_none_eligible"
                    else -> "preview_ready"
                },
            )
        }
        publish(snapshot)
    }

    /**
     * FR-041: Execute one eligible cleanup batch under an active automatic consent grant
     * with no extra batch confirmation dialog. Still enforces lock, scope, freshness,
     * multi-client safety, and live per-item revocation checks.
     */
    fun runAutomaticCleanup(
        executor: CleanupDeleteExecutor? = null,
    ): CleanupCommitResult? {
        if (isLocked()) return null
        val tokenId: String
        synchronized(stateLock) {
            if (unavailable) return null
            val grant = retentionManager.activeAutoGrant(
                latestState.principal,
                latestState.workspace,
                latestState.selectedStoreId,
            )
            if (grant == null || !grant.active || !latestState.policy.autoCleanupEnabled) {
                val revoked = latestState.copy(
                    autoGrantActive = false,
                    cleanupPreview = null,
                    retentionErrorKey = CleanupCommitStatus.REJECTED_REVOKED.name,
                    retentionStatusKey = "cleanup_rejected",
                )
                publish(revoked)
                return null
            }
            val scope = CleanupScope(
                principal = latestState.principal,
                workspace = latestState.workspace,
                storeId = latestState.selectedStoreId,
                hostConnected = latestState.hostConnected,
                multiClientActivityVerified = latestState.multiClientActivityVerified,
            )
            val token = retentionManager.previewCleanup(
                policy = latestState.policy,
                scope = scope,
                candidates = latestState.candidates,
            )
            tokenId = token.tokenId
            latestState = latestState.copy(
                cleanupPreview = token,
                retentionErrorKey = null,
            )
        }
        return commitCleanupBatch(
            userConfirmedBatch = false,
            expectedTokenId = tokenId,
            executor = executor,
        )
    }

    fun cancelCleanupPreview() {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            latestState.cleanupPreview?.let { retentionManager.cancelPreview(it.tokenId) }
            latestState.copy(
                cleanupPreview = null,
                retentionStatusKey = "preview_cancelled",
            )
        }
        publish(snapshot)
    }

    fun commitCleanupBatch(
        userConfirmedBatch: Boolean,
        expectedTokenId: String?,
        executor: CleanupDeleteExecutor? = null,
    ): CleanupCommitResult? {
        if (isLocked()) return null
        val token: CleanupPreviewToken
        val policy: RetentionPolicy
        val scope: CleanupScope
        val candidates: List<RetentionCandidate>
        synchronized(stateLock) {
            token = latestState.cleanupPreview ?: return null
            if (token.tokenId != expectedTokenId || unavailable) return null
            policy = latestState.policy
            scope = CleanupScope(
                principal = latestState.principal,
                workspace = latestState.workspace,
                storeId = latestState.selectedStoreId,
                hostConnected = latestState.hostConnected,
                multiClientActivityVerified = latestState.multiClientActivityVerified,
            )
            candidates = latestState.candidates
        }

        val effectiveExecutor = executor ?: deleteExecutorProvider(policy.storeId) ?: unavailableStoreExecutor()
        val result = retentionManager.commitCleanup(
            token = token,
            currentPolicy = policy,
            currentScope = scope,
            currentCandidates = candidates,
            userConfirmedBatch = userConfirmedBatch,
            executor = effectiveExecutor,
            liveStateProvider = {
                val live = latestState
                com.mythen.core.recovery.CleanupLiveState(
                    live.policy,
                    CleanupScope(
                        principal = live.principal,
                        workspace = live.workspace,
                        storeId = live.selectedStoreId,
                        hostConnected = live.hostConnected && !isLocked() && !unavailable &&
                            live.cleanupPreview?.tokenId == token.tokenId,
                        multiClientActivityVerified = live.multiClientActivityVerified,
                    ),
                    live.candidates,
                )
            },
        )

        val snapshot = synchronized(stateLock) {
            val confirmedSet = result.confirmedIds.toSet()
            if (latestState.cleanupPreview?.tokenId != token.tokenId) return result
            val remainingCandidates = latestState.candidates.filterNot {
                it.storeId == token.storeId && it.conversationId in confirmedSet
            }
            val remainingChats = latestState.currentStore.deviceChats.filterNot {
                token.storeId == "device-store" && it.conversationId in confirmedSet
            }
            val grant = retentionManager.activeAutoGrant(
                latestState.principal,
                latestState.workspace,
                latestState.selectedStoreId,
            )
            latestState.copy(
                candidates = remainingCandidates,
                currentStore = latestState.currentStore.copy(deviceChats = remainingChats),
                cleanupPreview = null,
                lastCleanupResult = result,
                autoGrantActive = grant != null && grant.active,
                retentionErrorKey = when (result.status) {
                    CleanupCommitStatus.COMMITTED,
                    CleanupCommitStatus.NO_ELIGIBLE,
                    -> null
                    else -> result.reason?.name ?: result.status.name
                },
                retentionStatusKey = when (result.status) {
                    CleanupCommitStatus.COMMITTED -> "cleanup_committed"
                    CleanupCommitStatus.PARTIAL_REVOKED -> "cleanup_partial_revoked"
                    CleanupCommitStatus.PARTIAL_INTERRUPTED -> "cleanup_partial_interrupted"
                    CleanupCommitStatus.NO_ELIGIBLE -> "preview_none_eligible"
                    else -> "cleanup_rejected"
                },
            )
        }
        publish(snapshot)
        return result
    }

    fun toggleExportCategory(category: BackupCategory) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val next = latestState.selectedExportCategories.toMutableSet()
            if (!next.add(category)) next.remove(category)
            latestState.copy(
                selectedExportCategories = next,
                backupErrorKey = null,
                backupStatusKey = null,
                partialFileMayExist = false,
            )
        }
        publish(snapshot)
    }

    fun setConflictPolicy(policy: RestoreConflictPolicy) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            latestState.copy(conflictPolicy = policy)
        }
        val cachedBytes = synchronized(stateLock) { previewStore }
        publish(snapshot)
        if (cachedBytes != null) {
            // Rebuilding preview requires fresh unlock passphrase from user; clear stale preview.
            val reset = synchronized(stateLock) {
                latestState.copy(restorePreview = null, restoreRequestedCategories = emptySet())
            }
            publish(reset)
        }
    }

    fun toggleRestoreCategory(category: BackupCategory) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val preview = latestState.restorePreview ?: return
            if (category !in preview.manifest.selectedCategories) return
            val next = latestState.restoreRequestedCategories.toMutableSet()
            if (!next.add(category)) next.remove(category)
            latestState.copy(restoreRequestedCategories = next)
        }
        publish(snapshot)
    }

    fun exportBackupToUri(
        contentResolver: ContentResolver,
        uri: Uri,
        passphrase: CharArray,
    ) {
        if (isLocked() || unavailable || latestState.busy) {
            passphrase.fill('\u0000')
            if (unavailable) publishError(ArchiveError.WRITE_FAILED, "device_store_unavailable", partial = false)
            return
        }
        val passCopy = passphrase.copyOf()
        passphrase.fill('\u0000')
        val inputSnapshot = synchronized(stateLock) {
            BackupExportInput(
                selectedCategories = latestState.selectedExportCategories,
                settings = latestState.currentStore.settings,
                sshProfiles = latestState.currentStore.sshProfiles,
                chats = latestState.exportChats,
            )
        }
        val ticket = markBusy("export_in_progress")
        cryptoExecutor.execute {
            try {
                if (isLocked()) {
                    publishError(ArchiveError.CANCELLED, "locked_cannot_export", partial = false)
                    return@execute
                }
                val result = MythenArchiveCodec.exportArchive(
                    input = inputSnapshot,
                    passphrase = passCopy,
                    createdAtMs = clock(),
                )
                when (result) {
                    is ArchiveExportResult.Failed -> {
                        publishError(result.error, result.messageKey, partial = result.partialFileMayExist)
                    }
                    is ArchiveExportResult.Success -> {
                        if (isLocked() || ticket != operation || unavailable) return@execute
                        val written = writeArchiveToUri(contentResolver, uri, result.bytes)
                        if (ticket != operation) return@execute
                        if (written) {
                            val next = synchronized(stateLock) {
                                latestState.copy(
                                    busy = false,
                                    lastExportManifest = result.manifest,
                                    backupErrorKey = null,
                                    lastArchiveError = null,
                                    partialFileMayExist = false,
                                    backupStatusKey = "export_success",
                                )
                            }
                            publish(next)
                        } else {
                            publishError(ArchiveError.WRITE_FAILED, "partial_export_failed", partial = true)
                        }
                    }
                }
            } finally {
                passCopy.fill('\u0000')
            }
        }
    }

    fun previewRestoreFromUri(
        contentResolver: ContentResolver,
        uri: Uri,
        passphrase: CharArray,
    ) {
        if (isLocked() || unavailable || latestState.busy) {
            passphrase.fill('\u0000')
            if (unavailable) publishError(ArchiveError.WRITE_FAILED, "device_store_unavailable", partial = false)
            return
        }
        val passCopy = passphrase.copyOf()
        passphrase.fill('\u0000')
        val storeSnapshot: BackupDeviceStore
        val conflictPolicy: RestoreConflictPolicy
        synchronized(stateLock) {
            storeSnapshot = latestState.currentStore
            conflictPolicy = latestState.conflictPolicy
        }
        val ticket = markBusy("restore_validating")
        cryptoExecutor.execute {
            try {
                if (isLocked()) {
                    publishError(ArchiveError.CANCELLED, "locked_cannot_restore", partial = false)
                    return@execute
                }
                val readResult = readBoundedFromUri(contentResolver, uri, MythenArchiveCodec.DEFAULT_MAX_ARCHIVE_BYTES)
                when (readResult) {
                    is SafReadResult.TooLarge -> publishError(ArchiveError.OVERSIZED_INPUT, "archive_too_large", partial = false)
                    is SafReadResult.Failed -> publishError(ArchiveError.CORRUPT_PAYLOAD, readResult.reasonKey, partial = false)
                    is SafReadResult.Ok -> {
                        val previewResult = MythenArchiveCodec.previewRestore(
                            archiveBytes = readResult.bytes,
                            passphrase = passCopy,
                            requestedCategories = null,
                            existingStore = storeSnapshot,
                            conflictPolicy = conflictPolicy,
                        )
                        if (isLocked() || ticket != operation || unavailable) return@execute
                        when (previewResult) {
                            is RestorePreviewResult.Rejected -> {
                                synchronized(stateLock) { previewStore = null }
                                publishError(previewResult.error, previewResult.messageKey, partial = false)
                            }
                            is RestorePreviewResult.Ready -> {
                                val next = synchronized(stateLock) {
                                    if (ticket != operation || isLocked()) return@execute
                                    previewStore = storeSnapshot
                                    latestState.copy(
                                        busy = false,
                                        restorePreview = previewResult.preview,
                                        restoreRequestedCategories = previewResult.preview.manifest.selectedCategories.toSet(),
                                        backupErrorKey = null,
                                        lastArchiveError = null,
                                        backupStatusKey = "restore_preview_ready",
                                        lastRestoreResult = null,
                                    )
                                }
                                synchronized(stateLock) {
                                    if (ticket == operation && !isLocked()) publish(next)
                                }
                            }
                        }
                    }
                }
            } finally {
                passCopy.fill('\u0000')
            }
        }
    }

    fun commitRestore(userConfirmed: Boolean, persist: (RestoreCommitResult.Committed) -> Boolean): RestoreCommitResult? {
        if (isLocked()) return null
        val snapshot: RecoveryUiState
        val outcome: RestoreCommitResult
        synchronized(stateLock) {
            val preview = latestState.restorePreview ?: return null
            if (unavailable || latestState.busy || previewStore != latestState.currentStore ||
                preview.conflictPolicy != latestState.conflictPolicy
            ) {
                cancelRestore()
                return null
            }
            val filteredPreview = preview.copy(
                requestedCategories = latestState.restoreRequestedCategories,
                settingsToApply = if (BackupCategory.SETTINGS in latestState.restoreRequestedCategories) {
                    preview.settingsToApply
                } else {
                    null
                },
                profilesToAdd = if (BackupCategory.SSH_PROFILES in latestState.restoreRequestedCategories) {
                    preview.profilesToAdd
                } else {
                    emptyList()
                },
                chatsToAdd = if (BackupCategory.DEVICE_CHATS in latestState.restoreRequestedCategories) {
                    preview.chatsToAdd
                } else {
                    emptyList()
                },
            )
            val confirmed = userConfirmed && latestState.restoreRequestedCategories.isNotEmpty()
            outcome = MythenArchiveCodec.commitRestore(
                existingStore = latestState.currentStore,
                preview = filteredPreview,
                userConfirmed = confirmed,
            )
            if (outcome is RestoreCommitResult.Committed) {
                val applied = runCatching {
                    if (isLocked() || !persist(outcome)) return@runCatching false
                    if (outcome.appliedSettings) {
                        outcome.store.settings?.retentionLimits?.firstOrNull { it.storeId == "device-store" }?.let {
                            val policy = it.copy(autoCleanupEnabled = false, policyRevision = 1)
                            if (!savePolicy(policy)) return@runCatching false
                            policiesByStore[policy.storeId] = policy
                        }
                    }
                    true
                }.getOrDefault(false)
                if (!applied) {
                    clearSensitiveDrafts()
                    publishError(ArchiveError.WRITE_FAILED, "restore_write_failed", partial = false)
                    return RestoreCommitResult.Unchanged(latestState.currentStore, "restore_write_failed")
                }
            }
            val nextStore = when (outcome) {
                is RestoreCommitResult.Committed -> {
                    // Restoring never re-enables automatic cleanup; revoke existing grants cleanly.
                    retentionManager.invalidateAfterRestore()
                    val resetPolicy = loadPolicy(latestState.selectedStoreId).withAutoCleanup(false)
                    policiesByStore[resetPolicy.storeId] = resetPolicy
                    outcome.store
                }
                is RestoreCommitResult.Unchanged -> outcome.store
            }
            previewStore = null
            snapshot = latestState.copy(
                currentStore = nextStore,
                policy = policiesByStore[latestState.selectedStoreId] ?: latestState.policy,
                autoGrantActive = if (outcome is RestoreCommitResult.Committed) false else latestState.autoGrantActive,
                restorePreview = null,
                restoreRequestedCategories = emptySet(),
                lastRestoreResult = outcome,
                backupErrorKey = null,
                backupStatusKey = when (outcome) {
                    is RestoreCommitResult.Committed -> "restore_success"
                    is RestoreCommitResult.Unchanged -> outcome.reason
                },
            )
        }
        publish(snapshot)
        return outcome
    }

    fun cancelRestore() {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            previewStore = null
            operation++
            latestState.copy(
                busy = false,
                restorePreview = null,
                restoreRequestedCategories = emptySet(),
                backupErrorKey = null,
                backupStatusKey = "restore_cancelled",
            )
        }
        publish(snapshot)
    }

    fun clearSensitiveDrafts() {
        val snapshot = synchronized(stateLock) {
            previewStore = null
            operation++
            latestState.cleanupPreview?.let { retentionManager.cancelPreview(it.tokenId) }
            latestState.copy(
                busy = false, restorePreview = null, restoreRequestedCategories = emptySet(),
                cleanupPreview = null, lastRestoreResult = null, backupStatusKey = null,
            )
        }
        publish(snapshot)
    }

    fun shutdown() {
        clearSensitiveDrafts()
        cryptoExecutor.shutdownNow()
    }

    private fun unavailableStoreExecutor(): CleanupDeleteExecutor =
        CleanupDeleteExecutor { _, _, _, _, _ -> DeletionOutcome.UNKNOWN_INTERRUPTED }

    private fun markBusy(statusKey: String): Long {
        val ticket: Long
        val next = synchronized(stateLock) {
            ticket = ++operation
            previewStore = null
            latestState.copy(
                busy = true, restorePreview = null, restoreRequestedCategories = emptySet(),
                lastRestoreResult = null, lastExportManifest = null,
                backupErrorKey = null,
                lastArchiveError = null,
                partialFileMayExist = false,
                backupStatusKey = statusKey,
            )
        }
        publish(next)
        return ticket
    }

    private fun publishError(error: ArchiveError, key: String, partial: Boolean) {
        val next = synchronized(stateLock) {
            latestState.copy(
                busy = false,
                backupErrorKey = key,
                lastArchiveError = error,
                partialFileMayExist = partial,
                backupStatusKey = null,
            )
        }
        publish(next)
    }

    private fun publish(next: RecoveryUiState) {
        latestState = next
        if (Looper.myLooper() == Looper.getMainLooper()) {
            onStateChanged(next)
        } else {
            mainHandler.post { onStateChanged(latestState) }
        }
    }

    companion object {
        const val BYTES_PER_MB: Long = 1_000_000L
        private const val STREAM_CHUNK_BYTES = 16 * 1024

        /**
         * Reads an encrypted archive from SAF with a strict byte cap before decryption (SEC-019).
         */
        fun readBoundedFromUri(
            contentResolver: ContentResolver,
            uri: Uri,
            maxBytes: Int = MythenArchiveCodec.DEFAULT_MAX_ARCHIVE_BYTES,
        ): SafReadResult {
            return try {
                val input = contentResolver.openInputStream(uri)
                    ?: return SafReadResult.Failed("cannot_open_file")
                input.use { stream ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(STREAM_CHUNK_BYTES)
                    var total = 0L
                    while (true) {
                        val read = stream.read(buf)
                        if (read < 0) break
                        total += read
                        if (total > maxBytes.toLong()) {
                            return SafReadResult.TooLarge
                        }
                        out.write(buf, 0, read)
                    }
                    SafReadResult.Ok(out.toByteArray())
                }
            } catch (_: Exception) {
                SafReadResult.Failed("file_read_failed")
            }
        }

        /**
         * Writes already-encrypted archive bytes directly to SAF without creating plaintext temp files.
         */
        fun writeArchiveToUri(
            contentResolver: ContentResolver,
            uri: Uri,
            encryptedBytes: ByteArray,
        ): Boolean {
            return try {
                val stream = contentResolver.openOutputStream(uri, "w") ?: return false
                stream.use { out ->
                    out.write(encryptedBytes)
                    out.flush()
                }
                true
            } catch (_: Exception) {
                false
            }
        }
    }
}
