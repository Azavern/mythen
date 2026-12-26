package com.mythen.android.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.mythen.core.alerts.ActivityAlertView
import com.mythen.core.alerts.ActivityEvent
import com.mythen.core.alerts.ActivityLedger
import com.mythen.core.alerts.AlertEventType
import com.mythen.core.alerts.AlertLocale
import com.mythen.core.alerts.AlertStatus
import com.mythen.core.alerts.AndroidNotificationDispatcher
import com.mythen.core.alerts.GenericNotificationFormatter
import com.mythen.core.alerts.NotificationEmitResult
import com.mythen.core.alerts.PairingActionResult
import com.mythen.core.alerts.PairingChallenge
import com.mythen.core.alerts.PairingRejectionReason
import com.mythen.core.alerts.TelegramChatType
import com.mythen.core.alerts.TelegramDispatchEngine
import com.mythen.core.alerts.TelegramPairingManager
import com.mythen.core.alerts.TelegramRecipient
import com.mythen.core.alerts.TelegramRouteRecord
import com.mythen.core.alerts.TelegramRouteState
import com.mythen.core.alerts.TelegramSenderTransport
import com.mythen.core.alerts.VpsTelegramScriptGenerator
import com.mythen.core.alerts.redactTelegramBotUrl

data class AlertUiState(
    val principal: String = "personal-owner",
    val profileId: String = "default-profile",
    val events: List<ActivityEvent> = emptyList(),
    val openedAlert: ActivityAlertView? = null,
    val notificationPermissionGranted: Boolean = false,
    val deviceAlertsEnabled: Boolean = true,
    val systemAlertsEmittedCount: Int = 0,
    val telegramRoute: TelegramRouteRecord? = null,
    val activeChallenge: PairingChallenge? = null,
    val selectedEventTypes: Set<AlertEventType> = setOf(
        AlertEventType.INPUT_REQUESTED,
        AlertEventType.TASK_FAILED,
    ),
    val lastPairingError: PairingRejectionReason? = null,
    val lastStatusKey: String? = null,
    val lastExportedScriptPreview: String? = null,
    val scriptExported: Boolean = false,
)

/**
 * Android controller bridging [ActivityLedger], generic lock-screen-safe notifications,
 * and [TelegramPairingManager] to Compose UI.
 *
 * Security invariants:
 * - Zero system alerts emitted when notification permission is denied (Activity stays intact).
 * - Android notifications carry fixed generic text only and zero approval action buttons.
 * - Opening an alert requires unlock and rechecks freshness against the source.
 * - Telegram stays OFF by default, rejects non-private recipients, never stores bot tokens,
 *   and enters PENDING_DEACTIVATION honestly when disabled offline.
 */
class AndroidAlertController(
    private val isLocked: () -> Boolean,
    private val onStateChanged: (AlertUiState) -> Unit,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val senderTransportProvider: (profileId: String) -> TelegramSenderTransport? = { null },
) {
    private val ledger = ActivityLedger()
    private val dispatcher = AndroidNotificationDispatcher(ledger)
    private val dispatchEngine = TelegramDispatchEngine(clock = clock)
    private val pairingManager = TelegramPairingManager(clock = clock, dispatchEngine = dispatchEngine)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val stateLock = Any()

    @Volatile
    private var latestState: AlertUiState = AlertUiState(
        telegramRoute = pairingManager.route("personal-owner", "default-profile"),
    )

    val state: AlertUiState
        get() = latestState

    fun selectContext(principal: String, profileId: String) {
        val snapshot = synchronized(stateLock) {
            val route = pairingManager.route(principal, profileId)
            latestState.copy(
                principal = principal,
                profileId = profileId,
                events = ledger.eventsForProfile(profileId),
                openedAlert = null,
                telegramRoute = route,
                activeChallenge = null,
                lastPairingError = null,
                lastStatusKey = null,
            )
        }
        publish(snapshot)
    }

    fun refreshPermissionState(context: Context) {
        val granted = hasNotificationPermission(context)
        val snapshot = synchronized(stateLock) {
            latestState.copy(notificationPermissionGranted = granted)
        }
        publish(snapshot)
    }

    fun setDeviceAlertsEnabled(enabled: Boolean) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            latestState.copy(
                deviceAlertsEnabled = enabled,
                lastStatusKey = if (enabled) "device_alerts_on" else "device_alerts_off",
            )
        }
        publish(snapshot)
    }

    fun recordVerifiedEvent(
        context: Context?,
        event: ActivityEvent,
        locale: AlertLocale,
        explicitPermissionOverride: Boolean? = null,
    ): NotificationEmitResult {
        val permissionAllowed = explicitPermissionOverride
            ?: (context != null && hasNotificationPermission(context))
        val shouldNotify = permissionAllowed && latestState.deviceAlertsEnabled
        val emitResult = dispatcher.onVerifiedEvent(
            event = event,
            permissionGranted = shouldNotify,
            locale = locale,
        )

        var emittedToSystem = 0
        val payload = emitResult.payload
        if (context != null && emitResult.systemAlertsEmitted == 1 && payload != null) {
            ensureNotificationChannel(context)
            emittedToSystem = postGenericSystemNotification(
                context = context,
                notificationId = payload.notificationId.hashCode(),
                title = payload.title,
                body = payload.body,
            )
        }

        val snapshot = synchronized(stateLock) {
            latestState.copy(
                events = ledger.eventsForProfile(latestState.profileId),
                notificationPermissionGranted = permissionAllowed,
                systemAlertsEmittedCount = latestState.systemAlertsEmittedCount + if (context != null) {
                    emittedToSystem
                } else {
                    emitResult.systemAlertsEmitted
                },
            )
        }
        publish(snapshot)
        return emitResult
    }

    fun openAlert(
        eventId: String,
        freshnessCheck: (ActivityEvent) -> AlertStatus?,
    ): ActivityAlertView? {
        val view = ledger.openAlert(
            profileId = latestState.profileId,
            eventId = eventId,
            isUnlocked = !isLocked(),
            freshnessCheck = freshnessCheck,
        )
        val snapshot = synchronized(stateLock) {
            latestState.copy(
                events = ledger.eventsForProfile(latestState.profileId),
                openedAlert = view,
            )
        }
        publish(snapshot)
        return view
    }

    fun closeOpenedAlert() {
        val snapshot = synchronized(stateLock) {
            latestState.copy(openedAlert = null)
        }
        publish(snapshot)
    }

    fun setSetupEligibility(hasSupportedHookOrSender: Boolean, unavailableReason: String? = null) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val route = pairingManager.checkSetupEligibility(
                principal = latestState.principal,
                profileId = latestState.profileId,
                hasSupportedHookOrSender = hasSupportedHookOrSender,
                unavailableReason = unavailableReason?.let(::redactTelegramBotUrl),
            )
            latestState.copy(
                telegramRoute = route,
                activeChallenge = null,
                lastPairingError = null,
            )
        }
        publish(snapshot)
    }

    fun startPairingChallenge(recipientIdText: String, chatType: TelegramChatType) {
        if (isLocked()) return
        val parsedId = recipientIdText.trim().toLongOrNull()
        if (parsedId == null) {
            val err = synchronized(stateLock) {
                latestState.copy(lastPairingError = PairingRejectionReason.INVALID_RECIPIENT_ID)
            }
            publish(err)
            return
        }
        val snapshot = synchronized(stateLock) {
            when (
                val res = pairingManager.startChallenge(
                    principal = latestState.principal,
                    profileId = latestState.profileId,
                    recipient = TelegramRecipient(parsedId, chatType),
                )
            ) {
                is PairingActionResult.Ok -> latestState.copy(
                    telegramRoute = res.route,
                    activeChallenge = res.challenge,
                    lastPairingError = null,
                    lastStatusKey = "challenge_started",
                )
                is PairingActionResult.Rejected -> latestState.copy(
                    telegramRoute = res.route,
                    activeChallenge = null,
                    lastPairingError = res.reason,
                )
            }
        }
        publish(snapshot)
    }

    fun verifyChallengeResponse(code: String, observedRecipientIdText: String, observedChatType: TelegramChatType) {
        if (isLocked()) return
        val observedId = observedRecipientIdText.trim().toLongOrNull()
        val snapshot = synchronized(stateLock) {
            val challenge = latestState.activeChallenge ?: return@synchronized latestState.copy(
                lastPairingError = PairingRejectionReason.NO_ACTIVE_CHALLENGE,
            )
            if (observedId == null) {
                return@synchronized latestState.copy(
                    lastPairingError = PairingRejectionReason.INVALID_RECIPIENT_ID,
                )
            }
            when (
                val res = pairingManager.verifyChallengeResponse(
                    challengeId = challenge.challengeId,
                    code = code.trim(),
                    observedPrincipal = latestState.principal,
                    observedProfileId = latestState.profileId,
                    observedRecipient = TelegramRecipient(observedId, observedChatType),
                )
            ) {
                is PairingActionResult.Ok -> latestState.copy(
                    telegramRoute = res.route,
                    activeChallenge = null,
                    lastPairingError = null,
                    lastStatusKey = "challenge_verified_awaiting_test_consent",
                )
                is PairingActionResult.Rejected -> latestState.copy(
                    telegramRoute = res.route,
                    activeChallenge = if (res.reason == PairingRejectionReason.CHALLENGE_EXPIRED ||
                        res.reason == PairingRejectionReason.CHALLENGE_REPLAYED
                    ) {
                        null
                    } else {
                        latestState.activeChallenge
                    },
                    lastPairingError = res.reason,
                )
            }
        }
        publish(snapshot)
    }

    fun sendApprovedTest(
        separateTestConsent: Boolean,
        locale: AlertLocale,
        transport: TelegramSenderTransport? = null,
    ) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val effectiveTransport = transport ?: senderTransportProvider(latestState.profileId)
                ?: return@synchronized latestState.copy(
                    lastPairingError = PairingRejectionReason.TEST_SEND_FAILED,
                    lastStatusKey = "test_sender_unavailable",
                )
            when (
                val res = pairingManager.sendPairingTest(
                    principal = latestState.principal,
                    profileId = latestState.profileId,
                    separateTestConsent = separateTestConsent,
                    locale = locale,
                    transport = effectiveTransport,
                )
            ) {
                is PairingActionResult.Ok -> latestState.copy(
                    telegramRoute = res.route,
                    lastPairingError = null,
                    lastStatusKey = "test_sent_awaiting_receipt",
                )
                is PairingActionResult.Rejected -> latestState.copy(
                    telegramRoute = res.route,
                    lastPairingError = res.reason,
                )
            }
        }
        publish(snapshot)
    }

    fun confirmReceiptInApp(confirmed: Boolean) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            when (
                val res = pairingManager.confirmReceiptInApp(
                    principal = latestState.principal,
                    profileId = latestState.profileId,
                    confirmed = confirmed,
                )
            ) {
                is PairingActionResult.Ok -> latestState.copy(
                    telegramRoute = res.route,
                    lastPairingError = null,
                    lastStatusKey = if (confirmed) "receipt_confirmed_select_events" else "pairing_cancelled",
                )
                is PairingActionResult.Rejected -> latestState.copy(
                    telegramRoute = res.route,
                    lastPairingError = res.reason,
                )
            }
        }
        publish(snapshot)
    }

    fun toggleEventType(eventType: AlertEventType) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val next = latestState.selectedEventTypes.toMutableSet()
            if (!next.add(eventType)) next.remove(eventType)
            latestState.copy(selectedEventTypes = next, lastPairingError = null)
        }
        publish(snapshot)
    }

    fun enableRoutineAlerts() {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            when (
                val res = pairingManager.enableRoutineAlerts(
                    principal = latestState.principal,
                    profileId = latestState.profileId,
                    selectedEvents = latestState.selectedEventTypes,
                )
            ) {
                is PairingActionResult.Ok -> latestState.copy(
                    telegramRoute = res.route,
                    lastPairingError = null,
                    lastStatusKey = "telegram_enabled",
                )
                is PairingActionResult.Rejected -> latestState.copy(
                    telegramRoute = res.route,
                    lastPairingError = res.reason,
                )
            }
        }
        publish(snapshot)
    }

    fun cancelPairing() {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val route = pairingManager.cancelPairing(latestState.principal, latestState.profileId)
            latestState.copy(
                telegramRoute = route,
                activeChallenge = null,
                lastPairingError = null,
                lastStatusKey = "pairing_cancelled",
            )
        }
        publish(snapshot)
    }

    fun disableTelegram(vpsOnline: Boolean, vpsAcknowledged: Boolean) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val route = pairingManager.disable(
                principal = latestState.principal,
                profileId = latestState.profileId,
                vpsOnline = vpsOnline,
                vpsAcknowledged = vpsAcknowledged,
            )
            latestState.copy(
                telegramRoute = route,
                activeChallenge = null,
                lastPairingError = null,
                lastStatusKey = if (route.state == TelegramRouteState.PENDING_DEACTIVATION) {
                    "pending_deactivation_offline"
                } else {
                    "telegram_disabled"
                },
            )
        }
        publish(snapshot)
    }

    fun acknowledgeVpsDeactivation() {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val route = pairingManager.acknowledgeVpsDeactivation(
                principal = latestState.principal,
                profileId = latestState.profileId,
            )
            latestState.copy(
                telegramRoute = route,
                lastPairingError = null,
                lastStatusKey = "telegram_disabled",
            )
        }
        publish(snapshot)
    }

    /**
     * Generates the token-free Python 3 VPS sender script only after explicit user consent.
     */
    fun exportSenderScript(
        explicitConsent: Boolean,
        configPath: String = VpsTelegramScriptGenerator.DEFAULT_CONFIG_PATH,
        onExport: ((String) -> Unit)? = null,
    ): Boolean {
        if (isLocked() || !explicitConsent) return false
        val script = try {
            VpsTelegramScriptGenerator.generateSenderScript(configPath)
        } catch (_: IllegalArgumentException) {
            return false
        }
        onExport?.invoke(script)
        val snapshot = synchronized(stateLock) {
            latestState.copy(
                lastExportedScriptPreview = script,
                scriptExported = true,
                lastStatusKey = "sender_script_ready",
            )
        }
        publish(snapshot)
        return true
    }

    fun formatPairingTestPreview(locale: AlertLocale): String =
        GenericNotificationFormatter.formatTelegramPairingTest(locale)

    private fun postGenericSystemNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
    ): Int {
        if (!hasNotificationPermission(context)) return 0
        val publicVersion = NotificationCompat.Builder(context, GENERIC_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        // Strictly zero action buttons on notifications (FR-025, SEC-012).
        val notification = NotificationCompat.Builder(context, GENERIC_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            1
        } catch (_: SecurityException) {
            0
        }
    }

    private fun publish(next: AlertUiState) {
        latestState = next
        if (Looper.myLooper() == Looper.getMainLooper()) {
            onStateChanged(next)
        } else {
            mainHandler.post { onStateChanged(latestState) }
        }
    }

    companion object {
        const val GENERIC_CHANNEL_ID = "mythen_generic_alerts"

        fun hasNotificationPermission(context: Context): Boolean {
            val managerEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
            if (!managerEnabled) return false
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        fun ensureNotificationChannel(context: Context) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(GENERIC_CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                GENERIC_CHANNEL_ID,
                "Mythen status alerts",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Generic alerts with no host, command, or secret details."
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            }
            manager.createNotificationChannel(channel)
        }
    }
}
