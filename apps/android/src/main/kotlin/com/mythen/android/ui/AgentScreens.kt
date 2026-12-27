package com.mythen.android.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mythen.core.agent.AgentApprovalRequest
import com.mythen.core.agent.AgentDecision
import com.mythen.core.agent.AgentEvent
import com.mythen.core.agent.AgentRunSnapshot
import com.mythen.core.agent.AutonomyLevel
import com.mythen.core.agent.CliCapabilitySpec
import com.mythen.core.agent.CliRouteState
import com.mythen.core.agent.CliRouteStatus
import com.mythen.core.agent.CliTool
import com.mythen.core.agent.DecisionResult
import com.mythen.core.agent.DecisionStatus
import com.mythen.core.agent.DefaultCliSpecs
import com.mythen.core.agent.DiscoverableHostTool
import com.mythen.core.agent.EffectiveAutonomy
import com.mythen.core.agent.LiveTestPreview
import com.mythen.core.agent.ToolBinaryObservation
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private data class CliStatusPresentation(
    val icon: ImageVector,
    val tone: StatusTone,
)

private fun cliStatusPresentation(status: CliRouteStatus): CliStatusPresentation = when (status) {
    CliRouteStatus.NOT_CHECKED -> CliStatusPresentation(
        icon = Icons.AutoMirrored.Rounded.HelpOutline,
        tone = StatusTone.NEUTRAL,
    )
    CliRouteStatus.CLI_MISSING -> CliStatusPresentation(
        icon = Icons.Rounded.WarningAmber,
        tone = StatusTone.WARNING,
    )
    CliRouteStatus.LOGGED_IN_UNVERIFIED -> CliStatusPresentation(
        icon = Icons.Rounded.Schedule,
        tone = StatusTone.WARNING,
    )
    CliRouteStatus.MANUAL_CONFIRMED -> CliStatusPresentation(
        icon = Icons.Rounded.CheckCircle,
        tone = StatusTone.ACCENT,
    )
    CliRouteStatus.VERIFIED_STRUCTURED -> CliStatusPresentation(
        icon = Icons.Rounded.Verified,
        tone = StatusTone.SUCCESS,
    )
    CliRouteStatus.UNAVAILABLE -> CliStatusPresentation(
        icon = Icons.Rounded.Block,
        tone = StatusTone.DANGER,
    )
}

private fun decisionStatusPresentation(status: DecisionStatus): CliStatusPresentation = when (status) {
    DecisionStatus.ACKNOWLEDGED,
    DecisionStatus.COMPLETED,
    -> CliStatusPresentation(Icons.Rounded.CheckCircle, StatusTone.SUCCESS)
    DecisionStatus.DENIED -> CliStatusPresentation(Icons.Rounded.Block, StatusTone.NEUTRAL)
    DecisionStatus.EXPIRED,
    DecisionStatus.REJECTED_STALE,
    -> CliStatusPresentation(Icons.Rounded.Schedule, StatusTone.WARNING)
    DecisionStatus.BLOCKED_POLICY,
    DecisionStatus.CONFLICTING_REUSE,
    DecisionStatus.NOT_FOUND,
    -> CliStatusPresentation(Icons.Rounded.ErrorOutline, StatusTone.DANGER)
}

private val EventTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

private fun formatEventTime(atMs: Long): String = try {
    Instant.ofEpochMilli(atMs)
        .atZone(ZoneId.systemDefault())
        .toLocalTime()
        .format(EventTimeFormatter)
} catch (_: Exception) {
    "--:--:--"
}

private fun toolDisplayName(tool: CliTool): String =
    DefaultCliSpecs.firstOrNull { it.tool == tool }?.displayName ?: tool.name

private fun isIndonesianLocale(labels: AgentLabels): Boolean = labels.back == "Kembali"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProviderCliGuideScreen(
    profileId: String,
    hostLabel: String,
    account: String,
    specs: List<CliCapabilitySpec>,
    routes: List<CliRouteState>,
    labels: AgentLabels,
    onBack: (() -> Unit)? = null,
    onOpenTerminalForTool: (CliTool) -> Unit,
    onMarkLoginDone: (CliTool) -> Unit,
    onPrepareLiveTest: (CliTool) -> LiveTestPreview?,
    onCancelLiveTest: (CliTool) -> Unit,
    onApproveLiveTest: (CliTool, String) -> Unit,
    onConfirmManualReply: (CliTool, Boolean) -> Unit,
    onOpenCodex: () -> Unit,
    onOpenAgentPreview: ((CliTool) -> Unit)? = null,
    isLiveMode: Boolean = true,
    hostConnected: Boolean = false,
    binaryDiscoveries: Map<CliTool, ToolBinaryObservation> = emptyMap(),
    hostTools: Map<DiscoverableHostTool, ToolBinaryObservation> = emptyMap(),
    tmuxAvailable: Boolean = false,
    discoveryInProgress: Boolean = false,
    checkingTools: Set<CliTool> = emptySet(),
    discoveryError: String? = null,
    lastDiscoveryAtMs: Long? = null,
    onCheckInstalledClis: (() -> Unit)? = null,
    onCheckSingleCli: ((CliTool) -> Unit)? = null,
    onOpenPersistentTmux: ((CliTool) -> Unit)? = null,
    onSwitchServer: (() -> Unit)? = null,
    onOpenSessions: (() -> Unit)? = null,
    showPracticeDiagnostics: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val semantic = MythenThemeDefaults.semanticColors
    var infoToolName by rememberSaveable(profileId) { mutableStateOf<String?>(null) }
    var activePreview by remember(profileId) { mutableStateOf<LiveTestPreview?>(null) }

    val infoSpec = infoToolName?.let { name -> specs.firstOrNull { it.tool.name == name } }

    MythenScaffold(
        modifier = modifier,
        title = labels.cliGuideTitle,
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
                        contentDescription = if (isIndonesianLocale(labels)) "Ganti server" else "Switch server",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        },
    ) {
        // Host identity & live read-only binary discovery card
        SurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "$hostLabel \u00B7 $account",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                StatusPill(
                    text = when {
                        !isLiveMode -> labels.simulatedBadge
                        hostConnected -> labels.liveModeBadge
                        else -> if (isIndonesianLocale(labels)) "Offline" else "Offline"
                    },
                    icon = when {
                        !isLiveMode -> Icons.Rounded.Science
                        hostConnected -> Icons.Rounded.CloudDone
                        else -> Icons.Rounded.CloudOff
                    },
                    tone = when {
                        !isLiveMode -> StatusTone.ACCENT
                        hostConnected -> StatusTone.SUCCESS
                        else -> StatusTone.WARNING
                    },
                )
            }

            Text(
                text = labels.installNotice,
                style = MaterialTheme.typography.bodySmall,
                color = semantic.subtleText,
            )

            if (onCheckInstalledClis != null) {
                if (!hostConnected) {
                    StatusBanner(
                        text = labels.hostOfflineBanner,
                        icon = Icons.Rounded.CloudOff,
                        tone = StatusTone.WARNING,
                        politeLiveRegion = true,
                    )
                    if (onOpenSessions != null) {
                        SecondaryTonalButton(
                            text = if (isIndonesianLocale(labels)) "Buka Sesi untuk menghubungkan" else "Open Sessions to connect",
                            icon = Icons.Rounded.Terminal,
                            onClick = onOpenSessions,
                        )
                    }
                } else if (discoveryError != null) {
                    StatusBanner(
                        text = labels.discoveryErrorText(discoveryError),
                        icon = Icons.Rounded.ErrorOutline,
                        tone = StatusTone.DANGER,
                        politeLiveRegion = true,
                    )
                } else if (hostTools.isEmpty() && !discoveryInProgress) {
                    Text(
                        text = labels.emptyDiscoveryHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.subtleText,
                    )
                }

                SecondaryTonalButton(
                    text = when {
                        discoveryInProgress -> labels.checkingInstalled
                        discoveryError != null -> labels.retryCheck
                        else -> labels.checkInstalled
                    },
                    onClick = onCheckInstalledClis,
                    enabled = hostConnected && !discoveryInProgress,
                    icon = if (discoveryInProgress) Icons.Rounded.Sync else Icons.Rounded.Search,
                )
            }

            val runtimeTools = listOf(
                DiscoverableHostTool.TMUX,
                DiscoverableHostTool.OLLAMA,
                DiscoverableHostTool.PYTHON3,
            ).mapNotNull { hostTools[it] }
            if (runtimeTools.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                ) {
                    runtimeTools.forEach { obs ->
                        val pillText = if (obs.found && obs.version != null) {
                            "${obs.tool.binaryName}: ${obs.version}"
                        } else if (obs.found) {
                            "${obs.tool.binaryName}: ${labels.binaryFoundBadge}"
                        } else {
                            "${obs.tool.binaryName}: ${labels.binaryMissingBadge}"
                        }
                        StatusPill(
                            text = pillText,
                            icon = if (obs.found) Icons.Rounded.CheckCircle else Icons.Rounded.RemoveCircleOutline,
                            tone = if (obs.found) StatusTone.SUCCESS else StatusTone.NEUTRAL,
                        )
                    }
                }
                Text(
                    text = if (tmuxAvailable) labels.tmuxReadyNote else labels.tmuxMissingNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.subtleText,
                )
            }

            if (lastDiscoveryAtMs != null) {
                Text(
                    text = "${labels.lastCheckedLabel} ${formatEventTime(lastDiscoveryAtMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = semantic.subtleText,
                )
            }
        }

        specs.forEach { spec ->
            key(spec.tool) {
                val route = routes.firstOrNull { it.tool == spec.tool && it.profileId == profileId }
                    ?: routes.firstOrNull { it.tool == spec.tool }
                val observation = binaryDiscoveries[spec.tool]
                val status = route?.status ?: CliRouteStatus.NOT_CHECKED
                val statusStyle = cliStatusPresentation(status)
                val isCheckingTool = spec.tool in checkingTools

                SurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs + 2.dp),
                        ) {
                            Text(
                                text = spec.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
                            ) {
                                StatusPill(
                                    text = labels.statusLabel(status),
                                    icon = statusStyle.icon,
                                    tone = statusStyle.tone,
                                )
                                if (observation != null && observation.found) {
                                    val versionPillText = observation.version ?: labels.binaryFoundBadge
                                    StatusPill(
                                        text = versionPillText,
                                        icon = Icons.Rounded.CheckCircle,
                                        tone = StatusTone.SUCCESS,
                                    )
                                }
                                if (status != CliRouteStatus.VERIFIED_STRUCTURED) {
                                    StatusPill(
                                        text = labels.terminalOnlyBadge,
                                        icon = Icons.Rounded.Terminal,
                                        tone = StatusTone.NEUTRAL,
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = { infoToolName = spec.tool.name },
                            modifier = Modifier
                                .size(MythenSpacing.minTouch)
                                .clip(CircleShape)
                                .background(semantic.surfaceSubtle),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = labels.toolInfo,
                                tint = semantic.subtleText,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    val resolvedPath = observation?.resolvedPath
                    if (resolvedPath != null) {
                        SummaryRow(
                            label = labels.pathLabel,
                            value = resolvedPath,
                            monospace = true,
                        )
                    }

                    val noteText = route?.note
                    Text(
                        text = labels.routeNoteText(noteText),
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.subtleText,
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                    ) {
                        val showCodexPrimary = spec.tool == CliTool.CODEX && isLiveMode
                        if (showCodexPrimary) {
                            PrimaryButton(
                                text = labels.openCodex,
                                enabled = hostConnected && !discoveryInProgress,
                                onClick = onOpenCodex,
                                icon = Icons.Rounded.VerifiedUser,
                            )
                        }
                        if (tmuxAvailable && onOpenPersistentTmux != null) {
                            if (showCodexPrimary) {
                                SecondaryTonalButton(
                                    text = labels.openPersistentTmux,
                                    onClick = { onOpenPersistentTmux(spec.tool) },
                                    icon = Icons.Rounded.Terminal,
                                )
                            } else {
                                PrimaryButton(
                                    text = labels.openPersistentTmux,
                                    onClick = { onOpenPersistentTmux(spec.tool) },
                                    icon = Icons.Rounded.Terminal,
                                )
                            }
                            QuietTextButton(
                                text = labels.openTerminalSignIn,
                                onClick = { onOpenTerminalForTool(spec.tool) },
                                icon = Icons.Rounded.Terminal,
                            )
                        } else {
                            if (showCodexPrimary) {
                                SecondaryTonalButton(
                                    text = labels.openTerminalSignIn,
                                    onClick = { onOpenTerminalForTool(spec.tool) },
                                    icon = Icons.Rounded.Terminal,
                                )
                            } else {
                                PrimaryButton(
                                    text = labels.openTerminalSignIn,
                                    onClick = { onOpenTerminalForTool(spec.tool) },
                                    icon = Icons.Rounded.Terminal,
                                )
                            }
                            if (onOpenPersistentTmux != null) {
                                QuietTextButton(
                                    text = labels.openPersistentTmux,
                                    onClick = { onOpenPersistentTmux(spec.tool) },
                                    icon = Icons.Rounded.Terminal,
                                )
                            }
                        }

                        if (onCheckSingleCli != null) {
                            SecondaryTonalButton(
                                text = if (isCheckingTool) labels.checkingInstalled else labels.checkSingleCli,
                                onClick = { onCheckSingleCli(spec.tool) },
                                enabled = hostConnected && !isCheckingTool && !discoveryInProgress,
                                icon = if (isCheckingTool) Icons.Rounded.Sync else Icons.Rounded.Search,
                            )
                        }

                        if (status == CliRouteStatus.NOT_CHECKED || status == CliRouteStatus.CLI_MISSING) {
                            SecondaryTonalButton(
                                text = labels.markLoginDone,
                                onClick = { onMarkLoginDone(spec.tool) },
                                icon = Icons.Rounded.HowToReg,
                            )
                        }

                        SecondaryTonalButton(
                            text = labels.previewLiveTest,
                            onClick = {
                                val preview = onPrepareLiveTest(spec.tool)
                                if (preview != null) {
                                    activePreview = preview
                                }
                            },
                            icon = Icons.Rounded.NetworkCheck,
                        )

                        if (status == CliRouteStatus.LOGGED_IN_UNVERIFIED) {
                            SecondaryTonalButton(
                                text = labels.confirmManualReply,
                                onClick = { onConfirmManualReply(spec.tool, true) },
                                icon = Icons.Rounded.VerifiedUser,
                            )
                        }

                        // Practice / Diagnostic preview is strictly excluded from the default live flow.
                        if (showPracticeDiagnostics && !isLiveMode && onOpenAgentPreview != null) {
                            QuietTextButton(
                                text = labels.openAgentPreview,
                                onClick = { onOpenAgentPreview(spec.tool) },
                                icon = Icons.Rounded.Visibility,
                            )
                        }
                    }
                }
            }
        }
    }

    if (infoSpec != null) {
        AlertDialog(
            onDismissRequest = { infoToolName = null },
            title = {
                Text(
                    text = infoSpec.displayName,
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = labels.officialDocsLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = semantic.subtleText,
                        )
                        SelectionContainer {
                            Text(
                                text = infoSpec.officialDocUrl,
                                style = MythenMonospaceStyle,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    CodeBlock(
                        text = "${infoSpec.checkBinaryCommand}\n${infoSpec.interactiveCliCommand}",
                        scrollableHorizontally = true,
                    )
                    SummaryRow(
                        label = labels.experimentLabel,
                        value = labels.experimentSummary(infoSpec),
                    )
                    SummaryRow(
                        label = labels.loginSeparationLabel,
                        value = labels.loginSeparationNote(infoSpec),
                    )
                    SummaryRow(
                        label = labels.removalLabel,
                        value = labels.uninstallHint(infoSpec),
                    )
                    SummaryRow(
                        label = labels.verifiedDateLabel,
                        value = infoSpec.verifiedDate,
                        monospace = true,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { infoToolName = null }) {
                    Text(labels.close)
                }
            },
        )
    }

    val preview = activePreview
    if (preview != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                onCancelLiveTest(preview.tool)
                activePreview = null
            },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = MythenSpacing.lg)
                    .padding(bottom = MythenSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs)) {
                    Text(
                        text = labels.testPreviewTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = toolDisplayName(preview.tool),
                        style = MaterialTheme.typography.labelLarge,
                        color = semantic.subtleText,
                    )
                }

                SummaryRow(
                    label = labels.executionHost,
                    value = preview.executionHost,
                )
                SummaryRow(
                    label = labels.processingDestination,
                    value = preview.processingDestination,
                )
                SummaryRow(
                    label = labels.modelLabel,
                    value = preview.model,
                    monospace = true,
                )
                SummaryRow(
                    label = labels.credentialAccount,
                    value = preview.credentialAccount,
                )

                Text(
                    text = labels.promptSummaryText(preview.promptSummary),
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.subtleText,
                )

                if (preview.possibleCharge) {
                    StatusBanner(
                        text = labels.possibleChargeWarning,
                        icon = Icons.Rounded.WarningAmber,
                        tone = StatusTone.WARNING,
                    )
                } else {
                    StatusBanner(
                        text = labels.noChargeNote,
                        icon = Icons.Outlined.Info,
                        tone = StatusTone.NEUTRAL,
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                ) {
                    PrimaryButton(
                        text = labels.confirmLiveTest,
                        onClick = {
                            onApproveLiveTest(preview.tool, preview.previewId)
                            activePreview = null
                        },
                        icon = Icons.Rounded.CheckCircle,
                    )
                    SecondaryTonalButton(
                        text = labels.cancelTest,
                        onClick = {
                            onCancelLiveTest(preview.tool)
                            activePreview = null
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun AgentSupervisionScreen(
    run: AgentRunSnapshot,
    labels: AgentLabels,
    lastAutonomyFeedback: EffectiveAutonomy?,
    lastDecisionResult: DecisionResult?,
    lastInjectionIgnored: Boolean,
    onBack: () -> Unit,
    onOpenTerminal: () -> Unit,
    onSelectAutonomy: (AutonomyLevel) -> Unit,
    onDecide: (AgentApprovalRequest, AgentDecision, Boolean) -> Unit,
    onRefresh: () -> Unit,
    onAddSampleRequest: ((Boolean, Boolean) -> Unit)? = null,
    onTestPromptInjection: (() -> Unit)? = null,
    onSimulateAdapterDisconnect: (() -> Unit)? = null,
    isLiveMode: Boolean = !run.identity.simulated,
    showPracticeDiagnostics: Boolean = false,
    tmuxAvailable: Boolean = false,
    onOpenPersistentTmux: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val isId = isIndonesianLocale(labels)
    var simDrawerExpanded by rememberSaveable(run.identity.runId) { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(run.pendingRequests.size, run.identity.runId) {
        while (run.pendingRequests.isNotEmpty()) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val autonomyOptions = remember(labels) {
        listOf(
            SegmentedOption(AutonomyLevel.STRICT, labels.autonomyLevel(AutonomyLevel.STRICT)),
            SegmentedOption(AutonomyLevel.BALANCED, labels.autonomyLevel(AutonomyLevel.BALANCED)),
            SegmentedOption(AutonomyLevel.AUTOMATIC, labels.autonomyLevel(AutonomyLevel.AUTOMATIC)),
        )
    }

    MythenScaffold(
        modifier = modifier,
        title = labels.agentSupervisionTitle,
        onBack = onBack,
        backLabel = labels.back,
        showDivider = true,
        actions = {
            IconButton(onClick = onRefresh) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = labels.refreshAction,
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
        },
    ) {
        // Run identity header card
        SurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = toolDisplayName(run.identity.tool),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isLiveMode && !run.identity.simulated) {
                    StatusPill(
                        text = labels.liveModeBadge,
                        icon = Icons.Rounded.CloudDone,
                        tone = StatusTone.SUCCESS,
                    )
                } else {
                    StatusPill(
                        text = labels.simulatedBadge,
                        icon = Icons.Rounded.Science,
                        tone = StatusTone.ACCENT,
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${run.identity.hostLabel} \u00B7 ${run.identity.account}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = run.identity.projectPath,
                    style = MythenMonospaceStyle,
                    color = semantic.subtleText,
                )
            }
            if (!isLiveMode || run.identity.simulated) {
                Text(
                    text = labels.simulatedNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.subtleText,
                )
            }
        }

        // Terminal-only fallback banner
        if (!run.capabilities.hasStructuredControl || run.fallbackReason != null) {
            StatusBanner(
                text = "${labels.fallbackTitle}: ${labels.fallbackReasonText(run.fallbackReason)}",
                icon = Icons.Rounded.WarningAmber,
                tone = StatusTone.WARNING,
                politeLiveRegion = true,
            )
            if (tmuxAvailable && onOpenPersistentTmux != null) {
                PrimaryButton(
                    text = labels.openPersistentTmux,
                    onClick = onOpenPersistentTmux,
                    icon = Icons.Rounded.Terminal,
                )
                SecondaryTonalButton(
                    text = labels.openTerminal,
                    onClick = onOpenTerminal,
                    icon = Icons.Rounded.Terminal,
                )
            } else {
                PrimaryButton(
                    text = labels.openTerminal,
                    onClick = onOpenTerminal,
                    icon = Icons.Rounded.Terminal,
                )
            }
        }

        // Capabilities
        SectionHeading(title = labels.capabilitiesLabel)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
        ) {
            CapabilityPill(labels.capProgress, run.capabilities.progress, labels)
            CapabilityPill(labels.capChanges, run.capabilities.changes, labels)
            CapabilityPill(labels.capDecision, run.capabilities.decision, labels)
            CapabilityPill(labels.capCancel, run.capabilities.cancellation, labels)
            CapabilityPill(labels.capRecovery, run.capabilities.recovery, labels)
        }

        // Autonomy control card
        SurfaceCard {
            Text(
                text = labels.autonomyLabel,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            SegmentedChipRow(
                options = autonomyOptions,
                selected = run.effectiveAutonomy,
                onSelect = onSelectAutonomy,
                enabled = run.active && run.capabilities.hasStructuredControl,
            )
            Text(
                text = labels.autonomyNote,
                style = MaterialTheme.typography.bodySmall,
                color = semantic.subtleText,
            )
            if (lastAutonomyFeedback != null && !lastAutonomyFeedback.allowed) {
                StatusBanner(
                    text = labels.autonomyReasonText(lastAutonomyFeedback.reason),
                    icon = Icons.Rounded.WarningAmber,
                    tone = StatusTone.WARNING,
                    politeLiveRegion = true,
                )
            }
        }

        // Decision & injection feedback banners
        if (lastDecisionResult != null) {
            val style = decisionStatusPresentation(lastDecisionResult.status)
            StatusBanner(
                text = "${labels.decisionLabel(lastDecisionResult.status)}: ${labels.decisionReasonText(lastDecisionResult.reason)}",
                icon = style.icon,
                tone = style.tone,
                politeLiveRegion = true,
            )
        }

        if (lastInjectionIgnored) {
            val message = if (isId) {
                "Baris mirip terminal diabaikan: parser terstruktur menolak input bukan event."
            } else {
                "Terminal-like line ignored: structured parser rejected non-event input."
            }
            StatusBanner(
                text = message,
                icon = Icons.Rounded.Security,
                tone = StatusTone.ACCENT,
                politeLiveRegion = true,
            )
        }

        // Pending requests
        SectionHeading(title = labels.pendingRequests)
        if (run.pendingRequests.isEmpty()) {
            Text(
                text = labels.noPendingRequests,
                style = MaterialTheme.typography.bodyMedium,
                color = semantic.subtleText,
            )
        } else {
            run.pendingRequests.forEach { request ->
                key(request.requestId, request.revision) {
                    PendingApprovalCard(
                        request = request,
                        labels = labels,
                        isId = isId,
                        runActive = run.active,
                        nowMs = nowMs,
                        onDecide = onDecide,
                    )
                }
            }
        }

        // Observed events timeline
        SectionHeading(title = labels.timelineTitle)
        SurfaceCard(
            contentPadding = PaddingValues(horizontal = MythenSpacing.lg, vertical = MythenSpacing.md),
            contentSpacing = MythenSpacing.sm,
        ) {
            if (run.events.isEmpty()) {
                val emptyText = if (isId) {
                    "Belum ada event terpantau."
                } else {
                    "No events observed yet."
                }
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.subtleText,
                )
            } else {
                val reversed = run.events.asReversed()
                reversed.forEachIndexed { index, event ->
                    EventTimelineRow(event = event, labels = labels)
                    if (index < reversed.lastIndex) {
                        HorizontalDivider(
                            color = semantic.borderSubtle,
                            thickness = 1.dp,
                        )
                    }
                }
            }
        }

        // Contract self-test controls appear ONLY in explicit Practice / Diagnostic mode, never in live flow.
        val allowDiagnosticDrawer = showPracticeDiagnostics &&
            !isLiveMode &&
            run.identity.simulated &&
            onAddSampleRequest != null &&
            onTestPromptInjection != null &&
            onSimulateAdapterDisconnect != null

        if (allowDiagnosticDrawer) {
            val drawerTitle = if (isId) {
                "Latihan / Diagnostik: kontrol pengujian kontrak"
            } else {
                "Practice / Diagnostic: contract test controls"
            }
            val sampleNormalLabel = if (isId) "Permintaan biasa" else "Normal request"
            val sampleSetupLabel = if (isId) "Butuh penyiapan" else "Setup step"
            val sampleForbiddenLabel = if (isId) "Diblokir kebijakan" else "Forbidden scope"

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(MythenSpacing.controlRadius))
                    .clickable(
                        role = Role.Button,
                        onClick = { simDrawerExpanded = !simDrawerExpanded },
                    ),
                shape = RoundedCornerShape(MythenSpacing.controlRadius),
                color = semantic.surfaceSubtle,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = MythenSpacing.minTouch)
                        .padding(horizontal = MythenSpacing.md, vertical = MythenSpacing.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Science,
                            contentDescription = null,
                            tint = semantic.subtleText,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = drawerTitle,
                            style = MaterialTheme.typography.labelLarge,
                            color = semantic.subtleText,
                        )
                    }
                    Icon(
                        imageVector = if (simDrawerExpanded) {
                            Icons.Rounded.ExpandLess
                        } else {
                            Icons.Rounded.ExpandMore
                        },
                        contentDescription = drawerTitle,
                        tint = semantic.subtleText,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            AnimatedVisibility(visible = simDrawerExpanded) {
                SurfaceCard(
                    containerColor = semantic.surfaceSubtle,
                    border = BorderStroke(1.dp, semantic.borderSubtle),
                    contentSpacing = MythenSpacing.sm,
                ) {
                    Text(
                        text = labels.simulateRequest,
                        style = MaterialTheme.typography.labelMedium,
                        color = semantic.subtleText,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                    ) {
                        CompactToggleChip(
                            label = sampleNormalLabel,
                            selected = false,
                            onClick = { onAddSampleRequest(false, false) },
                        )
                        CompactToggleChip(
                            label = sampleSetupLabel,
                            selected = false,
                            onClick = { onAddSampleRequest(false, true) },
                        )
                        CompactToggleChip(
                            label = sampleForbiddenLabel,
                            selected = false,
                            onClick = { onAddSampleRequest(true, false) },
                        )
                    }
                    SecondaryTonalButton(
                        text = labels.simulatePromptInjection,
                        onClick = onTestPromptInjection,
                        icon = Icons.Rounded.Security,
                    )
                    SecondaryTonalButton(
                        text = labels.simulateLostAdapter,
                        onClick = onSimulateAdapterDisconnect,
                        icon = Icons.Rounded.LinkOff,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.size(MythenSpacing.sm))
    }
}

@Composable
private fun CapabilityPill(
    label: String,
    available: Boolean,
    labels: AgentLabels,
) {
    val stateText = if (available) labels.capAvailable else labels.capUnavailable
    StatusPill(
        text = label,
        icon = if (available) Icons.Rounded.CheckCircle else Icons.Rounded.RemoveCircleOutline,
        tone = if (available) StatusTone.SUCCESS else StatusTone.NEUTRAL,
        modifier = Modifier.semantics {
            contentDescription = "$label: $stateText"
        },
    )
}

@Composable
private fun PendingApprovalCard(
    request: AgentApprovalRequest,
    labels: AgentLabels,
    isId: Boolean,
    runActive: Boolean,
    nowMs: Long,
    onDecide: (AgentApprovalRequest, AgentDecision, Boolean) -> Unit,
) {
    var setupConsentChecked by remember(request.requestId, request.revision) {
        mutableStateOf(request.explicitSetupConsent)
    }

    val remainingSeconds = ((request.expiresAtMs - nowMs).coerceAtLeast(0L) + 999L) / 1_000L
    val countdownText = if (remainingSeconds > 0L) {
        if (isId) "Sisa ${remainingSeconds} dtk" else "${remainingSeconds}s left"
    } else {
        if (isId) "Kedaluwarsa" else "Expired"
    }
    val countdownTone = when {
        remainingSeconds == 0L -> StatusTone.DANGER
        remainingSeconds <= 15L -> StatusTone.WARNING
        else -> StatusTone.NEUTRAL
    }

    val border = if (request.forbidden) {
        BorderStroke(1.dp, MythenThemeDefaults.semanticColors.danger.copy(alpha = 0.5f))
    } else if (request.isSetupStep) {
        BorderStroke(1.dp, MythenThemeDefaults.semanticColors.warning.copy(alpha = 0.5f))
    } else {
        null
    }

    SurfaceCard(border = border) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = labels.reviewRequest,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            StatusPill(
                text = countdownText,
                icon = Icons.Rounded.Schedule,
                tone = countdownTone,
            )
        }

        if (request.forbidden || request.isSetupStep) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            ) {
                if (request.forbidden) {
                    StatusPill(
                        text = labels.forbiddenBadge,
                        icon = Icons.Rounded.Block,
                        tone = StatusTone.DANGER,
                    )
                }
                if (request.isSetupStep) {
                    StatusPill(
                        text = labels.setupStepBadge,
                        icon = Icons.Rounded.Security,
                        tone = StatusTone.WARNING,
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm)) {
            SummaryRow(label = labels.destinationLabel, value = request.destination)
            SummaryRow(
                label = labels.projectLabel,
                value = request.projectPath,
                monospace = true,
            )
            SummaryRow(
                label = labels.scopeLabel,
                value = request.scope,
                monospace = true,
            )
            SummaryRow(label = labels.changeLabel, value = request.changeSummary)
        }

        if (request.isSetupStep) {
            val consentText = if (isId) {
                "Saya secara eksplisit menyetujui langkah penyiapan ini."
            } else {
                "I explicitly consent to this setup step."
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = MythenSpacing.minTouch)
                    .clip(RoundedCornerShape(MythenSpacing.controlRadius))
                    .clickable(
                        role = Role.Checkbox,
                        enabled = runActive && !request.forbidden,
                        onClick = { setupConsentChecked = !setupConsentChecked },
                    )
                    .padding(vertical = MythenSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
            ) {
                Checkbox(
                    checked = setupConsentChecked,
                    onCheckedChange = null,
                    enabled = runActive && !request.forbidden,
                )
                Text(
                    text = consentText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        val allowEnabled = runActive &&
            !request.forbidden &&
            (!request.isSetupStep || setupConsentChecked)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
        ) {
            SecondaryTonalButton(
                text = labels.denyAction,
                onClick = { onDecide(request, AgentDecision.DENY, false) },
                enabled = runActive,
                modifier = Modifier.weight(1f),
            )
            PrimaryButton(
                text = labels.allowAction,
                onClick = {
                    onDecide(
                        request,
                        AgentDecision.ALLOW,
                        if (request.isSetupStep) setupConsentChecked else false,
                    )
                },
                enabled = allowEnabled,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun EventTimelineRow(
    event: AgentEvent,
    labels: AgentLabels,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val icon: ImageVector
    val iconTint: Color
    val title: String
    val detail: String
    val timeText: String

    when (event) {
        is AgentEvent.Progress -> {
            icon = Icons.Rounded.Sync
            iconTint = MaterialTheme.colorScheme.primary
            title = labels.capProgress
            detail = event.message
            timeText = formatEventTime(event.atMs)
        }
        is AgentEvent.FileChange -> {
            icon = Icons.Rounded.Description
            iconTint = semantic.subtleText
            title = event.path
            detail = event.summary
            timeText = formatEventTime(event.atMs)
        }
        is AgentEvent.ApprovalNeeded -> {
            icon = Icons.Rounded.GppMaybe
            iconTint = semantic.warning
            title = labels.reviewRequest
            detail = "${event.request.scope}: ${event.request.changeSummary}"
            timeText = formatEventTime(event.request.createdAtMs)
        }
        is AgentEvent.DecisionAck -> {
            val style = decisionStatusPresentation(event.status)
            icon = style.icon
            iconTint = when (style.tone) {
                StatusTone.SUCCESS -> semantic.success
                StatusTone.WARNING -> semantic.warning
                StatusTone.DANGER -> semantic.danger
                StatusTone.ACCENT -> MaterialTheme.colorScheme.primary
                StatusTone.NEUTRAL -> semantic.subtleText
            }
            title = labels.decisionLabel(event.status)
            detail = event.requestId
            timeText = formatEventTime(event.atMs)
        }
        is AgentEvent.Completed -> {
            icon = Icons.Rounded.CheckCircle
            iconTint = semantic.success
            title = labels.decisionLabel(DecisionStatus.COMPLETED)
            detail = event.summary
            timeText = formatEventTime(event.atMs)
        }
        is AgentEvent.FallbackRequired -> {
            icon = Icons.Rounded.WarningAmber
            iconTint = semantic.warning
            title = labels.fallbackTitle
            detail = event.reason
            timeText = formatEventTime(event.atMs)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = MythenSpacing.xs),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm + 2.dp),
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(16.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = timeText,
                    style = MythenMonospaceStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                    color = semantic.subtleText,
                )
            }
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = semantic.subtleText,
            )
        }
    }
}
