package com.mythen.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ContentPasteOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.HistoryToggleOff
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mythen.android.terminal.AndroidTerminalController
import com.mythen.android.terminal.ContinuityBannerNotice
import com.mythen.android.terminal.ContinuityNoticeKind
import com.mythen.android.terminal.PendingLaunchChoice
import com.mythen.android.terminal.PendingTemporaryFallback
import com.mythen.android.terminal.SessionContinuityMeta
import com.mythen.android.terminal.TerminalContinuityActions
import com.mythen.android.terminal.TerminalContinuityUiState
import com.mythen.core.SessionLayout
import com.mythen.core.continuity.ControllerRole
import com.mythen.core.continuity.PersistedContinuityRecord
import com.mythen.core.continuity.ProcessLifetimeMode
import com.mythen.core.ssh.SshProfile
import com.mythen.core.terminal.PendingPaste
import com.mythen.core.terminal.SpecialKey
import com.mythen.core.terminal.TerminalSessionSnapshot
import com.mythen.core.terminal.TerminalStatus
import com.mythen.core.terminal.TerminalWorkspaceState
import com.mythen.core.terminal.VtCell
import com.mythen.core.terminal.VtColor
import com.mythen.core.terminal.VtKey
import com.mythen.core.terminal.VtLine
import com.mythen.core.terminal.VtModifiers
import com.mythen.core.terminal.VtSnapshot
import com.mythen.core.terminal.VtStyle

private val TerminalViewportBackground = Color(0xFF0D1117)
private val TerminalViewportForeground = Color(0xFFE6EDF3)
private val TerminalViewportMuted = Color(0xFF8B949E)
private val TerminalViewportBorder = Color(0xFF2B3544)
private val TerminalCursorFill = Color(0xFF83E4EC)
private val TerminalCursorText = Color(0xFF0D1117)

private val Ansi16Palette = arrayOf(
    Color(0xFF1F242D), // 0 black
    Color(0xFFFF6B72), // 1 red
    Color(0xFF56D364), // 2 green
    Color(0xFFE3B341), // 3 yellow
    Color(0xFF58A6FF), // 4 blue
    Color(0xFFBC8CFF), // 5 magenta
    Color(0xFF39C5CF), // 6 cyan
    Color(0xFFD0D7DE), // 7 white
    Color(0xFF6E7681), // 8 bright black
    Color(0xFFFFA198), // 9 bright red
    Color(0xFF7EE787), // 10 bright green
    Color(0xFFF2CC60), // 11 bright yellow
    Color(0xFF79C0FF), // 12 bright blue
    Color(0xFFD2A8FF), // 13 bright magenta
    Color(0xFF56D4DD), // 14 bright cyan
    Color(0xFFFFFFFF), // 15 bright white
)

private const val MinFontSizeSp = 10
private const val DefaultFontSizeSp = 13
private const val MaxFontSizeSp = 18
private const val WidePanMinCols = 100
private const val MinReportedCols = 20
private const val MaxReportedCols = 240
private const val MinReportedRows = 6
private const val MaxReportedRows = 120

private fun resolveVtColor(color: VtColor, defaultColor: Color): Color = when (color) {
    VtColor.Default -> defaultColor
    is VtColor.Rgb -> Color(color.red, color.green, color.blue)
    is VtColor.Indexed -> {
        val idx = color.index
        when {
            idx < 16 -> Ansi16Palette[idx]
            idx < 232 -> {
                val cube = idx - 16
                val r = cube / 36
                val g = (cube / 6) % 6
                val b = cube % 6
                Color(
                    red = if (r == 0) 0 else 55 + r * 40,
                    green = if (g == 0) 0 else 55 + g * 40,
                    blue = if (b == 0) 0 else 55 + b * 40,
                )
            }
            else -> {
                val gray = 8 + (idx - 232) * 10
                Color(gray, gray, gray)
            }
        }
    }
}

private fun buildStyledVtLine(
    line: VtLine,
    showCursorOnThisRow: Boolean,
    cursorCol: Int,
): AnnotatedString = buildAnnotatedString {
    val cells = line.cells
    var i = 0
    while (i < cells.size) {
        val cell = cells[i]
        if (cell.isContinuation) {
            i++
            continue
        }
        val isCursor = showCursorOnThisRow && i == cursorCol
        val style = cell.style
        val start = length
        append(cell.text.ifEmpty { " " })
        i++
        if (!isCursor) {
            while (i < cells.size) {
                val next = cells[i]
                if (next.isContinuation) {
                    i++
                    continue
                }
                val nextIsCursor = showCursorOnThisRow && i == cursorCol
                if (nextIsCursor || next.style != style) break
                append(next.text.ifEmpty { " " })
                i++
            }
        }
        val span = cellSpanStyle(style, isCursor)
        if (span != null) {
            addStyle(span, start, length)
        }
    }
}

private fun cellSpanStyle(style: VtStyle, isCursor: Boolean): SpanStyle? {
    if (!isCursor && style == VtStyle.DEFAULT) return null
    val rawFg = resolveVtColor(style.foreground, TerminalViewportForeground)
    val rawBg = resolveVtColor(style.background, TerminalViewportBackground)
    val baseFg = if (style.inverse) rawBg else rawFg
    val baseBg = when {
        style.inverse -> rawFg
        style.background == VtColor.Default -> Color.Unspecified
        else -> rawBg
    }
    val fg = when {
        isCursor -> TerminalCursorText
        style.invisible -> Color.Transparent
        style.dim -> baseFg.copy(alpha = 0.65f)
        else -> baseFg
    }
    val bg = if (isCursor) TerminalCursorFill else baseBg
    val decoration = when {
        style.underline && style.strikethrough ->
            TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
        style.underline -> TextDecoration.Underline
        style.strikethrough -> TextDecoration.LineThrough
        else -> null
    }
    return SpanStyle(
        color = fg,
        background = bg,
        fontWeight = if (style.bold) FontWeight.Bold else null,
        fontStyle = if (style.italic) FontStyle.Italic else null,
        textDecoration = decoration,
    )
}

private data class StatusPresentation(
    val text: String,
    val icon: ImageVector,
    val tone: StatusTone,
)

private fun statusPresentation(
    status: TerminalStatus,
    labels: TerminalLabels,
): StatusPresentation = when (status) {
    TerminalStatus.OPENING -> StatusPresentation(
        text = labels.statusOpening,
        icon = Icons.Rounded.Schedule,
        tone = StatusTone.ACCENT,
    )
    TerminalStatus.ACTIVE -> StatusPresentation(
        text = labels.statusActive,
        icon = Icons.Rounded.CheckCircle,
        tone = StatusTone.SUCCESS,
    )
    TerminalStatus.DISCONNECTED -> StatusPresentation(
        text = labels.statusDisconnected,
        icon = Icons.Rounded.LinkOff,
        tone = StatusTone.WARNING,
    )
    TerminalStatus.ENDED -> StatusPresentation(
        text = labels.statusEnded,
        icon = Icons.Rounded.StopCircle,
        tone = StatusTone.NEUTRAL,
    )
    TerminalStatus.FAILED -> StatusPresentation(
        text = labels.statusFailed,
        icon = Icons.Rounded.ErrorOutline,
        tone = StatusTone.DANGER,
    )
}

@Composable
private fun statusDotColor(status: TerminalStatus): Color {
    val semantic = MythenThemeDefaults.semanticColors
    return when (status) {
        TerminalStatus.OPENING -> MaterialTheme.colorScheme.primary
        TerminalStatus.ACTIVE -> semantic.success
        TerminalStatus.DISCONNECTED -> semantic.warning
        TerminalStatus.ENDED -> semantic.subtleText
        TerminalStatus.FAILED -> semantic.danger
    }
}

private fun extractInsertedSingleChar(previous: String, updated: String): Char? {
    if (updated.length != previous.length + 1) return null
    var prefix = 0
    while (prefix < previous.length && previous[prefix] == updated[prefix]) {
        prefix++
    }
    var suffix = 0
    while (
        suffix < previous.length - prefix &&
        previous[previous.length - 1 - suffix] == updated[updated.length - 1 - suffix]
    ) {
        suffix++
    }
    if (prefix + suffix != previous.length) return null
    return updated[prefix]
}

private fun TerminalStatus.isLive(): Boolean =
    this == TerminalStatus.ACTIVE || this == TerminalStatus.OPENING

private fun TerminalStatus.isFinished(): Boolean =
    this == TerminalStatus.DISCONNECTED ||
        this == TerminalStatus.ENDED ||
        this == TerminalStatus.FAILED

/**
 * UI-06: 3-layout session switcher (grouped panel, quick tabs, persistent list) with surviving
 * tmux session reattach banner, persistent/temporary launch dialog, and host privacy eye toggles.
 */
@Composable
internal fun SessionSwitcherSection(
    workspaceState: TerminalWorkspaceState,
    labels: TerminalLabels,
    onSelectLayout: (SessionLayout) -> Unit,
    onSelectSession: (String) -> Unit,
    modifier: Modifier = Modifier,
    connectedProfiles: List<SshProfile> = emptyList(),
    onNewTerminal: ((SshProfile) -> Unit)? = null,
    onDisconnectSession: ((String) -> Unit)? = null,
    onRemoveSession: ((String) -> Unit)? = null,
    collapsible: Boolean = false,
    initiallyExpanded: Boolean = true,
    continuityActions: TerminalContinuityActions? = AndroidTerminalController.currentActions(),
    continuityStateOverride: TerminalContinuityUiState? = null,
) {
    val continuityState = continuityStateOverride
        ?: continuityActions?.continuityComposeState?.value
        ?: TerminalContinuityUiState()

    var revealedProfileIds by rememberSaveable(
        stateSaver = listSaver(
            save = { it.toList() },
            restore = { it.toSet() },
        ),
    ) { mutableStateOf(emptySet<String>()) }
    var expanded by rememberSaveable(collapsible) { mutableStateOf(initiallyExpanded) }
    var showServerPicker by remember { mutableStateOf(false) }
    var disconnectTargetId by remember { mutableStateOf<String?>(null) }

    val disconnectTarget = remember(disconnectTargetId, workspaceState.sessions) {
        disconnectTargetId?.let { targetId ->
            workspaceState.sessions.firstOrNull { it.identity.sessionId == targetId }
        }
    }

    LaunchedEffect(disconnectTarget?.status) {
        if (disconnectTargetId != null && (disconnectTarget == null || !disconnectTarget.status.isLive())) {
            disconnectTargetId = null
        }
    }

    LaunchedEffect(connectedProfiles.size) {
        if (showServerPicker && connectedProfiles.size <= 1) {
            showServerPicker = false
        }
    }

    val allProfileIds = remember(workspaceState.sessions) {
        workspaceState.sessions.map { it.identity.profileId }.toSet()
    }
    val allHostsVisible = allProfileIds.isNotEmpty() && allProfileIds.all { it in revealedProfileIds }

    val toggleProfileVisibility: (String) -> Unit = { profileId ->
        revealedProfileIds = if (profileId in revealedProfileIds) {
            revealedProfileIds - profileId
        } else {
            revealedProfileIds + profileId
        }
    }

    val onRequestDisconnect: ((String) -> Unit)? =
        if (onDisconnectSession != null || onRemoveSession != null || continuityActions != null) {
            { sessionId -> disconnectTargetId = sessionId }
        } else {
            null
        }

    val layoutOptions = remember(labels) {
        listOf(
            SegmentedOption(SessionLayout.GROUPED_PANEL, labels.layoutGrouped),
            SegmentedOption(SessionLayout.QUICK_TABS, labels.layoutTabs),
            SegmentedOption(SessionLayout.PERSISTENT_LIST, labels.layoutList),
        )
    }

    val openForProfile: (SshProfile) -> Unit = { profile ->
        if (continuityActions != null) {
            continuityActions.requestLaunchChoice(profile)
        } else {
            onNewTerminal?.invoke(profile)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
    ) {
        val semantic = MythenThemeDefaults.semanticColors
        val totalBadgeCount = workspaceState.sessions.size + continuityState.survivingRecords.size
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = MythenSpacing.sm, bottom = MythenSpacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .let { base ->
                        if (collapsible) {
                            base
                                .clip(RoundedCornerShape(MythenSpacing.controlRadius))
                                .clickable(role = Role.Button) { expanded = !expanded }
                                .heightIn(min = MythenSpacing.minTouch)
                                .padding(vertical = 4.dp)
                        } else {
                            base
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            ) {
                Text(
                    text = labels.sessions,
                    style = MaterialTheme.typography.labelLarge,
                    color = semantic.subtleText,
                    modifier = Modifier.semantics { heading() },
                )
                if (totalBadgeCount > 0 && (!expanded && collapsible)) {
                    StatusPill(
                        text = "$totalBadgeCount",
                        icon = Icons.Rounded.Terminal,
                        tone = StatusTone.ACCENT,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (allProfileIds.isNotEmpty() && (!collapsible || expanded)) {
                    HostVisibilityToggleButton(
                        visible = allHostsVisible,
                        onToggle = {
                            revealedProfileIds = if (allHostsVisible) emptySet() else allProfileIds
                        },
                        showLabel = labels.showAllHosts,
                        hideLabel = labels.hideAllHosts,
                    )
                }
                if (collapsible) {
                    IconButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.size(MythenSpacing.minTouch),
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (expanded) labels.collapseSessions else labels.expandSessions,
                            tint = semantic.subtleText,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = !collapsible || expanded) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
            ) {
                continuityState.notice?.let { notice ->
                    ContinuityNoticeBanner(
                        notice = notice,
                        labels = labels,
                        onDismiss = { continuityActions?.dismissContinuityNotice() },
                    )
                }

                if (continuityState.survivingRecords.isNotEmpty() && continuityActions != null) {
                    SurvivingSessionsBanner(
                        records = continuityState.survivingRecords,
                        connectedProfiles = connectedProfiles,
                        busyIds = continuityState.busyRecordIds,
                        labels = labels,
                        onReattach = { profile, recordId ->
                            continuityActions.reattachSurvivingSession(profile, recordId) { openedId ->
                                onSelectSession(openedId)
                            }
                        },
                        onDismissLocator = { recordId ->
                            continuityActions.dismissSurvivingRecord(recordId)
                        },
                    )
                }

                if (connectedProfiles.isNotEmpty() && (onNewTerminal != null || continuityActions != null)) {
                    SecondaryTonalButton(
                        text = labels.newTerminal,
                        icon = Icons.Rounded.Add,
                        onClick = {
                            if (connectedProfiles.size == 1) {
                                openForProfile(connectedProfiles.first())
                            } else {
                                showServerPicker = true
                            }
                        },
                    )
                }

                SegmentedChipRow(
                    options = layoutOptions,
                    selected = workspaceState.layout,
                    onSelect = onSelectLayout,
                )

                if (workspaceState.sessions.isEmpty()) {
                    EmptySessionsCard(labels = labels)
                } else {
                    when (workspaceState.layout) {
                        SessionLayout.GROUPED_PANEL -> GroupedPanelSessions(
                            sessions = workspaceState.sessions,
                            selectedSessionId = workspaceState.selectedSessionId,
                            revealedProfileIds = revealedProfileIds,
                            continuityBySession = continuityState.sessionsById,
                            labels = labels,
                            onToggleProfileVisibility = toggleProfileVisibility,
                            onSelectSession = onSelectSession,
                            onRequestDisconnect = onRequestDisconnect,
                            onRemoveSession = onRemoveSession,
                        )
                        SessionLayout.QUICK_TABS -> QuickTabsSessions(
                            sessions = workspaceState.sessions,
                            selectedSessionId = workspaceState.selectedSessionId,
                            revealedProfileIds = revealedProfileIds,
                            continuityBySession = continuityState.sessionsById,
                            labels = labels,
                            onToggleProfileVisibility = toggleProfileVisibility,
                            onSelectSession = onSelectSession,
                            onRequestDisconnect = onRequestDisconnect,
                            onRemoveSession = onRemoveSession,
                        )
                        SessionLayout.PERSISTENT_LIST -> PersistentListSessions(
                            sessions = workspaceState.sessions,
                            selectedSessionId = workspaceState.selectedSessionId,
                            revealedProfileIds = revealedProfileIds,
                            continuityBySession = continuityState.sessionsById,
                            labels = labels,
                            onToggleProfileVisibility = toggleProfileVisibility,
                            onSelectSession = onSelectSession,
                            onRequestDisconnect = onRequestDisconnect,
                            onRemoveSession = onRemoveSession,
                        )
                    }
                }
            }
        }
    }

    if (showServerPicker && connectedProfiles.size > 1) {
        ChooseServerForTerminalDialog(
            profiles = connectedProfiles,
            labels = labels,
            onSelectProfile = { profile ->
                showServerPicker = false
                openForProfile(profile)
            },
            onDismiss = { showServerPicker = false },
        )
    }

    val pendingLaunch = continuityState.pendingLaunch
    if (pendingLaunch != null && continuityActions != null) {
        LaunchLifetimeDialog(
            choice = pendingLaunch,
            labels = labels,
            onLaunch = { mode, taskLabel ->
                val openedId = continuityActions.launchWithLifetime(
                    profile = pendingLaunch.profile,
                    mode = mode,
                    taskLabel = taskLabel,
                )
                if (openedId != null) {
                    onSelectSession(openedId)
                }
            },
            onDismiss = { continuityActions.cancelLaunchChoice() },
        )
    }

    val pendingFallback = continuityState.pendingFallback
    if (pendingFallback != null && continuityActions != null) {
        TemporaryFallbackDialog(
            fallback = pendingFallback,
            labels = labels,
            onConfirmTemporary = { continuityActions.confirmTemporaryFallback(pendingFallback.sessionId) },
            onCancel = { continuityActions.cancelTemporaryFallback(pendingFallback.sessionId) },
        )
    }

    if (disconnectTarget != null && disconnectTarget.status.isLive()) {
        val targetId = disconnectTarget.identity.sessionId
        val meta = continuityState.sessionsById[targetId]
        DisconnectSessionDialog(
            session = disconnectTarget,
            meta = meta,
            labels = labels,
            onDisconnectAndRemove = {
                disconnectTargetId = null
                if (meta?.lifetimeMode == ProcessLifetimeMode.PERSISTENT && continuityActions != null) {
                    continuityActions.detachPersistentSession(targetId, removeCard = true)
                } else {
                    onDisconnectSession?.invoke(targetId)
                    onRemoveSession?.invoke(targetId)
                }
            },
            onKeepReadOnly = {
                disconnectTargetId = null
                if (meta?.lifetimeMode == ProcessLifetimeMode.PERSISTENT && continuityActions != null) {
                    continuityActions.detachPersistentSession(targetId, removeCard = false)
                } else {
                    onDisconnectSession?.invoke(targetId)
                }
            },
            onEndRemoteSession = if (meta?.lifetimeMode == ProcessLifetimeMode.PERSISTENT && continuityActions != null) {
                {
                    disconnectTargetId = null
                    continuityActions.endRemoteSession(targetId, removeCard = false)
                }
            } else {
                null
            },
            onDismiss = { disconnectTargetId = null },
        )
    }
}

@Composable
private fun ContinuityNoticeBanner(
    notice: ContinuityBannerNotice,
    labels: TerminalLabels,
    onDismiss: () -> Unit,
) {
    val isDanger = notice.kind == ContinuityNoticeKind.REATTACH_PIN_MISMATCH ||
        notice.kind == ContinuityNoticeKind.REATTACH_REBOOTED ||
        notice.kind == ContinuityNoticeKind.REATTACH_IDENTITY_MISMATCH
    val isSuccess = notice.kind == ContinuityNoticeKind.STOP_CONFIRMED ||
        notice.kind == ContinuityNoticeKind.CONTROLLER_CLAIMED
    val semantic = MythenThemeDefaults.semanticColors
    val container = when {
        isDanger -> semantic.dangerContainer
        isSuccess -> semantic.successContainer
        else -> semantic.warningContainer
    }
    val tint = when {
        isDanger -> semantic.danger
        isSuccess -> semantic.success
        else -> semantic.warning
    }
    Surface(
        onClick = onDismiss,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(MythenSpacing.controlRadius),
        color = container,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = MythenSpacing.md, vertical = MythenSpacing.sm),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
        ) {
            Icon(
                imageVector = if (isSuccess) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(18.dp),
            )
            Text(
                text = labels.continuityNoticeText(notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = labels.cancel,
                tint = semantic.subtleText,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SurvivingSessionsBanner(
    records: List<PersistedContinuityRecord>,
    connectedProfiles: List<SshProfile>,
    busyIds: Set<String>,
    labels: TerminalLabels,
    onReattach: (SshProfile, String) -> Unit,
    onDismissLocator: (String) -> Unit,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val scheme = MaterialTheme.colorScheme
    val profilesById = remember(connectedProfiles) { connectedProfiles.associateBy { it.id } }

    SurfaceCard(
        containerColor = semantic.accentContainer,
        border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.4f)),
        contentPadding = PaddingValues(MythenSpacing.md),
        contentSpacing = MythenSpacing.sm,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
        ) {
            Icon(
                imageVector = Icons.Rounded.AllInclusive,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = labels.survivingTitle,
                style = MaterialTheme.typography.titleSmall,
                color = scheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            StatusPill(
                text = "${records.size}",
                icon = Icons.Rounded.Terminal,
                tone = StatusTone.ACCENT,
            )
        }
        Text(
            text = labels.survivingSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = semantic.subtleText,
        )

        records.forEach { rec ->
            val sessionId = rec.identity.sessionId
            val connectedProfile = profilesById[rec.identity.profileId]
            val isBusy = sessionId in busyIds
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(MythenSpacing.controlRadius),
                color = scheme.surfaceContainer,
                border = BorderStroke(1.dp, semantic.borderSubtle),
            ) {
                Column(
                    modifier = Modifier.padding(MythenSpacing.sm + 2.dp),
                    verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs + 2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = rec.identity.displayLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${rec.identity.hostLabel} · ${labels.accountPrefix}: ${rec.identity.account}",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.subtleText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = scheme.primary,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (connectedProfile != null) {
                            SecondaryTonalButton(
                                text = labels.reattachAction,
                                icon = Icons.Rounded.Link,
                                enabled = !isBusy,
                                containerColor = scheme.primary,
                                contentColor = scheme.onPrimary,
                                modifier = Modifier.weight(1f),
                                onClick = { onReattach(connectedProfile, sessionId) },
                            )
                        } else {
                            StatusPill(
                                text = labels.survivingConnectFirst,
                                icon = Icons.Rounded.LinkOff,
                                tone = StatusTone.WARNING,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        TextButton(
                            onClick = { onDismissLocator(sessionId) },
                            enabled = !isBusy,
                        ) {
                            Text(
                                text = labels.dismissLocator,
                                color = semantic.subtleText,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LaunchLifetimeDialog(
    choice: PendingLaunchChoice,
    labels: TerminalLabels,
    onLaunch: (ProcessLifetimeMode, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val scheme = MaterialTheme.colorScheme
    var taskLabel by remember(choice.profile.id) { mutableStateOf(choice.taskLabel) }
    val probe = choice.probe
    val tmuxReady = probe?.persistentSupported == true

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = labels.launchModeTitle,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm + 2.dp),
            ) {
                Text(
                    text = "${choice.profile.label} · ${labels.accountPrefix}: ${choice.profile.target.account}",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.subtleText,
                )

                OutlinedTextField(
                    value = taskLabel,
                    onValueChange = { taskLabel = it.take(48) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(labels.launchTaskLabel) },
                    placeholder = { Text(labels.launchTaskPlaceholder) },
                    singleLine = true,
                    shape = RoundedCornerShape(MythenSpacing.controlRadius),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = scheme.primary,
                        unfocusedBorderColor = semantic.borderSubtle,
                        focusedContainerColor = semantic.surfaceCode,
                        unfocusedContainerColor = semantic.surfaceCode,
                    ),
                )

                when {
                    choice.probing && probe == null -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = scheme.primary,
                            )
                            Text(
                                text = labels.launchProbingTmux,
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.subtleText,
                            )
                        }
                    }
                    tmuxReady && probe != null -> {
                        StatusBanner(
                            text = labels.launchTmuxVerified(probe.tmuxVersion ?: "tmux"),
                            icon = Icons.Rounded.CheckCircle,
                            tone = StatusTone.SUCCESS,
                        )
                    }
                    else -> {
                        StatusBanner(
                            text = labels.launchTmuxMissing,
                            icon = Icons.Rounded.WarningAmber,
                            tone = StatusTone.WARNING,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
            ) {
                if (tmuxReady || choice.probing) {
                    PrimaryButton(
                        text = labels.launchPersistentAction,
                        icon = Icons.Rounded.AllInclusive,
                        enabled = !choice.probing && tmuxReady,
                        onClick = { onLaunch(ProcessLifetimeMode.PERSISTENT, taskLabel.trim().ifEmpty { null }) },
                    )
                }
                SecondaryTonalButton(
                    text = labels.launchTemporaryAction,
                    icon = Icons.Rounded.Timer,
                    onClick = { onLaunch(ProcessLifetimeMode.TEMPORARY, taskLabel.trim().ifEmpty { null }) },
                )
                QuietTextButton(
                    text = labels.cancel,
                    onClick = onDismiss,
                )
            }
        },
    )
}

@Composable
private fun TemporaryFallbackDialog(
    fallback: PendingTemporaryFallback,
    labels: TerminalLabels,
    onConfirmTemporary: () -> Unit,
    onCancel: () -> Unit,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onCancel,
        title = {
            Text(
                text = labels.fallbackDialogTitle,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            ) {
                Text(
                    text = "${fallback.profile.label} / ${fallback.taskLabel}",
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                )
                Text(
                    text = labels.fallbackDialogBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface,
                )
                Text(
                    text = labels.temporaryHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.subtleText,
                )
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
            ) {
                PrimaryButton(
                    text = labels.fallbackConfirmTemporary,
                    icon = Icons.Rounded.Timer,
                    onClick = onConfirmTemporary,
                )
                QuietTextButton(
                    text = labels.cancel,
                    onClick = onCancel,
                )
            }
        },
    )
}

@Composable
private fun SessionRowActionButton(
    session: TerminalSessionSnapshot,
    labels: TerminalLabels,
    onRequestDisconnect: ((String) -> Unit)?,
    onRemoveSession: ((String) -> Unit)?,
) {
    val semantic = MythenThemeDefaults.semanticColors
    when {
        session.status.isLive() && onRequestDisconnect != null -> {
            IconButton(
                onClick = { onRequestDisconnect(session.identity.sessionId) },
                modifier = Modifier.size(MythenSpacing.minTouch),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = labels.disconnect,
                    tint = semantic.subtleText,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        session.status.isFinished() && onRemoveSession != null -> {
            IconButton(
                onClick = { onRemoveSession(session.identity.sessionId) },
                modifier = Modifier.size(MythenSpacing.minTouch),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = labels.removeSessionContentDescription,
                    tint = semantic.danger,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptySessionsCard(labels: TerminalLabels) {
    val semantic = MythenThemeDefaults.semanticColors
    SurfaceCard(
        containerColor = semantic.surfaceSubtle,
        contentPadding = PaddingValues(MythenSpacing.xl),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.md),
        ) {
            Icon(
                imageVector = Icons.Rounded.Terminal,
                contentDescription = null,
                tint = semantic.subtleText,
                modifier = Modifier.size(24.dp),
            )
            Text(
                text = labels.noSessions,
                style = MaterialTheme.typography.bodyMedium,
                color = semantic.subtleText,
            )
        }
    }
}

@Composable
private fun GroupedPanelSessions(
    sessions: List<TerminalSessionSnapshot>,
    selectedSessionId: String?,
    revealedProfileIds: Set<String>,
    continuityBySession: Map<String, SessionContinuityMeta>,
    labels: TerminalLabels,
    onToggleProfileVisibility: (String) -> Unit,
    onSelectSession: (String) -> Unit,
    onRequestDisconnect: ((String) -> Unit)?,
    onRemoveSession: ((String) -> Unit)?,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val grouped = remember(sessions) { sessions.groupBy { it.identity.profileId } }

    Column(verticalArrangement = Arrangement.spacedBy(MythenSpacing.md)) {
        grouped.forEach { (profileId, profileSessions) ->
            val firstIdentity = profileSessions.first().identity
            val hostVisible = profileId in revealedProfileIds

            SurfaceCard(
                contentPadding = PaddingValues(MythenSpacing.md),
                contentSpacing = MythenSpacing.sm,
                border = BorderStroke(1.dp, semantic.borderSubtle),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                ) {
                    Surface(
                        modifier = Modifier.size(36.dp),
                        shape = RoundedCornerShape(MythenSpacing.controlRadius),
                        color = semantic.accentContainer,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Dns,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = labels.hostGroupFormat(firstIdentity.hostLabel),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() },
                        )
                        HostDestinationRow(
                            destination = firstIdentity.destination,
                            visible = hostVisible,
                            onToggle = { onToggleProfileVisibility(profileId) },
                            showLabel = labels.showHostAddress,
                            hideLabel = labels.hideHostAddress,
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs + 2.dp)) {
                    profileSessions.forEach { session ->
                        val isSelected = session.identity.sessionId == selectedSessionId
                        GroupedSessionItem(
                            session = session,
                            meta = continuityBySession[session.identity.sessionId],
                            isSelected = isSelected,
                            labels = labels,
                            onClick = { onSelectSession(session.identity.sessionId) },
                            onRequestDisconnect = onRequestDisconnect,
                            onRemoveSession = onRemoveSession,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupedSessionItem(
    session: TerminalSessionSnapshot,
    meta: SessionContinuityMeta?,
    isSelected: Boolean,
    labels: TerminalLabels,
    onClick: () -> Unit,
    onRequestDisconnect: ((String) -> Unit)?,
    onRemoveSession: ((String) -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = MythenThemeDefaults.semanticColors
    val container = if (isSelected) semantic.accentContainer else semantic.surfaceSubtle
    val border = if (isSelected) {
        BorderStroke(1.5.dp, scheme.primary)
    } else {
        BorderStroke(1.dp, semantic.borderSubtle)
    }

    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MythenSpacing.minTouch)
            .semantics { selected = isSelected },
        shape = RoundedCornerShape(MythenSpacing.controlRadius),
        color = container,
        border = border,
    ) {
        Column(
            modifier = Modifier.padding(MythenSpacing.md),
            verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs + 2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            ) {
                Text(
                    text = session.identity.taskLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (session.pendingAlertId != null) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = labels.alertWaiting,
                        tint = semantic.warning,
                        modifier = Modifier.size(18.dp),
                    )
                }
                SessionRowActionButton(
                    session = session,
                    labels = labels,
                    onRequestDisconnect = onRequestDisconnect,
                    onRemoveSession = onRemoveSession,
                )
            }

            Text(
                text = "${labels.accountPrefix}: ${session.identity.account}",
                style = MaterialTheme.typography.bodySmall,
                color = semantic.subtleText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            SessionBadgesRow(session = session, meta = meta, labels = labels)
        }
    }
}

@Composable
private fun QuickTabsSessions(
    sessions: List<TerminalSessionSnapshot>,
    selectedSessionId: String?,
    revealedProfileIds: Set<String>,
    continuityBySession: Map<String, SessionContinuityMeta>,
    labels: TerminalLabels,
    onToggleProfileVisibility: (String) -> Unit,
    onSelectSession: (String) -> Unit,
    onRequestDisconnect: ((String) -> Unit)?,
    onRemoveSession: ((String) -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = MythenThemeDefaults.semanticColors
    val activeSession = sessions.firstOrNull { it.identity.sessionId == selectedSessionId }
        ?: sessions.first()
    val activeMeta = continuityBySession[activeSession.identity.sessionId]

    Column(verticalArrangement = Arrangement.spacedBy(MythenSpacing.md)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
        ) {
            sessions.forEach { session ->
                val isSelected = session.identity.sessionId == activeSession.identity.sessionId
                val dotColor = statusDotColor(session.status)
                val border = if (isSelected) {
                    BorderStroke(1.5.dp, scheme.primary)
                } else {
                    BorderStroke(1.dp, semantic.borderSubtle)
                }
                val container = if (isSelected) semantic.accentContainer else scheme.surfaceContainer

                Surface(
                    onClick = { onSelectSession(session.identity.sessionId) },
                    modifier = Modifier
                        .widthIn(min = 148.dp, max = 228.dp)
                        .heightIn(min = MythenSpacing.minTouch)
                        .semantics { selected = isSelected },
                    shape = RoundedCornerShape(MythenSpacing.controlRadius),
                    color = container,
                    border = border,
                ) {
                    Column(
                        modifier = Modifier.padding(
                            horizontal = MythenSpacing.md,
                            vertical = MythenSpacing.sm + 2.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(dotColor),
                            )
                            Text(
                                text = session.identity.taskLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (session.pendingAlertId != null) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = labels.alertWaiting,
                                    tint = semantic.warning,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        Text(
                            text = session.identity.hostLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.subtleText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        val hostVisible = activeSession.identity.profileId in revealedProfileIds
        SurfaceCard(
            border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.35f)),
            contentSpacing = MythenSpacing.sm,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            ) {
                Text(
                    text = activeSession.identity.taskLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                SessionRowActionButton(
                    session = activeSession,
                    labels = labels,
                    onRequestDisconnect = onRequestDisconnect,
                    onRemoveSession = onRemoveSession,
                )
            }
            Text(
                text = "${labels.hostGroupFormat(activeSession.identity.hostLabel)} · ${labels.accountPrefix}: ${activeSession.identity.account}",
                style = MaterialTheme.typography.bodySmall,
                color = semantic.subtleText,
            )
            HostDestinationRow(
                destination = activeSession.identity.destination,
                visible = hostVisible,
                onToggle = { onToggleProfileVisibility(activeSession.identity.profileId) },
                showLabel = labels.showHostAddress,
                hideLabel = labels.hideHostAddress,
            )
            SessionBadgesRow(session = activeSession, meta = activeMeta, labels = labels)
            Text(
                text = if (activeMeta?.lifetimeMode == ProcessLifetimeMode.PERSISTENT) {
                    labels.persistentHint
                } else {
                    labels.temporaryHint
                },
                style = MaterialTheme.typography.bodySmall,
                color = semantic.subtleText,
            )
            PrimaryButton(
                text = labels.openTerminal,
                icon = Icons.Rounded.Terminal,
                onClick = { onSelectSession(activeSession.identity.sessionId) },
            )
        }
    }
}

@Composable
private fun PersistentListSessions(
    sessions: List<TerminalSessionSnapshot>,
    selectedSessionId: String?,
    revealedProfileIds: Set<String>,
    continuityBySession: Map<String, SessionContinuityMeta>,
    labels: TerminalLabels,
    onToggleProfileVisibility: (String) -> Unit,
    onSelectSession: (String) -> Unit,
    onRequestDisconnect: ((String) -> Unit)?,
    onRemoveSession: ((String) -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = MythenThemeDefaults.semanticColors

    Column(verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm)) {
        sessions.forEach { session ->
            val isSelected = session.identity.sessionId == selectedSessionId
            val hostVisible = session.identity.profileId in revealedProfileIds
            val container = if (isSelected) semantic.accentContainer else scheme.surfaceContainer
            val border = if (isSelected) {
                BorderStroke(1.5.dp, scheme.primary)
            } else {
                BorderStroke(1.dp, semantic.borderSubtle)
            }

            SurfaceCard(
                modifier = Modifier.semantics { selected = isSelected },
                containerColor = container,
                border = border,
                onClick = { onSelectSession(session.identity.sessionId) },
                contentPadding = PaddingValues(MythenSpacing.md),
                contentSpacing = MythenSpacing.xs + 2.dp,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                ) {
                    Text(
                        text = session.identity.taskLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (session.pendingAlertId != null) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = labels.alertWaiting,
                            tint = semantic.warning,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    SessionRowActionButton(
                        session = session,
                        labels = labels,
                        onRequestDisconnect = onRequestDisconnect,
                        onRemoveSession = onRemoveSession,
                    )
                }

                Text(
                    text = "${session.identity.hostLabel} · ${labels.accountPrefix}: ${session.identity.account}",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.subtleText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                HostDestinationRow(
                    destination = session.identity.destination,
                    visible = hostVisible,
                    onToggle = { onToggleProfileVisibility(session.identity.profileId) },
                    showLabel = labels.showHostAddress,
                    hideLabel = labels.hideHostAddress,
                )

                SessionBadgesRow(
                    session = session,
                    meta = continuityBySession[session.identity.sessionId],
                    labels = labels,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionBadgesRow(
    session: TerminalSessionSnapshot,
    meta: SessionContinuityMeta?,
    labels: TerminalLabels,
) {
    val presentation = statusPresentation(session.status, labels)
    val isPersistent = meta?.lifetimeMode == ProcessLifetimeMode.PERSISTENT
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(MythenSpacing.xs + 2.dp),
        verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs + 2.dp),
    ) {
        StatusPill(
            text = presentation.text,
            icon = presentation.icon,
            tone = presentation.tone,
        )
        StatusPill(
            text = if (isPersistent) labels.persistentBadge else labels.temporaryBadge,
            icon = if (isPersistent) Icons.Rounded.AllInclusive else Icons.Rounded.Timer,
            tone = if (isPersistent) StatusTone.ACCENT else StatusTone.NEUTRAL,
        )
        if (meta != null && meta.controllerRole != ControllerRole.WRITER && session.status.isLive()) {
            StatusPill(
                text = labels.readOnlyRoleBadge,
                icon = Icons.Rounded.Lock,
                tone = StatusTone.WARNING,
            )
        }
        if (session.vtSnapshot.alternateScreen && session.status.isLive()) {
            StatusPill(
                text = labels.altScreenPill,
                icon = Icons.Rounded.Terminal,
                tone = StatusTone.ACCENT,
            )
        }
        if (session.pendingAlertId != null) {
            StatusPill(
                text = labels.alertWaiting,
                icon = Icons.Rounded.WarningAmber,
                tone = StatusTone.WARNING,
            )
        }
    }
}

/**
 * UI-05: Full-screen VT100/xterm TUI terminal screen with styled cell grid, immersive mode,
 * DECCKM/bracketed-paste/Alt/Ctrl key bar, persistent tmux continuity controls, and copyable view.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun TerminalScreen(
    workspaceState: TerminalWorkspaceState,
    session: TerminalSessionSnapshot,
    labels: TerminalLabels,
    clipboardEmptyNotice: Boolean,
    onBack: () -> Unit,
    onSelectLayout: (SessionLayout) -> Unit,
    onSelectSession: (String) -> Unit,
    onDraftChanged: (String) -> Unit,
    onSendDraft: () -> Unit,
    onSendSpecialKey: (SpecialKey) -> Unit,
    onSendCtrlChar: (Char) -> Unit,
    onRequestPaste: () -> Unit,
    onConfirmPaste: () -> Unit,
    onCancelPaste: () -> Unit,
    onDisconnect: () -> Unit,
    onDismissAlert: () -> Unit,
    onResize: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
    connectedProfiles: List<SshProfile> = emptyList(),
    onNewTerminal: ((SshProfile) -> Unit)? = null,
    onClearTerminal: () -> Unit = {},
    onDisconnectSession: ((String) -> Unit)? = null,
    onDisconnectAndRemove: () -> Unit = {},
    onRemoveSession: (String) -> Unit = {},
    continuityActions: TerminalContinuityActions? = AndroidTerminalController.currentActions(),
    continuityStateOverride: TerminalContinuityUiState? = null,
) {
    val continuityState = continuityStateOverride
        ?: continuityActions?.continuityComposeState?.value
        ?: TerminalContinuityUiState()
    val sessionId = session.identity.sessionId
    val sessionMeta = continuityState.sessionsById[sessionId]
    val isPersistent = sessionMeta?.lifetimeMode == ProcessLifetimeMode.PERSISTENT
    val isWriterRole = sessionMeta == null || sessionMeta.controllerRole == ControllerRole.WRITER

    val semantic = MythenThemeDefaults.semanticColors
    val scheme = MaterialTheme.colorScheme
    val canSend = session.status == TerminalStatus.ACTIVE && !session.inputPaused && isWriterRole
    val currentConnectedProfile = connectedProfiles.firstOrNull { it.id == session.identity.profileId }

    var autoScroll by rememberSaveable { mutableStateOf(true) }
    var immersiveMode by rememberSaveable { mutableStateOf(false) }
    var selectCopyMode by rememberSaveable { mutableStateOf(false) }
    var fitWidth by rememberSaveable { mutableStateOf(true) }
    var showComposerInImmersive by rememberSaveable { mutableStateOf(true) }
    var fontSizeSp by rememberSaveable { mutableIntStateOf(DefaultFontSizeSp) }
    var ctrlArmed by rememberSaveable(sessionId) { mutableStateOf(false) }
    var altArmed by rememberSaveable(sessionId) { mutableStateOf(false) }
    var showSwitcherSheet by remember { mutableStateOf(false) }
    var showDisconnectDialog by remember(sessionId) { mutableStateOf(false) }

    LaunchedEffect(session.status) {
        if (showDisconnectDialog && !session.status.isLive()) {
            showDisconnectDialog = false
        }
    }

    val statusInfo = statusPresentation(session.status, labels)
    val totalSanitized = session.vtSnapshot.strippedClipboardRequests +
        session.vtSnapshot.strippedLinks

    val handleKeyPress: (SpecialKey, VtKey?) -> Unit = { specialKey, vtKey ->
        val mods = VtModifiers(alt = altArmed, ctrl = ctrlArmed)
        ctrlArmed = false
        altArmed = false
        if (!mods.isNone && vtKey != null && continuityActions != null) {
            continuityActions.sendVtKey(sessionId, vtKey, mods)
        } else {
            onSendSpecialKey(specialKey)
        }
    }

    val handleDraftEdit: (String) -> Unit = draftEdit@{ updated ->
        if (ctrlArmed || altArmed) {
            val ch = extractInsertedSingleChar(session.draft, updated)
            if (ch != null) {
                val useCtrl = ctrlArmed
                val useAlt = altArmed
                ctrlArmed = false
                altArmed = false
                if (continuityActions != null) {
                    val sent = continuityActions.sendModifiedChar(
                        sessionId = sessionId,
                        codePoint = ch.code,
                        modifiers = VtModifiers(alt = useAlt, ctrl = useCtrl),
                    )
                    if (sent) return@draftEdit
                }
                if (useCtrl && !useAlt && (ch in 'a'..'z' || ch in 'A'..'Z')) {
                    onSendCtrlChar(ch.lowercaseChar())
                    return@draftEdit
                }
                if (useAlt && !useCtrl) {
                    onSendSpecialKey(SpecialKey.ESC)
                    onDraftChanged(ch.toString())
                    return@draftEdit
                }
            }
        }
        onDraftChanged(updated)
    }

    if (immersiveMode) {
        BackHandler { immersiveMode = false }
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(TerminalViewportBackground)
                .safeDrawingPadding()
                .imePadding()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ImmersiveTopStrip(
                session = session,
                isPersistent = isPersistent,
                isWriterRole = isWriterRole,
                fontSizeSp = fontSizeSp,
                fitWidth = fitWidth,
                selectCopyMode = selectCopyMode,
                showComposer = showComposerInImmersive,
                labels = labels,
                onExitImmersive = { immersiveMode = false },
                onFontSmaller = { fontSizeSp = (fontSizeSp - 1).coerceAtLeast(MinFontSizeSp) },
                onFontLarger = { fontSizeSp = (fontSizeSp + 1).coerceAtMost(MaxFontSizeSp) },
                onToggleFitWidth = { fitWidth = !fitWidth },
                onToggleCopyMode = { selectCopyMode = !selectCopyMode },
                onToggleComposer = { showComposerInImmersive = !showComposerInImmersive },
                onOpenSwitcher = { showSwitcherSheet = true },
            )

            val paste = workspaceState.pendingPaste
            if (paste != null) {
                PastePreviewCard(
                    paste = paste,
                    currentSession = session,
                    allSessions = workspaceState.sessions,
                    labels = labels,
                    onConfirmPaste = onConfirmPaste,
                    onCancelPaste = onCancelPaste,
                    onReturnToTarget = { onSelectSession(paste.targetSessionId) },
                )
            }

            TerminalVtViewport(
                session = session,
                autoScroll = autoScroll,
                fontSizeSp = fontSizeSp,
                fitWidth = fitWidth,
                selectCopyMode = selectCopyMode,
                labels = labels,
                onResize = onResize,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )

            SpecialKeyBar(
                enabled = canSend,
                ctrlArmed = ctrlArmed,
                altArmed = altArmed,
                labels = labels,
                onToggleCtrl = { ctrlArmed = !ctrlArmed },
                onToggleAlt = { altArmed = !altArmed },
                onPressKey = handleKeyPress,
                onRequestPaste = {
                    ctrlArmed = false
                    altArmed = false
                    onRequestPaste()
                },
                onClearTerminal = {
                    ctrlArmed = false
                    altArmed = false
                    onClearTerminal()
                },
            )

            if (showComposerInImmersive) {
                TerminalInputComposer(
                    draft = session.draft,
                    enabled = canSend,
                    ctrlArmed = ctrlArmed,
                    altArmed = altArmed,
                    labels = labels,
                    onDraftChanged = handleDraftEdit,
                    onSend = {
                        if (canSend) {
                            ctrlArmed = false
                            altArmed = false
                            onSendDraft()
                        }
                    },
                )
            }
        }
    } else {
        MythenScaffold(
            modifier = modifier,
            titleContent = {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = session.identity.taskLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = "${session.identity.hostLabel} · ${session.identity.account}",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantic.subtleText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            onBack = onBack,
            backLabel = labels.back,
            showDivider = true,
            actions = {
                IconButton(onClick = { immersiveMode = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Fullscreen,
                        contentDescription = labels.fullScreenEnter,
                        tint = scheme.onBackground,
                    )
                }
                if (currentConnectedProfile != null && (onNewTerminal != null || continuityActions != null)) {
                    IconButton(
                        onClick = {
                            if (continuityActions != null) {
                                continuityActions.requestLaunchChoice(currentConnectedProfile)
                            } else {
                                onNewTerminal?.invoke(currentConnectedProfile)
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = labels.newTerminal,
                            tint = scheme.onBackground,
                        )
                    }
                }
                IconButton(onClick = { showSwitcherSheet = true }) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = labels.switchSession,
                        tint = scheme.onBackground,
                    )
                }
                if (session.status.isLive()) {
                    IconButton(onClick = { showDisconnectDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.LinkOff,
                            contentDescription = labels.disconnect,
                            tint = semantic.danger,
                        )
                    }
                } else {
                    IconButton(onClick = { onRemoveSession(sessionId) }) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = labels.removeSessionContentDescription,
                            tint = semantic.danger,
                        )
                    }
                }
            },
            scrollable = false,
            contentVerticalArrangement = Arrangement.spacedBy(MythenSpacing.xs + 2.dp),
            contentPadding = PaddingValues(
                horizontal = MythenSpacing.md,
                vertical = MythenSpacing.xs + 2.dp,
            ),
        ) {
            // Compact status, continuity, and display mode strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(MythenSpacing.xs + 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(
                    text = statusInfo.text,
                    icon = statusInfo.icon,
                    tone = statusInfo.tone,
                    politeLiveRegion = true,
                )
                StatusPill(
                    text = if (isPersistent) labels.persistentBadge else labels.temporaryBadge,
                    icon = if (isPersistent) Icons.Rounded.AllInclusive else Icons.Rounded.Timer,
                    tone = if (isPersistent) StatusTone.ACCENT else StatusTone.NEUTRAL,
                )
                if (!isWriterRole && session.status.isLive()) {
                    StatusPill(
                        text = labels.readOnlyRoleBadge,
                        icon = Icons.Rounded.Lock,
                        tone = StatusTone.WARNING,
                    )
                }
                if (session.vtSnapshot.alternateScreen) {
                    StatusPill(
                        text = labels.altScreenPill,
                        icon = Icons.Rounded.Terminal,
                        tone = StatusTone.ACCENT,
                    )
                }
                if (session.vtSnapshot.applicationCursorKeys) {
                    StatusPill(
                        text = labels.appCursorPill,
                        icon = Icons.Rounded.Keyboard,
                        tone = StatusTone.NEUTRAL,
                    )
                }
                if (session.vtSnapshot.bracketedPaste) {
                    StatusPill(
                        text = labels.bracketPastePill,
                        icon = Icons.Rounded.ContentPaste,
                        tone = StatusTone.NEUTRAL,
                    )
                }
                if (!session.vtSnapshot.alternateScreen) {
                    CompactToggleChip(
                        label = if (autoScroll) labels.autoScrollOn else labels.autoScrollOff,
                        selected = autoScroll,
                        onClick = { autoScroll = !autoScroll },
                    )
                }
                CompactToggleChip(
                    label = if (fitWidth) labels.fitWidthOn else labels.fitWidthOff,
                    selected = !fitWidth,
                    onClick = { fitWidth = !fitWidth },
                )
                CompactToggleChip(
                    label = if (selectCopyMode) labels.selectCopyModeOn else labels.selectCopyModeOff,
                    selected = selectCopyMode,
                    onClick = { selectCopyMode = !selectCopyMode },
                )
                FontSizeControlPill(
                    fontSizeSp = fontSizeSp,
                    smallerLabel = labels.fontSmaller,
                    largerLabel = labels.fontLarger,
                    onSmaller = { fontSizeSp = (fontSizeSp - 1).coerceAtLeast(MinFontSizeSp) },
                    onLarger = { fontSizeSp = (fontSizeSp + 1).coerceAtMost(MaxFontSizeSp) },
                )
                if (isPersistent && session.status == TerminalStatus.ACTIVE && continuityActions != null) {
                    if (isWriterRole) {
                        CompactToggleChip(
                            label = labels.releaseController,
                            selected = false,
                            onClick = { continuityActions.releaseController(sessionId) },
                        )
                    } else {
                        CompactToggleChip(
                            label = labels.claimController,
                            selected = true,
                            onClick = { continuityActions.claimController(sessionId, currentConnectedProfile) },
                        )
                    }
                }
            }

            val hasBanners = continuityState.notice != null ||
                (!isWriterRole && session.status.isLive()) ||
                session.status.isFinished() ||
                session.vtSnapshot.truncated ||
                totalSanitized > 0 ||
                session.inputPaused ||
                clipboardEmptyNotice ||
                session.pendingAlertId != null

            if (hasBanners) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 156.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
                ) {
                    continuityState.notice?.let { notice ->
                        ContinuityNoticeBanner(
                            notice = notice,
                            labels = labels,
                            onDismiss = { continuityActions?.dismissContinuityNotice() },
                        )
                    }
                    if (!isWriterRole && session.status.isLive()) {
                        StatusBanner(
                            text = labels.readOnlyControllerNotice,
                            icon = Icons.Rounded.Lock,
                            tone = StatusTone.WARNING,
                            politeLiveRegion = true,
                        )
                    }
                    if (session.status.isFinished()) {
                        val lastError = session.lastError
                        val isFailure = session.status == TerminalStatus.FAILED && lastError != null
                        val bannerText = if (isFailure) labels.errorText(lastError) else labels.readOnlyNotice
                        val bannerContainer = if (isFailure) semantic.dangerContainer else semantic.warningContainer
                        val bannerIcon = if (isFailure) Icons.Rounded.ErrorOutline else Icons.Rounded.Info
                        val bannerTint = if (isFailure) semantic.danger else semantic.warning
                        val canReattachHere = isPersistent &&
                            session.status == TerminalStatus.DISCONNECTED &&
                            currentConnectedProfile != null &&
                            continuityActions != null &&
                            continuityState.survivingRecords.any { it.identity.sessionId == sessionId }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics(mergeDescendants = false) {
                                    liveRegion = LiveRegionMode.Polite
                                },
                            shape = RoundedCornerShape(MythenSpacing.controlRadius),
                            color = bannerContainer,
                            border = BorderStroke(1.dp, bannerTint.copy(alpha = 0.45f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(
                                    horizontal = MythenSpacing.md,
                                    vertical = MythenSpacing.sm,
                                ),
                                verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm + 2.dp),
                                ) {
                                    Icon(
                                        imageVector = bannerIcon,
                                        contentDescription = null,
                                        tint = bannerTint,
                                        modifier = Modifier
                                            .padding(top = 1.dp)
                                            .size(18.dp),
                                    )
                                    Text(
                                        text = bannerText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = scheme.onSurface,
                                    )
                                }
                                if (canReattachHere) {
                                    PrimaryButton(
                                        text = labels.reattachAction,
                                        icon = Icons.Rounded.Link,
                                        onClick = {
                                            continuityActions.reattachSurvivingSession(
                                                profile = currentConnectedProfile,
                                                persistedSessionId = sessionId,
                                            )
                                        },
                                    )
                                }
                                QuietTextButton(
                                    text = labels.removeSession,
                                    icon = Icons.Rounded.DeleteOutline,
                                    contentColor = semantic.danger,
                                    onClick = { onRemoveSession(sessionId) },
                                )
                            }
                        }
                    }
                    if (session.vtSnapshot.truncated) {
                        StatusBanner(
                            text = labels.truncatedNotice(
                                session.vtSnapshot.droppedLines,
                                session.vtSnapshot.droppedBytes,
                            ),
                            icon = Icons.Rounded.HistoryToggleOff,
                            tone = StatusTone.WARNING,
                        )
                    }
                    if (totalSanitized > 0) {
                        StatusBanner(
                            text = labels.sanitizedNotice(
                                session.vtSnapshot.strippedClipboardRequests,
                                session.vtSnapshot.strippedLinks,
                                0,
                            ),
                            icon = Icons.Rounded.Security,
                            tone = StatusTone.NEUTRAL,
                        )
                    }
                    if (session.inputPaused) {
                        StatusBanner(
                            text = labels.inputPausedNotice,
                            icon = Icons.Rounded.PauseCircleOutline,
                            tone = StatusTone.WARNING,
                            politeLiveRegion = true,
                        )
                    }
                    if (clipboardEmptyNotice) {
                        StatusBanner(
                            text = labels.clipboardEmpty,
                            icon = Icons.Rounded.ContentPasteOff,
                            tone = StatusTone.NEUTRAL,
                            politeLiveRegion = true,
                        )
                    }
                    if (session.pendingAlertId != null) {
                        AlertDismissBanner(
                            text = labels.alertWaiting,
                            dismissDescription = labels.cancel,
                            onDismiss = onDismissAlert,
                        )
                    }
                }
            }

            // Paste preview / frozen paste guard
            val paste = workspaceState.pendingPaste
            if (paste != null) {
                PastePreviewCard(
                    paste = paste,
                    currentSession = session,
                    allSessions = workspaceState.sessions,
                    labels = labels,
                    onConfirmPaste = onConfirmPaste,
                    onCancelPaste = onCancelPaste,
                    onReturnToTarget = { onSelectSession(paste.targetSessionId) },
                )
            }

            // High-contrast styled VT100 / xterm screen viewport
            TerminalVtViewport(
                session = session,
                autoScroll = autoScroll,
                fontSizeSp = fontSizeSp,
                fitWidth = fitWidth,
                selectCopyMode = selectCopyMode,
                labels = labels,
                onResize = onResize,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )

            // Extended TUI Special-key toolbar
            SpecialKeyBar(
                enabled = canSend,
                ctrlArmed = ctrlArmed,
                altArmed = altArmed,
                labels = labels,
                onToggleCtrl = { ctrlArmed = !ctrlArmed },
                onToggleAlt = { altArmed = !altArmed },
                onPressKey = handleKeyPress,
                onRequestPaste = {
                    ctrlArmed = false
                    altArmed = false
                    onRequestPaste()
                },
                onClearTerminal = {
                    ctrlArmed = false
                    altArmed = false
                    onClearTerminal()
                },
            )

            // IME input composer
            TerminalInputComposer(
                draft = session.draft,
                enabled = canSend,
                ctrlArmed = ctrlArmed,
                altArmed = altArmed,
                labels = labels,
                onDraftChanged = handleDraftEdit,
                onSend = {
                    if (canSend) {
                        ctrlArmed = false
                        altArmed = false
                        onSendDraft()
                    }
                },
            )
        }
    }

    if (showSwitcherSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSwitcherSheet = false },
            sheetState = sheetState,
            containerColor = scheme.surfaceContainer,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = MythenSpacing.lg)
                    .padding(bottom = MythenSpacing.xl),
            ) {
                SessionSwitcherSection(
                    workspaceState = workspaceState,
                    labels = labels,
                    onSelectLayout = onSelectLayout,
                    onSelectSession = { targetId ->
                        showSwitcherSheet = false
                        onSelectSession(targetId)
                    },
                    connectedProfiles = connectedProfiles,
                    onNewTerminal = onNewTerminal?.let { callback ->
                        { profile ->
                            showSwitcherSheet = false
                            callback(profile)
                        }
                    },
                    onDisconnectSession = { id ->
                        if (onDisconnectSession != null) {
                            onDisconnectSession(id)
                        } else if (id == sessionId) {
                            onDisconnect()
                        }
                    },
                    onRemoveSession = { id ->
                        if (id == sessionId) {
                            showSwitcherSheet = false
                        }
                        onRemoveSession(id)
                    },
                    continuityActions = continuityActions,
                    continuityStateOverride = continuityState,
                )
            }
        }
    }

    val pendingLaunch = continuityState.pendingLaunch
    if (pendingLaunch != null && continuityActions != null) {
        LaunchLifetimeDialog(
            choice = pendingLaunch,
            labels = labels,
            onLaunch = { mode, taskLabel ->
                val openedId = continuityActions.launchWithLifetime(
                    profile = pendingLaunch.profile,
                    mode = mode,
                    taskLabel = taskLabel,
                )
                if (openedId != null) {
                    onSelectSession(openedId)
                }
            },
            onDismiss = { continuityActions.cancelLaunchChoice() },
        )
    }

    val pendingFallback = continuityState.pendingFallback
    if (pendingFallback != null && continuityActions != null) {
        TemporaryFallbackDialog(
            fallback = pendingFallback,
            labels = labels,
            onConfirmTemporary = { continuityActions.confirmTemporaryFallback(pendingFallback.sessionId) },
            onCancel = {
                val cancellingCurrent = pendingFallback.sessionId == sessionId
                continuityActions.cancelTemporaryFallback(pendingFallback.sessionId)
                if (cancellingCurrent && workspaceState.sessions.size <= 1) {
                    onBack()
                }
            },
        )
    }

    if (showDisconnectDialog && session.status.isLive()) {
        DisconnectSessionDialog(
            session = session,
            meta = sessionMeta,
            labels = labels,
            onDisconnectAndRemove = {
                if (showDisconnectDialog) {
                    showDisconnectDialog = false
                    if (isPersistent && continuityActions != null) {
                        continuityActions.detachPersistentSession(sessionId, removeCard = true)
                    } else {
                        onDisconnectAndRemove()
                    }
                }
            },
            onKeepReadOnly = {
                if (showDisconnectDialog) {
                    showDisconnectDialog = false
                    if (isPersistent && continuityActions != null) {
                        continuityActions.detachPersistentSession(sessionId, removeCard = false)
                    } else {
                        onDisconnect()
                    }
                }
            },
            onEndRemoteSession = if (isPersistent && continuityActions != null) {
                {
                    if (showDisconnectDialog) {
                        showDisconnectDialog = false
                        continuityActions.endRemoteSession(sessionId, removeCard = false)
                    }
                }
            } else {
                null
            },
            onDismiss = { showDisconnectDialog = false },
        )
    }
}

@Composable
private fun ImmersiveTopStrip(
    session: TerminalSessionSnapshot,
    isPersistent: Boolean,
    isWriterRole: Boolean,
    fontSizeSp: Int,
    fitWidth: Boolean,
    selectCopyMode: Boolean,
    showComposer: Boolean,
    labels: TerminalLabels,
    onExitImmersive: () -> Unit,
    onFontSmaller: () -> Unit,
    onFontLarger: () -> Unit,
    onToggleFitWidth: () -> Unit,
    onToggleCopyMode: () -> Unit,
    onToggleComposer: () -> Unit,
    onOpenSwitcher: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF161C24))
            .border(1.dp, TerminalViewportBorder, RoundedCornerShape(8.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        IconButton(
            onClick = onExitImmersive,
            modifier = Modifier.size(MythenSpacing.minTouch),
        ) {
            Icon(
                imageVector = Icons.Rounded.FullscreenExit,
                contentDescription = labels.fullScreenExit,
                tint = TerminalViewportForeground,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = "${session.identity.hostLabel} · ${session.identity.taskLabel}",
            style = MaterialTheme.typography.labelMedium,
            color = TerminalViewportForeground,
            maxLines = 1,
        )
        Text(
            text = "${session.size.cols}x${session.size.rows}",
            style = MaterialTheme.typography.labelSmall,
            color = TerminalViewportMuted,
        )
        if (isPersistent) {
            Text(
                text = "tmux",
                style = MaterialTheme.typography.labelSmall,
                color = TerminalCursorFill,
            )
        }
        if (!isWriterRole) {
            Text(
                text = labels.readOnlyRoleBadge,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFFFCA82),
            )
        }
        ImmersiveChip(
            label = "A-",
            contentDescription = labels.fontSmaller,
            active = false,
            onClick = onFontSmaller,
        )
        Text(
            text = "${fontSizeSp}sp",
            style = MaterialTheme.typography.labelSmall,
            color = TerminalViewportMuted,
        )
        ImmersiveChip(
            label = "A+",
            contentDescription = labels.fontLarger,
            active = false,
            onClick = onFontLarger,
        )
        ImmersiveChip(
            label = if (fitWidth) labels.fitWidthOn else labels.fitWidthOff,
            contentDescription = if (fitWidth) labels.fitWidthOn else labels.fitWidthOff,
            active = !fitWidth,
            onClick = onToggleFitWidth,
        )
        ImmersiveChip(
            label = if (selectCopyMode) labels.selectCopyModeOn else labels.selectCopyModeOff,
            contentDescription = if (selectCopyMode) labels.selectCopyModeOn else labels.selectCopyModeOff,
            active = selectCopyMode,
            onClick = onToggleCopyMode,
        )
        IconButton(
            onClick = onToggleComposer,
            modifier = Modifier.size(MythenSpacing.minTouch),
        ) {
            Icon(
                imageVector = if (showComposer) Icons.Rounded.KeyboardHide else Icons.Rounded.Keyboard,
                contentDescription = if (showComposer) labels.hideComposer else labels.showComposer,
                tint = TerminalViewportForeground,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(
            onClick = onOpenSwitcher,
            modifier = Modifier.size(MythenSpacing.minTouch),
        ) {
            Icon(
                imageVector = Icons.Rounded.SwapHoriz,
                contentDescription = labels.switchSession,
                tint = TerminalViewportForeground,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun ImmersiveChip(
    label: String,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .widthIn(min = MythenSpacing.minTouch)
            .heightIn(min = MythenSpacing.minTouch)
            .semantics { this.contentDescription = contentDescription },
        shape = RoundedCornerShape(6.dp),
        color = if (active) TerminalCursorFill else Color(0xFF222B38),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) TerminalCursorText else TerminalViewportForeground,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun FontSizeControlPill(
    fontSizeSp: Int,
    smallerLabel: String,
    largerLabel: String,
    onSmaller: () -> Unit,
    onLarger: () -> Unit,
) {
    val semantic = MythenThemeDefaults.semanticColors
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = semantic.neutralContainer,
    ) {
        Row(
            modifier = Modifier.heightIn(min = MythenSpacing.minTouch),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .widthIn(min = MythenSpacing.minTouch)
                    .heightIn(min = MythenSpacing.minTouch)
                    .clickable(role = Role.Button, onClickLabel = smallerLabel, onClick = onSmaller)
                    .semantics { contentDescription = smallerLabel }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "A-",
                    style = MaterialTheme.typography.labelMedium,
                    color = semantic.onNeutralContainer,
                )
            }
            Text(
                text = "${fontSizeSp}sp",
                style = MaterialTheme.typography.labelSmall,
                color = semantic.subtleText,
            )
            Box(
                modifier = Modifier
                    .widthIn(min = MythenSpacing.minTouch)
                    .heightIn(min = MythenSpacing.minTouch)
                    .clickable(role = Role.Button, onClickLabel = largerLabel, onClick = onLarger)
                    .semantics { contentDescription = largerLabel }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "A+",
                    style = MaterialTheme.typography.labelMedium,
                    color = semantic.onNeutralContainer,
                )
            }
        }
    }
}

@Composable
private fun ChooseServerForTerminalDialog(
    profiles: List<SshProfile>,
    labels: TerminalLabels,
    onSelectProfile: (SshProfile) -> Unit,
    onDismiss: () -> Unit,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = labels.chooseServerForTerminal,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            ) {
                profiles.forEach { profile ->
                    Surface(
                        onClick = { onSelectProfile(profile) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = MythenSpacing.minTouch),
                        shape = RoundedCornerShape(MythenSpacing.controlRadius),
                        color = semantic.surfaceSubtle,
                        border = BorderStroke(1.dp, semantic.borderSubtle),
                    ) {
                        Row(
                            modifier = Modifier.padding(MythenSpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                        ) {
                            Surface(
                                modifier = Modifier.size(36.dp),
                                shape = RoundedCornerShape(MythenSpacing.controlRadius),
                                color = semantic.accentContainer,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Dns,
                                        contentDescription = null,
                                        tint = scheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = profile.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${labels.accountPrefix}: ${profile.target.account}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantic.subtleText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = labels.cancel,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

@Composable
private fun DisconnectSessionDialog(
    session: TerminalSessionSnapshot,
    meta: SessionContinuityMeta?,
    labels: TerminalLabels,
    onDisconnectAndRemove: () -> Unit,
    onKeepReadOnly: () -> Unit,
    onEndRemoteSession: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val scheme = MaterialTheme.colorScheme
    val isPersistent = meta?.lifetimeMode == ProcessLifetimeMode.PERSISTENT

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isPersistent) labels.persistentDisconnectDialogTitle else labels.disconnectDialogTitle,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(MythenSpacing.controlRadius),
                    color = semantic.surfaceCode,
                ) {
                    Column(
                        modifier = Modifier.padding(MythenSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = session.identity.taskLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = scheme.onSurface,
                        )
                        Text(
                            text = "${session.identity.hostLabel} · ${labels.accountPrefix}: ${session.identity.account}",
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.subtleText,
                        )
                    }
                }
                Text(
                    text = if (isPersistent) labels.persistentDisconnectDialogBody else labels.disconnectDialogBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface,
                )
                Text(
                    text = if (isPersistent) labels.persistentHint else labels.temporaryHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.subtleText,
                )
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
            ) {
                if (isPersistent) {
                    PrimaryButton(
                        text = labels.detachKeepRunning,
                        icon = Icons.Rounded.LinkOff,
                        onClick = onKeepReadOnly,
                    )
                    SecondaryTonalButton(
                        text = labels.detachAndHideCard,
                        icon = Icons.Rounded.Close,
                        onClick = onDisconnectAndRemove,
                    )
                    if (onEndRemoteSession != null) {
                        HorizontalDivider(
                            color = semantic.borderSubtle,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                        SecondaryTonalButton(
                            text = labels.endRemoteSessionAction,
                            icon = Icons.Rounded.StopCircle,
                            containerColor = semantic.dangerContainer,
                            contentColor = semantic.danger,
                            onClick = onEndRemoteSession,
                        )
                    }
                } else {
                    SecondaryTonalButton(
                        text = labels.disconnectAndRemove,
                        icon = Icons.Rounded.DeleteOutline,
                        containerColor = semantic.dangerContainer,
                        contentColor = semantic.danger,
                        onClick = onDisconnectAndRemove,
                    )
                    SecondaryTonalButton(
                        text = labels.keepReadOnly,
                        icon = Icons.Rounded.LinkOff,
                        onClick = onKeepReadOnly,
                    )
                }
                QuietTextButton(
                    text = labels.cancel,
                    onClick = onDismiss,
                )
            }
        },
    )
}

@Composable
private fun AlertDismissBanner(
    text: String,
    dismissDescription: String,
    onDismiss: () -> Unit,
) {
    val semantic = MythenThemeDefaults.semanticColors
    Surface(
        onClick = onDismiss,
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "$text. $dismissDescription"
                liveRegion = LiveRegionMode.Polite
            },
        shape = RoundedCornerShape(MythenSpacing.controlRadius),
        color = semantic.warningContainer,
        border = BorderStroke(1.dp, semantic.warning.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = MythenSpacing.md, vertical = MythenSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = semantic.warning,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = null,
                tint = semantic.subtleText,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun PastePreviewCard(
    paste: PendingPaste,
    currentSession: TerminalSessionSnapshot,
    allSessions: List<TerminalSessionSnapshot>,
    labels: TerminalLabels,
    onConfirmPaste: () -> Unit,
    onCancelPaste: () -> Unit,
    onReturnToTarget: () -> Unit,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val scheme = MaterialTheme.colorScheme
    val isFrozenOrMismatched = paste.frozenBySwitch || paste.targetSessionId != currentSession.identity.sessionId
    val targetSession = allSessions.firstOrNull { it.identity.sessionId == paste.targetSessionId }
    val targetLabel = if (targetSession != null) {
        "${targetSession.identity.hostLabel} / ${targetSession.identity.taskLabel}"
    } else {
        paste.targetSessionId
    }

    if (isFrozenOrMismatched) {
        SurfaceCard(
            containerColor = semantic.warningContainer,
            border = BorderStroke(1.dp, semantic.warning.copy(alpha = 0.55f)),
            contentPadding = PaddingValues(MythenSpacing.md),
            contentSpacing = MythenSpacing.sm,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = semantic.warning,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = labels.pasteFrozenTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = labels.pasteFrozenBody,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurface,
            )
            Text(
                text = "${labels.pasteTargetLabel}: $targetLabel",
                style = MaterialTheme.typography.labelMedium,
                color = semantic.subtleText,
            )
            PrimaryButton(
                text = labels.pasteReturnToTarget,
                onClick = onReturnToTarget,
            )
            QuietTextButton(
                text = labels.pasteCancel,
                onClick = onCancelPaste,
            )
        }
    } else {
        SurfaceCard(
            containerColor = semantic.accentContainer,
            border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.4f)),
            contentPadding = PaddingValues(MythenSpacing.md),
            contentSpacing = MythenSpacing.sm,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentPaste,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = labels.pastePreviewTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                StatusPill(
                    text = labels.pasteLinesLabel(paste.lineCount),
                    icon = Icons.Rounded.Info,
                    tone = StatusTone.NEUTRAL,
                )
            }
            Text(
                text = "${labels.pasteTargetLabel}: $targetLabel",
                style = MaterialTheme.typography.labelMedium,
                color = semantic.subtleText,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 104.dp)
                    .clip(RoundedCornerShape(MythenSpacing.controlRadius))
                    .background(semantic.surfaceCode)
                    .border(
                        width = 1.dp,
                        color = semantic.borderSubtle,
                        shape = RoundedCornerShape(MythenSpacing.controlRadius),
                    )
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(MythenSpacing.sm),
            ) {
                Text(
                    text = paste.text,
                    style = MythenMonospaceStyle,
                    color = scheme.onSurface,
                )
            }
            PrimaryButton(
                text = labels.pasteConfirm,
                enabled = currentSession.status == TerminalStatus.ACTIVE,
                onClick = onConfirmPaste,
            )
            QuietTextButton(
                text = labels.pasteCancel,
                onClick = onCancelPaste,
            )
        }
    }
}

@Composable
private fun TerminalVtViewport(
    session: TerminalSessionSnapshot,
    autoScroll: Boolean,
    fontSizeSp: Int,
    fitWidth: Boolean,
    selectCopyMode: Boolean,
    labels: TerminalLabels,
    onResize: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val vt: VtSnapshot = session.vtSnapshot
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    val lineTextStyle = remember(fontSizeSp) {
        TextStyle(
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Normal,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp * 1.18f).sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            color = TerminalViewportForeground,
        )
    }

    val cellMetrics = remember(textMeasurer, lineTextStyle) {
        val measured = textMeasurer.measure(
            text = AnnotatedString("MMMMMMMMMM"),
            style = lineTextStyle,
            softWrap = false,
            maxLines = 1,
        )
        val charW = (measured.size.width / 10f).coerceAtLeast(4f)
        val charH = measured.size.height.toFloat().coerceAtLeast(8f)
        charW to charH
    }

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var lastReportedSize by remember(session.identity.sessionId) {
        mutableStateOf(session.size.cols to session.size.rows)
    }

    val padPx = with(density) { (MythenSpacing.sm * 2).toPx() }

    LaunchedEffect(
        session.identity.sessionId,
        session.status,
        viewportSize,
        cellMetrics,
        fitWidth,
        padPx,
    ) {
        if (session.status != TerminalStatus.ACTIVE) return@LaunchedEffect
        if (viewportSize.width <= 0 || viewportSize.height <= 0) return@LaunchedEffect
        val usableW = (viewportSize.width - padPx).coerceAtLeast(1f)
        val usableH = (viewportSize.height - padPx).coerceAtLeast(1f)
        val measuredCols = (usableW / cellMetrics.first).toInt().coerceIn(MinReportedCols, MaxReportedCols)
        val targetCols = if (fitWidth) measuredCols else maxOf(measuredCols, WidePanMinCols)
        val targetRows = (usableH / cellMetrics.second).toInt().coerceIn(MinReportedRows, MaxReportedRows)
        val nextSize = targetCols to targetRows
        if (nextSize != lastReportedSize) {
            lastReportedSize = nextSize
            onResize(targetCols, targetRows)
        }
    }

    Surface(
        modifier = modifier
            .onSizeChanged { viewportSize = it }
            .semantics { contentDescription = labels.copyOutput },
        shape = RoundedCornerShape(MythenSpacing.controlRadius),
        color = TerminalViewportBackground,
        border = BorderStroke(1.dp, TerminalViewportBorder),
    ) {
        if (selectCopyMode) {
            val copyScroll = rememberScrollState()
            val selectableText = remember(vt, session.buffer.text) {
                if (vt.alternateScreen) {
                    vt.screenText()
                } else {
                    val sb = vt.scrollbackText()
                    val screen = vt.screenText()
                    when {
                        sb.isNotEmpty() && screen.isNotEmpty() -> "$sb\n$screen"
                        screen.isNotEmpty() -> screen
                        sb.isNotEmpty() -> sb
                        else -> session.buffer.text
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(copyScroll)
                    .horizontalScroll(rememberScrollState())
                    .padding(MythenSpacing.sm),
            ) {
                if (selectableText.isBlank()) {
                    Text(
                        text = labels.emptyOutput,
                        style = lineTextStyle.copy(color = TerminalViewportMuted),
                    )
                } else {
                    SelectionContainer {
                        Text(
                            text = selectableText,
                            style = lineTextStyle,
                        )
                    }
                }
            }
        } else if (vt.alternateScreen) {
            val hScroll = rememberScrollState()
            val showCursor = vt.cursorVisible && session.status == TerminalStatus.ACTIVE
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .let { base ->
                        if (!fitWidth) base.horizontalScroll(hScroll) else base
                    }
                    .padding(MythenSpacing.sm),
            ) {
                vt.lines.forEachIndexed { rowIdx, vtLine ->
                    val styled = remember(vtLine, showCursor && rowIdx == vt.cursorRow, vt.cursorCol) {
                        buildStyledVtLine(
                            line = vtLine,
                            showCursorOnThisRow = showCursor && rowIdx == vt.cursorRow,
                            cursorCol = vt.cursorCol,
                        )
                    }
                    Text(
                        text = styled,
                        style = lineTextStyle,
                        softWrap = false,
                        maxLines = 1,
                    )
                }
            }
        } else {
            val listState = rememberLazyListState()
            val hScroll = rememberScrollState()
            val showCursor = vt.cursorVisible && session.status == TerminalStatus.ACTIVE

            val lastVisiblePrimaryRow = remember(vt.lines, vt.cursorRow) {
                var lastNonEmpty = vt.cursorRow.coerceIn(0, (vt.lines.size - 1).coerceAtLeast(0))
                for (idx in vt.lines.lastIndex downTo lastNonEmpty + 1) {
                    val row = vt.lines[idx]
                    val hasContent = row.cells.any { c ->
                        c.text != " " || c.style != VtStyle.DEFAULT
                    }
                    if (hasContent) {
                        lastNonEmpty = idx
                        break
                    }
                }
                lastNonEmpty
            }

            val totalLines = vt.scrollback.size + (lastVisiblePrimaryRow + 1)
            val isCompletelyBlank = remember(vt.scrollback.size, lastVisiblePrimaryRow, vt.lines) {
                vt.scrollback.isEmpty() &&
                    lastVisiblePrimaryRow == 0 &&
                    vt.lines.firstOrNull()?.cells?.all { it.text == " " && it.style == VtStyle.DEFAULT } != false
            }

            LaunchedEffect(autoScroll, totalLines, vt.cursorRow, vt.cursorCol, session.identity.sessionId) {
                if (autoScroll && totalLines > 0 && !isCompletelyBlank) {
                    listState.scrollToItem((totalLines - 1).coerceAtLeast(0))
                }
            }

            if (isCompletelyBlank && !showCursor) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(MythenSpacing.sm),
                ) {
                    Text(
                        text = labels.emptyOutput,
                        style = lineTextStyle.copy(color = TerminalViewportMuted),
                    )
                }
            } else {
                val activeSubList = remember(vt.lines, lastVisiblePrimaryRow) {
                    if (vt.lines.isEmpty()) emptyList() else vt.lines.subList(0, lastVisiblePrimaryRow + 1)
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .let { base ->
                            if (!fitWidth) base.horizontalScroll(hScroll) else base
                        }
                        .padding(MythenSpacing.sm),
                ) {
                    itemsIndexed(
                        items = vt.scrollback,
                        key = { idx, _ -> "sb-$idx" },
                    ) { _, sbLine ->
                        val styled = remember(sbLine) {
                            buildStyledVtLine(
                                line = sbLine,
                                showCursorOnThisRow = false,
                                cursorCol = -1,
                            )
                        }
                        Text(
                            text = styled,
                            style = lineTextStyle,
                            softWrap = false,
                            maxLines = 1,
                        )
                    }
                    itemsIndexed(
                        items = activeSubList,
                        key = { idx, _ -> "act-$idx" },
                    ) { rowIdx, vtLine ->
                        val styled = remember(vtLine, showCursor && rowIdx == vt.cursorRow, vt.cursorCol) {
                            buildStyledVtLine(
                                line = vtLine,
                                showCursorOnThisRow = showCursor && rowIdx == vt.cursorRow,
                                cursorCol = vt.cursorCol,
                            )
                        }
                        Text(
                            text = styled,
                            style = lineTextStyle,
                            softWrap = false,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecialKeyBar(
    enabled: Boolean,
    ctrlArmed: Boolean,
    altArmed: Boolean,
    labels: TerminalLabels,
    onToggleCtrl: () -> Unit,
    onToggleAlt: () -> Unit,
    onPressKey: (SpecialKey, VtKey?) -> Unit,
    onRequestPaste: () -> Unit,
    onClearTerminal: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TerminalKeyChip(
            label = labels.keyEsc,
            enabled = enabled,
            onClick = { onPressKey(SpecialKey.ESC, VtKey.ESC) },
        )
        TerminalKeyChip(
            label = labels.keyTab,
            enabled = enabled,
            onClick = { onPressKey(SpecialKey.TAB, VtKey.TAB) },
        )
        TerminalKeyChip(
            label = labels.keyCtrl,
            enabled = enabled,
            active = ctrlArmed,
            contentDescription = if (ctrlArmed) labels.keyCtrlActive else labels.keyCtrl,
            isToggle = true,
            onClick = onToggleCtrl,
        )
        TerminalKeyChip(
            label = labels.keyAlt,
            enabled = enabled,
            active = altArmed,
            contentDescription = if (altArmed) labels.keyAltActive else labels.keyAlt,
            isToggle = true,
            onClick = onToggleAlt,
        )
        TerminalKeyChip(
            label = labels.keyCtrlC,
            enabled = enabled,
            onClick = { onPressKey(SpecialKey.CTRL_C, null) },
        )
        TerminalKeyChip(
            label = labels.keyCtrlD,
            enabled = enabled,
            onClick = { onPressKey(SpecialKey.CTRL_D, null) },
        )
        TerminalKeyChip(
            label = "↑",
            enabled = enabled,
            contentDescription = labels.keyUp,
            minWidth = 42.dp,
            onClick = { onPressKey(SpecialKey.UP, VtKey.UP) },
        )
        TerminalKeyChip(
            label = "↓",
            enabled = enabled,
            contentDescription = labels.keyDown,
            minWidth = 42.dp,
            onClick = { onPressKey(SpecialKey.DOWN, VtKey.DOWN) },
        )
        TerminalKeyChip(
            label = "←",
            enabled = enabled,
            contentDescription = labels.keyLeft,
            minWidth = 42.dp,
            onClick = { onPressKey(SpecialKey.LEFT, VtKey.LEFT) },
        )
        TerminalKeyChip(
            label = "→",
            enabled = enabled,
            contentDescription = labels.keyRight,
            minWidth = 42.dp,
            onClick = { onPressKey(SpecialKey.RIGHT, VtKey.RIGHT) },
        )
        TerminalKeyChip(
            label = labels.keyHome,
            enabled = enabled,
            onClick = { onPressKey(SpecialKey.HOME, VtKey.HOME) },
        )
        TerminalKeyChip(
            label = labels.keyEnd,
            enabled = enabled,
            onClick = { onPressKey(SpecialKey.END, VtKey.END) },
        )
        TerminalKeyChip(
            label = labels.keyPgUp,
            enabled = enabled,
            onClick = { onPressKey(SpecialKey.PAGE_UP, VtKey.PAGE_UP) },
        )
        TerminalKeyChip(
            label = labels.keyPgDn,
            enabled = enabled,
            onClick = { onPressKey(SpecialKey.PAGE_DOWN, VtKey.PAGE_DOWN) },
        )
        TerminalKeyChip(
            label = labels.keyPaste,
            enabled = enabled,
            onClick = onRequestPaste,
        )
        TerminalKeyChip(
            label = labels.clearScreen,
            enabled = true,
            contentDescription = labels.clearScreenContentDescription,
            onClick = onClearTerminal,
        )
    }
}

@Composable
private fun TerminalKeyChip(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    active: Boolean = false,
    contentDescription: String = label,
    isToggle: Boolean = false,
    minWidth: androidx.compose.ui.unit.Dp = 44.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = MythenThemeDefaults.semanticColors
    val container = if (active) scheme.primary else semantic.neutralContainer
    val content = if (active) scheme.onPrimary else semantic.onNeutralContainer
    val border = if (active) {
        BorderStroke(1.dp, scheme.primary)
    } else {
        BorderStroke(1.dp, semantic.borderSubtle)
    }

    Surface(
        modifier = Modifier
            .widthIn(min = maxOf(minWidth, MythenSpacing.minTouch))
            .heightIn(min = MythenSpacing.minTouch)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(8.dp))
            .clickable(
                enabled = enabled,
                role = if (isToggle) Role.Switch else Role.Button,
                onClick = onClick,
            )
            .semantics {
                this.contentDescription = contentDescription
                if (isToggle) {
                    this.selected = active
                }
            },
        shape = RoundedCornerShape(8.dp),
        color = container,
        border = border,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                color = content,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TerminalInputComposer(
    draft: String,
    enabled: Boolean,
    ctrlArmed: Boolean,
    altArmed: Boolean,
    labels: TerminalLabels,
    onDraftChanged: (String) -> Unit,
    onSend: () -> Unit,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val scheme = MaterialTheme.colorScheme
    val placeholderText = when {
        ctrlArmed && altArmed -> labels.keyCtrlAltActive
        ctrlArmed -> labels.keyCtrlActive
        altArmed -> labels.keyAltActive
        else -> labels.commandHint
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
    ) {
        OutlinedTextField(
            value = draft,
            onValueChange = onDraftChanged,
            enabled = enabled,
            modifier = Modifier.weight(1f),
            placeholder = {
                Text(
                    text = placeholderText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(MythenSpacing.controlRadius),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = scheme.primary,
                unfocusedBorderColor = if (ctrlArmed || altArmed) scheme.primary else semantic.borderSubtle,
                focusedContainerColor = semantic.surfaceCode,
                unfocusedContainerColor = semantic.surfaceCode,
                disabledContainerColor = semantic.surfaceSubtle,
                disabledBorderColor = semantic.borderSubtle,
            ),
            textStyle = MythenMonospaceStyle.copy(color = scheme.onSurface),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Send,
            ),
            keyboardActions = KeyboardActions(
                onSend = {
                    if (enabled) onSend()
                },
            ),
        )

        FilledIconButton(
            onClick = onSend,
            enabled = enabled,
            modifier = Modifier.size(MythenSpacing.minTouch),
            shape = RoundedCornerShape(MythenSpacing.controlRadius),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = scheme.primary,
                contentColor = scheme.onPrimary,
                disabledContainerColor = semantic.neutralContainer,
                disabledContentColor = semantic.subtleText.copy(alpha = 0.55f),
            ),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Send,
                contentDescription = labels.sendContentDescription,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
