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
import com.mythen.core.alerts.VpsTelegram
import com.mythen.core.alerts.TransportResult
import com.mythen.core.ssh.SshConnection
import java.util.concurrent.Executors
import com.mythen.core.alerts.VpsTelegramScriptGenerator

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
    val selectedEventTypes: Set<AlertEventType> = emptySet(),
    val config: VpsTelegram.Binding? = null,
    val busy: Boolean = false,
    val delivery: TransportResult? = null,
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
    private val connectionProvider: (String) -> SshConnection?,
) {
    private val ledger = ActivityLedger()
    private val dispatcher = AndroidNotificationDispatcher(ledger)
    private val dispatchEngine = TelegramDispatchEngine(clock = clock)
    private val pairingManager = TelegramPairingManager(clock = clock, dispatchEngine = dispatchEngine)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val stateLock = Any()
    @Volatile private var generation = 0L
    private var verifiedUntil = 0L
    private var testLocale = AlertLocale.EN
    private var bindingConnection: SshConnection? = null

    @Volatile
    private var latestState: AlertUiState = AlertUiState(
        telegramRoute = pairingManager.checkSetupEligibility("personal-owner", "default-profile", false),
    )

    val state: AlertUiState
        get() = latestState

    fun selectContext(principal: String, profileId: String) {
        if (state.principal == principal && state.profileId == profileId) return
        generation++
        val old = state
        if (old.telegramRoute?.state in pairingStates) pairingManager.cancelPairing(old.principal, old.profileId)
        bindingConnection = null
        verifiedUntil = 0L
        val previous = pairingManager.route(principal, profileId)
        val route = if (previous.pendingDeactivation) previous
            else pairingManager.checkSetupEligibility(principal, profileId, false)
        publish(AlertUiState(
            principal = principal, profileId = profileId, telegramRoute = route,
            events = ledger.eventsForProfile(profileId),
            deviceAlertsEnabled = old.deviceAlertsEnabled,
            notificationPermissionGranted = old.notificationPermissionGranted,
            systemAlertsEmittedCount = old.systemAlertsEmittedCount,
        ))
    }

    fun onLockOrBackground() {
        generation++
        if (state.busy) invalidateBinding()
    }

    private fun invalidateBinding() {
        bindingConnection = null
        verifiedUntil = 0L
        val route = state.telegramRoute?.takeIf { it.pendingDeactivation }
            ?: pairingManager.checkSetupEligibility(state.principal, state.profileId, false)
        publish(state.copy(config = null, busy = false, activeChallenge = null, telegramRoute = route,
            lastStatusKey = "check_again", selectedEventTypes = emptySet()))
    }

    /** Only the original connection may run the operation or publish a result. */
    private fun <T> remote(
        recheck: Boolean = false,
        perform: (VpsTelegram) -> T,
        complete: (T) -> Unit,
    ) {
        val captured = state
        if (isLocked() || captured.busy) return
        val connection = connectionProvider(captured.profileId)
        if (connection == null || !connection.active || (!recheck && connection !== bindingConnection)) {
            invalidateBinding()
            return
        }
        val token = ++generation
        publish(captured.copy(busy = true, lastPairingError = null, lastStatusKey = null))
        worker.execute {
            fun valid() = generation == token && !isLocked() && connection.active &&
                connection === connectionProvider(captured.profileId)
            val result = runCatching {
                check(valid())
                perform(VpsTelegram(connection, captured.profileId))
            }
            mainHandler.post {
                if (generation != token) return@post
                if (!valid() || result.isFailure) {
                    invalidateBinding()
                    return@post
                }
                bindingConnection = connection
                latestState = state.copy(busy = false)
                complete(result.getOrThrow())
            }
        }
    }

    private fun dispatch(event: ActivityEvent) {
        val route = state.telegramRoute ?: return
        val config = state.config ?: return
        val connection = bindingConnection ?: return
        if (event.profileId != route.profileId || route.state != TelegramRouteState.ENABLED ||
            event.toAlertEventType() !in route.enabledEvents || !config.enabled || isLocked()) return
        val token = generation
        worker.execute {
            if (generation != token || state.telegramRoute != route || isLocked() ||
                connectionProvider(route.profileId) !== connection) return@execute
            val result = VpsTelegram(connection, route.profileId).notify(config, event)
            mainHandler.post {
                if (generation == token && state.telegramRoute == route) publish(state.copy(delivery = result))
            }
        }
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
        if (emitResult.recordedInActivity) dispatch(event)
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

    fun checkSender() {
        if (state.telegramRoute?.state !in setOf(TelegramRouteState.UNAVAILABLE, TelegramRouteState.DISABLED)) return
        remote(recheck = true, perform = { it.check() }) { config ->
            if (config == null) {
                invalidateBinding()
                return@remote
            }
            // An already enabled remote route may be revoked. Never inherit its delivery grant.
            val route = pairingManager.checkSetupEligibility(state.principal, state.profileId, !config.enabled)
            publish(state.copy(telegramRoute = route, config = config, lastStatusKey = "checked"))
        }
    }

    fun startPairingChallenge(recipientIdText: String, chatType: TelegramChatType) {
        if (isLocked() || state.busy || state.telegramRoute?.state != TelegramRouteState.DISABLED) return
        val config = state.config ?: return
        if (config.enabled || recipientIdText.toLongOrNull() != config.recipient ||
            connectionProvider(state.profileId) !== bindingConnection) {
            invalidateBinding()
            return
        }
        when (val res = pairingManager.startChallenge(state.principal, state.profileId,
            TelegramRecipient(config.recipient, chatType))) {
            is PairingActionResult.Ok -> publish(state.copy(
                telegramRoute = res.route, activeChallenge = res.challenge,
                selectedEventTypes = emptySet(), lastPairingError = null, lastStatusKey = null,
            ))
            is PairingActionResult.Rejected -> publish(state.copy(lastPairingError = res.reason))
        }
    }

    fun verifyChallengeResponse(challengeId: String) {
        val challenge = state.activeChallenge?.takeIf { it.challengeId == challengeId } ?: return
        val config = state.config ?: return
        if (clock() >= challenge.expiresAtMs) {
            cancelPairing()
            publish(state.copy(lastPairingError = PairingRejectionReason.CHALLENGE_EXPIRED))
            return
        }
        remote(perform = { it.verify(config, challenge) }) { verified ->
            if (!verified) {
                publish(state.copy(lastStatusKey = "proof_missing"))
                return@remote
            }
            when (val res = pairingManager.verifyChallengeResponse(
                challengeId, challenge.code, state.principal, state.profileId,
                TelegramRecipient(config.recipient, TelegramChatType.PRIVATE),
            )) {
                is PairingActionResult.Ok -> {
                    verifiedUntil = challenge.expiresAtMs
                    publish(state.copy(telegramRoute = res.route, activeChallenge = null))
                }
                is PairingActionResult.Rejected -> {
                    cancelPairing()
                    publish(state.copy(lastPairingError = res.reason))
                }
            }
        }
    }

    fun sendApprovedTest(separateTestConsent: Boolean, locale: AlertLocale) {
        if (!separateTestConsent || state.telegramRoute?.state != TelegramRouteState.SETUP_INCOMPLETE) return
        val config = state.config ?: return
        val deadline = verifiedUntil
        if (clock() >= deadline) {
            cancelPairing()
            publish(state.copy(lastPairingError = PairingRejectionReason.CHALLENGE_EXPIRED))
            return
        }
        remote(perform = { sender ->
            check(clock() < deadline)
            sender.test(config, locale)
        }) { result ->
            testLocale = locale
            val res = pairingManager.sendPairingTest(state.principal, state.profileId, true, locale) { _, _ -> result }
            if (res is PairingActionResult.Ok) {
                publish(state.copy(telegramRoute = res.route, delivery = result))
            } else {
                cancelPairing()
                publish(state.copy(delivery = result, lastStatusKey = "test_failed"))
            }
        }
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
        val config = state.config ?: return
        val selected = state.selectedEventTypes
        if (state.telegramRoute?.state != TelegramRouteState.RECEIPT_CONFIRMED || selected.isEmpty()) return
        val deadline = verifiedUntil
        remote(perform = {
            check(clock() < deadline)
            it.enable(config, selected, testLocale)
        }) { enabled ->
            if (enabled == null) {
                invalidateBinding()
                return@remote
            }
            when (val res = pairingManager.enableRoutineAlerts(state.principal, state.profileId, selected)) {
                is PairingActionResult.Ok -> publish(state.copy(
                    telegramRoute = res.route, config = enabled, lastStatusKey = "telegram_enabled", delivery = null,
                ))
                is PairingActionResult.Rejected -> invalidateBinding()
            }
        }
    }

    fun cancelPairing() {
        if (isLocked() || state.busy || state.telegramRoute?.state !in pairingStates) return
        verifiedUntil = 0L
        val route = pairingManager.cancelPairing(state.principal, state.profileId)
        publish(state.copy(telegramRoute = route, activeChallenge = null, lastPairingError = null,
            selectedEventTypes = emptySet(), lastStatusKey = null))
    }

    fun disableTelegram(vpsOnline: Boolean, vpsAcknowledged: Boolean) {
        if (isLocked() || state.busy || vpsAcknowledged) return
        val config = state.config?.takeIf { it.enabled } ?: return
        generation++
        val route = pairingManager.disable(state.principal, state.profileId, vpsOnline, false)
        publish(state.copy(telegramRoute = route, delivery = null, lastPairingError = null))
        if (vpsOnline) remote(perform = { it.disable(config) }) { confirmed ->
            if (confirmed) confirmedDisabled() else invalidateBinding()
        }
    }

    fun checkDisabled() {
        if (state.telegramRoute?.pendingDeactivation != true) return
        remote(recheck = true, perform = { it.check() }) { config ->
            if (config != null && !config.enabled) confirmedDisabled()
            else publish(state.copy(config = config, lastStatusKey = "still_pending"))
        }
    }

    private fun confirmedDisabled() {
        pairingManager.acknowledgeVpsDeactivation(state.principal, state.profileId)
        val route = pairingManager.checkSetupEligibility(state.principal, state.profileId, false)
        publish(state.copy(telegramRoute = route, config = null, lastStatusKey = "telegram_disabled"))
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
        private val worker = Executors.newSingleThreadExecutor { r ->
            Thread(r, "mythen-alerts").apply { isDaemon = true }
        }
        private val pairingStates = setOf(
            TelegramRouteState.CHALLENGE_PENDING, TelegramRouteState.SETUP_INCOMPLETE,
            TelegramRouteState.TEST_SENT, TelegramRouteState.RECEIPT_CONFIRMED,
        )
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
