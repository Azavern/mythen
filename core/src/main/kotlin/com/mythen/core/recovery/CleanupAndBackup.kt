package com.mythen.core.recovery

import com.mythen.core.ssh.SshProfile
import com.mythen.core.ssh.SshTarget
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters

const val MILLIS_PER_DAY: Long = 86_400_000L

// ---------------------------------------------------------------------------
// Personal Retention & Cleanup (FR-038..FR-041, SEC-017)
// ---------------------------------------------------------------------------

enum class CleanupMode {
    ASK_EVERY_TIME,
    AUTOMATIC,
}

enum class CleanupCommitStatus {
    NO_ELIGIBLE,
    COMMITTED,
    PARTIAL_REVOKED,
    PARTIAL_INTERRUPTED,
    REJECTED_CHANGED_BATCH,
    REJECTED_EXPIRED,
    REJECTED_WRONG_SCOPE,
    REJECTED_DISCONNECTED,
    REJECTED_REVOKED,
    REJECTED_UNRELIABLE,
    REJECTED_UNVERIFIED_MULTI_CLIENT,
}

enum class CleanupRejectionReason {
    INVALID_POLICY,
    UNRELIABLE_TIMESTAMP,
    UNRELIABLE_SIZE,
    ACTIVE_THREAD,
    WRONG_PRINCIPAL,
    WRONG_WORKSPACE,
    WRONG_STORE,
    TEMPORARY_EXCLUDED,
    AUDIT_EXCLUDED,
    SHARED_EXCLUDED,
    CHANGED_BATCH,
    EXPIRED_TOKEN,
    CANCELLED_OR_USED_TOKEN,
    DISCONNECTED,
    CONSENT_REVOKED,
    POLICY_REVISION_CHANGED,
    MULTI_CLIENT_UNCHECKED,
}

/**
 * Validates raw retention policy limits before construction.
 * Returns null if valid, or a stable reason key if invalid.
 */
fun validateRetentionLimits(maxAgeDays: Int?, maxTotalBytes: Long?): String? {
    if (maxAgeDays != null && maxAgeDays <= 0) return "max_age_days_must_be_positive"
    if (maxTotalBytes != null && maxTotalBytes <= 0L) return "max_total_bytes_must_be_positive"
    return null
}

/**
 * Independent personal Chat retention limits per store (FR-038, DEC-009, DEC-010).
 * Both limits start OFF (null) and automatic cleanup starts OFF (false).
 */
@Serializable
data class RetentionPolicy(
    val storeId: String,
    val maxAgeDays: Int? = null,
    val maxTotalBytes: Long? = null,
    val autoCleanupEnabled: Boolean = false,
    val policyRevision: Int = 1,
) {
    init {
        require(storeId.isNotBlank() && storeId.length <= 128) { "invalid_store_id" }
        require(storeId.none { it.isISOControl() || it.category == CharCategory.FORMAT }) { "invalid_store_id" }
        if (maxAgeDays != null) {
            require(maxAgeDays > 0) { "max_age_days_must_be_positive" }
        }
        if (maxTotalBytes != null) {
            require(maxTotalBytes > 0L) { "max_total_bytes_must_be_positive" }
        }
        require(policyRevision >= 1) { "invalid_policy_revision" }
    }

    fun withAgeLimit(days: Int?): RetentionPolicy = copy(
        maxAgeDays = days,
        policyRevision = policyRevision + 1,
    )

    fun withSizeLimit(bytes: Long?): RetentionPolicy = copy(
        maxTotalBytes = bytes,
        policyRevision = policyRevision + 1,
    )

    fun withAutoCleanup(enabled: Boolean): RetentionPolicy = copy(
        autoCleanupEnabled = enabled,
        policyRevision = policyRevision + 1,
    )

    fun mode(): CleanupMode = if (autoCleanupEnabled) CleanupMode.AUTOMATIC else CleanupMode.ASK_EVERY_TIME
}

data class RetentionCandidate(
    val conversationId: String,
    val revision: Int,
    val byteSize: Long,
    val lastUpdatedMs: Long,
    val active: Boolean,
    val principal: String,
    val workspace: String,
    val storeId: String,
    val isTemporary: Boolean = false,
    val isAudit: Boolean = false,
    val isShared: Boolean = false,
    val sizeReliable: Boolean = true,
    val timestampReliable: Boolean = true,
) {
    init {
        require(conversationId.isNotBlank() && conversationId.length <= 128) { "invalid_conversation_id" }
        require(revision >= 1) { "invalid_conversation_revision" }
        require(principal.isNotBlank() && principal.length <= 128) { "invalid_principal" }
        require(workspace.isNotBlank() && workspace.length <= 128) { "invalid_workspace" }
        require(storeId.isNotBlank() && storeId.length <= 128) { "invalid_store_id" }
    }
}

data class CleanupScope(
    val principal: String,
    val workspace: String,
    val storeId: String,
    val hostConnected: Boolean = true,
    val multiClientActivityVerified: Boolean = true,
) {
    init {
        require(principal.isNotBlank() && workspace.isNotBlank() && storeId.isNotBlank()) { "invalid_cleanup_scope" }
    }
}

data class SelectedCandidateVersion(
    val conversationId: String,
    val revision: Int,
    val byteSize: Long,
    val lastUpdatedMs: Long,
)

data class CleanupPreviewToken(
    val tokenId: String,
    val principal: String,
    val workspace: String,
    val storeId: String,
    val policyRevision: Int,
    val selected: List<SelectedCandidateVersion>,
    val totalBytesInScope: Long,
    val recoverableBytes: Long,
    val projectedRemainingBytes: Long,
    val unresolvedExcessBytes: Long,
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val mode: CleanupMode,
    val estimateStale: Boolean = false,
    val uncertaintyReason: CleanupRejectionReason? = null,
) {
    val selectedIds: List<String>
        get() = selected.map { it.conversationId }
}

data class AutoCleanupGrant(
    val grantId: String,
    val principal: String,
    val workspace: String,
    val storeId: String,
    val policyRevision: Int,
    val grantedAtMs: Long,
    val active: Boolean = true,
)

enum class DeletionOutcome {
    CONFIRMED,
    RETAINED_CHANGED,
    RETAINED_SKIPPED,
    UNKNOWN_INTERRUPTED,
}

fun interface CleanupDeleteExecutor {
    fun deleteOne(
        expected: SelectedCandidateVersion,
        principal: String,
        workspace: String,
        storeId: String,
        policyRevision: Int,
    ): DeletionOutcome
}

data class CleanupLiveState(
    val policy: RetentionPolicy,
    val scope: CleanupScope,
    val candidates: List<RetentionCandidate>,
)

data class CleanupCommitResult(
    val status: CleanupCommitStatus,
    val reason: CleanupRejectionReason? = null,
    val confirmedIds: List<String> = emptyList(),
    val retainedIds: List<String> = emptyList(),
    val unknownIds: List<String> = emptyList(),
    val confirmedCount: Int = confirmedIds.size,
    val retainedCount: Int = retainedIds.size,
    val unknownCount: Int = unknownIds.size,
    val bytesFreed: Long = 0L,
    val policyRevision: Int,
)

/**
 * Deterministic retention planner and authority gate (FR-038..FR-041, SEC-017).
 * Enforces owner, workspace, store, policy revision, exact IDs/revisions, freshness,
 * and per-item authorization before every deletion.
 */
class PersonalRetentionManager(
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private data class ScopeKey(val principal: String, val workspace: String, val storeId: String)

    private val activeTokens = mutableMapOf<String, CleanupPreviewToken>()
    private val consumedOrCancelledTokens = mutableSetOf<String>()
    private val autoGrants = mutableMapOf<ScopeKey, AutoCleanupGrant>()
    private var tokenSeq: Long = 0L
    private var grantSeq: Long = 0L

    @Synchronized
    fun previewCleanup(
        policy: RetentionPolicy,
        scope: CleanupScope,
        candidates: List<RetentionCandidate>,
        ttlMs: Long = 300_000L,
    ): CleanupPreviewToken {
        require(policy.storeId == scope.storeId) { "policy_store_mismatch" }
        val now = clock()
        val safeTtl = ttlMs.coerceAtLeast(1L)
        val tokenId = "cleanup-preview-${++tokenSeq}"

        // Restrict strictly to this principal, workspace, store, and non-excluded personal saved Chat records.
        val scopedPersonal = candidates.filter {
            it.principal == scope.principal &&
                it.workspace == scope.workspace &&
                it.storeId == scope.storeId &&
                !it.isTemporary &&
                !it.isAudit &&
                !it.isShared
        }
        require(scopedPersonal.distinctBy { it.conversationId }.size == scopedPersonal.size) {
            "duplicate_conversation_id_in_scope"
        }

        if (!scope.hostConnected) {
            return registerToken(
                CleanupPreviewToken(
                    tokenId = tokenId,
                    principal = scope.principal,
                    workspace = scope.workspace,
                    storeId = scope.storeId,
                    policyRevision = policy.policyRevision,
                    selected = emptyList(),
                    totalBytesInScope = safeSumSizes(scopedPersonal) ?: 0L,
                    recoverableBytes = 0L,
                    projectedRemainingBytes = safeSumSizes(scopedPersonal) ?: 0L,
                    unresolvedExcessBytes = 0L,
                    createdAtMs = now,
                    expiresAtMs = now + safeTtl,
                    mode = policy.mode(),
                    estimateStale = true,
                    uncertaintyReason = CleanupRejectionReason.DISCONNECTED,
                ),
            )
        }

        val totalBytes = safeSumSizes(scopedPersonal)
        if (totalBytes == null || scopedPersonal.any { !it.sizeReliable || it.byteSize < 0L }) {
            return registerToken(
                CleanupPreviewToken(
                    tokenId = tokenId,
                    principal = scope.principal,
                    workspace = scope.workspace,
                    storeId = scope.storeId,
                    policyRevision = policy.policyRevision,
                    selected = emptyList(),
                    totalBytesInScope = 0L,
                    recoverableBytes = 0L,
                    projectedRemainingBytes = 0L,
                    unresolvedExcessBytes = 0L,
                    createdAtMs = now,
                    expiresAtMs = now + safeTtl,
                    mode = policy.mode(),
                    estimateStale = true,
                    uncertaintyReason = CleanupRejectionReason.UNRELIABLE_SIZE,
                ),
            )
        }

        // Reject unreliable or future timestamps anywhere in the evaluated store.
        if (scopedPersonal.any { !it.timestampReliable || it.lastUpdatedMs < 0L || it.lastUpdatedMs > now }) {
            return registerToken(
                CleanupPreviewToken(
                    tokenId = tokenId,
                    principal = scope.principal,
                    workspace = scope.workspace,
                    storeId = scope.storeId,
                    policyRevision = policy.policyRevision,
                    selected = emptyList(),
                    totalBytesInScope = totalBytes,
                    recoverableBytes = 0L,
                    projectedRemainingBytes = totalBytes,
                    unresolvedExcessBytes = policy.maxTotalBytes?.let { (totalBytes - it).coerceAtLeast(0L) } ?: 0L,
                    createdAtMs = now,
                    expiresAtMs = now + safeTtl,
                    mode = policy.mode(),
                    estimateStale = true,
                    uncertaintyReason = CleanupRejectionReason.UNRELIABLE_TIMESTAMP,
                ),
            )
        }

        val maxAgeDays = policy.maxAgeDays
        val maxTotalBytes = policy.maxTotalBytes
        if (maxAgeDays == null && maxTotalBytes == null) {
            return registerToken(
                CleanupPreviewToken(
                    tokenId = tokenId,
                    principal = scope.principal,
                    workspace = scope.workspace,
                    storeId = scope.storeId,
                    policyRevision = policy.policyRevision,
                    selected = emptyList(),
                    totalBytesInScope = totalBytes,
                    recoverableBytes = 0L,
                    projectedRemainingBytes = totalBytes,
                    unresolvedExcessBytes = 0L,
                    createdAtMs = now,
                    expiresAtMs = now + safeTtl,
                    mode = policy.mode(),
                ),
            )
        }

        // Only closed (inactive) conversations can ever be selected; active threads stay protected.
        val eligibleSorted = scopedPersonal
            .filter { !it.active }
            .sortedWith(compareBy<RetentionCandidate>({ it.lastUpdatedMs }, { it.conversationId }))

        val selectedMap = linkedMapOf<String, RetentionCandidate>()
        var recoverableBytes = 0L
        var projectedRemaining = totalBytes

        // Step 1: Age limit (inclusive equality: ageMs >= maxAgeDays * MILLIS_PER_DAY qualifies).
        if (maxAgeDays != null) {
            val ageThresholdMs = safeMultiplyAge(maxAgeDays)
            for (candidate in eligibleSorted) {
                val ageMs = now - candidate.lastUpdatedMs
                if (ageMs >= ageThresholdMs) {
                    if (selectedMap.putIfAbsent(candidate.conversationId, candidate) == null) {
                        recoverableBytes += candidate.byteSize
                        projectedRemaining -= candidate.byteSize
                    }
                }
            }
        }

        // Step 2: Size limit (strictly above cap; equality produces zero additional deletions).
        if (maxTotalBytes != null && projectedRemaining > maxTotalBytes) {
            for (candidate in eligibleSorted) {
                if (projectedRemaining <= maxTotalBytes) break
                if (selectedMap.containsKey(candidate.conversationId)) continue
                selectedMap[candidate.conversationId] = candidate
                recoverableBytes += candidate.byteSize
                projectedRemaining -= candidate.byteSize
            }
        }

        val unresolvedExcess = if (maxTotalBytes != null && projectedRemaining > maxTotalBytes) {
            projectedRemaining - maxTotalBytes
        } else {
            0L
        }

        val selectedVersions = selectedMap.values.map {
            SelectedCandidateVersion(
                conversationId = it.conversationId,
                revision = it.revision,
                byteSize = it.byteSize,
                lastUpdatedMs = it.lastUpdatedMs,
            )
        }

        return registerToken(
            CleanupPreviewToken(
                tokenId = tokenId,
                principal = scope.principal,
                workspace = scope.workspace,
                storeId = scope.storeId,
                policyRevision = policy.policyRevision,
                selected = selectedVersions,
                totalBytesInScope = totalBytes,
                recoverableBytes = recoverableBytes,
                projectedRemainingBytes = projectedRemaining,
                unresolvedExcessBytes = unresolvedExcess,
                createdAtMs = now,
                expiresAtMs = now + safeTtl,
                mode = policy.mode(),
            ),
        )
    }

    @Synchronized
    fun cancelPreview(tokenId: String) {
        activeTokens.remove(tokenId)
        consumedOrCancelledTokens.add(tokenId)
    }

    @Synchronized
    fun enableAutoCleanup(
        principal: String,
        workspace: String,
        storeId: String,
        policy: RetentionPolicy,
    ): AutoCleanupGrant {
        require(policy.storeId == storeId) { "policy_store_mismatch" }
        require(policy.autoCleanupEnabled) { "auto_cleanup_not_enabled_in_policy" }
        val key = ScopeKey(principal, workspace, storeId)
        val grant = AutoCleanupGrant(
            grantId = "auto-grant-${++grantSeq}",
            principal = principal,
            workspace = workspace,
            storeId = storeId,
            policyRevision = policy.policyRevision,
            grantedAtMs = clock(),
            active = true,
        )
        autoGrants[key] = grant
        return grant
    }

    @Synchronized
    fun revokeAutoCleanup(principal: String, workspace: String, storeId: String) {
        val key = ScopeKey(principal, workspace, storeId)
        val existing = autoGrants[key]
        if (existing != null) {
            autoGrants[key] = existing.copy(active = false)
        }
        val toInvalidate = activeTokens.values
            .filter {
                it.principal == principal &&
                    it.workspace == workspace &&
                    it.storeId == storeId &&
                    it.mode == CleanupMode.AUTOMATIC
            }
            .map { it.tokenId }
        for (id in toInvalidate) {
            activeTokens.remove(id)
            consumedOrCancelledTokens.add(id)
        }
    }

    @Synchronized
    fun activeAutoGrant(principal: String, workspace: String, storeId: String): AutoCleanupGrant? {
        return autoGrants[ScopeKey(principal, workspace, storeId)]?.takeIf { it.active }
    }

    @Synchronized
    fun invalidateAfterRestore(storeId: String? = null) {
        val keys = autoGrants.keys.filter { storeId == null || it.storeId == storeId }
        for (key in keys) {
            autoGrants[key]?.let { autoGrants[key] = it.copy(active = false) }
        }
        val tokenIds = activeTokens.values
            .filter { storeId == null || it.storeId == storeId }
            .map { it.tokenId }
        for (id in tokenIds) {
            activeTokens.remove(id)
            consumedOrCancelledTokens.add(id)
        }
    }

    fun commitCleanup(
        token: CleanupPreviewToken,
        currentPolicy: RetentionPolicy,
        currentScope: CleanupScope,
        currentCandidates: List<RetentionCandidate>,
        userConfirmedBatch: Boolean,
        executor: CleanupDeleteExecutor,
        liveStateProvider: (() -> CleanupLiveState)? = null,
    ): CleanupCommitResult {
        val initialCheck = synchronized(this) {
            validateBeforeStart(
                token = token,
                currentPolicy = currentPolicy,
                currentScope = currentScope,
                currentCandidates = currentCandidates,
                userConfirmedBatch = userConfirmedBatch,
            )
        }
        if (initialCheck != null) {
            return initialCheck
        }

        if (token.selected.isEmpty()) {
            synchronized(this) { consumeToken(token.tokenId) }
            return CleanupCommitResult(
                status = CleanupCommitStatus.NO_ELIGIBLE,
                policyRevision = currentPolicy.policyRevision,
            )
        }

        val confirmed = mutableListOf<String>()
        val retained = mutableListOf<String>()
        val unknown = mutableListOf<String>()
        var bytesFreed = 0L

        for ((index, expected) in token.selected.withIndex()) {
            val live = liveStateProvider?.invoke()
                ?: CleanupLiveState(currentPolicy, currentScope, currentCandidates)

            val stepRejection = synchronized(this) {
                validateBeforeSingleItem(
                    token = token,
                    expected = expected,
                    live = live,
                )
            }
            if (stepRejection != null) {
                for (remainingIndex in index until token.selected.size) {
                    retained.add(token.selected[remainingIndex].conversationId)
                }
                synchronized(this) { consumeToken(token.tokenId) }
                val partialStatus = if (confirmed.isEmpty()) {
                    when (stepRejection) {
                        CleanupRejectionReason.CONSENT_REVOKED -> CleanupCommitStatus.REJECTED_REVOKED
                        CleanupRejectionReason.EXPIRED_TOKEN -> CleanupCommitStatus.REJECTED_EXPIRED
                        CleanupRejectionReason.DISCONNECTED -> CleanupCommitStatus.REJECTED_DISCONNECTED
                        CleanupRejectionReason.MULTI_CLIENT_UNCHECKED -> CleanupCommitStatus.REJECTED_UNVERIFIED_MULTI_CLIENT
                        CleanupRejectionReason.WRONG_PRINCIPAL,
                        CleanupRejectionReason.WRONG_WORKSPACE,
                        CleanupRejectionReason.WRONG_STORE,
                        -> CleanupCommitStatus.REJECTED_WRONG_SCOPE
                        else -> CleanupCommitStatus.REJECTED_CHANGED_BATCH
                    }
                } else {
                    when (stepRejection) {
                        CleanupRejectionReason.CONSENT_REVOKED -> CleanupCommitStatus.PARTIAL_REVOKED
                        CleanupRejectionReason.DISCONNECTED -> CleanupCommitStatus.PARTIAL_INTERRUPTED
                        else -> CleanupCommitStatus.PARTIAL_REVOKED
                    }
                }
                return CleanupCommitResult(
                    status = partialStatus,
                    reason = stepRejection,
                    confirmedIds = confirmed,
                    retainedIds = retained,
                    unknownIds = unknown,
                    bytesFreed = bytesFreed,
                    policyRevision = live.policy.policyRevision,
                )
            }

            when (executor.deleteOne(expected, token.principal, token.workspace, token.storeId, token.policyRevision)) {
                DeletionOutcome.CONFIRMED -> {
                    confirmed.add(expected.conversationId)
                    bytesFreed += expected.byteSize
                }
                DeletionOutcome.RETAINED_CHANGED -> {
                    retained.add(expected.conversationId)
                }
                DeletionOutcome.RETAINED_SKIPPED -> {
                    retained.add(expected.conversationId)
                }
                DeletionOutcome.UNKNOWN_INTERRUPTED -> {
                    unknown.add(expected.conversationId)
                    for (remainingIndex in (index + 1) until token.selected.size) {
                        retained.add(token.selected[remainingIndex].conversationId)
                    }
                    synchronized(this) { consumeToken(token.tokenId) }
                    return CleanupCommitResult(
                        status = CleanupCommitStatus.PARTIAL_INTERRUPTED,
                        reason = CleanupRejectionReason.DISCONNECTED,
                        confirmedIds = confirmed,
                        retainedIds = retained,
                        unknownIds = unknown,
                        bytesFreed = bytesFreed,
                        policyRevision = live.policy.policyRevision,
                    )
                }
            }
        }

        synchronized(this) { consumeToken(token.tokenId) }
        return CleanupCommitResult(
            status = CleanupCommitStatus.COMMITTED,
            confirmedIds = confirmed,
            retainedIds = retained,
            unknownIds = unknown,
            bytesFreed = bytesFreed,
            policyRevision = currentPolicy.policyRevision,
        )
    }

    private fun validateBeforeStart(
        token: CleanupPreviewToken,
        currentPolicy: RetentionPolicy,
        currentScope: CleanupScope,
        currentCandidates: List<RetentionCandidate>,
        userConfirmedBatch: Boolean,
    ): CleanupCommitResult? {
        if (token.tokenId in consumedOrCancelledTokens || !activeTokens.containsKey(token.tokenId)) {
            return rejected(CleanupCommitStatus.REJECTED_EXPIRED, CleanupRejectionReason.CANCELLED_OR_USED_TOKEN, currentPolicy.policyRevision, token)
        }
        val now = clock()
        if (now >= token.expiresAtMs) {
            consumeToken(token.tokenId)
            return rejected(CleanupCommitStatus.REJECTED_EXPIRED, CleanupRejectionReason.EXPIRED_TOKEN, currentPolicy.policyRevision, token)
        }
        if (token.uncertaintyReason != null) {
            val status = if (token.uncertaintyReason == CleanupRejectionReason.DISCONNECTED) {
                CleanupCommitStatus.REJECTED_DISCONNECTED
            } else {
                CleanupCommitStatus.REJECTED_UNRELIABLE
            }
            return rejected(status, token.uncertaintyReason, currentPolicy.policyRevision, token)
        }
        if (token.principal != currentScope.principal) {
            return rejected(CleanupCommitStatus.REJECTED_WRONG_SCOPE, CleanupRejectionReason.WRONG_PRINCIPAL, currentPolicy.policyRevision, token)
        }
        if (token.workspace != currentScope.workspace) {
            return rejected(CleanupCommitStatus.REJECTED_WRONG_SCOPE, CleanupRejectionReason.WRONG_WORKSPACE, currentPolicy.policyRevision, token)
        }
        if (token.storeId != currentScope.storeId || currentPolicy.storeId != token.storeId) {
            return rejected(CleanupCommitStatus.REJECTED_WRONG_SCOPE, CleanupRejectionReason.WRONG_STORE, currentPolicy.policyRevision, token)
        }
        if (!currentScope.hostConnected) {
            return rejected(CleanupCommitStatus.REJECTED_DISCONNECTED, CleanupRejectionReason.DISCONNECTED, currentPolicy.policyRevision, token)
        }
        if (currentPolicy.policyRevision != token.policyRevision) {
            consumeToken(token.tokenId)
            return rejected(CleanupCommitStatus.REJECTED_CHANGED_BATCH, CleanupRejectionReason.POLICY_REVISION_CHANGED, currentPolicy.policyRevision, token)
        }
        if (token.mode == CleanupMode.ASK_EVERY_TIME) {
            if (!userConfirmedBatch) {
                return rejected(CleanupCommitStatus.REJECTED_REVOKED, CleanupRejectionReason.CONSENT_REVOKED, currentPolicy.policyRevision, token)
            }
        } else {
            if (!currentScope.multiClientActivityVerified) {
                return rejected(CleanupCommitStatus.REJECTED_UNVERIFIED_MULTI_CLIENT, CleanupRejectionReason.MULTI_CLIENT_UNCHECKED, currentPolicy.policyRevision, token)
            }
            val grant = autoGrants[ScopeKey(token.principal, token.workspace, token.storeId)]
            if (grant == null || !grant.active || grant.policyRevision != token.policyRevision || !currentPolicy.autoCleanupEnabled) {
                consumeToken(token.tokenId)
                return rejected(CleanupCommitStatus.REJECTED_REVOKED, CleanupRejectionReason.CONSENT_REVOKED, currentPolicy.policyRevision, token)
            }
        }

        // Verify exact batch integrity before deleting even the first item.
        val byId = currentCandidates.filter {
            it.principal == token.principal &&
                it.workspace == token.workspace &&
                it.storeId == token.storeId
        }.associateBy { it.conversationId }

        for (expected in token.selected) {
            val actual = byId[expected.conversationId]
                ?: return rejected(CleanupCommitStatus.REJECTED_CHANGED_BATCH, CleanupRejectionReason.CHANGED_BATCH, currentPolicy.policyRevision, token)
            val problem = checkCandidateUnchanged(expected, actual, token, now)
            if (problem != null) {
                consumeToken(token.tokenId)
                return rejected(CleanupCommitStatus.REJECTED_CHANGED_BATCH, problem, currentPolicy.policyRevision, token)
            }
        }
        return null
    }

    private fun validateBeforeSingleItem(
        token: CleanupPreviewToken,
        expected: SelectedCandidateVersion,
        live: CleanupLiveState,
    ): CleanupRejectionReason? {
        val now = clock()
        if (token.tokenId in consumedOrCancelledTokens || !activeTokens.containsKey(token.tokenId)) {
            return CleanupRejectionReason.CONSENT_REVOKED
        }
        if (now >= token.expiresAtMs) return CleanupRejectionReason.EXPIRED_TOKEN
        if (live.scope.principal != token.principal) return CleanupRejectionReason.WRONG_PRINCIPAL
        if (live.scope.workspace != token.workspace) return CleanupRejectionReason.WRONG_WORKSPACE
        if (live.scope.storeId != token.storeId || live.policy.storeId != token.storeId) return CleanupRejectionReason.WRONG_STORE
        if (!live.scope.hostConnected) return CleanupRejectionReason.DISCONNECTED
        if (live.policy.policyRevision != token.policyRevision) return CleanupRejectionReason.POLICY_REVISION_CHANGED
        if (token.mode == CleanupMode.AUTOMATIC) {
            if (!live.scope.multiClientActivityVerified) return CleanupRejectionReason.MULTI_CLIENT_UNCHECKED
            val grant = autoGrants[ScopeKey(token.principal, token.workspace, token.storeId)]
            if (grant == null || !grant.active || grant.policyRevision != token.policyRevision || !live.policy.autoCleanupEnabled) {
                return CleanupRejectionReason.CONSENT_REVOKED
            }
        }
        val actual = live.candidates.firstOrNull {
            it.principal == token.principal &&
                it.workspace == token.workspace &&
                it.storeId == token.storeId &&
                it.conversationId == expected.conversationId
        } ?: return CleanupRejectionReason.CHANGED_BATCH

        return checkCandidateUnchanged(expected, actual, token, now)
    }

    private fun checkCandidateUnchanged(
        expected: SelectedCandidateVersion,
        actual: RetentionCandidate,
        token: CleanupPreviewToken,
        now: Long,
    ): CleanupRejectionReason? {
        if (actual.principal != token.principal) return CleanupRejectionReason.WRONG_PRINCIPAL
        if (actual.workspace != token.workspace) return CleanupRejectionReason.WRONG_WORKSPACE
        if (actual.storeId != token.storeId) return CleanupRejectionReason.WRONG_STORE
        if (actual.isTemporary) return CleanupRejectionReason.TEMPORARY_EXCLUDED
        if (actual.isAudit) return CleanupRejectionReason.AUDIT_EXCLUDED
        if (actual.isShared) return CleanupRejectionReason.SHARED_EXCLUDED
        if (actual.active) return CleanupRejectionReason.ACTIVE_THREAD
        if (!actual.sizeReliable || actual.byteSize < 0L) return CleanupRejectionReason.UNRELIABLE_SIZE
        if (!actual.timestampReliable || actual.lastUpdatedMs < 0L || actual.lastUpdatedMs > now) {
            return CleanupRejectionReason.UNRELIABLE_TIMESTAMP
        }
        if (actual.revision != expected.revision ||
            actual.byteSize != expected.byteSize ||
            actual.lastUpdatedMs != expected.lastUpdatedMs
        ) {
            return CleanupRejectionReason.CHANGED_BATCH
        }
        return null
    }

    private fun rejected(
        status: CleanupCommitStatus,
        reason: CleanupRejectionReason,
        policyRevision: Int,
        token: CleanupPreviewToken,
    ): CleanupCommitResult = CleanupCommitResult(
        status = status,
        reason = reason,
        confirmedIds = emptyList(),
        retainedIds = token.selectedIds,
        unknownIds = emptyList(),
        bytesFreed = 0L,
        policyRevision = policyRevision,
    )

    private fun registerToken(token: CleanupPreviewToken): CleanupPreviewToken {
        activeTokens[token.tokenId] = token
        return token
    }

    private fun consumeToken(tokenId: String) {
        activeTokens.remove(tokenId)
        consumedOrCancelledTokens.add(tokenId)
    }

    private fun safeSumSizes(items: List<RetentionCandidate>): Long? {
        var total = 0L
        for (item in items) {
            if (item.byteSize < 0L) return null
            if (Long.MAX_VALUE - total < item.byteSize) return null
            total += item.byteSize
        }
        return total
    }

    private fun safeMultiplyAge(days: Int): Long {
        val d = days.toLong()
        return if (d > Long.MAX_VALUE / MILLIS_PER_DAY) Long.MAX_VALUE else d * MILLIS_PER_DAY
    }
}

// ---------------------------------------------------------------------------
// Selective Encrypted Backup & Safe Restore (FR-042..FR-044, SEC-018, SEC-019)
// ---------------------------------------------------------------------------

@Serializable
enum class BackupCategory {
    SETTINGS,
    SSH_PROFILES,
    DEVICE_CHATS,
}

@Serializable
enum class ChatHistoryMode {
    VPS,
    DEVICE_ONLY,
    TEMPORARY,
}

@Serializable
enum class RestoreConflictPolicy {
    KEEP_EXISTING,
    SKIP_IDENTICAL,
    IMPORT_COPY,
}

@Serializable
data class Argon2KdfParams(
    val version: Int = EXPECTED_VERSION,
    val memoryKb: Int = DEFAULT_MEMORY_KB,
    val iterations: Int = DEFAULT_ITERATIONS,
    val parallelism: Int = DEFAULT_PARALLELISM,
) {
    init {
        require(version == EXPECTED_VERSION) { "unsupported_argon2_version" }
        require(memoryKb in MIN_MEMORY_KB..MAX_MEMORY_KB) { "invalid_argon2_memory" }
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "invalid_argon2_iterations" }
        require(parallelism in MIN_PARALLELISM..MAX_PARALLELISM) { "invalid_argon2_parallelism" }
    }

    companion object {
        const val EXPECTED_VERSION: Int = Argon2Parameters.ARGON2_VERSION_13 // 19
        // Mobile-safe Argon2id defaults aligned with OWASP Password Storage guidance (19 MiB, t=2, p=1).
        // Unit tests may configure smaller values within MIN..MAX for fast execution.
        const val DEFAULT_MEMORY_KB: Int = 19_456
        const val DEFAULT_ITERATIONS: Int = 2
        const val DEFAULT_PARALLELISM: Int = 1
        const val MIN_MEMORY_KB: Int = 1_024
        const val MAX_MEMORY_KB: Int = 65_536
        const val MIN_ITERATIONS: Int = 1
        const val MAX_ITERATIONS: Int = 10
        const val MIN_PARALLELISM: Int = 1
        const val MAX_PARALLELISM: Int = 4
    }
}

@Serializable
data class PortableSettings(
    val locale: String = "SYSTEM",
    val appearance: String = "SYSTEM",
    val sessionLayout: String = "GROUPED_PANEL",
    val retentionLimits: List<RetentionPolicy> = emptyList(),
) {
    fun sanitized(): PortableSettings {
        val safeLocale = if (locale in ALLOWED_LOCALES) locale else "SYSTEM"
        val safeAppearance = if (appearance in ALLOWED_APPEARANCES) appearance else "SYSTEM"
        val safeLayout = if (sessionLayout in ALLOWED_LAYOUTS) sessionLayout else "GROUPED_PANEL"
        // Automation consent is NEVER portable; always reset to false.
        val safeLimits = retentionLimits.map { it.copy(autoCleanupEnabled = false) }
        return PortableSettings(
            locale = safeLocale,
            appearance = safeAppearance,
            sessionLayout = safeLayout,
            retentionLimits = safeLimits,
        )
    }

    companion object {
        private val ALLOWED_LOCALES = setOf("SYSTEM", "EN", "ID")
        private val ALLOWED_APPEARANCES = setOf("SYSTEM", "LIGHT", "DARK")
        private val ALLOWED_LAYOUTS = setOf("GROUPED_PANEL", "QUICK_TABS", "PERSISTENT_LIST")
    }
}

/**
 * Strictly portable SSH profile allowlist (FR-043, SEC-018).
 * Excludes pin, savedKeyUri, savedKeyName, passwords, private keys, passphrases, and trust grants.
 */
@Serializable
data class PortableSshProfile(
    val id: String,
    val label: String,
    val host: String,
    val port: Int,
    val account: String,
) {
    init {
        require(UUID.fromString(id).toString() == id) { "invalid_profile_id" }
        require(label.isNotBlank() && label.length <= 64) { "invalid_profile_label" }
        require(label.none { it.isISOControl() || it.category == CharCategory.FORMAT }) { "invalid_profile_label" }
        // Reuse SshTarget validation for host, port, and account.
        SshTarget(host = host, port = port, account = account)
    }

    fun toInactiveSshProfile(): SshProfile = SshProfile(
        id = id,
        label = label,
        target = SshTarget(host = host, port = port, account = account),
        pin = null,
        savedKeyUri = null,
        savedKeyName = null,
    )
}

fun SshProfile.toPortable(): PortableSshProfile = PortableSshProfile(
    id = id,
    label = label,
    host = target.host,
    port = target.port,
    account = target.account,
)

@Serializable
data class PortableChatMessage(
    val messageId: String,
    val role: String,
    val text: String,
    val recordedAtMs: Long,
    val complete: Boolean = true,
) {
    init {
        require(messageId.isNotBlank() && messageId.length <= 128) { "invalid_message_id" }
        require(role in ALLOWED_ROLES) { "invalid_message_role" }
        require(text.length <= MAX_MESSAGE_TEXT_CHARS) { "message_too_large" }
        require(recordedAtMs >= 0L) { "invalid_recorded_at" }
    }

    companion object {
        val ALLOWED_ROLES = setOf("USER", "ASSISTANT", "SYSTEM")
        const val MAX_MESSAGE_TEXT_CHARS = 65_536
    }
}

@Serializable
data class PortableChatThread(
    val conversationId: String,
    val title: String,
    val updatedAtMs: Long,
    val messages: List<PortableChatMessage>,
) {
    init {
        require(conversationId.isNotBlank() && conversationId.length <= 128) { "invalid_conversation_id" }
        require(title.isNotBlank() && title.length <= 128) { "invalid_chat_title" }
        require(title.none { it.isISOControl() || it.category == CharCategory.FORMAT }) { "invalid_chat_title" }
        require(updatedAtMs >= 0L) { "invalid_updated_at" }
        require(messages.distinctBy { it.messageId }.size == messages.size) { "duplicate_message_id" }
    }
}

data class ExportChatCandidate(
    val thread: PortableChatThread,
    val historyMode: ChatHistoryMode,
)

@Serializable
data class BackupManifest(
    val archiveId: String,
    val schemaVersion: Int,
    val createdAtMs: Long,
    val selectedCategories: List<BackupCategory>,
    val settingsCount: Int,
    val sshProfilesCount: Int,
    val deviceChatsCount: Int,
    val excludedSummary: List<String>,
    val sensitiveTextWarning: Boolean,
)

@Serializable
private data class PortableArchivePayload(
    val schemaVersion: Int = MythenArchiveCodec.PAYLOAD_SCHEMA_VERSION,
    val manifest: BackupManifest,
    val settings: PortableSettings? = null,
    val sshProfiles: List<PortableSshProfile>? = null,
    val deviceChats: List<PortableChatThread>? = null,
)

data class BackupExportInput(
    val selectedCategories: Set<BackupCategory>,
    val settings: PortableSettings? = null,
    val sshProfiles: List<SshProfile> = emptyList(),
    val chats: List<ExportChatCandidate> = emptyList(),
)

enum class ArchiveError {
    EMPTY_CATEGORY_SELECTION,
    WEAK_PASSPHRASE,
    OVERSIZED_INPUT,
    TRUNCATED_ARCHIVE,
    INVALID_MAGIC,
    UNSUPPORTED_VERSION,
    INVALID_KDF_PARAMS,
    AUTHENTICATION_FAILED,
    CORRUPT_PAYLOAD,
    FORBIDDEN_STRUCTURE,
    WRITE_FAILED,
    CANCELLED,
    INTERRUPTED,
}

sealed class ArchiveExportResult {
    data class Success(
        val bytes: ByteArray,
        val manifest: BackupManifest,
    ) : ArchiveExportResult() {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Success) return false
            return bytes.contentEquals(other.bytes) && manifest == other.manifest
        }

        override fun hashCode(): Int = 31 * bytes.contentHashCode() + manifest.hashCode()
    }

    data class Failed(
        val error: ArchiveError,
        val messageKey: String,
        val partialFileMayExist: Boolean = false,
    ) : ArchiveExportResult()
}

fun interface ArchiveSink {
    fun writeAll(bytes: ByteArray): Boolean
}

data class RestoredSshProfile(
    val profile: SshProfile,
    val connected: Boolean = false,
    val trustVerified: Boolean = false,
    val credentialsRequired: Boolean = true,
) {
    init {
        require(!connected && !trustVerified && credentialsRequired) {
            "imported_profile_must_be_inactive_and_untrusted"
        }
        require(profile.pin == null && profile.savedKeyUri == null && profile.savedKeyName == null) {
            "imported_profile_must_strip_trust_and_key_refs"
        }
    }
}

data class RestoreConflictItem(
    val category: BackupCategory,
    val itemId: String,
    val label: String,
    val reason: String,
    val resolution: String,
)

data class BackupDeviceStore(
    val settings: PortableSettings? = null,
    val sshProfiles: List<SshProfile> = emptyList(),
    val deviceChats: List<PortableChatThread> = emptyList(),
    val autoCleanupEnabled: Boolean = false,
    val deviceLockEnabled: Boolean = true,
)

data class RestorePreview(
    val manifest: BackupManifest,
    val requestedCategories: Set<BackupCategory>,
    val conflictPolicy: RestoreConflictPolicy,
    val settingsToApply: PortableSettings?,
    val profilesToAdd: List<RestoredSshProfile>,
    val chatsToAdd: List<PortableChatThread>,
    val conflicts: List<RestoreConflictItem>,
    val strippedForbiddenFields: List<String>,
    val activeConnectionsStarted: Int = 0,
    val trustGrantsRestored: Int = 0,
    val credentialsRestored: Int = 0,
    val approvalsRestored: Int = 0,
    val autoCleanupGrantsRestored: Int = 0,
)

sealed class RestorePreviewResult {
    data class Ready(val preview: RestorePreview) : RestorePreviewResult()
    data class Rejected(val error: ArchiveError, val messageKey: String) : RestorePreviewResult()
}

sealed class RestoreCommitResult {
    data class Committed(
        val store: BackupDeviceStore,
        val appliedSettings: Boolean,
        val addedProfiles: List<RestoredSshProfile>,
        val addedChats: List<PortableChatThread>,
        val skippedCount: Int,
        val strippedForbiddenFields: List<String>,
    ) : RestoreCommitResult()

    data class Unchanged(
        val store: BackupDeviceStore,
        val reason: String,
    ) : RestoreCommitResult()
}

/**
 * Whole-payload encrypted portable archive codec (FR-042..FR-044, SEC-018, SEC-019).
 *
 * Wire format (fixed 48-byte authenticated prefix + ciphertext + 16-byte GCM tag):
 * - [0..8)   Magic ASCII "MYTHBAK1"
 * - [8..10)  Format version uint16 BE (1)
 * - [10]     Argon2 version uint8 (19 = 0x13)
 * - [11..15) Argon2 memoryKb uint32 BE
 * - [15]     Argon2 iterations uint8
 * - [16]     Argon2 parallelism uint8
 * - [17]     Salt length uint8 (16)
 * - [18]     GCM IV length uint8 (12)
 * - [19]     Reserved flags uint8 (0)
 * - [20..36) Random salt (16 bytes)
 * - [36..48) Random AES-GCM IV (12 bytes)
 * - [48..)   AES-256-GCM ciphertext + 128-bit auth tag (AAD = bytes [0..48))
 *
 * No plaintext manifest metadata is placed outside the encrypted payload.
 */
object MythenArchiveCodec {
    private val MAGIC = "MYTHBAK1".toByteArray(Charsets.US_ASCII)
    const val ARCHIVE_FORMAT_VERSION: Int = 1
    const val PAYLOAD_SCHEMA_VERSION: Int = 1
    private const val FIXED_HEADER_BYTES = 20
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val GCM_TAG_BYTES = 16
    private const val KEY_BYTES = 32
    private const val PREFIX_BYTES = FIXED_HEADER_BYTES + SALT_BYTES + IV_BYTES
    const val MIN_ARCHIVE_BYTES: Int = PREFIX_BYTES + GCM_TAG_BYTES
    const val DEFAULT_MAX_ARCHIVE_BYTES: Int = 16 * 1024 * 1024
    private const val MAX_JSON_DEPTH = 8
    const val MIN_PASSPHRASE_LENGTH: Int = 10

    private val random = SecureRandom()
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    private val ALLOWED_TOP_LEVEL_KEYS = setOf("schemaVersion", "manifest", "settings", "sshProfiles", "deviceChats")
    private val ALLOWED_SETTINGS_KEYS = setOf("locale", "appearance", "sessionLayout", "retentionLimits")
    private val ALLOWED_LIMIT_KEYS = setOf("storeId", "maxAgeDays", "maxTotalBytes", "autoCleanupEnabled", "policyRevision")
    private val ALLOWED_PROFILE_KEYS = setOf("id", "label", "host", "port", "account")
    private val ALLOWED_CHAT_KEYS = setOf("conversationId", "title", "updatedAtMs", "messages")
    private val ALLOWED_MESSAGE_KEYS = setOf("messageId", "role", "text", "recordedAtMs", "complete")
    private val ALLOWED_MANIFEST_KEYS = setOf(
        "archiveId",
        "schemaVersion",
        "createdAtMs",
        "selectedCategories",
        "settingsCount",
        "sshProfilesCount",
        "deviceChatsCount",
        "excludedSummary",
        "sensitiveTextWarning",
    )

    fun isStrongPassphrase(passphrase: CharArray): Boolean {
        if (passphrase.size < MIN_PASSPHRASE_LENGTH) return false
        if (passphrase.all { it.isWhitespace() }) return false
        if (passphrase.distinct().size < 3) return false
        return true
    }

    fun exportArchive(
        input: BackupExportInput,
        passphrase: CharArray,
        createdAtMs: Long = System.currentTimeMillis(),
        kdfParams: Argon2KdfParams = Argon2KdfParams(),
        maxArchiveBytes: Int = DEFAULT_MAX_ARCHIVE_BYTES,
    ): ArchiveExportResult {
        if (input.selectedCategories.isEmpty()) {
            return ArchiveExportResult.Failed(ArchiveError.EMPTY_CATEGORY_SELECTION, "empty_category_selection")
        }
        if (!isStrongPassphrase(passphrase)) {
            return ArchiveExportResult.Failed(ArchiveError.WEAK_PASSPHRASE, "weak_passphrase")
        }

        val orderedCategories = BackupCategory.entries.filter { it in input.selectedCategories }
        val excluded = mutableListOf(
            "credentials",
            "private_keys",
            "passphrases",
            "saved_key_refs",
            "host_pins",
            "bot_tokens",
            "session_handles",
            "automation_grants",
            "lock_bypass",
            "pending_approvals",
        )

        val portableSettings = if (BackupCategory.SETTINGS in input.selectedCategories) {
            (input.settings ?: PortableSettings()).sanitized()
        } else {
            null
        }
        val portableProfiles = if (BackupCategory.SSH_PROFILES in input.selectedCategories) {
            input.sshProfiles.map { it.toPortable() }
        } else {
            null
        }
        val filteredChats = if (BackupCategory.DEVICE_CHATS in input.selectedCategories) {
            val nonDevice = input.chats.count { it.historyMode != ChatHistoryMode.DEVICE_ONLY }
            if (nonDevice > 0) excluded.add("non_device_chats")
            input.chats
                .filter { it.historyMode == ChatHistoryMode.DEVICE_ONLY }
                .map { it.thread }
        } else {
            null
        }

        val manifest = BackupManifest(
            archiveId = UUID.randomUUID().toString(),
            schemaVersion = PAYLOAD_SCHEMA_VERSION,
            createdAtMs = createdAtMs,
            selectedCategories = orderedCategories,
            settingsCount = if (portableSettings != null) 1 else 0,
            sshProfilesCount = portableProfiles?.size ?: 0,
            deviceChatsCount = filteredChats?.size ?: 0,
            excludedSummary = excluded,
            sensitiveTextWarning = BackupCategory.DEVICE_CHATS in input.selectedCategories,
        )

        val payload = PortableArchivePayload(
            schemaVersion = PAYLOAD_SCHEMA_VERSION,
            manifest = manifest,
            settings = portableSettings,
            sshProfiles = portableProfiles,
            deviceChats = filteredChats,
        )

        val plaintextBytes = try {
            json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        } catch (_: Exception) {
            return ArchiveExportResult.Failed(ArchiveError.CORRUPT_PAYLOAD, "export_encoding_failed")
        }

        if (plaintextBytes.size.toLong() + PREFIX_BYTES + GCM_TAG_BYTES > maxArchiveBytes.toLong()) {
            plaintextBytes.fill(0)
            return ArchiveExportResult.Failed(ArchiveError.OVERSIZED_INPUT, "archive_exceeds_limit")
        }

        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val header = encodeHeader(kdfParams)
        val prefix = ByteArray(PREFIX_BYTES)
        System.arraycopy(header, 0, prefix, 0, FIXED_HEADER_BYTES)
        System.arraycopy(salt, 0, prefix, FIXED_HEADER_BYTES, SALT_BYTES)
        System.arraycopy(iv, 0, prefix, FIXED_HEADER_BYTES + SALT_BYTES, IV_BYTES)

        val key = deriveKeyArgon2id(passphrase, salt, kdfParams)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(prefix)
            val ciphertext = cipher.doFinal(plaintextBytes)
            val output = ByteArray(PREFIX_BYTES + ciphertext.size)
            System.arraycopy(prefix, 0, output, 0, PREFIX_BYTES)
            System.arraycopy(ciphertext, 0, output, PREFIX_BYTES, ciphertext.size)
            if (output.size > maxArchiveBytes) {
                ArchiveExportResult.Failed(ArchiveError.OVERSIZED_INPUT, "archive_exceeds_limit")
            } else {
                ArchiveExportResult.Success(output, manifest)
            }
        } catch (_: Exception) {
            ArchiveExportResult.Failed(ArchiveError.WRITE_FAILED, "encryption_failed")
        } finally {
            key.fill(0)
            plaintextBytes.fill(0)
        }
    }

    fun exportToSink(
        input: BackupExportInput,
        passphrase: CharArray,
        sink: ArchiveSink,
        createdAtMs: Long = System.currentTimeMillis(),
        kdfParams: Argon2KdfParams = Argon2KdfParams(),
        maxArchiveBytes: Int = DEFAULT_MAX_ARCHIVE_BYTES,
    ): ArchiveExportResult {
        val result = exportArchive(input, passphrase, createdAtMs, kdfParams, maxArchiveBytes)
        if (result !is ArchiveExportResult.Success) return result
        val written = try {
            sink.writeAll(result.bytes)
        } catch (_: Exception) {
            false
        }
        return if (written) {
            result
        } else {
            ArchiveExportResult.Failed(
                error = ArchiveError.WRITE_FAILED,
                messageKey = "partial_export_failed",
                partialFileMayExist = true,
            )
        }
    }

    /**
     * Encrypts arbitrary JSON plaintext using the exact same wire format.
     * Useful for testing strict sanitizer stripping against crafted untrusted archives.
     */
    internal fun encryptRawPayloadForTest(
        rawJson: String,
        passphrase: CharArray,
        kdfParams: Argon2KdfParams,
    ): ByteArray {
        val plaintextBytes = rawJson.toByteArray(Charsets.UTF_8)
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val header = encodeHeader(kdfParams)
        val prefix = ByteArray(PREFIX_BYTES)
        System.arraycopy(header, 0, prefix, 0, FIXED_HEADER_BYTES)
        System.arraycopy(salt, 0, prefix, FIXED_HEADER_BYTES, SALT_BYTES)
        System.arraycopy(iv, 0, prefix, FIXED_HEADER_BYTES + SALT_BYTES, IV_BYTES)
        val key = deriveKeyArgon2id(passphrase, salt, kdfParams)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(prefix)
            val ciphertext = cipher.doFinal(plaintextBytes)
            ByteArray(PREFIX_BYTES + ciphertext.size).also { out ->
                System.arraycopy(prefix, 0, out, 0, PREFIX_BYTES)
                System.arraycopy(ciphertext, 0, out, PREFIX_BYTES, ciphertext.size)
            }
        } finally {
            key.fill(0)
            plaintextBytes.fill(0)
        }
    }

    fun previewRestore(
        archiveBytes: ByteArray,
        passphrase: CharArray,
        requestedCategories: Set<BackupCategory>? = null,
        existingStore: BackupDeviceStore = BackupDeviceStore(),
        conflictPolicy: RestoreConflictPolicy = RestoreConflictPolicy.KEEP_EXISTING,
        maxArchiveBytes: Int = DEFAULT_MAX_ARCHIVE_BYTES,
    ): RestorePreviewResult {
        if (archiveBytes.size > maxArchiveBytes) {
            return RestorePreviewResult.Rejected(ArchiveError.OVERSIZED_INPUT, "archive_too_large")
        }
        if (archiveBytes.size < MIN_ARCHIVE_BYTES) {
            return RestorePreviewResult.Rejected(ArchiveError.TRUNCATED_ARCHIVE, "archive_truncated")
        }
        if (passphrase.isEmpty() || passphrase.all { it.isWhitespace() }) {
            return RestorePreviewResult.Rejected(ArchiveError.AUTHENTICATION_FAILED, "archive_unlock_failed")
        }

        // Validate fixed header before key derivation to reject malformed/unsupported files safely.
        for (i in MAGIC.indices) {
            if (archiveBytes[i] != MAGIC[i]) {
                return RestorePreviewResult.Rejected(ArchiveError.INVALID_MAGIC, "invalid_archive_format")
            }
        }
        val formatVersion = readUInt16BE(archiveBytes, 8)
        if (formatVersion != ARCHIVE_FORMAT_VERSION) {
            return RestorePreviewResult.Rejected(ArchiveError.UNSUPPORTED_VERSION, "unsupported_archive_version")
        }
        val argonVersion = archiveBytes[10].toInt() and 0xFF
        val memoryKb = readInt32BE(archiveBytes, 11)
        val iterations = archiveBytes[15].toInt() and 0xFF
        val parallelism = archiveBytes[16].toInt() and 0xFF
        val saltLen = archiveBytes[17].toInt() and 0xFF
        val ivLen = archiveBytes[18].toInt() and 0xFF
        val flags = archiveBytes[19].toInt() and 0xFF
        if (flags != 0 || saltLen != SALT_BYTES || ivLen != IV_BYTES) {
            return RestorePreviewResult.Rejected(ArchiveError.INVALID_KDF_PARAMS, "invalid_archive_header")
        }
        val kdfParams = try {
            Argon2KdfParams(
                version = argonVersion,
                memoryKb = memoryKb,
                iterations = iterations,
                parallelism = parallelism,
            )
        } catch (_: IllegalArgumentException) {
            return RestorePreviewResult.Rejected(ArchiveError.INVALID_KDF_PARAMS, "invalid_kdf_parameters")
        }

        val prefix = archiveBytes.copyOfRange(0, PREFIX_BYTES)
        val salt = archiveBytes.copyOfRange(FIXED_HEADER_BYTES, FIXED_HEADER_BYTES + SALT_BYTES)
        val iv = archiveBytes.copyOfRange(FIXED_HEADER_BYTES + SALT_BYTES, PREFIX_BYTES)
        val ciphertext = archiveBytes.copyOfRange(PREFIX_BYTES, archiveBytes.size)

        val key = deriveKeyArgon2id(passphrase, salt, kdfParams)
        val decryptedBytes = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(prefix)
            cipher.doFinal(ciphertext)
        } catch (_: AEADBadTagException) {
            return RestorePreviewResult.Rejected(ArchiveError.AUTHENTICATION_FAILED, "archive_unlock_failed")
        } catch (_: Exception) {
            return RestorePreviewResult.Rejected(ArchiveError.AUTHENTICATION_FAILED, "archive_unlock_failed")
        } finally {
            key.fill(0)
        }

        return try {
            val rawJson = decodeUtf8Strict(decryptedBytes)
                ?: return RestorePreviewResult.Rejected(ArchiveError.CORRUPT_PAYLOAD, "invalid_payload_utf8")
            parseAndBuildPreview(
                rawJson = rawJson,
                requestedCategories = requestedCategories,
                existingStore = existingStore,
                conflictPolicy = conflictPolicy,
            )
        } finally {
            decryptedBytes.fill(0)
        }
    }

    fun commitRestore(
        existingStore: BackupDeviceStore,
        preview: RestorePreview,
        userConfirmed: Boolean,
        interruptedBeforeCommit: Boolean = false,
    ): RestoreCommitResult {
        if (!userConfirmed) {
            return RestoreCommitResult.Unchanged(existingStore, "restore_cancelled")
        }
        if (interruptedBeforeCommit) {
            return RestoreCommitResult.Unchanged(existingStore, "restore_interrupted")
        }

        val nextSettings = if (preview.settingsToApply != null) {
            preview.settingsToApply.sanitized()
        } else {
            existingStore.settings
        }

        // Preserve existing profiles untouched (including their pins and key refs).
        val mergedProfiles = existingStore.sshProfiles.toMutableList()
        val addedProfiles = mutableListOf<RestoredSshProfile>()
        for (restored in preview.profilesToAdd) {
            if (mergedProfiles.none { it.id == restored.profile.id } &&
                mergedProfiles.none { it.target == restored.profile.target }
            ) {
                mergedProfiles.add(restored.profile)
                addedProfiles.add(restored)
            }
        }

        val mergedChats = existingStore.deviceChats.toMutableList()
        val addedChats = mutableListOf<PortableChatThread>()
        for (chat in preview.chatsToAdd) {
            if (mergedChats.none { it.conversationId == chat.conversationId }) {
                mergedChats.add(chat)
                addedChats.add(chat)
            }
        }

        val updatedStore = existingStore.copy(
            settings = nextSettings,
            sshProfiles = mergedProfiles,
            deviceChats = mergedChats,
            // Never restore automatic cleanup grants or disable device lock on import.
            autoCleanupEnabled = false,
            deviceLockEnabled = existingStore.deviceLockEnabled,
        )

        return RestoreCommitResult.Committed(
            store = updatedStore,
            appliedSettings = preview.settingsToApply != null,
            addedProfiles = addedProfiles,
            addedChats = addedChats,
            skippedCount = preview.conflicts.count { it.resolution != "IMPORT_COPY" },
            strippedForbiddenFields = preview.strippedForbiddenFields,
        )
    }

    private fun parseAndBuildPreview(
        rawJson: String,
        requestedCategories: Set<BackupCategory>?,
        existingStore: BackupDeviceStore,
        conflictPolicy: RestoreConflictPolicy,
    ): RestorePreviewResult {
        val rootElement = try {
            json.parseToJsonElement(rawJson)
        } catch (_: Exception) {
            return RestorePreviewResult.Rejected(ArchiveError.CORRUPT_PAYLOAD, "invalid_payload_json")
        }
        if (exceedsDepth(rootElement, 0)) {
            return RestorePreviewResult.Rejected(ArchiveError.FORBIDDEN_STRUCTURE, "payload_too_deep")
        }
        val root = rootElement as? JsonObject
            ?: return RestorePreviewResult.Rejected(ArchiveError.CORRUPT_PAYLOAD, "payload_not_object")

        val strippedFields = linkedSetOf<String>()
        recordStrippedKeys(root, ALLOWED_TOP_LEVEL_KEYS, "root", strippedFields)

        val schemaVersion = (root["schemaVersion"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
            ?: return RestorePreviewResult.Rejected(ArchiveError.UNSUPPORTED_VERSION, "missing_schema_version")
        if (schemaVersion != PAYLOAD_SCHEMA_VERSION) {
            return RestorePreviewResult.Rejected(ArchiveError.UNSUPPORTED_VERSION, "unsupported_payload_version")
        }

        val manifestObj = root["manifest"] as? JsonObject
            ?: return RestorePreviewResult.Rejected(ArchiveError.CORRUPT_PAYLOAD, "missing_manifest")
        recordStrippedKeys(manifestObj, ALLOWED_MANIFEST_KEYS, "manifest", strippedFields)
        val manifest = parseManifest(manifestObj)
            ?: return RestorePreviewResult.Rejected(ArchiveError.CORRUPT_PAYLOAD, "invalid_manifest")
        if (manifest.schemaVersion != PAYLOAD_SCHEMA_VERSION || manifest.selectedCategories.isEmpty()) {
            return RestorePreviewResult.Rejected(ArchiveError.EMPTY_CATEGORY_SELECTION, "invalid_manifest_categories")
        }

        val available = manifest.selectedCategories.toSet()
        // A selected subset must not hide a malformed category or an incorrect manifest count.
        val settings = if (BackupCategory.SETTINGS in available) {
            val obj = root["settings"] as? JsonObject
                ?: return RestorePreviewResult.Rejected(ArchiveError.CORRUPT_PAYLOAD, "missing_settings_category")
            recordStrippedKeys(obj, ALLOWED_SETTINGS_KEYS, "settings", strippedFields)
            parseSettings(obj, strippedFields)
                ?: return RestorePreviewResult.Rejected(ArchiveError.CORRUPT_PAYLOAD, "invalid_settings_category")
        } else null
        val profiles = if (BackupCategory.SSH_PROFILES in available) {
            (root["sshProfiles"] as? JsonArray)?.let { parseProfiles(it, strippedFields) }
                ?: return RestorePreviewResult.Rejected(ArchiveError.CORRUPT_PAYLOAD, "invalid_ssh_profiles_category")
        } else emptyList()
        val chats = if (BackupCategory.DEVICE_CHATS in available) {
            (root["deviceChats"] as? JsonArray)?.let { parseChats(it, strippedFields) }
                ?: return RestorePreviewResult.Rejected(ArchiveError.CORRUPT_PAYLOAD, "invalid_device_chats_category")
        } else emptyList()
        if (manifest.settingsCount != (if (settings != null) 1 else 0) ||
            manifest.sshProfilesCount != profiles.size || manifest.deviceChatsCount != chats.size ||
            (settings == null && root["settings"]?.let { it !is kotlinx.serialization.json.JsonNull } == true) ||
            (BackupCategory.SSH_PROFILES !in available && root["sshProfiles"]?.let { it !is kotlinx.serialization.json.JsonNull } == true) ||
            (BackupCategory.DEVICE_CHATS !in available && root["deviceChats"]?.let { it !is kotlinx.serialization.json.JsonNull } == true)
        ) return RestorePreviewResult.Rejected(ArchiveError.CORRUPT_PAYLOAD, "manifest_mismatch")
        val effectiveCategories = if (requestedCategories == null) {
            available
        } else {
            requestedCategories intersect available
        }
        if (effectiveCategories.isEmpty()) {
            return RestorePreviewResult.Rejected(ArchiveError.EMPTY_CATEGORY_SELECTION, "no_matching_categories")
        }

        val conflicts = mutableListOf<RestoreConflictItem>()

        // 1. Settings (strict allowlist; never restores automation consent or lock bypass).
        var settingsToApply: PortableSettings? = null
        if (BackupCategory.SETTINGS in effectiveCategories && settings != null) {
            val parsedSettings = settings

            val existing = existingStore.settings
            if (existing == null) {
                settingsToApply = parsedSettings
            } else if (existing.sanitized() == parsedSettings) {
                conflicts.add(
                    RestoreConflictItem(
                        category = BackupCategory.SETTINGS,
                        itemId = "settings",
                        label = "settings",
                        reason = "identical",
                        resolution = "SKIP_IDENTICAL",
                    ),
                )
            } else {
                when (conflictPolicy) {
                    RestoreConflictPolicy.KEEP_EXISTING,
                    RestoreConflictPolicy.SKIP_IDENTICAL,
                    -> conflicts.add(
                        RestoreConflictItem(
                            category = BackupCategory.SETTINGS,
                            itemId = "settings",
                            label = "settings",
                            reason = "existing_preserved",
                            resolution = conflictPolicy.name,
                        ),
                    )
                    RestoreConflictPolicy.IMPORT_COPY -> {
                        settingsToApply = parsedSettings
                        conflicts.add(
                            RestoreConflictItem(
                                category = BackupCategory.SETTINGS,
                                itemId = "settings",
                                label = "settings",
                                reason = "overwritten_by_explicit_copy",
                                resolution = "IMPORT_COPY",
                            ),
                        )
                    }
                }
            }
        }

        // 2. SSH profiles (always restored inactive, unpinned, with zero key references).
        val profilesToAdd = mutableListOf<RestoredSshProfile>()
        if (BackupCategory.SSH_PROFILES in effectiveCategories) {

            val usedIds = existingStore.sshProfiles.map { it.id }.toMutableSet()
            val usedTargets = existingStore.sshProfiles.map { it.target }.toMutableSet()
            val existingById = existingStore.sshProfiles.associateBy { it.id }

            for (incoming in profiles) {
                val inactiveProfile = incoming.toInactiveSshProfile()
                val sameId = existingById[inactiveProfile.id]
                val targetExists = inactiveProfile.target in usedTargets
                val labelExists = existingStore.sshProfiles.any { it.label == inactiveProfile.label }

                if (sameId == null && !targetExists && !labelExists) {
                    usedIds.add(inactiveProfile.id)
                    usedTargets.add(inactiveProfile.target)
                    profilesToAdd.add(RestoredSshProfile(inactiveProfile))
                } else {
                    val identical = sameId != null &&
                        sameId.label == inactiveProfile.label &&
                        sameId.target == inactiveProfile.target
                    when (conflictPolicy) {
                        RestoreConflictPolicy.KEEP_EXISTING -> conflicts.add(
                            RestoreConflictItem(
                                category = BackupCategory.SSH_PROFILES,
                                itemId = inactiveProfile.id,
                                label = inactiveProfile.label,
                                reason = if (identical) "identical" else "profile_collision",
                                resolution = "KEEP_EXISTING",
                            ),
                        )
                        RestoreConflictPolicy.SKIP_IDENTICAL -> conflicts.add(
                            RestoreConflictItem(
                                category = BackupCategory.SSH_PROFILES,
                                itemId = inactiveProfile.id,
                                label = inactiveProfile.label,
                                reason = if (identical) "identical" else "profile_collision",
                                resolution = if (identical) "SKIP_IDENTICAL" else "KEEP_EXISTING",
                            ),
                        )
                        RestoreConflictPolicy.IMPORT_COPY -> {
                            if (targetExists) {
                                // ProfileCatalog requires unique (host, port, account); keep existing target safely.
                                conflicts.add(
                                    RestoreConflictItem(
                                        category = BackupCategory.SSH_PROFILES,
                                        itemId = inactiveProfile.id,
                                        label = inactiveProfile.label,
                                        reason = "target_exists_preserved",
                                        resolution = "KEEP_EXISTING",
                                    ),
                                )
                            } else {
                                val newId = UUID.randomUUID().toString()
                                val copyLabel = appendCopySuffix(inactiveProfile.label, 64)
                                val copied = inactiveProfile.copy(
                                    id = newId,
                                    label = copyLabel,
                                    pin = null,
                                    savedKeyUri = null,
                                    savedKeyName = null,
                                )
                                usedIds.add(newId)
                                usedTargets.add(copied.target)
                                profilesToAdd.add(RestoredSshProfile(copied))
                                conflicts.add(
                                    RestoreConflictItem(
                                        category = BackupCategory.SSH_PROFILES,
                                        itemId = inactiveProfile.id,
                                        label = copyLabel,
                                        reason = "imported_as_copy",
                                        resolution = "IMPORT_COPY",
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Device-only Chat history.
        val chatsToAdd = mutableListOf<PortableChatThread>()
        if (BackupCategory.DEVICE_CHATS in effectiveCategories) {

            val existingById = existingStore.deviceChats.associateBy { it.conversationId }
            val usedChatIds = existingStore.deviceChats.map { it.conversationId }.toMutableSet()

            for (incoming in chats) {
                val existing = existingById[incoming.conversationId]
                if (existing == null && incoming.conversationId !in usedChatIds) {
                    usedChatIds.add(incoming.conversationId)
                    chatsToAdd.add(incoming)
                } else {
                    val identical = existing != null && existing.title == incoming.title && existing.messages == incoming.messages
                    when (conflictPolicy) {
                        RestoreConflictPolicy.KEEP_EXISTING -> conflicts.add(
                            RestoreConflictItem(
                                category = BackupCategory.DEVICE_CHATS,
                                itemId = incoming.conversationId,
                                label = incoming.title,
                                reason = if (identical) "identical" else "chat_collision",
                                resolution = "KEEP_EXISTING",
                            ),
                        )
                        RestoreConflictPolicy.SKIP_IDENTICAL -> conflicts.add(
                            RestoreConflictItem(
                                category = BackupCategory.DEVICE_CHATS,
                                itemId = incoming.conversationId,
                                label = incoming.title,
                                reason = if (identical) "identical" else "chat_collision",
                                resolution = if (identical) "SKIP_IDENTICAL" else "KEEP_EXISTING",
                            ),
                        )
                        RestoreConflictPolicy.IMPORT_COPY -> {
                            val newId = generateUniqueCopyId(incoming.conversationId, usedChatIds)
                            val copyTitle = appendCopySuffix(incoming.title, 128)
                            usedChatIds.add(newId)
                            chatsToAdd.add(incoming.copy(conversationId = newId, title = copyTitle))
                            conflicts.add(
                                RestoreConflictItem(
                                    category = BackupCategory.DEVICE_CHATS,
                                    itemId = incoming.conversationId,
                                    label = copyTitle,
                                    reason = "imported_as_copy",
                                    resolution = "IMPORT_COPY",
                                ),
                            )
                        }
                    }
                }
            }
        }

        return RestorePreviewResult.Ready(
            RestorePreview(
                manifest = manifest,
                requestedCategories = effectiveCategories,
                conflictPolicy = conflictPolicy,
                settingsToApply = settingsToApply,
                profilesToAdd = profilesToAdd,
                chatsToAdd = chatsToAdd,
                conflicts = conflicts,
                strippedForbiddenFields = strippedFields.toList(),
            ),
        )
    }

    private fun parseManifest(obj: JsonObject): BackupManifest? {
        val archiveId = obj.str("archiveId") ?: return null
        val schemaVersion = obj.int("schemaVersion") ?: return null
        val createdAtMs = obj.long("createdAtMs") ?: return null
        val catArr = obj["selectedCategories"] as? JsonArray ?: return null
        val categories = catArr.map { el ->
            val raw = (el as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
            BackupCategory.entries.firstOrNull { it.name == raw } ?: return null
        }.distinct()
        if (categories.size != catArr.size) return null
        val settingsCount = obj.int("settingsCount") ?: return null
        val sshProfilesCount = obj.int("sshProfilesCount") ?: return null
        val deviceChatsCount = obj.int("deviceChatsCount") ?: return null
        val excludedArr = obj["excludedSummary"] as? JsonArray ?: return null
        val excluded = excludedArr.map { el ->
            (el as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
        }
        val warning = obj.bool("sensitiveTextWarning") ?: return null
        if (settingsCount < 0 || sshProfilesCount < 0 || deviceChatsCount < 0 || createdAtMs < 0L) return null
        return BackupManifest(
            archiveId = archiveId,
            schemaVersion = schemaVersion,
            createdAtMs = createdAtMs,
            selectedCategories = categories,
            settingsCount = settingsCount,
            sshProfilesCount = sshProfilesCount,
            deviceChatsCount = deviceChatsCount,
            excludedSummary = excluded,
            sensitiveTextWarning = warning,
        )
    }

    private fun parseSettings(obj: JsonObject, strippedFields: MutableSet<String>): PortableSettings? {
        val locale = obj.str("locale") ?: "SYSTEM"
        val appearance = obj.str("appearance") ?: "SYSTEM"
        val sessionLayout = obj.str("sessionLayout") ?: "GROUPED_PANEL"
        val limitsEl = obj["retentionLimits"]
        val limits = if (limitsEl == null) {
            emptyList()
        } else {
            val arr = limitsEl as? JsonArray ?: return null
            arr.map { el ->
                val limObj = el as? JsonObject ?: return null
                recordStrippedKeys(limObj, ALLOWED_LIMIT_KEYS, "settings.retentionLimits", strippedFields)
                val storeId = limObj.str("storeId") ?: return null
                val maxAgeDays = limObj.optionalInt("maxAgeDays")
                val maxTotalBytes = limObj.optionalLong("maxTotalBytes")
                val autoFlag = limObj.optionalBool("autoCleanupEnabled")
                if (autoFlag == true) {
                    strippedFields.add("settings.retentionLimits.autoCleanupEnabled")
                }
                val rev = limObj.optionalInt("policyRevision") ?: 1
                try {
                    RetentionPolicy(
                        storeId = storeId,
                        maxAgeDays = maxAgeDays,
                        maxTotalBytes = maxTotalBytes,
                        // Automation consent NEVER restores enabled.
                        autoCleanupEnabled = false,
                        policyRevision = rev.coerceAtLeast(1),
                    )
                } catch (_: IllegalArgumentException) {
                    return null
                }
            }
        }
        return PortableSettings(
            locale = locale,
            appearance = appearance,
            sessionLayout = sessionLayout,
            retentionLimits = limits,
        ).sanitized()
    }

    private fun parseProfiles(arr: JsonArray, strippedFields: MutableSet<String>): List<PortableSshProfile>? {
        val result = mutableListOf<PortableSshProfile>()
        for (el in arr) {
            val obj = el as? JsonObject ?: return null
            recordStrippedKeys(obj, ALLOWED_PROFILE_KEYS, "sshProfiles", strippedFields)
            val id = obj.str("id") ?: return null
            val label = obj.str("label") ?: return null
            val host = obj.str("host") ?: return null
            val port = obj.int("port") ?: return null
            val account = obj.str("account") ?: return null
            try {
                result.add(PortableSshProfile(id = id, label = label, host = host, port = port, account = account))
            } catch (_: IllegalArgumentException) {
                return null
            }
        }
        return if (result.distinctBy { it.id }.size == result.size) result else null
    }

    private fun parseChats(arr: JsonArray, strippedFields: MutableSet<String>): List<PortableChatThread>? {
        val result = mutableListOf<PortableChatThread>()
        for (el in arr) {
            val obj = el as? JsonObject ?: return null
            recordStrippedKeys(obj, ALLOWED_CHAT_KEYS, "deviceChats", strippedFields)
            val id = obj.str("conversationId") ?: return null
            val title = obj.str("title") ?: return null
            val updatedAtMs = obj.long("updatedAtMs") ?: return null
            val msgArr = obj["messages"] as? JsonArray ?: return null
            val messages = mutableListOf<PortableChatMessage>()
            for (msgEl in msgArr) {
                val msgObj = msgEl as? JsonObject ?: return null
                recordStrippedKeys(msgObj, ALLOWED_MESSAGE_KEYS, "deviceChats.messages", strippedFields)
                val msgId = msgObj.str("messageId") ?: return null
                val role = msgObj.str("role") ?: return null
                val text = msgObj.strAllowEmpty("text") ?: return null
                val recordedAtMs = msgObj.long("recordedAtMs") ?: return null
                val complete = msgObj.optionalBool("complete") ?: true
                try {
                    messages.add(PortableChatMessage(msgId, role, text, recordedAtMs, complete))
                } catch (_: IllegalArgumentException) {
                    return null
                }
            }
            try {
                result.add(PortableChatThread(id, title, updatedAtMs, messages))
            } catch (_: IllegalArgumentException) {
                return null
            }
        }
        return if (result.distinctBy { it.conversationId }.size == result.size) result else null
    }

    private fun recordStrippedKeys(
        obj: JsonObject,
        allowed: Set<String>,
        path: String,
        out: MutableSet<String>,
    ) {
        for (key in obj.keys) {
            if (key !in allowed) {
                out.add("$path.$key")
            }
        }
    }

    private fun exceedsDepth(element: JsonElement, depth: Int): Boolean {
        if (depth > MAX_JSON_DEPTH) return true
        return when (element) {
            is JsonObject -> element.values.any { exceedsDepth(it, depth + 1) }
            is JsonArray -> element.any { exceedsDepth(it, depth + 1) }
            is JsonPrimitive -> false
        }
    }

    private fun encodeHeader(kdf: Argon2KdfParams): ByteArray {
        val buf = ByteBuffer.allocate(FIXED_HEADER_BYTES)
        buf.put(MAGIC)
        buf.putShort(ARCHIVE_FORMAT_VERSION.toShort())
        buf.put(kdf.version.toByte())
        buf.putInt(kdf.memoryKb)
        buf.put(kdf.iterations.toByte())
        buf.put(kdf.parallelism.toByte())
        buf.put(SALT_BYTES.toByte())
        buf.put(IV_BYTES.toByte())
        buf.put(0.toByte())
        return buf.array()
    }

    private fun deriveKeyArgon2id(
        passphrase: CharArray,
        salt: ByteArray,
        params: Argon2KdfParams,
    ): ByteArray {
        val passBytes = encodeUtf8Chars(passphrase)
        return try {
            val argonParams = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(params.version)
                .withSalt(salt)
                .withMemoryAsKB(params.memoryKb)
                .withIterations(params.iterations)
                .withParallelism(params.parallelism)
                .build()
            val generator = Argon2BytesGenerator()
            generator.init(argonParams)
            val key = ByteArray(KEY_BYTES)
            generator.generateBytes(passBytes, key)
            key
        } finally {
            passBytes.fill(0)
        }
    }

    private fun encodeUtf8Chars(chars: CharArray): ByteArray {
        val charBuf = CharBuffer.wrap(chars)
        val byteBuf = Charsets.UTF_8.newEncoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
            .encode(charBuf)
        val out = ByteArray(byteBuf.remaining())
        byteBuf.get(out)
        if (byteBuf.hasArray()) byteBuf.array().fill(0)
        return out
    }

    private fun decodeUtf8Strict(bytes: ByteArray): String? {
        if (bytes.isEmpty()) return null
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (_: CharacterCodingException) {
            null
        }
    }

    private fun readUInt16BE(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)
    }

    private fun readInt32BE(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }

    private fun appendCopySuffix(base: String, maxLen: Int): String {
        val suffix = " (copy)"
        return if (base.length + suffix.length <= maxLen) {
            base + suffix
        } else {
            base.take(maxLen - suffix.length) + suffix
        }
    }

    private fun generateUniqueCopyId(baseId: String, existing: Set<String>): String {
        var idx = 1
        while (true) {
            val candidate = "${baseId.take(115)}-copy-$idx"
            if (candidate !in existing) return candidate
            idx++
        }
    }

    private fun JsonObject.str(key: String): String? {
        val p = this[key] as? JsonPrimitive ?: return null
        if (!p.isString) return null
        return p.contentOrNull?.takeIf { it.isNotBlank() }
    }

    private fun JsonObject.strAllowEmpty(key: String): String? {
        val p = this[key] as? JsonPrimitive ?: return null
        if (!p.isString) return null
        return p.contentOrNull
    }

    private fun JsonObject.int(key: String): Int? {
        val p = this[key] as? JsonPrimitive ?: return null
        if (p.isString) return null
        return p.intOrNull
    }

    private fun JsonObject.optionalInt(key: String): Int? {
        val el = this[key] ?: return null
        val p = el as? JsonPrimitive ?: return null
        if (p.isString) return null
        return p.intOrNull
    }

    private fun JsonObject.long(key: String): Long? {
        val p = this[key] as? JsonPrimitive ?: return null
        if (p.isString) return null
        return p.longOrNull
    }

    private fun JsonObject.optionalLong(key: String): Long? {
        val el = this[key] ?: return null
        val p = el as? JsonPrimitive ?: return null
        if (p.isString) return null
        return p.longOrNull
    }

    private fun JsonObject.bool(key: String): Boolean? {
        val p = this[key] as? JsonPrimitive ?: return null
        if (p.isString) return null
        return p.booleanOrNull
    }

    private fun JsonObject.optionalBool(key: String): Boolean? {
        val el = this[key] ?: return null
        val p = el as? JsonPrimitive ?: return null
        if (p.isString) return null
        return p.booleanOrNull
    }
}
