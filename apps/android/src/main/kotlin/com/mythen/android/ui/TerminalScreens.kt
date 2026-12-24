package com.mythen.android.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ContentPasteOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HistoryToggleOff
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mythen.core.SessionLayout
import com.mythen.core.ssh.SshProfile
import com.mythen.core.terminal.PendingPaste
import com.mythen.core.terminal.SpecialKey
import com.mythen.core.terminal.TerminalSessionSnapshot
import com.mythen.core.terminal.TerminalStatus
import com.mythen.core.terminal.TerminalWorkspaceState

private val TerminalViewportBackground = Color(0xFF10151C)
private val TerminalViewportForeground = Color(0xFFE6EDF3)
private val TerminalViewportMuted = Color(0xFF8B949E)
private val TerminalViewportBorder = Color(0xFF2B3544)

private const val ApproxCharWidthDp = 7.8f
private const val ApproxLineHeightDp = 16f
private const val MinReportedCols = 20
private const val MaxReportedCols = 240
private const val MinReportedRows = 8
private const val MaxReportedRows = 120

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

private fun extractInsertedAsciiLetter(previous: String, updated: String): Char? {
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
    val ch = updated[prefix]
    return if (ch in 'a'..'z' || ch in 'A'..'Z') ch.lowercaseChar() else null
}

private fun TerminalStatus.isLive(): Boolean =
    this == TerminalStatus.ACTIVE || this == TerminalStatus.OPENING

private fun TerminalStatus.isFinished(): Boolean =
    this == TerminalStatus.DISCONNECTED ||
        this == TerminalStatus.ENDED ||
        this == TerminalStatus.FAILED

/**
 * UI-06: 3-layout session switcher (grouped panel, quick tabs, persistent list).
 * Keeps host addresses hidden by default to match WorkspaceScreen and ProfileListScreen.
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
) {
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
        if (onDisconnectSession != null || onRemoveSession != null) {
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

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
    ) {
        val semantic = MythenThemeDefaults.semanticColors
        val headerContent = @Composable {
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
                    if (workspaceState.sessions.isNotEmpty() && (!expanded && collapsible)) {
                        StatusPill(
                            text = "${workspaceState.sessions.size}",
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
                            modifier = Modifier.size(40.dp),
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
        }
        headerContent()

        AnimatedVisibility(visible = !collapsible || expanded) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
            ) {
                if (connectedProfiles.isNotEmpty() && onNewTerminal != null) {
                    SecondaryTonalButton(
                        text = labels.newTerminal,
                        icon = Icons.Rounded.Add,
                        onClick = {
                            if (connectedProfiles.size == 1) {
                                onNewTerminal(connectedProfiles.first())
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

    if (showServerPicker && connectedProfiles.size > 1 && onNewTerminal != null) {
        ChooseServerForTerminalDialog(
            profiles = connectedProfiles,
            labels = labels,
            onSelectProfile = { profile ->
                showServerPicker = false
                onNewTerminal(profile)
            },
            onDismiss = { showServerPicker = false },
        )
    }

    if (disconnectTarget != null && disconnectTarget.status.isLive()) {
        DisconnectSessionDialog(
            session = disconnectTarget,
            labels = labels,
            onDisconnectAndRemove = {
                val targetId = disconnectTarget.identity.sessionId
                disconnectTargetId = null
                onDisconnectSession?.invoke(targetId)
                onRemoveSession?.invoke(targetId)
            },
            onKeepReadOnly = {
                val targetId = disconnectTarget.identity.sessionId
                disconnectTargetId = null
                onDisconnectSession?.invoke(targetId)
            },
            onDismiss = { disconnectTargetId = null },
        )
    }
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
                modifier = Modifier.size(40.dp),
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
                modifier = Modifier.size(40.dp),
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

            SessionBadgesRow(session = session, labels = labels)
        }
    }
}

@Composable
private fun QuickTabsSessions(
    sessions: List<TerminalSessionSnapshot>,
    selectedSessionId: String?,
    revealedProfileIds: Set<String>,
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
            SessionBadgesRow(session = activeSession, labels = labels)
            Text(
                text = labels.temporaryHint,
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

                SessionBadgesRow(session = session, labels = labels)
            }
        }
    }
}

@Composable
private fun SessionBadgesRow(
    session: TerminalSessionSnapshot,
    labels: TerminalLabels,
) {
    val presentation = statusPresentation(session.status, labels)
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
            text = labels.temporaryBadge,
            icon = Icons.Rounded.Timer,
            tone = StatusTone.NEUTRAL,
        )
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
 * UI-05: Mobile terminal screen with explicit destination header, session switcher sheet,
 * status notices, frozen-safe paste preview, selectable output viewport, special-key bar,
 * and IME composer.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
) {
    val semantic = MythenThemeDefaults.semanticColors
    val scheme = MaterialTheme.colorScheme
    val canSend = session.status == TerminalStatus.ACTIVE && !session.inputPaused
    val currentConnectedProfile = if (onNewTerminal != null) {
        connectedProfiles.firstOrNull { it.id == session.identity.profileId }
    } else {
        null
    }

    var autoScroll by rememberSaveable { mutableStateOf(true) }
    var ctrlArmed by rememberSaveable(session.identity.sessionId) { mutableStateOf(false) }
    var showSwitcherSheet by remember { mutableStateOf(false) }
    var showDisconnectDialog by remember(session.identity.sessionId) { mutableStateOf(false) }

    LaunchedEffect(session.status) {
        if (showDisconnectDialog && !session.status.isLive()) {
            showDisconnectDialog = false
        }
    }

    val statusInfo = statusPresentation(session.status, labels)
    val totalSanitized = session.buffer.strippedClipboardRequests +
        session.buffer.strippedLinks +
        session.buffer.strippedControlSequences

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
            if (currentConnectedProfile != null && onNewTerminal != null) {
                IconButton(onClick = { onNewTerminal(currentConnectedProfile) }) {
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
                IconButton(onClick = { onRemoveSession(session.identity.sessionId) }) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = labels.removeSessionContentDescription,
                        tint = semantic.danger,
                    )
                }
            }
        },
        scrollable = false,
        contentVerticalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
        contentPadding = PaddingValues(
            horizontal = MythenSpacing.md,
            vertical = MythenSpacing.sm,
        ),
    ) {
        // Compact status and follow-output strip
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.xs + 2.dp),
            verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs + 2.dp),
        ) {
            StatusPill(
                text = statusInfo.text,
                icon = statusInfo.icon,
                tone = statusInfo.tone,
                politeLiveRegion = true,
            )
            StatusPill(
                text = labels.temporaryBadge,
                icon = Icons.Rounded.Timer,
                tone = StatusTone.NEUTRAL,
            )
            CompactToggleChip(
                label = if (autoScroll) labels.autoScrollOn else labels.autoScrollOff,
                selected = autoScroll,
                onClick = { autoScroll = !autoScroll },
            )
        }

        val hasBanners = session.status.isFinished() ||
            session.buffer.truncated ||
            totalSanitized > 0 ||
            session.inputPaused ||
            clipboardEmptyNotice ||
            session.pendingAlertId != null

        if (hasBanners) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 184.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs + 2.dp),
            ) {
                if (session.status.isFinished()) {
                    val lastError = session.lastError
                    val isFailure = session.status == TerminalStatus.FAILED && lastError != null
                    val bannerText = if (isFailure) labels.errorText(lastError) else labels.readOnlyNotice
                    val bannerContainer = if (isFailure) semantic.dangerContainer else semantic.warningContainer
                    val bannerIcon = if (isFailure) Icons.Rounded.ErrorOutline else Icons.Rounded.Info
                    val bannerTint = if (isFailure) semantic.danger else semantic.warning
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
                            QuietTextButton(
                                text = labels.removeSession,
                                icon = Icons.Rounded.DeleteOutline,
                                contentColor = semantic.danger,
                                onClick = { onRemoveSession(session.identity.sessionId) },
                            )
                        }
                    }
                }
                if (session.buffer.truncated) {
                    StatusBanner(
                        text = labels.truncatedNotice(
                            session.buffer.droppedLines,
                            session.buffer.droppedBytes,
                        ),
                        icon = Icons.Rounded.HistoryToggleOff,
                        tone = StatusTone.WARNING,
                    )
                }
                if (totalSanitized > 0) {
                    StatusBanner(
                        text = labels.sanitizedNotice(
                            session.buffer.strippedClipboardRequests,
                            session.buffer.strippedLinks,
                            session.buffer.strippedControlSequences,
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

        // High-contrast selectable terminal output viewport
        TerminalOutputViewport(
            session = session,
            autoScroll = autoScroll,
            labels = labels,
            onResize = onResize,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        )

        // Special-key toolbar
        SpecialKeyBar(
            enabled = canSend,
            ctrlArmed = ctrlArmed,
            labels = labels,
            onToggleCtrl = { ctrlArmed = !ctrlArmed },
            onSendSpecialKey = { key ->
                ctrlArmed = false
                onSendSpecialKey(key)
            },
            onRequestPaste = {
                ctrlArmed = false
                onRequestPaste()
            },
            onClearTerminal = {
                ctrlArmed = false
                onClearTerminal()
            },
        )

        // IME input composer
        TerminalInputComposer(
            draft = session.draft,
            enabled = canSend,
            ctrlArmed = ctrlArmed,
            labels = labels,
            onDraftChanged = { updated ->
                if (ctrlArmed) {
                    val ctrlLetter = extractInsertedAsciiLetter(session.draft, updated)
                    if (ctrlLetter != null) {
                        ctrlArmed = false
                        onSendCtrlChar(ctrlLetter)
                        return@TerminalInputComposer
                    }
                }
                onDraftChanged(updated)
            },
            onSend = {
                if (canSend) {
                    ctrlArmed = false
                    onSendDraft()
                }
            },
        )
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
                        } else if (id == session.identity.sessionId) {
                            onDisconnect()
                        }
                    },
                    onRemoveSession = { id ->
                        if (id == session.identity.sessionId) {
                            showSwitcherSheet = false
                        }
                        onRemoveSession(id)
                    },
                )
            }
        }
    }

    if (showDisconnectDialog && session.status.isLive()) {
        DisconnectSessionDialog(
            session = session,
            labels = labels,
            onDisconnectAndRemove = {
                if (showDisconnectDialog) {
                    showDisconnectDialog = false
                    onDisconnectAndRemove()
                }
            },
            onKeepReadOnly = {
                if (showDisconnectDialog) {
                    showDisconnectDialog = false
                    onDisconnect()
                }
            },
            onDismiss = { showDisconnectDialog = false },
        )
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
    labels: TerminalLabels,
    onDisconnectAndRemove: () -> Unit,
    onKeepReadOnly: () -> Unit,
    onDismiss: () -> Unit,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = labels.disconnectDialogTitle,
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
                    text = labels.disconnectDialogBody,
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
                    .heightIn(max = 120.dp)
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
private fun TerminalOutputViewport(
    session: TerminalSessionSnapshot,
    autoScroll: Boolean,
    labels: TerminalLabels,
    onResize: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val outputScrollState = rememberScrollState()
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var lastReportedSize by remember(session.identity.sessionId) {
        mutableStateOf(session.size.cols to session.size.rows)
    }

    val density = LocalDensity.current
    val horizontalPadPx = with(density) { (MythenSpacing.md * 2).toPx() }
    val verticalPadPx = with(density) { (MythenSpacing.md * 2).toPx() }

    LaunchedEffect(
        session.identity.sessionId,
        session.status,
        viewportSize,
        horizontalPadPx,
        verticalPadPx,
    ) {
        if (session.status != TerminalStatus.ACTIVE) return@LaunchedEffect
        if (viewportSize.width <= 0 || viewportSize.height <= 0) return@LaunchedEffect
        val usableWidthDp = with(density) {
            (viewportSize.width - horizontalPadPx).coerceAtLeast(0f).toDp().value
        }
        val usableHeightDp = with(density) {
            (viewportSize.height - verticalPadPx).coerceAtLeast(0f).toDp().value
        }
        val cols = (usableWidthDp / ApproxCharWidthDp).toInt().coerceIn(MinReportedCols, MaxReportedCols)
        val rows = (usableHeightDp / ApproxLineHeightDp).toInt().coerceIn(MinReportedRows, MaxReportedRows)
        val nextSize = cols to rows
        if (nextSize != lastReportedSize) {
            lastReportedSize = nextSize
            onResize(cols, rows)
        }
    }

    LaunchedEffect(autoScroll, session.buffer.text.length, session.identity.sessionId) {
        if (autoScroll && session.buffer.text.isNotEmpty()) {
            outputScrollState.animateScrollTo(outputScrollState.maxValue)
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(outputScrollState)
                .padding(MythenSpacing.md),
        ) {
            if (session.buffer.text.isEmpty()) {
                Text(
                    text = labels.emptyOutput,
                    style = MythenMonospaceStyle.copy(color = TerminalViewportMuted),
                )
            } else {
                SelectionContainer {
                    Text(
                        text = session.buffer.text,
                        style = MythenMonospaceStyle.copy(color = TerminalViewportForeground),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun SpecialKeyBar(
    enabled: Boolean,
    ctrlArmed: Boolean,
    labels: TerminalLabels,
    onToggleCtrl: () -> Unit,
    onSendSpecialKey: (SpecialKey) -> Unit,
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
            onClick = { onSendSpecialKey(SpecialKey.ESC) },
        )
        TerminalKeyChip(
            label = labels.keyTab,
            enabled = enabled,
            onClick = { onSendSpecialKey(SpecialKey.TAB) },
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
            label = labels.keyCtrlC,
            enabled = enabled,
            onClick = { onSendSpecialKey(SpecialKey.CTRL_C) },
        )
        TerminalKeyChip(
            label = "↑",
            enabled = enabled,
            contentDescription = labels.keyUp,
            minWidth = 44.dp,
            onClick = { onSendSpecialKey(SpecialKey.UP) },
        )
        TerminalKeyChip(
            label = "↓",
            enabled = enabled,
            contentDescription = labels.keyDown,
            minWidth = 44.dp,
            onClick = { onSendSpecialKey(SpecialKey.DOWN) },
        )
        TerminalKeyChip(
            label = "←",
            enabled = enabled,
            contentDescription = labels.keyLeft,
            minWidth = 44.dp,
            onClick = { onSendSpecialKey(SpecialKey.LEFT) },
        )
        TerminalKeyChip(
            label = "→",
            enabled = enabled,
            contentDescription = labels.keyRight,
            minWidth = 44.dp,
            onClick = { onSendSpecialKey(SpecialKey.RIGHT) },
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
            .widthIn(min = minWidth)
            .heightIn(min = 40.dp)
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
            modifier = Modifier.padding(horizontal = MythenSpacing.md, vertical = MythenSpacing.sm),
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
    labels: TerminalLabels,
    onDraftChanged: (String) -> Unit,
    onSend: () -> Unit,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val scheme = MaterialTheme.colorScheme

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
                    text = if (ctrlArmed) labels.keyCtrlActive else labels.commandHint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(MythenSpacing.controlRadius),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = scheme.primary,
                unfocusedBorderColor = if (ctrlArmed) scheme.primary else semantic.borderSubtle,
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
