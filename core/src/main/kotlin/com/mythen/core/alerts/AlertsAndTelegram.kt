package com.mythen.core.alerts

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID

// ---------------------------------------------------------------------------
// Activity Ledger & Generic Android Notifications (FR-025, SEC-012)
// ---------------------------------------------------------------------------

enum class AlertLocale {
    EN,
    ID,
}

enum class AlertEventType(val wireName: String) {
    INPUT_REQUESTED("input_requested"),
    TASK_COMPLETED("task_completed"),
    TASK_FAILED("task_failed"),
}

enum class AlertStatus {
    WAITING_INPUT,
    COMPLETED,
    FAILED,
    RESOLVED,
    UNKNOWN,
    STALE,
}

private val summaryKeyRegex = Regex("[a-z0-9_.-]{1,64}")
private val safeIdentifierRegex = Regex("[a-zA-Z0-9_.:-]{1,128}")
private val telegramBotTokenUrlRegex = Regex("(https?://api\\.telegram\\.org/bot)[^/\\s?#]+", RegexOption.IGNORE_CASE)
private val telegramRawTokenRegex = Regex("(?i)\\bbot[0-9]{5,15}:[A-Za-z0-9_-]{16,64}\\b")
private val safeConfigPathRegex = Regex("^(~|/)[A-Za-z0-9._/-]{1,200}$")

/**
 * Redacts Telegram Bot API tokens from URLs, logs, or diagnostic strings (SEC-021).
 */
fun redactTelegramBotUrl(raw: String): String {
    val urlRedacted = telegramBotTokenUrlRegex.replace(raw) { "${it.groupValues[1]}[REDACTED]" }
    return telegramRawTokenRegex.replace(urlRedacted, "bot[REDACTED]")
}

/**
 * Verified tool event record stored in UI-11 Activity.
 * Structurally forbids raw commands, prompts, hostnames, usernames, paths, and secrets.
 */
data class ActivityEvent(
    val eventId: String,
    val runId: String,
    val profileId: String,
    val observedAtMs: Long,
    val status: AlertStatus,
    val summaryKey: String,
    val stale: Boolean = false,
    val needsRefresh: Boolean = false,
) {
    init {
        require(safeIdentifierRegex.matches(eventId)) { "invalid_event_id" }
        require(safeIdentifierRegex.matches(runId)) { "invalid_run_id" }
        require(safeIdentifierRegex.matches(profileId)) { "invalid_profile_id" }
        require(observedAtMs >= 0L) { "invalid_observed_at" }
        require(summaryKeyRegex.matches(summaryKey)) { "invalid_summary_key" }
    }

    fun toAlertEventType(): AlertEventType? {
        if (stale || needsRefresh) return null
        return when (status) {
            AlertStatus.WAITING_INPUT -> AlertEventType.INPUT_REQUESTED
            AlertStatus.COMPLETED -> AlertEventType.TASK_COMPLETED
            AlertStatus.FAILED -> AlertEventType.TASK_FAILED
            AlertStatus.RESOLVED, AlertStatus.UNKNOWN, AlertStatus.STALE -> null
        }
    }
}

data class ActivityAlertView(
    val event: ActivityEvent,
    val requiresUnlock: Boolean,
    val refreshedFromSource: Boolean,
    val showApprovalButtons: Boolean,
    val canDecide: Boolean,
    val statusMessageKey: String,
)

/**
 * Bounded, thread-safe Activity ledger for verified events (FR-025, SEC-012).
 */
class ActivityLedger(
    private val maxEvents: Int = 200,
) {
    init {
        require(maxEvents > 0) { "max_events_must_be_positive" }
    }

    private data class EventKey(val profileId: String, val runId: String, val eventId: String)

    private val events = linkedMapOf<EventKey, ActivityEvent>()

    @Synchronized
    fun record(event: ActivityEvent): Boolean {
        val key = EventKey(event.profileId, event.runId, event.eventId)
        if (events.containsKey(key)) return false
        while (events.size >= maxEvents) {
            val oldest = events.entries.iterator()
            if (oldest.hasNext()) {
                oldest.next()
                oldest.remove()
            }
        }
        events[key] = event
        return true
    }

    @Synchronized
    fun updateStatus(
        profileId: String,
        runId: String,
        eventId: String,
        status: AlertStatus,
        observedAtMs: Long,
        stale: Boolean = false,
        needsRefresh: Boolean = false,
    ): ActivityEvent? {
        val key = EventKey(profileId, runId, eventId)
        val existing = events[key] ?: return null
        val updated = existing.copy(
            status = status,
            observedAtMs = observedAtMs.coerceAtLeast(existing.observedAtMs),
            stale = stale,
            needsRefresh = needsRefresh,
        )
        events[key] = updated
        return updated
    }

    @Synchronized
    fun find(profileId: String, eventId: String): ActivityEvent? {
        return events.values.firstOrNull { it.profileId == profileId && it.eventId == eventId }
    }

    @Synchronized
    fun allEvents(): List<ActivityEvent> = events.values.toList()

    @Synchronized
    fun eventsForProfile(profileId: String): List<ActivityEvent> =
        events.values.filter { it.profileId == profileId }

    /**
     * Opens an alert, enforces unlock, and rechecks freshness against the original source.
     * Notifications and alert cards NEVER expose approval buttons; resolved/stale events NEVER allow decisions.
     */
    fun openAlert(
        profileId: String,
        eventId: String,
        isUnlocked: Boolean,
        freshnessCheck: (ActivityEvent) -> AlertStatus?,
    ): ActivityAlertView? {
        val snapshot = synchronized(this) { find(profileId, eventId) } ?: return null
        if (!isUnlocked) {
            return ActivityAlertView(
                event = snapshot,
                requiresUnlock = true,
                refreshedFromSource = false,
                showApprovalButtons = false,
                canDecide = false,
                statusMessageKey = "unlock_required_before_check",
            )
        }

        val currentStatus = freshnessCheck(snapshot)
        val refreshedEvent = synchronized(this) {
            if (currentStatus == null) {
                updateStatus(
                    profileId = snapshot.profileId,
                    runId = snapshot.runId,
                    eventId = snapshot.eventId,
                    status = snapshot.status,
                    observedAtMs = snapshot.observedAtMs,
                    stale = true,
                    needsRefresh = true,
                ) ?: snapshot
            } else {
                updateStatus(
                    profileId = snapshot.profileId,
                    runId = snapshot.runId,
                    eventId = snapshot.eventId,
                    status = currentStatus,
                    observedAtMs = snapshot.observedAtMs,
                    stale = currentStatus == AlertStatus.STALE,
                    needsRefresh = currentStatus == AlertStatus.UNKNOWN || currentStatus == AlertStatus.STALE,
                ) ?: snapshot
            }
        }

        val stillWaiting = refreshedEvent.status == AlertStatus.WAITING_INPUT &&
            !refreshedEvent.stale &&
            !refreshedEvent.needsRefresh

        val statusKey = when {
            currentStatus == null -> "source_unavailable_stale"
            stillWaiting -> "open_original_session_to_review"
            refreshedEvent.status == AlertStatus.RESOLVED -> "already_resolved_no_action"
            refreshedEvent.status == AlertStatus.COMPLETED -> "task_completed_no_action"
            refreshedEvent.status == AlertStatus.FAILED -> "task_failed_inspect_session"
            else -> "status_unknown_refresh_needed"
        }

        return ActivityAlertView(
            event = refreshedEvent,
            requiresUnlock = false,
            refreshedFromSource = currentStatus != null,
            // Approval buttons are strictly forbidden on alert views; review happens only in the original controller.
            showApprovalButtons = false,
            canDecide = false,
            statusMessageKey = statusKey,
        )
    }
}

data class AndroidNotificationPayload(
    val notificationId: String,
    val title: String,
    val body: String,
    val eventType: AlertEventType,
    val hasActionButtons: Boolean = false,
)

/**
 * Fixed lock-screen-safe localized message formatter for Android and Telegram (FR-025, FR-049, SEC-012).
 * Zero hostnames, usernames, project names, commands, prompts, logs, or secrets are ever formatted.
 */
object GenericNotificationFormatter {
    fun formatAndroid(event: ActivityEvent, locale: AlertLocale): AndroidNotificationPayload? {
        val eventType = event.toAlertEventType() ?: return null
        val (title, body) = when (eventType) {
            AlertEventType.INPUT_REQUESTED -> when (locale) {
                AlertLocale.EN -> "Mythen · Input needed" to "A session needs your input. Open Mythen."
                AlertLocale.ID -> "Mythen · Perlu masukan" to "Sebuah sesi memerlukan masukan Anda. Buka Mythen."
            }
            AlertEventType.TASK_COMPLETED -> when (locale) {
                AlertLocale.EN -> "Mythen · Task finished" to "A task finished. Open Mythen for details."
                AlertLocale.ID -> "Mythen · Tugas selesai" to "Sebuah tugas telah selesai. Buka Mythen untuk detail."
            }
            AlertEventType.TASK_FAILED -> when (locale) {
                AlertLocale.EN -> "Mythen · Needs attention" to "A task needs attention. Open Mythen."
                AlertLocale.ID -> "Mythen · Perlu perhatian" to "Sebuah tugas memerlukan perhatian. Buka Mythen."
            }
        }
        return AndroidNotificationPayload(
            notificationId = event.eventId,
            title = title,
            body = body,
            eventType = eventType,
            hasActionButtons = false,
        )
    }

    fun formatTelegramText(eventType: AlertEventType, locale: AlertLocale): String {
        return when (eventType) {
            AlertEventType.INPUT_REQUESTED -> when (locale) {
                AlertLocale.EN -> "A session needs your input. Open Mythen."
                AlertLocale.ID -> "Sebuah sesi memerlukan masukan Anda. Buka Mythen."
            }
            AlertEventType.TASK_COMPLETED -> when (locale) {
                AlertLocale.EN -> "A task finished. Open Mythen for details."
                AlertLocale.ID -> "Sebuah tugas telah selesai. Buka Mythen untuk detail."
            }
            AlertEventType.TASK_FAILED -> when (locale) {
                AlertLocale.EN -> "A task needs attention. Open Mythen."
                AlertLocale.ID -> "Sebuah tugas memerlukan perhatian. Buka Mythen."
            }
        }
    }

    fun formatTelegramPairingTest(locale: AlertLocale): String {
        return when (locale) {
            AlertLocale.EN -> "Mythen test alert. Confirm receipt inside Mythen to enable alerts."
            AlertLocale.ID -> "Pesan uji Mythen. Konfirmasi penerimaan di Mythen untuk mengaktifkan notifikasi."
        }
    }
}

data class NotificationEmitResult(
    val recordedInActivity: Boolean,
    val systemAlertsEmitted: Int,
    val payload: AndroidNotificationPayload?,
)

/**
 * Coordinates Activity recording and Android system notification emission.
 * Denied notification permission emits zero system alerts while keeping Activity intact (FR-025).
 */
class AndroidNotificationDispatcher(
    val ledger: ActivityLedger = ActivityLedger(),
) {
    private val emittedPayloads = mutableListOf<AndroidNotificationPayload>()
    private val emittedKeys = mutableSetOf<String>()

    @Synchronized
    fun onVerifiedEvent(
        event: ActivityEvent,
        permissionGranted: Boolean,
        locale: AlertLocale,
    ): NotificationEmitResult {
        val recorded = ledger.record(event)
        if (!permissionGranted || !recorded) {
            return NotificationEmitResult(
                recordedInActivity = recorded,
                systemAlertsEmitted = 0,
                payload = null,
            )
        }
        val payload = GenericNotificationFormatter.formatAndroid(event, locale)
            ?: return NotificationEmitResult(
                recordedInActivity = true,
                systemAlertsEmitted = 0,
                payload = null,
            )
        val dedupeKey = "${event.profileId}:${event.runId}:${event.eventId}"
        if (!emittedKeys.add(dedupeKey)) {
            return NotificationEmitResult(
                recordedInActivity = true,
                systemAlertsEmitted = 0,
                payload = null,
            )
        }
        emittedPayloads.add(payload)
        return NotificationEmitResult(
            recordedInActivity = true,
            systemAlertsEmitted = 1,
            payload = payload,
        )
    }

    @Synchronized
    fun emittedCount(): Int = emittedPayloads.size

    @Synchronized
    fun emittedAlerts(): List<AndroidNotificationPayload> = emittedPayloads.toList()
}

// ---------------------------------------------------------------------------
// Optional VPS Telegram Pairing & Dispatch (FR-048..FR-050, SEC-021)
// ---------------------------------------------------------------------------

enum class TelegramChatType {
    PRIVATE,
    GROUP,
    SUPERGROUP,
    CHANNEL,
    UNKNOWN,
}

data class TelegramRecipient(
    val recipientId: Long,
    val chatType: TelegramChatType,
) {
    val isValidPrivate: Boolean
        get() = chatType == TelegramChatType.PRIVATE && recipientId > 0L
}

enum class TelegramRouteState {
    DISABLED,
    SETUP_INCOMPLETE,
    CHALLENGE_PENDING,
    TEST_SENT,
    RECEIPT_CONFIRMED,
    ENABLED,
    UNAVAILABLE,
    PENDING_DEACTIVATION,
}

data class PairingChallenge(
    val challengeId: String,
    val code: String,
    val principal: String,
    val profileId: String,
    val recipientId: Long,
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val consumed: Boolean = false,
)

/**
 * Route metadata stored outside the bot token secret.
 * Never contains a bot token, pairing code, or private content (SEC-021).
 */
data class TelegramRouteRecord(
    val routeId: String,
    val principal: String,
    val profileId: String,
    val recipientId: Long?,
    val routeRevision: Int,
    val state: TelegramRouteState,
    val enabledEvents: Set<AlertEventType>,
    val testConsentGranted: Boolean,
    val testAcceptedByService: Boolean,
    val receiptConfirmedInApp: Boolean,
    val setupEligible: Boolean,
    val unavailableReason: String?,
    val pendingDeactivation: Boolean,
    val updatedAtMs: Long,
)

enum class PairingRejectionReason {
    SETUP_INCOMPLETE,
    NON_PRIVATE_RECIPIENT,
    INVALID_RECIPIENT_ID,
    NO_ACTIVE_CHALLENGE,
    CHALLENGE_EXPIRED,
    CHALLENGE_REPLAYED,
    WRONG_PRINCIPAL,
    WRONG_PROFILE,
    WRONG_RECIPIENT,
    WRONG_CODE,
    SEPARATE_TEST_CONSENT_REQUIRED,
    RECEIPT_NOT_CONFIRMED,
    EMPTY_EVENT_SELECTION,
    TEST_SEND_FAILED,
}

sealed class PairingActionResult {
    data class Ok(val route: TelegramRouteRecord, val challenge: PairingChallenge? = null) : PairingActionResult()
    data class Rejected(val reason: PairingRejectionReason, val route: TelegramRouteRecord) : PairingActionResult()
}

enum class TransportResult {
    ACCEPTED,
    TIMEOUT_UNCERTAIN,
    RATE_LIMITED,
    FAILED,
}

enum class DeliveryOutcome {
    QUEUED,
    ACCEPTED,
    UNCERTAIN,
    RECEIPT_OBSERVED,
    SUPPRESSED_DUPLICATE,
    SUPPRESSED_STALE,
    SUPPRESSED_RATE_LIMITED,
    SUPPRESSED_REVOKED,
    SUPPRESSED_EVENT_DISABLED,
    FAILED,
}

data class VerifiedToolEvent(
    val eventId: String,
    val runId: String,
    val principal: String,
    val profileId: String,
    val status: AlertStatus,
    val observedAtMs: Long,
    val stale: Boolean = false,
) {
    init {
        require(safeIdentifierRegex.matches(eventId)) { "invalid_event_id" }
        require(safeIdentifierRegex.matches(runId)) { "invalid_run_id" }
        require(safeIdentifierRegex.matches(principal)) { "invalid_principal" }
        require(safeIdentifierRegex.matches(profileId)) { "invalid_profile_id" }
    }

    fun toAlertEventType(): AlertEventType? {
        if (stale) return null
        return when (status) {
            AlertStatus.WAITING_INPUT -> AlertEventType.INPUT_REQUESTED
            AlertStatus.COMPLETED -> AlertEventType.TASK_COMPLETED
            AlertStatus.FAILED -> AlertEventType.TASK_FAILED
            AlertStatus.RESOLVED, AlertStatus.UNKNOWN, AlertStatus.STALE -> null
        }
    }
}

data class TelegramDispatchRecord(
    val eventId: String,
    val runId: String,
    val routeId: String,
    val routeRevision: Int,
    val outcome: DeliveryOutcome,
    val messageText: String?,
    val attempts: Int,
    val atMs: Long,
)

fun interface TelegramSenderTransport {
    fun send(recipientId: Long, text: String): TransportResult
}

/**
 * Manages optional VPS Telegram pairing lifecycle (FR-048, FR-050, SEC-021).
 * Off by default; enforces private recipient verification, one-use expiring challenges,
 * separate test consent, in-app receipt confirmation, and explicit event selection.
 */
class TelegramPairingManager(
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val dispatchEngine: TelegramDispatchEngine? = null,
) {
    private data class RouteKey(val principal: String, val profileId: String)

    private val random = SecureRandom()
    private val routes = mutableMapOf<RouteKey, TelegramRouteRecord>()
    private val challenges = mutableMapOf<String, PairingChallenge>()
    private val activeChallengeByRoute = mutableMapOf<RouteKey, String>()
    private val verifiedChallengeRoutes = mutableSetOf<RouteKey>()

    @Synchronized
    fun route(principal: String, profileId: String): TelegramRouteRecord {
        return routes.getOrPut(RouteKey(principal, profileId)) {
            defaultRoute(principal, profileId)
        }
    }

    @Synchronized
    fun checkSetupEligibility(
        principal: String,
        profileId: String,
        hasSupportedHookOrSender: Boolean,
        unavailableReason: String? = null,
    ): TelegramRouteRecord {
        val key = RouteKey(principal, profileId)
        val current = route(principal, profileId)
        val updated = if (hasSupportedHookOrSender) {
            current.copy(
                setupEligible = true,
                unavailableReason = null,
                state = if (current.state == TelegramRouteState.UNAVAILABLE) TelegramRouteState.DISABLED else current.state,
                updatedAtMs = clock(),
            )
        } else {
            invalidateChallenge(key)
            verifiedChallengeRoutes.remove(key)
            dispatchEngine?.revokeRoute(current.routeId, current.routeRevision)
            current.copy(
                setupEligible = false,
                state = TelegramRouteState.UNAVAILABLE,
                unavailableReason = unavailableReason ?: "no_supported_event_source_or_sender",
                enabledEvents = emptySet(),
                testConsentGranted = false,
                testAcceptedByService = false,
                receiptConfirmedInApp = false,
                routeRevision = current.routeRevision + 1,
                updatedAtMs = clock(),
            )
        }
        routes[key] = updated
        return updated
    }

    @Synchronized
    fun startChallenge(
        principal: String,
        profileId: String,
        recipient: TelegramRecipient,
        ttlMs: Long = 300_000L,
    ): PairingActionResult {
        val key = RouteKey(principal, profileId)
        val current = route(principal, profileId)
        if (!current.setupEligible) {
            return PairingActionResult.Rejected(PairingRejectionReason.SETUP_INCOMPLETE, current)
        }
        if (recipient.chatType != TelegramChatType.PRIVATE) {
            return PairingActionResult.Rejected(PairingRejectionReason.NON_PRIVATE_RECIPIENT, current)
        }
        if (recipient.recipientId <= 0L) {
            return PairingActionResult.Rejected(PairingRejectionReason.INVALID_RECIPIENT_ID, current)
        }

        invalidateChallenge(key)
        verifiedChallengeRoutes.remove(key)
        dispatchEngine?.revokeRoute(current.routeId, current.routeRevision)
        val now = clock()
        val safeTtl = ttlMs.coerceAtLeast(1L)
        val challenge = PairingChallenge(
            challengeId = UUID.randomUUID().toString(),
            code = generateChallengeCode(),
            principal = principal,
            profileId = profileId,
            recipientId = recipient.recipientId,
            createdAtMs = now,
            expiresAtMs = now + safeTtl,
            consumed = false,
        )
        challenges[challenge.challengeId] = challenge
        activeChallengeByRoute[key] = challenge.challengeId

        val updated = current.copy(
            recipientId = recipient.recipientId,
            routeRevision = current.routeRevision + 1,
            state = TelegramRouteState.CHALLENGE_PENDING,
            enabledEvents = emptySet(),
            testConsentGranted = false,
            testAcceptedByService = false,
            receiptConfirmedInApp = false,
            pendingDeactivation = false,
            updatedAtMs = now,
        )
        routes[key] = updated
        return PairingActionResult.Ok(updated, challenge)
    }

    @Synchronized
    fun verifyChallengeResponse(
        challengeId: String,
        code: String,
        observedPrincipal: String,
        observedProfileId: String,
        observedRecipient: TelegramRecipient,
    ): PairingActionResult {
        val challenge = challenges[challengeId]
            ?: return PairingActionResult.Rejected(
                PairingRejectionReason.NO_ACTIVE_CHALLENGE,
                route(observedPrincipal, observedProfileId),
            )
        val key = RouteKey(challenge.principal, challenge.profileId)
        val current = route(challenge.principal, challenge.profileId)

        if (challenge.consumed) {
            return PairingActionResult.Rejected(PairingRejectionReason.CHALLENGE_REPLAYED, current)
        }
        if (clock() >= challenge.expiresAtMs) {
            challenges[challengeId] = challenge.copy(consumed = true)
            activeChallengeByRoute.remove(key)
            val reset = current.copy(state = TelegramRouteState.SETUP_INCOMPLETE, updatedAtMs = clock())
            routes[key] = reset
            return PairingActionResult.Rejected(PairingRejectionReason.CHALLENGE_EXPIRED, reset)
        }
        if (observedPrincipal != challenge.principal) {
            return PairingActionResult.Rejected(PairingRejectionReason.WRONG_PRINCIPAL, current)
        }
        if (observedProfileId != challenge.profileId) {
            return PairingActionResult.Rejected(PairingRejectionReason.WRONG_PROFILE, current)
        }
        if (observedRecipient.chatType != TelegramChatType.PRIVATE) {
            return PairingActionResult.Rejected(PairingRejectionReason.NON_PRIVATE_RECIPIENT, current)
        }
        if (observedRecipient.recipientId <= 0L) {
            return PairingActionResult.Rejected(PairingRejectionReason.INVALID_RECIPIENT_ID, current)
        }
        if (observedRecipient.recipientId != challenge.recipientId) {
            return PairingActionResult.Rejected(PairingRejectionReason.WRONG_RECIPIENT, current)
        }
        if (!constantTimeEquals(challenge.code, code)) {
            return PairingActionResult.Rejected(PairingRejectionReason.WRONG_CODE, current)
        }

        // Consume immediately so the challenge can never be replayed.
        challenges[challengeId] = challenge.copy(consumed = true)
        activeChallengeByRoute.remove(key)
        verifiedChallengeRoutes.add(key)

        val updated = current.copy(
            state = TelegramRouteState.SETUP_INCOMPLETE,
            recipientId = challenge.recipientId,
            testConsentGranted = false,
            testAcceptedByService = false,
            receiptConfirmedInApp = false,
            enabledEvents = emptySet(),
            updatedAtMs = clock(),
        )
        routes[key] = updated
        return PairingActionResult.Ok(updated)
    }

    @Synchronized
    fun sendPairingTest(
        principal: String,
        profileId: String,
        separateTestConsent: Boolean,
        locale: AlertLocale,
        transport: TelegramSenderTransport,
    ): PairingActionResult {
        val key = RouteKey(principal, profileId)
        val current = route(principal, profileId)
        val recipientId = current.recipientId
        if (key !in verifiedChallengeRoutes || recipientId == null || recipientId <= 0L) {
            return PairingActionResult.Rejected(PairingRejectionReason.SETUP_INCOMPLETE, current)
        }
        if (!separateTestConsent) {
            return PairingActionResult.Rejected(PairingRejectionReason.SEPARATE_TEST_CONSENT_REQUIRED, current)
        }

        val testText = GenericNotificationFormatter.formatTelegramPairingTest(locale)
        val result = transport.send(recipientId, testText)
        return if (result == TransportResult.ACCEPTED) {
            val updated = current.copy(
                state = TelegramRouteState.TEST_SENT,
                testConsentGranted = true,
                testAcceptedByService = true,
                receiptConfirmedInApp = false,
                enabledEvents = emptySet(),
                updatedAtMs = clock(),
            )
            routes[key] = updated
            PairingActionResult.Ok(updated)
        } else {
            PairingActionResult.Rejected(PairingRejectionReason.TEST_SEND_FAILED, current)
        }
    }

    @Synchronized
    fun confirmReceiptInApp(
        principal: String,
        profileId: String,
        confirmed: Boolean,
    ): PairingActionResult {
        val key = RouteKey(principal, profileId)
        val current = route(principal, profileId)
        if (current.state != TelegramRouteState.TEST_SENT || !current.testAcceptedByService) {
            return PairingActionResult.Rejected(PairingRejectionReason.RECEIPT_NOT_CONFIRMED, current)
        }
        if (!confirmed) {
            return PairingActionResult.Ok(cancelPairing(principal, profileId))
        }
        val updated = current.copy(
            state = TelegramRouteState.RECEIPT_CONFIRMED,
            receiptConfirmedInApp = true,
            enabledEvents = emptySet(),
            updatedAtMs = clock(),
        )
        routes[key] = updated
        return PairingActionResult.Ok(updated)
    }

    @Synchronized
    fun enableRoutineAlerts(
        principal: String,
        profileId: String,
        selectedEvents: Set<AlertEventType>,
    ): PairingActionResult {
        val key = RouteKey(principal, profileId)
        val current = route(principal, profileId)
        if (current.state != TelegramRouteState.RECEIPT_CONFIRMED ||
            !current.testConsentGranted ||
            !current.receiptConfirmedInApp
        ) {
            return PairingActionResult.Rejected(PairingRejectionReason.RECEIPT_NOT_CONFIRMED, current)
        }
        if (selectedEvents.isEmpty()) {
            return PairingActionResult.Rejected(PairingRejectionReason.EMPTY_EVENT_SELECTION, current)
        }
        val updated = current.copy(
            state = TelegramRouteState.ENABLED,
            enabledEvents = selectedEvents.toSet(),
            routeRevision = current.routeRevision + 1,
            pendingDeactivation = false,
            updatedAtMs = clock(),
        )
        routes[key] = updated
        return PairingActionResult.Ok(updated)
    }

    @Synchronized
    fun cancelPairing(principal: String, profileId: String): TelegramRouteRecord {
        val key = RouteKey(principal, profileId)
        val current = route(principal, profileId)
        invalidateChallenge(key)
        verifiedChallengeRoutes.remove(key)
        dispatchEngine?.revokeRoute(current.routeId, current.routeRevision)
        val updated = current.copy(
            recipientId = null,
            routeRevision = current.routeRevision + 1,
            state = TelegramRouteState.DISABLED,
            enabledEvents = emptySet(),
            testConsentGranted = false,
            testAcceptedByService = false,
            receiptConfirmedInApp = false,
            pendingDeactivation = false,
            updatedAtMs = clock(),
        )
        routes[key] = updated
        return updated
    }

    @Synchronized
    fun changeRecipient(principal: String, profileId: String): TelegramRouteRecord {
        // Recipient change suspends this route only and requires fresh pairing.
        return cancelPairing(principal, profileId)
    }

    @Synchronized
    fun disable(
        principal: String,
        profileId: String,
        vpsOnline: Boolean,
        vpsAcknowledged: Boolean,
    ): TelegramRouteRecord {
        val key = RouteKey(principal, profileId)
        val current = route(principal, profileId)
        val nextRev = current.routeRevision + 1
        invalidateChallenge(key)
        verifiedChallengeRoutes.remove(key)
        // Immediately halt queued dispatches locally for old and current revisions.
        dispatchEngine?.revokeRoute(current.routeId, current.routeRevision)

        val confirmedOff = vpsOnline && vpsAcknowledged
        val updated = current.copy(
            routeRevision = nextRev,
            state = if (confirmedOff) TelegramRouteState.DISABLED else TelegramRouteState.PENDING_DEACTIVATION,
            enabledEvents = emptySet(),
            testConsentGranted = false,
            testAcceptedByService = false,
            receiptConfirmedInApp = false,
            pendingDeactivation = !confirmedOff,
            updatedAtMs = clock(),
        )
        routes[key] = updated
        return updated
    }

    @Synchronized
    fun acknowledgeVpsDeactivation(principal: String, profileId: String): TelegramRouteRecord {
        val key = RouteKey(principal, profileId)
        val current = route(principal, profileId)
        if (current.state != TelegramRouteState.PENDING_DEACTIVATION) {
            return current
        }
        val updated = current.copy(
            state = TelegramRouteState.DISABLED,
            pendingDeactivation = false,
            enabledEvents = emptySet(),
            updatedAtMs = clock(),
        )
        routes[key] = updated
        return updated
    }

    private fun invalidateChallenge(key: RouteKey) {
        val activeId = activeChallengeByRoute.remove(key) ?: return
        val existing = challenges[activeId] ?: return
        challenges[activeId] = existing.copy(consumed = true)
    }

    private fun defaultRoute(principal: String, profileId: String): TelegramRouteRecord = TelegramRouteRecord(
        routeId = "tg-route-${UUID.randomUUID()}",
        principal = principal,
        profileId = profileId,
        recipientId = null,
        routeRevision = 1,
        state = TelegramRouteState.DISABLED,
        enabledEvents = emptySet(),
        testConsentGranted = false,
        testAcceptedByService = false,
        receiptConfirmedInApp = false,
        setupEligible = true,
        unavailableReason = null,
        pendingDeactivation = false,
        updatedAtMs = clock(),
    )

    private fun generateChallengeCode(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        val sb = StringBuilder(32)
        for (b in bytes) {
            sb.append(String.format(Locale.ROOT, "%02x", b.toInt() and 0xFF))
        }
        return sb.toString()
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        return MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
    }
}

/**
 * VPS-side dispatch gate enforcing route revision, revocation, deduplication,
 * freshness, rate limits, uncertain-send handling, and fixed localized templates (FR-049, FR-050, SEC-021).
 */
class TelegramDispatchEngine(
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val maxEventAgeMs: Long = 300_000L,
    private val maxPerWindow: Int = 5,
    private val windowMs: Long = 60_000L,
    private val maxAttempts: Int = 2,
) {
    private data class DedupeKey(val routeId: String, val routeRevision: Int, val runId: String, val eventId: String)
    private data class QueuedItem(val event: VerifiedToolEvent, val routeId: String, val routeRevision: Int, val locale: AlertLocale)

    private val queue = mutableListOf<QueuedItem>()
    private val revokedUpToRevision = mutableMapOf<String, Int>()
    private val handledKeys = mutableMapOf<DedupeKey, TelegramDispatchRecord>()
    private val dispatchTimestampsByRoute = mutableMapOf<String, MutableList<Long>>()
    private val history = mutableListOf<TelegramDispatchRecord>()

    @Synchronized
    fun enqueue(
        event: VerifiedToolEvent,
        route: TelegramRouteRecord,
        locale: AlertLocale = AlertLocale.EN,
    ): TelegramDispatchRecord {
        val now = clock()
        val eventType = event.toAlertEventType()
        if (event.principal != route.principal || event.profileId != route.profileId) {
            return record(event, route, DeliveryOutcome.SUPPRESSED_REVOKED, null, 0, now)
        }
        if (route.state != TelegramRouteState.ENABLED || isRevoked(route.routeId, route.routeRevision)) {
            return record(event, route, DeliveryOutcome.SUPPRESSED_REVOKED, null, 0, now)
        }
        if (eventType == null || now - event.observedAtMs > maxEventAgeMs || event.observedAtMs > now) {
            return record(event, route, DeliveryOutcome.SUPPRESSED_STALE, null, 0, now)
        }
        if (eventType !in route.enabledEvents) {
            return record(event, route, DeliveryOutcome.SUPPRESSED_EVENT_DISABLED, null, 0, now)
        }
        val key = DedupeKey(route.routeId, route.routeRevision, event.runId, event.eventId)
        if (handledKeys.containsKey(key) ||
            queue.any { it.routeId == route.routeId && it.routeRevision == route.routeRevision && it.event.runId == event.runId && it.event.eventId == event.eventId }
        ) {
            return record(event, route, DeliveryOutcome.SUPPRESSED_DUPLICATE, null, 0, now)
        }
        queue.add(QueuedItem(event, route.routeId, route.routeRevision, locale))
        return record(event, route, DeliveryOutcome.QUEUED, null, 0, now)
    }

    @Synchronized
    fun revokeRoute(routeId: String, upToRevision: Int): Int {
        val prev = revokedUpToRevision[routeId] ?: 0
        if (upToRevision > prev) {
            revokedUpToRevision[routeId] = upToRevision
        }
        val now = clock()
        var suppressed = 0
        val iter = queue.iterator()
        while (iter.hasNext()) {
            val item = iter.next()
            if (item.routeId == routeId && item.routeRevision <= revokedUpToRevision.getValue(routeId)) {
                iter.remove()
                suppressed++
                val rec = TelegramDispatchRecord(
                    eventId = item.event.eventId,
                    runId = item.event.runId,
                    routeId = item.routeId,
                    routeRevision = item.routeRevision,
                    outcome = DeliveryOutcome.SUPPRESSED_REVOKED,
                    messageText = null,
                    attempts = 0,
                    atMs = now,
                )
                history.add(rec)
            }
        }
        return suppressed
    }

    @Synchronized
    fun flushQueue(
        currentRoute: TelegramRouteRecord,
        transport: TelegramSenderTransport,
    ): List<TelegramDispatchRecord> {
        val results = mutableListOf<TelegramDispatchRecord>()
        val items = queue.filter { it.routeId == currentRoute.routeId }
        queue.removeAll { it.routeId == currentRoute.routeId }

        for (item in items) {
            val now = clock()
            val eventType = item.event.toAlertEventType()
            val outcomeRecord = when {
                currentRoute.state != TelegramRouteState.ENABLED ||
                    currentRoute.recipientId == null ||
                    currentRoute.recipientId <= 0L ||
                    currentRoute.routeRevision != item.routeRevision ||
                    isRevoked(item.routeId, item.routeRevision) -> {
                    record(item.event, currentRoute.copy(routeRevision = item.routeRevision), DeliveryOutcome.SUPPRESSED_REVOKED, null, 0, now)
                }
                eventType == null || now - item.event.observedAtMs > maxEventAgeMs || item.event.observedAtMs > now -> {
                    record(item.event, currentRoute, DeliveryOutcome.SUPPRESSED_STALE, null, 0, now)
                }
                eventType !in currentRoute.enabledEvents -> {
                    record(item.event, currentRoute, DeliveryOutcome.SUPPRESSED_EVENT_DISABLED, null, 0, now)
                }
                handledKeys.containsKey(DedupeKey(item.routeId, item.routeRevision, item.event.runId, item.event.eventId)) -> {
                    record(item.event, currentRoute, DeliveryOutcome.SUPPRESSED_DUPLICATE, null, 0, now)
                }
                isRateLimited(item.routeId, now) -> {
                    record(item.event, currentRoute, DeliveryOutcome.SUPPRESSED_RATE_LIMITED, null, 0, now)
                }
                else -> dispatchOne(item, currentRoute.recipientId, eventType, transport, now)
            }
            results.add(outcomeRecord)
        }
        return results
    }

    @Synchronized
    fun markReceiptObserved(routeId: String, routeRevision: Int, runId: String, eventId: String): Boolean {
        val key = DedupeKey(routeId, routeRevision, runId, eventId)
        val existing = handledKeys[key] ?: return false
        if (existing.outcome != DeliveryOutcome.ACCEPTED && existing.outcome != DeliveryOutcome.UNCERTAIN) {
            return false
        }
        val updated = existing.copy(outcome = DeliveryOutcome.RECEIPT_OBSERVED, atMs = clock())
        handledKeys[key] = updated
        history.add(updated)
        return true
    }

    @Synchronized
    fun pendingCount(routeId: String): Int = queue.count { it.routeId == routeId }

    @Synchronized
    fun records(): List<TelegramDispatchRecord> = history.toList()

    private fun dispatchOne(
        item: QueuedItem,
        recipientId: Long,
        eventType: AlertEventType,
        transport: TelegramSenderTransport,
        now: Long,
    ): TelegramDispatchRecord {
        val text = GenericNotificationFormatter.formatTelegramText(eventType, item.locale)
        val key = DedupeKey(item.routeId, item.routeRevision, item.event.runId, item.event.eventId)
        var attempts = 0
        var finalOutcome = DeliveryOutcome.FAILED

        while (attempts < maxAttempts) {
            attempts++
            val result = transport.send(recipientId, text)
            when (result) {
                TransportResult.ACCEPTED -> {
                    recordDispatchTimestamp(item.routeId, now)
                    finalOutcome = DeliveryOutcome.ACCEPTED
                    break
                }
                TransportResult.TIMEOUT_UNCERTAIN -> {
                    // Never blindly retry after an ambiguous send timeout.
                    recordDispatchTimestamp(item.routeId, now)
                    finalOutcome = DeliveryOutcome.UNCERTAIN
                    break
                }
                TransportResult.RATE_LIMITED -> {
                    finalOutcome = DeliveryOutcome.SUPPRESSED_RATE_LIMITED
                    break
                }
                TransportResult.FAILED -> {
                    finalOutcome = DeliveryOutcome.FAILED
                }
            }
        }

        val rec = TelegramDispatchRecord(
            eventId = item.event.eventId,
            runId = item.event.runId,
            routeId = item.routeId,
            routeRevision = item.routeRevision,
            outcome = finalOutcome,
            messageText = text,
            attempts = attempts,
            atMs = now,
        )
        handledKeys[key] = rec
        history.add(rec)
        return rec
    }

    private fun isRevoked(routeId: String, revision: Int): Boolean {
        val cutoff = revokedUpToRevision[routeId] ?: return false
        return revision <= cutoff
    }

    private fun isRateLimited(routeId: String, now: Long): Boolean {
        val timestamps = dispatchTimestampsByRoute.getOrPut(routeId) { mutableListOf() }
        timestamps.removeAll { now - it >= windowMs }
        return timestamps.size >= maxPerWindow
    }

    private fun recordDispatchTimestamp(routeId: String, now: Long) {
        val timestamps = dispatchTimestampsByRoute.getOrPut(routeId) { mutableListOf() }
        timestamps.removeAll { now - it >= windowMs }
        timestamps.add(now)
    }

    private fun record(
        event: VerifiedToolEvent,
        route: TelegramRouteRecord,
        outcome: DeliveryOutcome,
        messageText: String?,
        attempts: Int,
        now: Long,
    ): TelegramDispatchRecord {
        val rec = TelegramDispatchRecord(
            eventId = event.eventId,
            runId = event.runId,
            routeId = route.routeId,
            routeRevision = route.routeRevision,
            outcome = outcome,
            messageText = messageText,
            attempts = attempts,
            atMs = now,
        )
        history.add(rec)
        return rec
    }
}

// ---------------------------------------------------------------------------
// Inbound Command & Approval Rejection Guard (FR-049, SEC-012, SEC-021)
// ---------------------------------------------------------------------------

data class InboundTelegramMessage(
    val chatId: Long,
    val chatType: TelegramChatType,
    val text: String,
)

enum class InboundDisposition {
    PAIRING_CODE_CANDIDATE,
    REJECTED_COMMAND,
    REJECTED_APPROVAL_ATTEMPT,
    REJECTED_NON_PRIVATE_CHAT,
    REJECTED_UNRECOGNIZED,
}

data class InboundEvaluation(
    val disposition: InboundDisposition,
    val sideEffectsAllowed: Boolean = false,
)

object InboundTelegramGuard {
    private val pairingCodeFormat = Regex("^[a-f0-9]{32}$")
    private val approvalKeywords = setOf(
        "approve",
        "allow",
        "deny",
        "reject",
        "confirm",
        "yes",
        "no",
        "ok",
        "setuju",
        "tolak",
        "ya",
        "tidak",
    )

    fun evaluate(message: InboundTelegramMessage): InboundEvaluation {
        if (message.chatType != TelegramChatType.PRIVATE || message.chatId <= 0L) {
            return InboundEvaluation(InboundDisposition.REJECTED_NON_PRIVATE_CHAT, sideEffectsAllowed = false)
        }
        val trimmed = message.text.trim()
        if (trimmed.startsWith("/")) {
            return InboundEvaluation(InboundDisposition.REJECTED_COMMAND, sideEffectsAllowed = false)
        }
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower in approvalKeywords || lower.startsWith("approve ") || lower.startsWith("deny ") || lower.startsWith("allow ")) {
            return InboundEvaluation(InboundDisposition.REJECTED_APPROVAL_ATTEMPT, sideEffectsAllowed = false)
        }
        if (pairingCodeFormat.matches(lower)) {
            return InboundEvaluation(InboundDisposition.PAIRING_CODE_CANDIDATE, sideEffectsAllowed = false)
        }
        return InboundEvaluation(InboundDisposition.REJECTED_UNRECOGNIZED, sideEffectsAllowed = false)
    }
}

// ---------------------------------------------------------------------------
// Safe Python 3 VPS Sender Script Generator (SEC-021)
// ---------------------------------------------------------------------------

object VpsTelegramScriptGenerator {
    const val DEFAULT_CONFIG_PATH: String = "~/.config/mythen/telegram.json"

    /**
     * Generates a stdlib-only Python 3 sender script that runs on the user's VPS.
     * - Bot token is read solely from a 0600 JSON config file on the VPS.
     * - Never takes secrets in CLI arguments, never logs URLs or tokens.
     * - Disables paid broadcasts and redirects, accepts zero inbound commands/approvals.
     * - Sends fixed localized templates only (no raw prompts, hostnames, paths, or logs).
     */
    fun generateSenderScript(configPath: String = DEFAULT_CONFIG_PATH): String {
        require(safeConfigPathRegex.matches(configPath)) { "unsafe_config_path" }
        require(!configPath.contains("..")) { "config_path_traversal_rejected" }

        return """
#!/usr/bin/env python3
'''Mythen optional VPS Telegram alert sender (fixed templates only, no inbound commands).'''
import json
import os
import re
import stat
import sys
import urllib.error
import urllib.request

CONFIG_PATH = os.path.expanduser("$configPath")
MAX_STDIN_BYTES = 4096
TOKEN_URL_RE = re.compile(r"(https?://api\.telegram\.org/bot)[^/\s?#]+", re.IGNORECASE)

TEMPLATES = {
    "en": {
        "input_requested": "A session needs your input. Open Mythen.",
        "task_completed": "A task finished. Open Mythen for details.",
        "task_failed": "A task needs attention. Open Mythen.",
    },
    "id": {
        "input_requested": "Sebuah sesi memerlukan masukan Anda. Buka Mythen.",
        "task_completed": "Sebuah tugas telah selesai. Buka Mythen untuk detail.",
        "task_failed": "Sebuah tugas memerlukan perhatian. Buka Mythen.",
    },
}


class NoRedirectHandler(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        raise ValueError("redirect_blocked")


def redact(text):
    return TOKEN_URL_RE.sub(r"\1[REDACTED]", str(text))


def load_config(path):
    st = os.lstat(path)
    if stat.S_ISLNK(st.st_mode):
        raise PermissionError("config_symlink_rejected")
    if not stat.S_ISREG(st.st_mode):
        raise PermissionError("config_not_regular_file")
    if st.st_uid != os.getuid():
        raise PermissionError("config_owner_mismatch")
    if (st.st_mode & 0o077) != 0:
        raise PermissionError("config_permissions_must_be_0600")
    with open(path, "r", encoding="utf-8") as fh:
        return json.load(fh)


def main():
    if len(sys.argv) != 1:
        sys.stderr.write("error:cli_args_not_allowed\n")
        return 2
    try:
        cfg = load_config(CONFIG_PATH)
    except Exception as exc:
        sys.stderr.write(f"error:config:{redact(exc)}\n")
        return 1

    if not cfg.get("enabled", False):
        sys.stdout.write("suppressed:disabled\n")
        return 0

    token = cfg.get("bot_token", "")
    recipient_id = cfg.get("recipient_id", 0)
    route_revision = cfg.get("route_revision", 0)
    enabled_events = set(cfg.get("enabled_events", []))
    locale = cfg.get("locale", "en")
    if locale not in TEMPLATES:
        locale = "en"

    if not isinstance(token, str) or ":" not in token:
        sys.stderr.write("error:invalid_token_config\n")
        return 1
    if isinstance(recipient_id, bool) or not isinstance(recipient_id, int) or recipient_id <= 0:
        sys.stderr.write("error:invalid_private_recipient\n")
        return 1

    raw = sys.stdin.buffer.read(MAX_STDIN_BYTES + 1)
    if len(raw) > MAX_STDIN_BYTES:
        sys.stderr.write("error:event_too_large\n")
        return 1
    try:
        event = json.loads(raw.decode("utf-8"))
    except Exception:
        sys.stderr.write("error:invalid_event_json\n")
        return 1

    if event.get("route_revision") != route_revision:
        sys.stdout.write("suppressed:stale_revision\n")
        return 0

    event_type = event.get("event_type", "")
    if event_type not in enabled_events or event_type not in TEMPLATES[locale]:
        sys.stdout.write("suppressed:event_not_enabled\n")
        return 0

    payload = json.dumps({
        "chat_id": recipient_id,
        "text": TEMPLATES[locale][event_type],
        "allow_paid_broadcast": False,
        "disable_web_page_preview": True,
    }).encode("utf-8")

    url = f"https://api.telegram.org/bot{token}/sendMessage"
    req = urllib.request.Request(
        url,
        data=payload,
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    opener = urllib.request.build_opener(NoRedirectHandler())
    try:
        with opener.open(req, timeout=10) as resp:
            if 200 <= resp.status < 300:
                sys.stdout.write("accepted\n")
                return 0
            sys.stdout.write("failed\n")
            return 1
    except urllib.error.HTTPError as exc:
        if exc.code == 429:
            sys.stdout.write("rate_limited\n")
            return 1
        sys.stderr.write(f"error:http:{exc.code}\n")
        return 1
    except Exception as exc:
        sys.stderr.write(f"error:uncertain:{redact(exc)}\n")
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
""".trimStart()
    }
}
