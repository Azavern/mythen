package com.mythen.android.alerts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.mythen.android.ui.CodeBlock
import com.mythen.android.ui.DangerTextButton
import com.mythen.android.ui.MythenScaffold
import com.mythen.android.ui.MythenSpacing
import com.mythen.android.ui.MythenThemeDefaults
import com.mythen.android.ui.PrimaryButton
import com.mythen.android.ui.QuietTextButton
import com.mythen.android.ui.SecondaryTonalButton
import com.mythen.core.alerts.TransportResult
import com.mythen.android.ui.StatusBanner
import com.mythen.android.ui.StatusPill
import com.mythen.android.ui.StatusTone
import com.mythen.android.ui.SummaryRow
import com.mythen.android.ui.SurfaceCard
import com.mythen.core.alerts.AlertEventType
import com.mythen.core.alerts.AlertLocale
import com.mythen.core.alerts.AlertStatus
import com.mythen.core.alerts.GenericNotificationFormatter
import com.mythen.core.alerts.TelegramChatType
import com.mythen.core.alerts.TelegramRouteState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * UI-11 verified Activity feed. Never displays approval buttons on notifications or stale alerts.
 */
@Composable
fun ActivityScreen(
    state: AlertUiState,
    isIndonesian: Boolean,
    onBack: (() -> Unit)? = null,
    onOpenAlert: (String) -> Unit,
    onCloseAlert: () -> Unit,
    onOpenNotifications: () -> Unit,
    onSwitchServer: (() -> Unit)? = null,
) {
    val labels = remember(isIndonesian) { AlertLabels(isIndonesian) }
    val semantic = MythenThemeDefaults.semanticColors
    val formatter = remember {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.ROOT).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }

    MythenScaffold(
        title = labels.activityTitle,
        onBack = onBack,
        backLabel = labels.back,
        showDivider = true,
        actions = {
            if (onSwitchServer != null) {
                IconButton(
                    onClick = onSwitchServer,
                    modifier = Modifier.size(MythenSpacing.minTouch),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = if (isIndonesian) "Ganti server" else "Switch server",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        },
    ) {
        StatusBanner(
            text = labels.noApprovalButtonsNote,
            icon = Icons.Rounded.Security,
            tone = StatusTone.NEUTRAL,
        )

        SecondaryTonalButton(
            text = labels.openNotificationSettings,
            icon = Icons.Rounded.Notifications,
            onClick = onOpenNotifications,
        )

        val opened = state.openedAlert
        if (opened != null) {
            SurfaceCard {
                Text(
                    text = labels.alertDetailHeading,
                    style = MaterialTheme.typography.titleMedium,
                )
                StatusPill(
                    text = labels.alertStatusText(opened.event.status),
                    icon = if (opened.event.stale || opened.event.needsRefresh) {
                        Icons.Rounded.WarningAmber
                    } else {
                        Icons.Rounded.CheckCircle
                    },
                    tone = when {
                        opened.requiresUnlock || opened.event.stale || opened.event.needsRefresh -> StatusTone.WARNING
                        opened.event.status == AlertStatus.FAILED -> StatusTone.DANGER
                        else -> StatusTone.NEUTRAL
                    },
                    politeLiveRegion = true,
                )
                StatusBanner(
                    text = labels.alertMessageText(opened.statusMessageKey),
                    icon = if (opened.requiresUnlock || opened.event.stale) {
                        Icons.Rounded.WarningAmber
                    } else {
                        Icons.Rounded.Security
                    },
                    tone = if (opened.requiresUnlock || opened.event.stale) {
                        StatusTone.WARNING
                    } else {
                        StatusTone.ACCENT
                    },
                    politeLiveRegion = true,
                )
                SummaryRow(
                    label = labels.lastObserved,
                    value = formatter.format(Date(opened.event.observedAtMs)),
                    monospace = true,
                )
                QuietTextButton(
                    text = labels.close,
                    onClick = onCloseAlert,
                )
            }
        }

        if (state.events.isEmpty()) {
            SurfaceCard {
                Text(
                    text = labels.activityEmpty,
                    style = MaterialTheme.typography.bodyMedium,
                    color = semantic.subtleText,
                )
            }
        } else {
            state.events.forEach { event ->
                SurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = labels.summaryText(event.summaryKey),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        StatusPill(
                            text = labels.alertStatusText(event.status),
                            icon = when {
                                event.stale || event.needsRefresh -> Icons.Rounded.WarningAmber
                                event.status == AlertStatus.FAILED -> Icons.Rounded.ErrorOutline
                                else -> Icons.Rounded.CheckCircle
                            },
                            tone = when {
                                event.stale || event.needsRefresh || event.status == AlertStatus.WAITING_INPUT -> StatusTone.WARNING
                                event.status == AlertStatus.FAILED -> StatusTone.DANGER
                                event.status == AlertStatus.COMPLETED -> StatusTone.SUCCESS
                                else -> StatusTone.NEUTRAL
                            },
                        )
                    }
                    SummaryRow(
                        label = labels.lastObserved,
                        value = formatter.format(Date(event.observedAtMs)),
                        monospace = true,
                    )
                    if (event.stale || event.needsRefresh) {
                        StatusBanner(
                            text = labels.staleRefreshNote,
                            icon = Icons.Rounded.WarningAmber,
                            tone = StatusTone.WARNING,
                        )
                    }
                    SecondaryTonalButton(
                        text = labels.openEvent,
                        icon = Icons.Rounded.Refresh,
                        onClick = { onOpenAlert(event.eventId) },
                    )
                }
            }
        }
    }
}

/**
 * UI-16 Android notifications and optional VPS Telegram pairing screen.
 * Keeps Activity usable with denied permission and exposes all 8 TelegramRouteState values honestly.
 */
@Composable
fun NotificationsTelegramScreen(
    state: AlertUiState,
    isIndonesian: Boolean,
    onBack: () -> Unit,
    onRequestAndroidPermission: () -> Unit,
    onToggleDeviceAlerts: (Boolean) -> Unit,
    onStartChallenge: (String, TelegramChatType) -> Unit,
    serverLabel: String,
    onCheckSender: () -> Unit,
    onVerifyChallenge: (String) -> Unit,
    onSendApprovedTest: (Boolean) -> Unit,
    onConfirmReceipt: (Boolean) -> Unit,
    onToggleEventType: (AlertEventType) -> Unit,
    onEnableRoutineAlerts: () -> Unit,
    onCancelPairing: () -> Unit,
    onDisableOnline: () -> Unit,
    onDisableOffline: () -> Unit,
    onAcknowledgeDeactivation: () -> Unit,
    onExportSenderScript: (Boolean) -> Unit,
) {
    val labels = remember(isIndonesian) { AlertLabels(isIndonesian) }
    val locale = if (isIndonesian) AlertLocale.ID else AlertLocale.EN
    val semantic = MythenThemeDefaults.semanticColors
    val route = state.telegramRoute
    val routeState = route?.state ?: TelegramRouteState.DISABLED

    val config = state.config
    var scriptConsentChecked by remember(state.profileId) { mutableStateOf(false) }

    MythenScaffold(
        title = labels.notificationsTitle,
        onBack = onBack,
        backLabel = labels.back,
        showDivider = true,
    ) {
        // Card 1: Android local generic alerts
        SurfaceCard {
            Text(
                text = labels.androidAlertsHeading,
                style = MaterialTheme.typography.titleMedium,
            )
            StatusPill(
                text = if (state.notificationPermissionGranted) labels.permissionGranted else labels.permissionDenied,
                icon = if (state.notificationPermissionGranted) Icons.Rounded.Notifications else Icons.Rounded.NotificationsOff,
                tone = if (state.notificationPermissionGranted) StatusTone.SUCCESS else StatusTone.WARNING,
                politeLiveRegion = true,
            )
            Text(
                text = labels.privacyNoteAndroid,
                style = MaterialTheme.typography.bodyMedium,
                color = semantic.subtleText,
            )
            if (!state.notificationPermissionGranted) {
                SecondaryTonalButton(
                    text = labels.requestPermission,
                    onClick = onRequestAndroidPermission,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = labels.deviceAlertsToggle,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = state.deviceAlertsEnabled,
                    onCheckedChange = onToggleDeviceAlerts,
                )
            }
        }

        // Card 2: Optional Telegram (VPS) pairing & 8-state machine
        SurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = labels.telegramHeading,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                StatusPill(
                    text = labels.routeStateLabel(routeState),
                    icon = when (routeState) {
                        TelegramRouteState.ENABLED,
                        TelegramRouteState.RECEIPT_CONFIRMED,
                        -> Icons.Rounded.CheckCircle
                        TelegramRouteState.PENDING_DEACTIVATION,
                        TelegramRouteState.CHALLENGE_PENDING,
                        TelegramRouteState.TEST_SENT,
                        -> Icons.Rounded.WarningAmber
                        TelegramRouteState.UNAVAILABLE -> Icons.Rounded.ErrorOutline
                        else -> Icons.Rounded.NotificationsOff
                    },
                    tone = when (routeState) {
                        TelegramRouteState.ENABLED -> StatusTone.SUCCESS
                        TelegramRouteState.RECEIPT_CONFIRMED,
                        TelegramRouteState.TEST_SENT,
                        TelegramRouteState.CHALLENGE_PENDING,
                        -> StatusTone.ACCENT
                        TelegramRouteState.PENDING_DEACTIVATION -> StatusTone.WARNING
                        TelegramRouteState.UNAVAILABLE -> StatusTone.DANGER
                        else -> StatusTone.NEUTRAL
                    },
                    politeLiveRegion = true,
                )
            }

            Text(
                text = labels.telegramDisclosure,
                style = MaterialTheme.typography.bodyMedium,
                color = semantic.subtleText,
            )

            if (state.lastPairingError != null) {
                StatusBanner(
                    text = labels.rejectionLabel(state.lastPairingError),
                    icon = Icons.Rounded.ErrorOutline,
                    tone = StatusTone.DANGER,
                    politeLiveRegion = true,
                )
            }

            if (serverLabel.isEmpty()) {
                Text(labels.noServer)
                return@SurfaceCard
            }
            SummaryRow(label = labels.server, value = serverLabel)
            if (config != null) SummaryRow(label = labels.recipientIdLabel, value = config.recipient.toString())
            when (state.lastStatusKey) {
                "check_again" -> StatusBanner(text = labels.checkAgain, icon = Icons.Rounded.WarningAmber, tone = StatusTone.WARNING, politeLiveRegion = true)
                "proof_missing" -> StatusBanner(text = labels.proofMissing, icon = Icons.Rounded.WarningAmber, tone = StatusTone.WARNING, politeLiveRegion = true)
                "still_pending" -> StatusBanner(text = labels.pending, icon = Icons.Rounded.WarningAmber, tone = StatusTone.WARNING, politeLiveRegion = true)
                "telegram_disabled" -> StatusBanner(text = labels.routeStateLabel(TelegramRouteState.DISABLED), icon = Icons.Rounded.CheckCircle, tone = StatusTone.NEUTRAL, politeLiveRegion = true)
            }
            when (state.delivery) {
                TransportResult.ACCEPTED -> if (routeState == TelegramRouteState.ENABLED) StatusBanner(text = labels.accepted, icon = Icons.Rounded.CheckCircle, tone = StatusTone.SUCCESS, politeLiveRegion = true)
                TransportResult.TIMEOUT_UNCERTAIN -> StatusBanner(text = labels.uncertain, icon = Icons.Rounded.WarningAmber, tone = StatusTone.WARNING, politeLiveRegion = true)
                TransportResult.RATE_LIMITED -> StatusBanner(text = labels.limited, icon = Icons.Rounded.WarningAmber, tone = StatusTone.WARNING, politeLiveRegion = true)
                TransportResult.FAILED -> StatusBanner(text = labels.failed, icon = Icons.Rounded.ErrorOutline, tone = StatusTone.DANGER, politeLiveRegion = true)
                null -> Unit
            }
            HorizontalDivider(color = semantic.borderSubtle)
            if (state.busy) {
                Text(labels.checking)
                return@SurfaceCard
            }

            when (routeState) {
                TelegramRouteState.UNAVAILABLE, TelegramRouteState.DISABLED -> {
                    when {
                        config == null -> {
                            var showSetupGuide by remember { mutableStateOf(false) }
                            if (showSetupGuide) {
                                androidx.compose.material3.AlertDialog(
                                    onDismissRequest = { showSetupGuide = false },
                                    title = { Text(if (isIndonesian) "Panduan penyiapan Telegram" else "Telegram setup guide") },
                                    text = { Text(labels.needsVerifiedHook) },
                                    confirmButton = {
                                        androidx.compose.material3.TextButton(onClick = { showSetupGuide = false }) {
                                            Text(labels.close)
                                        }
                                    },
                                )
                            }
                            Text(
                                text = if (isIndonesian) {
                                    "Siapkan bot khusus dan telegram.json (izin 0600) di VPS, lalu periksa koneksinya."
                                } else {
                                    "Prepare a dedicated bot and telegram.json (0600) on the VPS, then check configuration."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.subtleText,
                            )
                            QuietTextButton(
                                text = if (isIndonesian) "Buka panduan penyiapan" else "View setup guide",
                                onClick = { showSetupGuide = true },
                            )
                            SecondaryTonalButton(text = labels.check, onClick = onCheckSender)
                        }
                        config.enabled -> {
                            Text(labels.remoteActive)
                            Text(labels.disableScope)
                            SecondaryTonalButton(text = labels.disableAlertsOnline, onClick = onDisableOnline)
                        }
                        else -> {
                            PrimaryButton(
                                text = labels.startVerification,
                                onClick = { onStartChallenge(config.recipient.toString(), TelegramChatType.PRIVATE) },
                            )
                            QuietTextButton(text = labels.check, onClick = onCheckSender)
                        }
                    }
                }
                TelegramRouteState.CHALLENGE_PENDING -> {
                    val challenge = state.activeChallenge
                    if (challenge != null) {
                        Text(labels.enterChallengeInput)
                        Text(labels.challengeCodeLabel, style = MaterialTheme.typography.labelMedium)
                        SelectionContainer { Text(challenge.code) }
                        PrimaryButton(
                            text = labels.verifyChallenge,
                            onClick = { onVerifyChallenge(challenge.challengeId) },
                        )
                    }
                    QuietTextButton(text = labels.cancel, onClick = onCancelPairing)
                }
                TelegramRouteState.SETUP_INCOMPLETE -> {
                    CodeBlock(
                        label = labels.testPreviewLabel,
                        text = GenericNotificationFormatter.formatTelegramPairingTest(locale),
                    )
                    PrimaryButton(
                        text = labels.sendApprovedTest,
                        icon = Icons.AutoMirrored.Rounded.Send,
                        onClick = { onSendApprovedTest(true) },
                    )
                    QuietTextButton(
                        text = labels.cancel,
                        onClick = onCancelPairing,
                    )
                }

                TelegramRouteState.TEST_SENT -> {
                    StatusBanner(
                        text = labels.waitingReceiptNote,
                        icon = Icons.Rounded.WarningAmber,
                        tone = StatusTone.ACCENT,
                    )
                    PrimaryButton(
                        text = labels.confirmReceipt,
                        icon = Icons.Rounded.CheckCircle,
                        onClick = { onConfirmReceipt(true) },
                    )
                    DangerTextButton(
                        text = labels.didNotArrive,
                        onClick = { onConfirmReceipt(false) },
                    )
                }

                TelegramRouteState.RECEIPT_CONFIRMED -> {
                    Text(labels.enableScope)
                    Text(
                        text = labels.eventTypesLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = semantic.subtleText,
                    )
                    AlertEventType.entries.forEach { eventType ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                        ) {
                            Checkbox(
                                checked = eventType in state.selectedEventTypes,
                                onCheckedChange = { onToggleEventType(eventType) },
                            )
                            Text(
                                text = labels.eventTypeLabel(eventType),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    PrimaryButton(
                        text = labels.enableAlerts,
                        enabled = state.selectedEventTypes.isNotEmpty(),
                        onClick = onEnableRoutineAlerts,
                    )
                    QuietTextButton(
                        text = labels.cancel,
                        onClick = onCancelPairing,
                    )
                }

                TelegramRouteState.ENABLED -> {
                    Text(labels.disableScope)
                    SummaryRow(
                        label = labels.eventTypesLabel,
                        value = route?.enabledEvents.orEmpty().joinToString(", ") { labels.eventTypeLabel(it) },
                    )
                    SecondaryTonalButton(
                        text = labels.disableAlertsOnline,
                        onClick = onDisableOnline,
                    )
                    DangerTextButton(
                        text = labels.disableAlertsOffline,
                        onClick = onDisableOffline,
                    )
                }

                TelegramRouteState.PENDING_DEACTIVATION -> {
                    StatusBanner(
                        text = labels.pendingDeactivationWarning,
                        icon = Icons.Rounded.WarningAmber,
                        tone = StatusTone.WARNING,
                        politeLiveRegion = true,
                    )
                    if (config?.enabled == true) {
                        Text(labels.disableScope)
                        SecondaryTonalButton(text = labels.disableAlertsOnline, onClick = onDisableOnline)
                    }
                    PrimaryButton(
                        text = labels.acknowledgeDeactivation,
                        onClick = onAcknowledgeDeactivation,
                    )
                }
            }
        }

        // Card 3: Optional VPS sender script generation with explicit consent (collapsed by default)
        var showScriptCard by remember { mutableStateOf(false) }
        SurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = labels.exportScriptHeading,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                androidx.compose.material3.TextButton(onClick = { showScriptCard = !showScriptCard }) {
                    Text(
                        if (showScriptCard) (if (isIndonesian) "Tutup" else "Hide")
                        else (if (isIndonesian) "Buka" else "Show"),
                    )
                }
            }
            if (showScriptCard) {
                Text(
                    text = labels.exportScriptNote,
                    style = MaterialTheme.typography.bodyMedium,
                    color = semantic.subtleText,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                ) {
                    Checkbox(
                        checked = scriptConsentChecked,
                        onCheckedChange = { scriptConsentChecked = it },
                    )
                    Text(
                        text = labels.exportScriptConsent,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
                SecondaryTonalButton(
                    text = labels.exportScriptButton,
                    enabled = scriptConsentChecked,
                    onClick = { onExportSenderScript(true) },
                )
                val preview = state.lastExportedScriptPreview
                if (preview != null) {
                    CodeBlock(
                        label = labels.senderConfigLabel,
                        text = preview,
                        scrollableHorizontally = true,
                    )
                }
            }
        }
    }
}
