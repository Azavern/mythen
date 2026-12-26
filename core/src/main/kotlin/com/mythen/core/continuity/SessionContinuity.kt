package com.mythen.core.continuity

import com.mythen.core.ProtectedStorage
import com.mythen.core.RedactedEvent
import com.mythen.core.StorageReadResult
import com.mythen.core.ssh.SshConnection
import com.mythen.core.ssh.SshFailure
import com.mythen.core.ssh.SshProblem
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

const val CONTINUITY_SCHEMA_VERSION = 1

@Serializable
enum class SessionKind {
    TERMINAL,
    AGENT,
}

enum class TransportState {
    OFFLINE,
    CONNECTING,
    TRUSTED,
    AUTHENTICATED,
    BROKEN,
}

@Serializable
enum class ProcessLifetimeMode {
    PERSISTENT,
    TEMPORARY,
}

enum class ProcessState {
    STARTING,
    LIVE,
    ENDED,
    UNKNOWN,
    REBOOT_INVALIDATED,
}

enum class TaskStatus {
    IDLE,
    RUNNING,
    WAITING_INPUT,
    COMPLETED,
    FAILED,
    CANCELLED,
    UNKNOWN,
}

enum class ControllerRole {
    WRITER,
    READ_ONLY,
    RELINQUISHED,
    SUSPENDED_AMBIGUOUS,
}

enum class DeliveryState {
    DRAFT,
    DISPATCHED_UNKNOWN,
    CONFIRMED,
    UNSENT,
    REJECTED_STALE,
    REJECTED_READ_ONLY,
    REJECTED_EXPIRED,
    REJECTED_POLICY,
    REJECTED_LOCKED,
}

enum class DeliveryFault {
    NONE,
    BEFORE_DISPATCH,
    AFTER_DISPATCH,
}

enum class ApprovalDecisionKind {
    ALLOW,
    DENY,
}

enum class ReattachOutcome {
    REATTACHED_WRITER,
    CONTROLLER_CHANGED_READ_ONLY,
    LOCKED,
    HOST_PIN_MISMATCH,
    IDENTITY_MISMATCH,
    POLICY_REVOKED,
    HOST_REBOOTED,
    PROCESS_ENDED,
    NOT_FOUND,
}

enum class ControllerTransferOutcome {
    TRANSFERRED,
    RELEASED_PENDING_CLAIM,
    REFUSED_NOT_CONTROLLER,
    REFUSED_NOT_IDLE,
    REFUSED_PENDING_APPROVAL,
    REFUSED_UNCERTAIN_DELIVERY,
    REFUSED_UNSUPPORTED,
    REFUSED_NOT_RELEASED,
    REFUSED_LOCKED,
    REFUSED_DISCONNECTED,
    REFUSED_STALE_OBSERVATION,
    REFUSED_EPOCH_MISMATCH,
    REFUSED_NOT_FOUND,
}

enum class StopOutcome {
    CONFIRMED_STOPPED,
    UNKNOWN_STOP,
    ALREADY_ENDED,
    REFUSED_READ_ONLY,
    REFUSED_LOCKED,
    REFUSED_STALE_OR_UNVERIFIED,
    REFUSED_REBOOTED,
    REFUSED_NOT_FOUND,
    REFUSED_REMOTE,
}

private fun requireCleanIdentifier(value: String, fieldName: String, maxLen: Int = 128) {
    require(value.isNotBlank() && value.length <= maxLen) { "$fieldName must be 1..$maxLen non-blank chars" }
    require(value.none { it.isISOControl() || it.category == CharCategory.FORMAT }) {
        "$fieldName must not contain control characters"
    }
}

@Serializable
data class ContinuitySessionIdentity(
    val sessionId: String,
    val profileId: String,
    val hostLabel: String,
    val hostFingerprint: String,
    val account: String,
    val workspace: String,
    val principal: String,
    val remoteInstanceId: String,
    val hostBootId: String,
    val hostEpoch: Int = 1,
    val controllerId: String,
    val controllerEpoch: Int = 1,
    val policyRevision: Int = 1,
    val kind: SessionKind,
    val displayLabel: String,
    val supportsControllerTransfer: Boolean = false,
) {
    init {
        requireCleanIdentifier(sessionId, "sessionId")
        requireCleanIdentifier(profileId, "profileId")
        requireCleanIdentifier(hostLabel, "hostLabel", 64)
        requireCleanIdentifier(hostFingerprint, "hostFingerprint", 128)
        requireCleanIdentifier(account, "account", 64)
        requireCleanIdentifier(workspace, "workspace", 256)
        requireCleanIdentifier(principal, "principal", 128)
        requireCleanIdentifier(remoteInstanceId, "remoteInstanceId", 128)
        requireCleanIdentifier(hostBootId, "hostBootId", 64)
        requireCleanIdentifier(controllerId, "controllerId", 128)
        requireCleanIdentifier(displayLabel, "displayLabel", 64)
        require(hostEpoch >= 1) { "hostEpoch must be >= 1" }
        require(controllerEpoch >= 1) { "controllerEpoch must be >= 1" }
        require(policyRevision >= 1) { "policyRevision must be >= 1" }
    }
}

data class PendingApprovalIntent(
    val requestId: String,
    val sessionId: String,
    val intentRevision: Int,
    val hostBootId: String,
    val hostEpoch: Int,
    val controllerId: String,
    val controllerEpoch: Int,
    val policyRevision: Int,
    val scope: String,
    val expiresAtMs: Long,
    val forbiddenByPolicy: Boolean = false,
) {
    init {
        requireCleanIdentifier(requestId, "requestId")
        requireCleanIdentifier(sessionId, "sessionId")
        require(intentRevision >= 1) { "intentRevision must be >= 1" }
    }
}

data class RemoteSessionVerification(
    val profileId: String,
    val hostFingerprint: String,
    val account: String,
    val workspace: String,
    val principal: String,
    val remoteInstanceId: String,
    val hostBootId: String,
    val hostEpoch: Int,
    val policyRevision: Int,
    val policyPermitsAccess: Boolean,
    val processAlive: Boolean,
    val activeControllerId: String,
    val activeControllerEpoch: Int,
    val taskStatus: TaskStatus,
    val livePendingRequest: PendingApprovalIntent? = null,
    val observedAtMs: Long,
)

data class ActionAttemptRecord(
    val attemptId: String,
    val sessionId: String,
    val operationKind: String,
    val intentRevision: Int,
    val deliveryState: DeliveryState,
    val recordedAtMs: Long,
    val effectCount: Int?,
    val reason: String,
)

data class BoundPastePreview(
    val sessionId: String,
    val controllerId: String,
    val controllerEpoch: Int,
    val transportGeneration: Int,
    val text: String,
)

data class SessionViewHandle(
    val sessionId: String,
    val viewerId: String,
    val role: ControllerRole,
    val controllerEpoch: Int,
    val canSendInput: Boolean,
    val canDecideApproval: Boolean,
)

data class ReattachResult(
    val sessionId: String,
    val outcome: ReattachOutcome,
    val role: ControllerRole,
    val processState: ProcessState,
    val pendingApproval: PendingApprovalIntent?,
    val reason: String,
)

data class ControllerTransferResult(
    val sessionId: String,
    val outcome: ControllerTransferOutcome,
    val activeControllerId: String?,
    val controllerEpoch: Int,
    val role: ControllerRole,
    val reason: String,
)

sealed interface RemoteStopReport {
    data class Confirmed(val mayHaveSurvivingChildren: Boolean = true) : RemoteStopReport
    data class Dropped(val reason: String) : RemoteStopReport
    data object AlreadyEnded : RemoteStopReport
    data class Refused(val reason: String) : RemoteStopReport
}

data class StopSessionResult(
    val sessionId: String,
    val outcome: StopOutcome,
    val mayHaveSurvivingChildren: Boolean,
    val reason: String,
)

data class SelectionMetrics(
    val selectedSessionId: String,
    val profileId: String,
    val hostLabel: String,
    val displayLabel: String,
    val transportState: TransportState,
    val processState: ProcessState,
    val taskStatus: TaskStatus,
    val controllerRole: ControllerRole,
)

data class RemoteDeliveredEffect(
    val sessionId: String,
    val profileId: String,
    val attemptId: String,
    val kind: String,
    val payload: String,
)

@Serializable
data class TmuxAttachmentBinding(
    val sessionName: String,
    val tmuxSessionId: String,
    val sessionCreated: String,
    val bootId: String,
)

data class ContinuitySessionSnapshot(
    val identity: ContinuitySessionIdentity,
    val transportState: TransportState,
    val transportGeneration: Int,
    val lifetimeMode: ProcessLifetimeMode,
    val processState: ProcessState,
    val taskStatus: TaskStatus,
    val activeControllerId: String,
    val controllerEpoch: Int,
    val controllerRole: ControllerRole,
    val observationStale: Boolean,
    val lastObservedAtMs: Long,
    val pendingApproval: PendingApprovalIntent?,
    val uncertainAttemptIds: Set<String>,
    val draftText: String,
    val outputTotalBytes: Long,
    val outputRetainedBytes: Int,
    val outputTruncated: Boolean,
    val tmuxBinding: TmuxAttachmentBinding?,
)

/**
 * Bounded per-session byte buffer for streaming output without copying on session selection.
 * Supports high-throughput 1 MiB+ floods while keeping selection latency O(1) (SEC-004, NFR-003).
 */
private class BoundedByteRing(
    private val capacity: Int = 131_072,
) {
    private val ring = ByteArray(capacity)
    private var writePos = 0
    private var filled = 0
    var totalBytesSeen: Long = 0L
        private set
    var truncated: Boolean = false
        private set

    val retainedBytes: Int
        get() = filled

    fun append(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        totalBytesSeen += bytes.size.toLong()
        if (bytes.size >= capacity) {
            System.arraycopy(bytes, bytes.size - capacity, ring, 0, capacity)
            writePos = 0
            filled = capacity
            truncated = true
            return
        }
        val firstPart = minOf(bytes.size, capacity - writePos)
        System.arraycopy(bytes, 0, ring, writePos, firstPart)
        val remaining = bytes.size - firstPart
        if (remaining > 0) {
            System.arraycopy(bytes, firstPart, ring, 0, remaining)
        }
        writePos = (writePos + bytes.size) % capacity
        if (filled + bytes.size > capacity) {
            filled = capacity
            truncated = true
        } else {
            filled += bytes.size
        }
    }
}

@Serializable
data class PersistedContinuityRecord(
    val identity: ContinuitySessionIdentity,
    val lifetimeMode: ProcessLifetimeMode,
    val lastObservedAtMs: Long,
    val tmuxBinding: TmuxAttachmentBinding? = null,
    val uncertainAttemptIds: List<String> = emptyList(),
) {
    init {
        require(lifetimeMode == ProcessLifetimeMode.PERSISTENT) {
            "Only PERSISTENT session locators may be persisted across process death"
        }
        for (attemptId in uncertainAttemptIds) {
            requireCleanIdentifier(attemptId, "uncertainAttemptId")
        }
    }
}

@Serializable
data class PersistedContinuityCatalog(
    val version: Int = CONTINUITY_SCHEMA_VERSION,
    val records: List<PersistedContinuityRecord> = emptyList(),
) {
    init {
        require(version == CONTINUITY_SCHEMA_VERSION) { "Unsupported continuity schema version: $version" }
        require(records.distinctBy { it.identity.sessionId }.size == records.size) {
            "Duplicate sessionId in PersistedContinuityCatalog"
        }
    }
}

sealed class ContinuityStoreResult {
    data class Ok(val catalog: PersistedContinuityCatalog) : ContinuityStoreResult()
    data class Unavailable(val reason: String) : ContinuityStoreResult()
}

/**
 * Atomic, backup-protected continuity locator store backed by [ProtectedStorage] (FR-015, SEC-005).
 * Stores only opaque locator metadata and uncertain attempt IDs: never passwords, private keys,
 * passphrases, raw prompts, terminal output, or temporary sessions.
 */
class VersionedContinuityStore(
    private val storage: ProtectedStorage,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun load(): ContinuityStoreResult {
        return when (val primary = storage.read()) {
            is StorageReadResult.Missing -> ContinuityStoreResult.Ok(PersistedContinuityCatalog())
            is StorageReadResult.Unavailable -> ContinuityStoreResult.Unavailable(primary.reason)
            is StorageReadResult.Ok -> {
                decodeCatalog(primary.bytes)?.let { ContinuityStoreResult.Ok(it) }
                    ?: restoreFromBackup("corrupt_primary")
            }
        }
    }

    fun save(catalog: PersistedContinuityCatalog): Boolean {
        val encoded = try {
            require(catalog.version == CONTINUITY_SCHEMA_VERSION)
            require(catalog.records.distinctBy { it.identity.sessionId }.size == catalog.records.size)
            require(catalog.records.all { it.lifetimeMode == ProcessLifetimeMode.PERSISTENT })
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

    private fun restoreFromBackup(reason: String): ContinuityStoreResult {
        return when (val backup = storage.readBackup()) {
            is StorageReadResult.Unavailable -> ContinuityStoreResult.Unavailable("backup_unavailable:${backup.reason}")
            is StorageReadResult.Missing -> ContinuityStoreResult.Unavailable("$reason:backup_missing")
            is StorageReadResult.Ok -> {
                val restored = decodeCatalog(backup.bytes)
                    ?: return ContinuityStoreResult.Unavailable("$reason:backup_corrupt")
                ContinuityStoreResult.Ok(restored)
            }
        }
    }

    private fun decodeCatalog(bytes: ByteArray): PersistedContinuityCatalog? {
        val raw = decodeUtf8Strict(bytes) ?: return null
        return try {
            val obj = json.parseToJsonElement(raw) as? JsonObject ?: return null
            val version = (obj["version"] as? JsonPrimitive)?.intOrNull ?: return null
            if (version != CONTINUITY_SCHEMA_VERSION) return null
            val decoded = json.decodeFromString<PersistedContinuityCatalog>(raw)
            if (decoded.version != CONTINUITY_SCHEMA_VERSION) null else decoded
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

sealed class ContinuityRestoreResult {
    data class Restored(val sessionCount: Int, val uncertainAttemptCount: Int) : ContinuityRestoreResult()
    data class Unavailable(val reason: String) : ContinuityRestoreResult()
}

/**
 * Coordinates independent transport, process lifetime, task status, single-controller authority,
 * and action delivery state across multiple hosts and sessions (FR-014, FR-015, FR-045..FR-047,
 * NFR-001..NFR-003, SEC-002, SEC-004, SEC-005, SEC-008, SEC-020).
 */
class SessionContinuityCoordinator(
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val outputCapacityBytes: Int = 131_072,
) {
    private class HostLinkState(
        var transportState: TransportState,
        var generation: Int,
        var verifiedFingerprint: String,
    )

    private class SessionRecord(
        var identity: ContinuitySessionIdentity,
        val lifetimeMode: ProcessLifetimeMode,
        var processState: ProcessState,
        var taskStatus: TaskStatus,
        var activeControllerId: String,
        var controllerEpoch: Int,
        var controllerRole: ControllerRole,
        var observationStale: Boolean,
        var lastObservedAtMs: Long,
        var pendingApproval: PendingApprovalIntent? = null,
        var draftText: String = "",
        var tmuxBinding: TmuxAttachmentBinding? = null,
        val outputBuffer: BoundedByteRing,
        val attempts: LinkedHashMap<String, ActionAttemptRecord> = linkedMapOf(),
        val uncertainAttemptIds: LinkedHashSet<String> = linkedSetOf(),
        val closedRequestIds: MutableSet<String> = mutableSetOf(),
        val expiredRequestIds: MutableSet<String> = mutableSetOf(),
    )

    private val hosts = HashMap<String, HostLinkState>()
    private val sessions = LinkedHashMap<String, SessionRecord>()
    private var selectedSessionId: String? = null
    private var focusedSessionId: String? = null
    private var pendingPaste: BoundPastePreview? = null
    private var appLocked: Boolean = false
    private val remoteEffects = ArrayList<RemoteDeliveredEffect>()
    private val auditLog = ArrayList<RedactedEvent>()

    @Synchronized
    fun isLocked(): Boolean = appLocked

    @Synchronized
    fun selectedSessionId(): String? = selectedSessionId

    @Synchronized
    fun focusedSessionId(): String? = focusedSessionId

    @Synchronized
    fun pendingPaste(): BoundPastePreview? = pendingPaste

    @Synchronized
    fun remoteEffects(): List<RemoteDeliveredEffect> = remoteEffects.toList()

    @Synchronized
    fun auditLog(): List<RedactedEvent> = auditLog.toList()

    @Synchronized
    fun registerSession(
        identity: ContinuitySessionIdentity,
        lifetimeMode: ProcessLifetimeMode,
        initialTaskStatus: TaskStatus = TaskStatus.IDLE,
        tmuxBinding: TmuxAttachmentBinding? = null,
        initialDraft: String = "",
        select: Boolean = true,
    ): ContinuitySessionSnapshot {
        require(!sessions.containsKey(identity.sessionId)) { "Session already exists: ${identity.sessionId}" }
        val now = clock()
        val host = hosts.getOrPut(identity.profileId) {
            HostLinkState(
                transportState = TransportState.AUTHENTICATED,
                generation = 1,
                verifiedFingerprint = identity.hostFingerprint,
            )
        }
        val record = SessionRecord(
            identity = identity,
            lifetimeMode = lifetimeMode,
            processState = ProcessState.LIVE,
            taskStatus = initialTaskStatus,
            activeControllerId = identity.controllerId,
            controllerEpoch = identity.controllerEpoch,
            controllerRole = ControllerRole.WRITER,
            observationStale = false,
            lastObservedAtMs = now,
            draftText = initialDraft,
            tmuxBinding = tmuxBinding,
            outputBuffer = BoundedByteRing(outputCapacityBytes),
        )
        sessions[identity.sessionId] = record
        if (select) {
            if (selectedSessionId != identity.sessionId) {
                pendingPaste = null
            }
            selectedSessionId = identity.sessionId
            focusedSessionId = identity.sessionId
        }
        return toSnapshot(record, host)
    }

    @Synchronized
    fun snapshot(sessionId: String): ContinuitySessionSnapshot? {
        val record = sessions[sessionId] ?: return null
        val host = hosts[record.identity.profileId] ?: return null
        return toSnapshot(record, host)
    }

    @Synchronized
    fun hostTransportState(profileId: String): TransportState? = hosts[profileId]?.transportState

    @Synchronized
    fun hostTransportGeneration(profileId: String): Int? = hosts[profileId]?.generation

    /**
     * Opens a view handle for [viewerId]. Only the verified active controller receives [ControllerRole.WRITER];
     * any second view is strictly [ControllerRole.READ_ONLY] (FR-014, DEC-004).
     */
    @Synchronized
    fun openView(sessionId: String, viewerId: String): SessionViewHandle? {
        val record = sessions[sessionId] ?: return null
        val host = hosts[record.identity.profileId] ?: return null
        val isWriter = !appLocked &&
            host.transportState == TransportState.AUTHENTICATED &&
            !record.observationStale &&
            record.processState == ProcessState.LIVE &&
            record.controllerRole == ControllerRole.WRITER &&
            viewerId == record.activeControllerId
        val role = if (isWriter) ControllerRole.WRITER else ControllerRole.READ_ONLY
        return SessionViewHandle(
            sessionId = sessionId,
            viewerId = viewerId,
            role = role,
            controllerEpoch = record.controllerEpoch,
            canSendInput = isWriter,
            canDecideApproval = isWriter && record.pendingApproval != null,
        )
    }

    /**
     * Selects a session in O(1) without copying buffered output (NFR-003). Never transfers keyboard
     * focus while locked, and invalidates any paste preview bound to another session (SEC-004).
     */
    @Synchronized
    fun selectSession(sessionId: String): SelectionMetrics? {
        if (appLocked) return null
        val record = sessions[sessionId] ?: return null
        val host = hosts[record.identity.profileId] ?: return null
        if (selectedSessionId != sessionId) {
            pendingPaste = null
        }
        selectedSessionId = sessionId
        focusedSessionId = sessionId
        return SelectionMetrics(
            selectedSessionId = sessionId,
            profileId = record.identity.profileId,
            hostLabel = record.identity.hostLabel,
            displayLabel = record.identity.displayLabel,
            transportState = host.transportState,
            processState = record.processState,
            taskStatus = record.taskStatus,
            controllerRole = record.controllerRole,
        )
    }

    @Synchronized
    fun updateDraft(sessionId: String, draft: String) {
        if (appLocked) return
        sessions[sessionId]?.draftText = draft
    }

    /**
     * Appends raw output to [sessionId]'s isolated ring buffer. Never changes selection or focus (SEC-004).
     */
    @Synchronized
    fun appendOutput(sessionId: String, bytes: ByteArray) {
        sessions[sessionId]?.outputBuffer?.append(bytes)
    }

    @Synchronized
    fun setTaskStatus(sessionId: String, status: TaskStatus) {
        val record = sessions[sessionId] ?: return
        val host = hosts[record.identity.profileId] ?: return
        if (host.transportState != TransportState.AUTHENTICATED || record.observationStale) return
        record.taskStatus = status
        record.lastObservedAtMs = clock()
    }

    /**
     * Registers an authoritative pending approval request for [sessionId]. Never steals focus or
     * selection from another host/session, and ignores stale or already closed request IDs (SEC-008).
     */
    @Synchronized
    fun offerApprovalRequest(sessionId: String, request: PendingApprovalIntent): Boolean {
        val record = sessions[sessionId] ?: return false
        val host = hosts[record.identity.profileId] ?: return false
        if (host.transportState != TransportState.AUTHENTICATED || record.observationStale) return false
        if (record.processState != ProcessState.LIVE) return false
        if (request.sessionId != sessionId) return false
        if (request.requestId in record.closedRequestIds) return false
        if (request.hostBootId != record.identity.hostBootId ||
            request.hostEpoch != record.identity.hostEpoch ||
            request.controllerId != record.activeControllerId ||
            request.controllerEpoch != record.controllerEpoch ||
            request.policyRevision != record.identity.policyRevision
        ) {
            return false
        }
        if (clock() >= request.expiresAtMs) return false
        record.pendingApproval = request
        record.taskStatus = TaskStatus.WAITING_INPUT
        record.lastObservedAtMs = clock()
        return true
    }

    @Synchronized
    fun startPastePreview(sessionId: String, viewerId: String, text: String): BoundPastePreview? {
        if (appLocked || selectedSessionId != sessionId) return null
        val record = sessions[sessionId] ?: return null
        val host = hosts[record.identity.profileId] ?: return null
        if (host.transportState != TransportState.AUTHENTICATED || record.observationStale) return null
        if (record.processState != ProcessState.LIVE) return null
        if (record.controllerRole != ControllerRole.WRITER || viewerId != record.activeControllerId) return null
        val preview = BoundPastePreview(
            sessionId = sessionId,
            controllerId = viewerId,
            controllerEpoch = record.controllerEpoch,
            transportGeneration = host.generation,
            text = text,
        )
        pendingPaste = preview
        return preview
    }

    @Synchronized
    fun cancelPaste() {
        pendingPaste = null
    }

    @Synchronized
    fun confirmPaste(
        sessionId: String,
        viewerId: String,
        attemptId: String,
        fault: DeliveryFault = DeliveryFault.NONE,
    ): ActionAttemptRecord {
        val preview = pendingPaste
        pendingPaste = null
        val hostGen = sessions[sessionId]?.let { hosts[it.identity.profileId]?.generation }
        val epoch = sessions[sessionId]?.controllerEpoch
        if (preview == null ||
            preview.sessionId != sessionId ||
            preview.controllerId != viewerId ||
            preview.transportGeneration != hostGen ||
            preview.controllerEpoch != epoch ||
            selectedSessionId != sessionId
        ) {
            return recordRejectedAttempt(
                sessionId = sessionId,
                attemptId = attemptId,
                operationKind = "paste",
                intentRevision = 0,
                state = DeliveryState.REJECTED_STALE,
                reason = "paste_preview_invalidated",
            )
        }
        return sendInput(sessionId, viewerId, attemptId, preview.text.toByteArray(Charsets.UTF_8), fault)
    }

    /**
     * Dispatches terminal input bound strictly to [sessionId], [viewerId], and active controller epoch.
     * Display labels are never consulted for routing. Uncertain sends after transport loss are recorded
     * as [DeliveryState.DISPATCHED_UNKNOWN] and never automatically replayed (FR-014, FR-015, NFR-001, NFR-002).
     */
    @Synchronized
    fun sendInput(
        sessionId: String,
        viewerId: String,
        attemptId: String,
        payload: ByteArray,
        fault: DeliveryFault = DeliveryFault.NONE,
    ): ActionAttemptRecord {
        val now = clock()
        val record = sessions[sessionId] ?: return ActionAttemptRecord(
            attemptId = attemptId,
            sessionId = sessionId,
            operationKind = "send",
            intentRevision = 0,
            deliveryState = DeliveryState.REJECTED_STALE,
            recordedAtMs = now,
            effectCount = 0,
            reason = "session_not_found",
        )
        val host = hosts[record.identity.profileId]!!
        if (appLocked) {
            return recordRejectedAttempt(sessionId, attemptId, "send", 0, DeliveryState.REJECTED_LOCKED, "app_locked")
        }
        if (record.attempts.containsKey(attemptId) || attemptId in record.uncertainAttemptIds) {
            return recordRejectedAttempt(sessionId, attemptId, "send", 0, DeliveryState.REJECTED_STALE, "duplicate_attempt_no_replay")
        }
        if (host.transportState != TransportState.AUTHENTICATED || record.observationStale || record.processState != ProcessState.LIVE) {
            return recordRejectedAttempt(sessionId, attemptId, "send", 0, DeliveryState.REJECTED_STALE, "session_not_verified_live")
        }
        if (record.controllerRole != ControllerRole.WRITER || viewerId != record.activeControllerId) {
            return recordRejectedAttempt(sessionId, attemptId, "send", 0, DeliveryState.REJECTED_READ_ONLY, "read_only_viewer")
        }

        return when (fault) {
            DeliveryFault.BEFORE_DISPATCH -> {
                disconnectHost(record.identity.profileId)
                val attempt = ActionAttemptRecord(
                    attemptId = attemptId,
                    sessionId = sessionId,
                    operationKind = "send",
                    intentRevision = 0,
                    deliveryState = DeliveryState.UNSENT,
                    recordedAtMs = now,
                    effectCount = 0,
                    reason = "disconnected_before_dispatch",
                )
                record.attempts[attemptId] = attempt
                recordAudit(record, "send.unsent", attemptId, "disconnected_before_dispatch", 0)
                attempt
            }
            DeliveryFault.AFTER_DISPATCH -> {
                remoteEffects.add(
                    RemoteDeliveredEffect(
                        sessionId = sessionId,
                        profileId = record.identity.profileId,
                        attemptId = attemptId,
                        kind = "send",
                        payload = String(payload, Charsets.UTF_8),
                    ),
                )
                record.uncertainAttemptIds.add(attemptId)
                disconnectHost(record.identity.profileId)
                val attempt = ActionAttemptRecord(
                    attemptId = attemptId,
                    sessionId = sessionId,
                    operationKind = "send",
                    intentRevision = 0,
                    deliveryState = DeliveryState.DISPATCHED_UNKNOWN,
                    recordedAtMs = now,
                    effectCount = null,
                    reason = "disconnected_after_dispatch_unknown",
                )
                record.attempts[attemptId] = attempt
                recordAudit(record, "send.unknown", attemptId, "disconnected_after_dispatch", null)
                attempt
            }
            DeliveryFault.NONE -> {
                remoteEffects.add(
                    RemoteDeliveredEffect(
                        sessionId = sessionId,
                        profileId = record.identity.profileId,
                        attemptId = attemptId,
                        kind = "send",
                        payload = String(payload, Charsets.UTF_8),
                    ),
                )
                val attempt = ActionAttemptRecord(
                    attemptId = attemptId,
                    sessionId = sessionId,
                    operationKind = "send",
                    intentRevision = 0,
                    deliveryState = DeliveryState.CONFIRMED,
                    recordedAtMs = now,
                    effectCount = 1,
                    reason = "confirmed",
                )
                record.attempts[attemptId] = attempt
                record.lastObservedAtMs = now
                recordAudit(record, "send.confirmed", attemptId, "ok", 1)
                attempt
            }
        }
    }

    /**
     * Submits a single approval decision bound to [sessionId], [viewerId], [requestId], [intentRevision],
     * controller epoch, host lifetime, expiry, and policy (FR-014, FR-016, SEC-008, SEC-020).
     */
    @Synchronized
    fun decideApproval(
        sessionId: String,
        viewerId: String,
        decisionId: String,
        requestId: String,
        intentRevision: Int,
        decision: ApprovalDecisionKind,
        fault: DeliveryFault = DeliveryFault.NONE,
    ): ActionAttemptRecord {
        val now = clock()
        val opKind = if (decision == ApprovalDecisionKind.ALLOW) "approval_allow" else "approval_deny"
        val record = sessions[sessionId] ?: return ActionAttemptRecord(
            attemptId = decisionId,
            sessionId = sessionId,
            operationKind = opKind,
            intentRevision = intentRevision,
            deliveryState = DeliveryState.REJECTED_STALE,
            recordedAtMs = now,
            effectCount = 0,
            reason = "session_not_found",
        )
        val host = hosts[record.identity.profileId]!!
        if (appLocked) {
            return recordRejectedAttempt(sessionId, decisionId, opKind, intentRevision, DeliveryState.REJECTED_LOCKED, "app_locked")
        }
        if (record.attempts.containsKey(decisionId) || decisionId in record.uncertainAttemptIds) {
            return recordRejectedAttempt(sessionId, decisionId, opKind, intentRevision, DeliveryState.REJECTED_STALE, "duplicate_decision_id")
        }
        if (host.transportState != TransportState.AUTHENTICATED || record.observationStale || record.processState != ProcessState.LIVE) {
            return recordRejectedAttempt(sessionId, decisionId, opKind, intentRevision, DeliveryState.REJECTED_STALE, "stale_or_unverified_session")
        }
        if (record.controllerRole != ControllerRole.WRITER || viewerId != record.activeControllerId) {
            return recordRejectedAttempt(sessionId, decisionId, opKind, intentRevision, DeliveryState.REJECTED_READ_ONLY, "read_only_viewer")
        }
        if (requestId in record.closedRequestIds) {
            return recordRejectedAttempt(sessionId, decisionId, opKind, intentRevision, DeliveryState.REJECTED_STALE, "request_already_decided")
        }
        if (requestId in record.expiredRequestIds) {
            return recordRejectedAttempt(sessionId, decisionId, opKind, intentRevision, DeliveryState.REJECTED_EXPIRED, "request_expired")
        }
        val pending = record.pendingApproval
        if (pending == null ||
            pending.requestId != requestId ||
            pending.intentRevision != intentRevision ||
            pending.hostBootId != record.identity.hostBootId ||
            pending.hostEpoch != record.identity.hostEpoch ||
            pending.controllerId != record.activeControllerId ||
            pending.controllerEpoch != record.controllerEpoch ||
            pending.policyRevision != record.identity.policyRevision
        ) {
            return recordRejectedAttempt(sessionId, decisionId, opKind, intentRevision, DeliveryState.REJECTED_STALE, "request_mismatch_or_missing")
        }
        if (now >= pending.expiresAtMs) {
            record.expiredRequestIds.add(pending.requestId)
            record.pendingApproval = null
            return recordRejectedAttempt(sessionId, decisionId, opKind, intentRevision, DeliveryState.REJECTED_EXPIRED, "request_expired")
        }
        if (decision == ApprovalDecisionKind.ALLOW && pending.forbiddenByPolicy) {
            return recordRejectedAttempt(sessionId, decisionId, opKind, intentRevision, DeliveryState.REJECTED_POLICY, "forbidden_by_policy")
        }

        return when (fault) {
            DeliveryFault.BEFORE_DISPATCH -> {
                disconnectHost(record.identity.profileId)
                val attempt = ActionAttemptRecord(
                    attemptId = decisionId,
                    sessionId = sessionId,
                    operationKind = opKind,
                    intentRevision = intentRevision,
                    deliveryState = DeliveryState.UNSENT,
                    recordedAtMs = now,
                    effectCount = 0,
                    reason = "disconnected_before_dispatch",
                )
                record.attempts[decisionId] = attempt
                recordAudit(record, "approval.unsent", decisionId, "disconnected_before_dispatch", 0)
                attempt
            }
            DeliveryFault.AFTER_DISPATCH -> {
                remoteEffects.add(
                    RemoteDeliveredEffect(
                        sessionId = sessionId,
                        profileId = record.identity.profileId,
                        attemptId = decisionId,
                        kind = opKind,
                        payload = "$requestId:$intentRevision:${decision.name}",
                    ),
                )
                record.closedRequestIds.add(requestId)
                record.pendingApproval = null
                record.uncertainAttemptIds.add(decisionId)
                disconnectHost(record.identity.profileId)
                val attempt = ActionAttemptRecord(
                    attemptId = decisionId,
                    sessionId = sessionId,
                    operationKind = opKind,
                    intentRevision = intentRevision,
                    deliveryState = DeliveryState.DISPATCHED_UNKNOWN,
                    recordedAtMs = now,
                    effectCount = null,
                    reason = "disconnected_after_dispatch_unknown",
                )
                record.attempts[decisionId] = attempt
                recordAudit(record, "approval.unknown", decisionId, "disconnected_after_dispatch", null)
                attempt
            }
            DeliveryFault.NONE -> {
                remoteEffects.add(
                    RemoteDeliveredEffect(
                        sessionId = sessionId,
                        profileId = record.identity.profileId,
                        attemptId = decisionId,
                        kind = opKind,
                        payload = "$requestId:$intentRevision:${decision.name}",
                    ),
                )
                record.closedRequestIds.add(requestId)
                record.pendingApproval = null
                // Acknowledging a decision never marks the overall task COMPLETED on its own.
                record.taskStatus = TaskStatus.RUNNING
                record.lastObservedAtMs = now
                val attempt = ActionAttemptRecord(
                    attemptId = decisionId,
                    sessionId = sessionId,
                    operationKind = opKind,
                    intentRevision = intentRevision,
                    deliveryState = DeliveryState.CONFIRMED,
                    recordedAtMs = now,
                    effectCount = 1,
                    reason = "decision_recorded",
                )
                record.attempts[decisionId] = attempt
                recordAudit(record, "approval.recorded", decisionId, decision.name.lowercase(), 1)
                attempt
            }
        }
    }

    /**
     * Locks the application immediately (SEC-005). Marks all hosts offline and observations stale
     * without terminating remote processes or resolving any pending approval.
     */
    @Synchronized
    fun lockApp() {
        appLocked = true
        pendingPaste = null
        for (profileId in hosts.keys.toList()) {
            disconnectHost(profileId)
        }
    }

    /**
     * Unlocks local UI access only (SEC-005). Hosts stay offline and sessions stay read-only/stale
     * until individually reconnected and verified.
     */
    @Synchronized
    fun unlockApp() {
        appLocked = false
    }

    /**
     * Disconnects a single host (FR-006, FR-047, SEC-004). Leaves all other hosts unaffected.
     * Sends zero termination signals to remote processes.
     */
    @Synchronized
    fun disconnectHost(profileId: String) {
        val host = hosts[profileId] ?: return
        host.transportState = TransportState.OFFLINE
        host.generation += 1
        val paste = pendingPaste
        if (paste != null && sessions[paste.sessionId]?.identity?.profileId == profileId) {
            pendingPaste = null
        }
        for (record in sessions.values) {
            if (record.identity.profileId != profileId) continue
            record.observationStale = true
            record.pendingApproval = null
            if (record.processState == ProcessState.LIVE || record.processState == ProcessState.STARTING) {
                record.processState = ProcessState.UNKNOWN
            }
            // Drop mid-transfer leaves both sides safely read-only/ambiguous.
            if (record.controllerRole == ControllerRole.RELINQUISHED) {
                record.controllerRole = ControllerRole.SUSPENDED_AMBIGUOUS
            }
        }
    }

    /**
     * Reconnects and verifies a single session in strict SEC-020 order:
     * unlock -> host pin -> profile/account/workspace/principal -> policy -> host boot lifetime ->
     * remote instance survival -> controller authority -> fresh pending approval.
     * Reconnecting host B never refreshes host A, and uncertain attempts are never replayed (FR-015).
     */
    @Synchronized
    fun reconnectAndVerify(
        sessionId: String,
        verification: RemoteSessionVerification,
    ): ReattachResult {
        val record = sessions[sessionId] ?: return ReattachResult(
            sessionId = sessionId,
            outcome = ReattachOutcome.NOT_FOUND,
            role = ControllerRole.READ_ONLY,
            processState = ProcessState.UNKNOWN,
            pendingApproval = null,
            reason = "session_not_found",
        )
        val host = hosts[record.identity.profileId]!!
        if (appLocked) {
            return ReattachResult(
                sessionId = sessionId,
                outcome = ReattachOutcome.LOCKED,
                role = ControllerRole.READ_ONLY,
                processState = record.processState,
                pendingApproval = null,
                reason = "app_locked",
            )
        }
        if (verification.hostFingerprint != record.identity.hostFingerprint) {
            host.transportState = TransportState.BROKEN
            host.generation += 1
            for (sibling in sessions.values) {
                if (sibling.identity.profileId != record.identity.profileId) continue
                sibling.observationStale = true
                sibling.pendingApproval = null
                sibling.controllerRole = ControllerRole.READ_ONLY
                if (sibling.processState == ProcessState.LIVE || sibling.processState == ProcessState.STARTING) {
                    sibling.processState = ProcessState.UNKNOWN
                }
            }
            recordAudit(record, "reattach.rejected", sessionId, "host_pin_mismatch", 0)
            return ReattachResult(
                sessionId = sessionId,
                outcome = ReattachOutcome.HOST_PIN_MISMATCH,
                role = ControllerRole.READ_ONLY,
                processState = ProcessState.UNKNOWN,
                pendingApproval = null,
                reason = "host_pin_mismatch",
            )
        }
        if (verification.profileId != record.identity.profileId ||
            verification.account != record.identity.account ||
            verification.workspace != record.identity.workspace ||
            verification.principal != record.identity.principal
        ) {
            record.observationStale = true
            record.pendingApproval = null
            record.controllerRole = ControllerRole.READ_ONLY
            recordAudit(record, "reattach.rejected", sessionId, "identity_mismatch", 0)
            return ReattachResult(
                sessionId = sessionId,
                outcome = ReattachOutcome.IDENTITY_MISMATCH,
                role = ControllerRole.READ_ONLY,
                processState = ProcessState.UNKNOWN,
                pendingApproval = null,
                reason = "identity_mismatch",
            )
        }
        host.transportState = TransportState.AUTHENTICATED
        if (!verification.policyPermitsAccess) {
            record.observationStale = true
            record.pendingApproval = null
            record.controllerRole = ControllerRole.READ_ONLY
            record.identity = record.identity.copy(policyRevision = verification.policyRevision)
            recordAudit(record, "reattach.rejected", sessionId, "policy_revoked", 0)
            return ReattachResult(
                sessionId = sessionId,
                outcome = ReattachOutcome.POLICY_REVOKED,
                role = ControllerRole.READ_ONLY,
                processState = ProcessState.UNKNOWN,
                pendingApproval = null,
                reason = "policy_revoked",
            )
        }
        if (verification.hostBootId != record.identity.hostBootId ||
            verification.hostEpoch != record.identity.hostEpoch
        ) {
            record.processState = ProcessState.REBOOT_INVALIDATED
            record.taskStatus = TaskStatus.UNKNOWN
            record.observationStale = true
            record.pendingApproval = null
            record.controllerRole = ControllerRole.READ_ONLY
            record.lastObservedAtMs = verification.observedAtMs
            recordAudit(record, "reattach.rejected", sessionId, "host_rebooted", 0)
            return ReattachResult(
                sessionId = sessionId,
                outcome = ReattachOutcome.HOST_REBOOTED,
                role = ControllerRole.READ_ONLY,
                processState = ProcessState.REBOOT_INVALIDATED,
                pendingApproval = null,
                reason = "host_rebooted",
            )
        }
        if (!verification.processAlive || verification.remoteInstanceId != record.identity.remoteInstanceId) {
            record.processState = ProcessState.ENDED
            record.taskStatus = TaskStatus.COMPLETED
            record.observationStale = true
            record.pendingApproval = null
            record.controllerRole = ControllerRole.READ_ONLY
            record.lastObservedAtMs = verification.observedAtMs
            recordAudit(record, "reattach.rejected", sessionId, "process_ended", 0)
            return ReattachResult(
                sessionId = sessionId,
                outcome = ReattachOutcome.PROCESS_ENDED,
                role = ControllerRole.READ_ONLY,
                processState = ProcessState.ENDED,
                pendingApproval = null,
                reason = "process_ended",
            )
        }

        record.processState = ProcessState.LIVE
        record.taskStatus = verification.taskStatus
        record.observationStale = false
        record.lastObservedAtMs = verification.observedAtMs
        record.identity = record.identity.copy(policyRevision = verification.policyRevision)

        if (verification.activeControllerId != record.activeControllerId ||
            verification.activeControllerEpoch != record.controllerEpoch ||
            record.controllerRole == ControllerRole.SUSPENDED_AMBIGUOUS
        ) {
            record.activeControllerId = verification.activeControllerId
            record.controllerEpoch = verification.activeControllerEpoch
            record.controllerRole = ControllerRole.READ_ONLY
            record.pendingApproval = null
            recordAudit(record, "reattach.read_only", sessionId, "controller_changed", 0)
            return ReattachResult(
                sessionId = sessionId,
                outcome = ReattachOutcome.CONTROLLER_CHANGED_READ_ONLY,
                role = ControllerRole.READ_ONLY,
                processState = ProcessState.LIVE,
                pendingApproval = null,
                reason = "controller_changed",
            )
        }

        record.controllerRole = ControllerRole.WRITER
        val liveRequest = verification.livePendingRequest
        val refreshedPending = if (liveRequest != null &&
            liveRequest.sessionId == sessionId &&
            liveRequest.requestId !in record.closedRequestIds &&
            liveRequest.hostBootId == record.identity.hostBootId &&
            liveRequest.hostEpoch == record.identity.hostEpoch &&
            liveRequest.controllerId == record.activeControllerId &&
            liveRequest.controllerEpoch == record.controllerEpoch &&
            liveRequest.policyRevision == record.identity.policyRevision
        ) {
            if (clock() >= liveRequest.expiresAtMs) {
                record.expiredRequestIds.add(liveRequest.requestId)
                null
            } else {
                liveRequest
            }
        } else {
            null
        }
        record.pendingApproval = refreshedPending
        recordAudit(record, "reattach.verified", sessionId, "writer_restored", 0)
        return ReattachResult(
            sessionId = sessionId,
            outcome = ReattachOutcome.REATTACHED_WRITER,
            role = ControllerRole.WRITER,
            processState = ProcessState.LIVE,
            pendingApproval = refreshedPending,
            reason = "verified_live_writer",
        )
    }

    /**
     * Reconciles a previously uncertain attempt after reading authoritative remote state (FR-015).
     */
    @Synchronized
    fun reconcileAttempt(
        sessionId: String,
        attemptId: String,
        remoteObservedApplied: Boolean,
    ): ActionAttemptRecord? {
        val record = sessions[sessionId] ?: return null
        if (attemptId !in record.uncertainAttemptIds) return record.attempts[attemptId]
        record.uncertainAttemptIds.remove(attemptId)
        val prior = record.attempts[attemptId]
        val reconciled = ActionAttemptRecord(
            attemptId = attemptId,
            sessionId = sessionId,
            operationKind = prior?.operationKind ?: "reconciled",
            intentRevision = prior?.intentRevision ?: 0,
            deliveryState = if (remoteObservedApplied) DeliveryState.CONFIRMED else DeliveryState.UNSENT,
            recordedAtMs = clock(),
            effectCount = if (remoteObservedApplied) 1 else 0,
            reason = if (remoteObservedApplied) "reconciled_applied" else "reconciled_not_applied",
        )
        record.attempts[attemptId] = reconciled
        return reconciled
    }

    /**
     * Step 1 of explicit controller transfer (FR-014, DEC-004): current writer explicitly releases
     * control only at verified idle with no pending approvals or uncertain deliveries.
     */
    @Synchronized
    fun releaseController(
        sessionId: String,
        currentControllerId: String,
    ): ControllerTransferResult {
        val record = sessions[sessionId] ?: return ControllerTransferResult(
            sessionId = sessionId,
            outcome = ControllerTransferOutcome.REFUSED_NOT_FOUND,
            activeControllerId = null,
            controllerEpoch = 0,
            role = ControllerRole.READ_ONLY,
            reason = "session_not_found",
        )
        val host = hosts[record.identity.profileId]!!
        if (appLocked) {
            return transferRefused(record, ControllerTransferOutcome.REFUSED_LOCKED, "app_locked")
        }
        if (host.transportState != TransportState.AUTHENTICATED) {
            return transferRefused(record, ControllerTransferOutcome.REFUSED_DISCONNECTED, "host_disconnected")
        }
        if (record.observationStale || record.processState != ProcessState.LIVE) {
            return transferRefused(record, ControllerTransferOutcome.REFUSED_STALE_OBSERVATION, "observation_stale")
        }
        if (!record.identity.supportsControllerTransfer) {
            return transferRefused(record, ControllerTransferOutcome.REFUSED_UNSUPPORTED, "transfer_unsupported")
        }
        if (record.controllerRole != ControllerRole.WRITER || currentControllerId != record.activeControllerId) {
            return transferRefused(record, ControllerTransferOutcome.REFUSED_NOT_CONTROLLER, "not_active_controller")
        }
        if (record.pendingApproval != null) {
            return transferRefused(record, ControllerTransferOutcome.REFUSED_PENDING_APPROVAL, "pending_approval_open")
        }
        if (record.uncertainAttemptIds.isNotEmpty()) {
            return transferRefused(record, ControllerTransferOutcome.REFUSED_UNCERTAIN_DELIVERY, "uncertain_delivery_pending")
        }
        if (record.taskStatus != TaskStatus.IDLE) {
            return transferRefused(record, ControllerTransferOutcome.REFUSED_NOT_IDLE, "task_not_idle")
        }

        record.controllerRole = ControllerRole.RELINQUISHED
        pendingPaste = pendingPaste?.takeIf { it.sessionId != sessionId }
        recordAudit(record, "controller.released", sessionId, "awaiting_claim", 0)
        return ControllerTransferResult(
            sessionId = sessionId,
            outcome = ControllerTransferOutcome.RELEASED_PENDING_CLAIM,
            activeControllerId = record.activeControllerId,
            controllerEpoch = record.controllerEpoch,
            role = record.controllerRole,
            reason = "released_at_verified_idle",
        )
    }

    /**
     * Step 2 of explicit controller transfer (FR-014, DEC-004): new controller claims writer
     * authority only after explicit release and an authoritative incremented epoch.
     */
    @Synchronized
    fun claimController(
        sessionId: String,
        newControllerId: String,
        verifiedNextEpoch: Int,
    ): ControllerTransferResult {
        requireCleanIdentifier(newControllerId, "newControllerId")
        val record = sessions[sessionId] ?: return ControllerTransferResult(
            sessionId = sessionId,
            outcome = ControllerTransferOutcome.REFUSED_NOT_FOUND,
            activeControllerId = null,
            controllerEpoch = 0,
            role = ControllerRole.READ_ONLY,
            reason = "session_not_found",
        )
        val host = hosts[record.identity.profileId]!!
        if (appLocked) {
            return transferRefused(record, ControllerTransferOutcome.REFUSED_LOCKED, "app_locked")
        }
        if (host.transportState != TransportState.AUTHENTICATED) {
            return transferRefused(record, ControllerTransferOutcome.REFUSED_DISCONNECTED, "host_disconnected")
        }
        if (record.observationStale || record.processState != ProcessState.LIVE) {
            return transferRefused(record, ControllerTransferOutcome.REFUSED_STALE_OBSERVATION, "observation_stale")
        }
        if (!record.identity.supportsControllerTransfer) {
            return transferRefused(record, ControllerTransferOutcome.REFUSED_UNSUPPORTED, "transfer_unsupported")
        }
        if (record.controllerRole != ControllerRole.RELINQUISHED) {
            return transferRefused(record, ControllerTransferOutcome.REFUSED_NOT_RELEASED, "controller_not_released")
        }
        if (record.taskStatus != TaskStatus.IDLE) {
            return transferRefused(record, ControllerTransferOutcome.REFUSED_NOT_IDLE, "task_not_idle")
        }
        if (verifiedNextEpoch != record.controllerEpoch + 1) {
            return transferRefused(record, ControllerTransferOutcome.REFUSED_EPOCH_MISMATCH, "epoch_mismatch")
        }

        record.activeControllerId = newControllerId
        record.controllerEpoch = verifiedNextEpoch
        record.controllerRole = ControllerRole.WRITER
        record.identity = record.identity.copy(
            controllerId = newControllerId,
            controllerEpoch = verifiedNextEpoch,
        )
        record.lastObservedAtMs = clock()
        recordAudit(record, "controller.transferred", sessionId, "epoch_$verifiedNextEpoch", 1)
        return ControllerTransferResult(
            sessionId = sessionId,
            outcome = ControllerTransferOutcome.TRANSFERRED,
            activeControllerId = record.activeControllerId,
            controllerEpoch = record.controllerEpoch,
            role = ControllerRole.WRITER,
            reason = "controller_transferred",
        )
    }

    /**
     * Explicitly terminates one verified remote session (FR-047, SEC-020). Refuses stale, locked,
     * rebooted, or read-only requests and reports [StopOutcome.UNKNOWN_STOP] honestly when
     * confirmation is lost.
     */
    @Synchronized
    fun endSession(
        sessionId: String,
        viewerId: String,
        stopExecutor: (ContinuitySessionIdentity) -> RemoteStopReport,
    ): StopSessionResult {
        val record = sessions[sessionId] ?: return StopSessionResult(
            sessionId = sessionId,
            outcome = StopOutcome.REFUSED_NOT_FOUND,
            mayHaveSurvivingChildren = false,
            reason = "session_not_found",
        )
        val host = hosts[record.identity.profileId]!!
        if (appLocked) {
            return StopSessionResult(sessionId, StopOutcome.REFUSED_LOCKED, false, "app_locked")
        }
        if (record.processState == ProcessState.REBOOT_INVALIDATED) {
            return StopSessionResult(sessionId, StopOutcome.REFUSED_REBOOTED, false, "host_rebooted_refuse_reused_name")
        }
        if (host.transportState != TransportState.AUTHENTICATED || record.observationStale || record.processState != ProcessState.LIVE) {
            return StopSessionResult(sessionId, StopOutcome.REFUSED_STALE_OR_UNVERIFIED, false, "unverified_instance")
        }
        if (record.controllerRole != ControllerRole.WRITER || viewerId != record.activeControllerId) {
            return StopSessionResult(sessionId, StopOutcome.REFUSED_READ_ONLY, false, "read_only_viewer")
        }

        return when (val report = stopExecutor(record.identity)) {
            is RemoteStopReport.Confirmed -> {
                record.processState = ProcessState.ENDED
                record.taskStatus = TaskStatus.CANCELLED
                record.pendingApproval = null
                record.lastObservedAtMs = clock()
                recordAudit(record, "session.ended", sessionId, "confirmed", 1)
                StopSessionResult(
                    sessionId = sessionId,
                    outcome = StopOutcome.CONFIRMED_STOPPED,
                    mayHaveSurvivingChildren = report.mayHaveSurvivingChildren,
                    reason = "confirmed_stopped",
                )
            }
            is RemoteStopReport.Dropped -> {
                record.processState = ProcessState.UNKNOWN
                record.observationStale = true
                record.pendingApproval = null
                disconnectHost(record.identity.profileId)
                recordAudit(record, "session.stop_unknown", sessionId, report.reason, null)
                StopSessionResult(
                    sessionId = sessionId,
                    outcome = StopOutcome.UNKNOWN_STOP,
                    mayHaveSurvivingChildren = true,
                    reason = report.reason,
                )
            }
            RemoteStopReport.AlreadyEnded -> {
                record.processState = ProcessState.ENDED
                record.taskStatus = TaskStatus.COMPLETED
                record.pendingApproval = null
                record.lastObservedAtMs = clock()
                StopSessionResult(sessionId, StopOutcome.ALREADY_ENDED, false, "already_ended")
            }
            is RemoteStopReport.Refused -> {
                StopSessionResult(sessionId, StopOutcome.REFUSED_REMOTE, false, report.reason)
            }
        }
    }

    /**
     * Exports only persistent session locators and opaque uncertain attempt IDs for survival across
     * Android process death (FR-015, SEC-005). Temporary sessions, drafts, raw prompts, credentials,
     * and pending approvals are strictly excluded.
     */
    @Synchronized
    fun exportForPersistence(): PersistedContinuityCatalog {
        val records = sessions.values
            .filter { it.lifetimeMode == ProcessLifetimeMode.PERSISTENT && it.processState != ProcessState.ENDED }
            .map { record ->
                PersistedContinuityRecord(
                    identity = record.identity.copy(
                        controllerId = record.activeControllerId,
                        controllerEpoch = record.controllerEpoch,
                    ),
                    lifetimeMode = ProcessLifetimeMode.PERSISTENT,
                    lastObservedAtMs = record.lastObservedAtMs,
                    tmuxBinding = record.tmuxBinding,
                    uncertainAttemptIds = record.uncertainAttemptIds.toList(),
                )
            }
        return PersistedContinuityCatalog(version = CONTINUITY_SCHEMA_VERSION, records = records)
    }

    /**
     * Restores persistent session locators after Android process death. Starts locked, offline,
     * read-only, and stale so no restored record grants authority or replays uncertain bytes (FR-015, SEC-005).
     */
    @Synchronized
    fun restoreAfterProcessDeath(store: VersionedContinuityStore): ContinuityRestoreResult {
        return when (val loaded = store.load()) {
            is ContinuityStoreResult.Unavailable -> ContinuityRestoreResult.Unavailable(loaded.reason)
            is ContinuityStoreResult.Ok -> {
                hosts.clear()
                sessions.clear()
                pendingPaste = null
                selectedSessionId = null
                focusedSessionId = null
                appLocked = true
                var uncertainTotal = 0
                for (persisted in loaded.catalog.records) {
                    hosts.getOrPut(persisted.identity.profileId) {
                        HostLinkState(
                            transportState = TransportState.OFFLINE,
                            generation = 2,
                            verifiedFingerprint = persisted.identity.hostFingerprint,
                        )
                    }
                    val record = SessionRecord(
                        identity = persisted.identity,
                        lifetimeMode = persisted.lifetimeMode,
                        processState = ProcessState.UNKNOWN,
                        taskStatus = TaskStatus.UNKNOWN,
                        activeControllerId = persisted.identity.controllerId,
                        controllerEpoch = persisted.identity.controllerEpoch,
                        controllerRole = ControllerRole.READ_ONLY,
                        observationStale = true,
                        lastObservedAtMs = persisted.lastObservedAtMs,
                        tmuxBinding = persisted.tmuxBinding,
                        outputBuffer = BoundedByteRing(outputCapacityBytes),
                    )
                    for (attemptId in persisted.uncertainAttemptIds) {
                        record.uncertainAttemptIds.add(attemptId)
                        record.attempts[attemptId] = ActionAttemptRecord(
                            attemptId = attemptId,
                            sessionId = persisted.identity.sessionId,
                            operationKind = "persisted_uncertain",
                            intentRevision = 0,
                            deliveryState = DeliveryState.DISPATCHED_UNKNOWN,
                            recordedAtMs = persisted.lastObservedAtMs,
                            effectCount = null,
                            reason = "restored_uncertain_no_replay",
                        )
                        uncertainTotal++
                    }
                    sessions[persisted.identity.sessionId] = record
                }
                ContinuityRestoreResult.Restored(
                    sessionCount = sessions.size,
                    uncertainAttemptCount = uncertainTotal,
                )
            }
        }
    }

    private fun transferRefused(
        record: SessionRecord,
        outcome: ControllerTransferOutcome,
        reason: String,
    ): ControllerTransferResult = ControllerTransferResult(
        sessionId = record.identity.sessionId,
        outcome = outcome,
        activeControllerId = record.activeControllerId,
        controllerEpoch = record.controllerEpoch,
        role = record.controllerRole,
        reason = reason,
    )

    private fun recordRejectedAttempt(
        sessionId: String,
        attemptId: String,
        operationKind: String,
        intentRevision: Int,
        state: DeliveryState,
        reason: String,
    ): ActionAttemptRecord {
        val attempt = ActionAttemptRecord(
            attemptId = attemptId,
            sessionId = sessionId,
            operationKind = operationKind,
            intentRevision = intentRevision,
            deliveryState = state,
            recordedAtMs = clock(),
            effectCount = 0,
            reason = reason,
        )
        sessions[sessionId]?.let { record ->
            recordAudit(record, "$operationKind.rejected", attemptId, reason, 0)
        }
        return attempt
    }

    private fun recordAudit(
        record: SessionRecord,
        event: String,
        correlation: String,
        reason: String,
        effectCount: Int?,
    ) {
        auditLog.add(
            RedactedEvent(
                event = event,
                atEpochMs = clock(),
                correlation = correlation,
                principal = record.identity.principal,
                scope = record.identity.sessionId,
                policyRevision = record.identity.policyRevision,
                reason = reason,
                effectCount = effectCount,
            ),
        )
    }

    private fun toSnapshot(
        record: SessionRecord,
        host: HostLinkState,
    ): ContinuitySessionSnapshot = ContinuitySessionSnapshot(
        identity = record.identity,
        transportState = host.transportState,
        transportGeneration = host.generation,
        lifetimeMode = record.lifetimeMode,
        processState = record.processState,
        taskStatus = record.taskStatus,
        activeControllerId = record.activeControllerId,
        controllerEpoch = record.controllerEpoch,
        controllerRole = record.controllerRole,
        observationStale = record.observationStale,
        lastObservedAtMs = record.lastObservedAtMs,
        pendingApproval = record.pendingApproval,
        uncertainAttemptIds = record.uncertainAttemptIds.toSet(),
        draftText = record.draftText,
        outputTotalBytes = record.outputBuffer.totalBytesSeen,
        outputRetainedBytes = record.outputBuffer.retainedBytes,
        outputTruncated = record.outputBuffer.truncated,
        tmuxBinding = record.tmuxBinding,
    )
}

data class TmuxProbeReport(
    val tmuxAvailable: Boolean,
    val tmuxVersion: String?,
    val bootId: String?,
    val persistentSupported: Boolean,
    val fallbackReason: String?,
)

data class LaunchLifetimeDecision(
    val effectiveMode: ProcessLifetimeMode,
    val requiresTemporaryConfirmation: Boolean,
    val disconnectionRiskDisclosed: Boolean,
    val offerSeparateSetupPreview: Boolean,
    val reason: String,
)

data class TmuxSessionInfo(
    val sessionName: String,
    val tmuxSessionId: String,
    val sessionCreated: String,
    val attachedClients: Int,
)

sealed interface TmuxCreateResult {
    data class Created(val binding: TmuxAttachmentBinding) : TmuxCreateResult
    data class UnknownCreate(val reason: String) : TmuxCreateResult
    data class Failed(val reason: String) : TmuxCreateResult
}

sealed interface TmuxReattachCheck {
    data class Verified(
        val attachCommand: String,
        val attachedClients: Int,
        val binding: TmuxAttachmentBinding,
    ) : TmuxReattachCheck

    data class RebootDetected(val expectedBootId: String, val observedBootId: String?) : TmuxReattachCheck
    data class ReusedNameMismatch(val expectedSessionId: String, val observedSessionId: String) : TmuxReattachCheck
    data object SessionEnded : TmuxReattachCheck
    data class Unreachable(val reason: String) : TmuxReattachCheck
}

data class TmuxDisconnectResult(
    val sessionName: String,
    val detachedRemotely: Boolean,
    val terminationSent: Boolean,
)

sealed interface TmuxEndResult {
    data class ConfirmedStopped(val mayHaveSurvivingChildren: Boolean = true) : TmuxEndResult
    data class UnknownStop(val reason: String) : TmuxEndResult
    data object AlreadyEnded : TmuxEndResult
    data class RefusedRebooted(val expectedBootId: String, val observedBootId: String?) : TmuxEndResult
    data class RefusedMismatch(val reason: String) : TmuxEndResult
    data class Failed(val reason: String) : TmuxEndResult
}

/**
 * Manages safe non-interpolated `tmux` capability probing, session creation, reboot-aware
 * reattachment, detach-only disconnect, and verified remote termination (FR-045, FR-046, FR-047, SEC-020).
 */
class TmuxContinuityManager {
    fun isValidSessionName(name: String): Boolean = sessionNameRegex.matches(name)

    fun validateSessionName(name: String): String {
        require(sessionNameRegex.matches(name)) {
            "Invalid tmux session name: must match mythen_[a-zA-Z0-9_-]{1,32}"
        }
        return name
    }

    fun shellQuote(value: String): String {
        require(!value.contains('\u0000')) { "Shell argument must not contain NUL bytes" }
        return "'" + value.replace("'", "'\\''") + "'"
    }

    fun buildProbeCommand(): String =
        "printf 'BOOT=%s\\nTMUX=%s\\n' \"$(cat /proc/sys/kernel/random/boot_id 2>/dev/null || true)\" \"$(tmux -V 2>/dev/null || true)\""

    fun buildCreateCommand(sessionName: String, workingDir: String? = null): String {
        val safeName = validateSessionName(sessionName)
        val dirArg = if (workingDir != null) {
            validateWorkingDir(workingDir)
            " -c ${shellQuote(workingDir)}"
        } else {
            ""
        }
        return "tmux new-session -d -P -F '#{session_id}\\t#{session_created}' -s ${shellQuote(safeName)}$dirArg"
    }

    fun buildListCommand(): String =
        "tmux list-sessions -F '#{session_name}\\t#{session_id}\\t#{session_created}\\t#{session_attached}'"

    fun buildAttachCommand(sessionName: String): String {
        val safeName = validateSessionName(sessionName)
        // Prefix '=' forces exact session name matching in tmux rather than prefix matching.
        return "tmux attach-session -t ${shellQuote("=$safeName")}"
    }

    fun buildDetachCommand(sessionName: String): String {
        val safeName = validateSessionName(sessionName)
        return "tmux detach-client -s ${shellQuote("=$safeName")}"
    }

    fun buildKillCommand(sessionName: String): String {
        val safeName = validateSessionName(sessionName)
        return "tmux kill-session -t ${shellQuote("=$safeName")}"
    }

    fun buildVerifySessionCommand(sessionName: String): String {
        val safeName = validateSessionName(sessionName)
        val target = shellQuote("=$safeName")
        return "printf 'BOOT=%s\\n' \"$(cat /proc/sys/kernel/random/boot_id 2>/dev/null || true)\"; " +
            "tmux display-message -p -t $target '#{session_name}\\t#{session_id}\\t#{session_created}\\t#{session_attached}' 2>/dev/null || printf 'MISSING\\n'"
    }

    fun probeHost(connection: SshConnection): TmuxProbeReport {
        val result = try {
            connection.execCommand(buildProbeCommand(), timeoutMs = 10_000L, maxOutputBytes = 4096)
        } catch (failure: SshFailure) {
            return TmuxProbeReport(
                tmuxAvailable = false,
                tmuxVersion = null,
                bootId = null,
                persistentSupported = false,
                fallbackReason = "probe_failed:${failure.reason.name.lowercase()}",
            )
        }
        if (result.exitCode != 0 || result.truncated) {
            return TmuxProbeReport(
                tmuxAvailable = false,
                tmuxVersion = null,
                bootId = null,
                persistentSupported = false,
                fallbackReason = "probe_exit_${result.exitCode}",
            )
        }
        val lines = String(result.stdout, Charsets.UTF_8)
            .replace("\r\n", "\n")
            .replace("\r", "")
            .split('\n')
        var rawBoot: String? = null
        var rawTmux: String? = null
        for (line in lines) {
            when {
                line.startsWith("BOOT=") -> rawBoot = line.removePrefix("BOOT=").trim()
                line.startsWith("TMUX=") -> rawTmux = line.removePrefix("TMUX=").trim()
            }
        }
        val bootId = rawBoot?.takeIf { bootIdRegex.matches(it) }
        val tmuxVersion = rawTmux?.takeIf { tmuxVersionRegex.matches(it) }
        val tmuxAvailable = tmuxVersion != null
        val persistentSupported = tmuxAvailable && bootId != null
        val fallbackReason = when {
            !tmuxAvailable -> "tmux_missing"
            bootId == null -> "boot_id_unverified"
            else -> null
        }
        return TmuxProbeReport(
            tmuxAvailable = tmuxAvailable,
            tmuxVersion = tmuxVersion,
            bootId = bootId,
            persistentSupported = persistentSupported,
            fallbackReason = fallbackReason,
        )
    }

    /**
     * Resolves session lifetime policy (FR-045, FR-046): defaults to [ProcessLifetimeMode.PERSISTENT]
     * when verified on the host, honors explicit [ProcessLifetimeMode.TEMPORARY], and explicitly
     * discloses temporary fallback without installing software when tmux is unavailable.
     */
    fun decideLaunchLifetime(
        probe: TmuxProbeReport,
        requested: ProcessLifetimeMode? = null,
    ): LaunchLifetimeDecision {
        if (requested == ProcessLifetimeMode.TEMPORARY) {
            return LaunchLifetimeDecision(
                effectiveMode = ProcessLifetimeMode.TEMPORARY,
                requiresTemporaryConfirmation = false,
                disconnectionRiskDisclosed = true,
                offerSeparateSetupPreview = false,
                reason = "user_selected_temporary",
            )
        }
        if (probe.persistentSupported) {
            return LaunchLifetimeDecision(
                effectiveMode = ProcessLifetimeMode.PERSISTENT,
                requiresTemporaryConfirmation = false,
                disconnectionRiskDisclosed = false,
                offerSeparateSetupPreview = false,
                reason = "verified_tmux_persistent",
            )
        }
        return LaunchLifetimeDecision(
            effectiveMode = ProcessLifetimeMode.TEMPORARY,
            requiresTemporaryConfirmation = true,
            disconnectionRiskDisclosed = true,
            offerSeparateSetupPreview = !probe.tmuxAvailable,
            reason = probe.fallbackReason ?: "persistence_unavailable",
        )
    }

    fun createSession(
        connection: SshConnection,
        sessionName: String,
        expectedBootId: String,
        workingDir: String? = null,
    ): TmuxCreateResult {
        val safeName = validateSessionName(sessionName)
        require(bootIdRegex.matches(expectedBootId)) { "Invalid expectedBootId" }
        val result = try {
            connection.execCommand(buildCreateCommand(safeName, workingDir), timeoutMs = 10_000L, maxOutputBytes = 4096)
        } catch (failure: SshFailure) {
            return when (failure.reason) {
                SshProblem.UNREACHABLE, SshProblem.TIMEOUT -> TmuxCreateResult.UnknownCreate(failure.reason.name.lowercase())
                else -> TmuxCreateResult.Failed(failure.reason.name.lowercase())
            }
        }
        if (result.exitCode != 0) {
            return TmuxCreateResult.Failed("tmux_create_exit_${result.exitCode}")
        }
        val firstLine = String(result.stdout, Charsets.UTF_8).trim().lineSequence().firstOrNull().orEmpty()
        val parts = firstLine.split('\t')
        if (parts.size != 2 || !tmuxSessionIdRegex.matches(parts[0]) || !tmuxCreatedRegex.matches(parts[1])) {
            return TmuxCreateResult.UnknownCreate("unparseable_tmux_create_output")
        }
        return TmuxCreateResult.Created(
            TmuxAttachmentBinding(
                sessionName = safeName,
                tmuxSessionId = parts[0],
                sessionCreated = parts[1],
                bootId = expectedBootId,
            ),
        )
    }

    fun listSessions(connection: SshConnection): List<TmuxSessionInfo> {
        val result = try {
            connection.execCommand(buildListCommand(), timeoutMs = 10_000L, maxOutputBytes = 32_768)
        } catch (_: SshFailure) {
            return emptyList()
        }
        if (result.exitCode != 0) return emptyList()
        return String(result.stdout, Charsets.UTF_8)
            .replace("\r\n", "\n")
            .split('\n')
            .mapNotNull { line -> parseTmuxSessionLine(line) }
    }

    /**
     * Verifies boot identity and exact tmux instance identity before permitting reattachment (FR-015, SEC-020).
     * Refuses stale attachment after host reboot or session-name reuse.
     */
    fun verifyForReattach(
        connection: SshConnection,
        expected: TmuxAttachmentBinding,
    ): TmuxReattachCheck {
        val safeName = validateSessionName(expected.sessionName)
        val result = try {
            connection.execCommand(buildVerifySessionCommand(safeName), timeoutMs = 10_000L, maxOutputBytes = 4096)
        } catch (failure: SshFailure) {
            return TmuxReattachCheck.Unreachable(failure.reason.name.lowercase())
        }
        if (result.exitCode != 0) {
            return TmuxReattachCheck.Unreachable("verify_exit_${result.exitCode}")
        }
        val lines = String(result.stdout, Charsets.UTF_8)
            .replace("\r\n", "\n")
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val observedBootId = lines.firstOrNull { it.startsWith("BOOT=") }
            ?.removePrefix("BOOT=")
            ?.trim()
            ?.takeIf { bootIdRegex.matches(it) }
        if (observedBootId == null || observedBootId != expected.bootId) {
            return TmuxReattachCheck.RebootDetected(expected.bootId, observedBootId)
        }
        val infoLine = lines.firstOrNull { !it.startsWith("BOOT=") } ?: return TmuxReattachCheck.SessionEnded
        if (infoLine == "MISSING") {
            return TmuxReattachCheck.SessionEnded
        }
        val info = parseTmuxSessionLine(infoLine) ?: return TmuxReattachCheck.SessionEnded
        if (info.sessionName != safeName ||
            info.tmuxSessionId != expected.tmuxSessionId ||
            info.sessionCreated != expected.sessionCreated
        ) {
            return TmuxReattachCheck.ReusedNameMismatch(expected.tmuxSessionId, info.tmuxSessionId)
        }
        return TmuxReattachCheck.Verified(
            attachCommand = buildAttachCommand(safeName),
            attachedClients = info.attachedClients,
            binding = expected,
        )
    }

    /**
     * Disconnects the phone view from a persistent tmux session without sending any termination
     * signal (FR-047).
     */
    fun disconnectSession(
        connection: SshConnection?,
        sessionName: String,
    ): TmuxDisconnectResult {
        val safeName = validateSessionName(sessionName)
        if (connection == null || !connection.active) {
            return TmuxDisconnectResult(
                sessionName = safeName,
                detachedRemotely = false,
                terminationSent = false,
            )
        }
        val detached = try {
            connection.execCommand(buildDetachCommand(safeName), timeoutMs = 5_000L, maxOutputBytes = 1024).exitCode == 0
        } catch (_: SshFailure) {
            false
        }
        return TmuxDisconnectResult(
            sessionName = safeName,
            detachedRemotely = detached,
            terminationSent = false,
        )
    }

    /**
     * Explicitly kills one verified tmux session (FR-047, SEC-020). Verifies bootId and session
     * instance before issuing `tmux kill-session`, and reports [TmuxEndResult.UnknownStop] if the
     * connection drops before remote confirmation arrives.
     */
    fun endSession(
        connection: SshConnection,
        expected: TmuxAttachmentBinding,
    ): TmuxEndResult {
        val safeName = validateSessionName(expected.sessionName)
        when (val verified = verifyForReattach(connection, expected)) {
            is TmuxReattachCheck.RebootDetected ->
                return TmuxEndResult.RefusedRebooted(verified.expectedBootId, verified.observedBootId)
            is TmuxReattachCheck.ReusedNameMismatch ->
                return TmuxEndResult.RefusedMismatch("reused_name_mismatch:${verified.observedSessionId}")
            TmuxReattachCheck.SessionEnded ->
                return TmuxEndResult.AlreadyEnded
            is TmuxReattachCheck.Unreachable ->
                return TmuxEndResult.UnknownStop("precheck_unreachable:${verified.reason}")
            is TmuxReattachCheck.Verified -> Unit
        }
        val killResult = try {
            connection.execCommand(buildKillCommand(safeName), timeoutMs = 10_000L, maxOutputBytes = 2048)
        } catch (failure: SshFailure) {
            return when (failure.reason) {
                SshProblem.UNREACHABLE, SshProblem.TIMEOUT -> TmuxEndResult.UnknownStop(failure.reason.name.lowercase())
                else -> TmuxEndResult.Failed(failure.reason.name.lowercase())
            }
        }
        if (killResult.exitCode == 0) {
            return TmuxEndResult.ConfirmedStopped(mayHaveSurvivingChildren = true)
        }
        val stderrText = String(killResult.stderr, Charsets.UTF_8)
        if (stderrText.contains("can't find session", ignoreCase = true) ||
            stderrText.contains("no server running", ignoreCase = true)
        ) {
            return TmuxEndResult.AlreadyEnded
        }
        return TmuxEndResult.Failed("tmux_kill_exit_${killResult.exitCode}")
    }

    private fun parseTmuxSessionLine(line: String): TmuxSessionInfo? {
        val parts = line.trim().split('\t')
        if (parts.size != 4) return null
        val name = parts[0]
        val id = parts[1]
        val created = parts[2]
        val attached = parts[3].toIntOrNull() ?: return null
        if (!sessionNameRegex.matches(name) ||
            !tmuxSessionIdRegex.matches(id) ||
            !tmuxCreatedRegex.matches(created) ||
            attached < 0
        ) {
            return null
        }
        return TmuxSessionInfo(
            sessionName = name,
            tmuxSessionId = id,
            sessionCreated = created,
            attachedClients = attached,
        )
    }

    private fun validateWorkingDir(path: String) {
        require(path.isNotBlank() && path.length <= 512) { "workingDir must be 1..512 chars" }
        require(path.none { it.isISOControl() || it == '\u0000' }) {
            "workingDir must not contain control characters"
        }
    }

    private companion object {
        val sessionNameRegex = Regex("^mythen_[a-zA-Z0-9_-]{1,32}$")
        val bootIdRegex = Regex("^[0-9a-fA-F-]{8,64}$")
        val tmuxVersionRegex = Regex("^tmux [a-zA-Z0-9._-]{1,32}$")
        val tmuxSessionIdRegex = Regex("^\\$[0-9]{1,16}$")
        val tmuxCreatedRegex = Regex("^[0-9]{1,16}$")
    }
}
