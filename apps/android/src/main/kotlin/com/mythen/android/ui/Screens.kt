package com.mythen.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected as semanticsSelected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mythen.android.strings.MythenStrings
import com.mythen.core.AppLocale
import com.mythen.core.ConsentOutcome
import com.mythen.core.ConsentRequest
import com.mythen.core.ConsentResult
import com.mythen.core.LockTimeout
import com.mythen.core.RecoveryAction
import com.mythen.core.RedactedEvent
import com.mythen.core.UiState

enum class MainNavTab {
    SESSIONS,
    AGENTS,
    CHAT,
    ACTIVITY,
    SETTINGS,
}

@Composable
fun MythenBottomNavigationBar(
    selectedTab: MainNavTab,
    strings: MythenStrings,
    onSelectTab: (MainNavTab) -> Unit,
    modifier: Modifier = Modifier,
    attentionActivityCount: Int = 0,
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = MythenThemeDefaults.semanticColors

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Transparent,
                        0.38f to scheme.background.copy(alpha = 0.88f),
                        1.0f to scheme.background,
                    ),
                ),
            )
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, semantic.borderSubtle),
            shadowElevation = 12.dp,
            tonalElevation = 2.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MainNavTab.entries.forEach { tab ->
                    val (label, icon) = when (tab) {
                        MainNavTab.SESSIONS -> strings.tabSessions to Icons.Rounded.Terminal
                        MainNavTab.AGENTS -> strings.tabAgents to Icons.Rounded.Memory
                        MainNavTab.CHAT -> strings.tabChat to Icons.Rounded.Forum
                        MainNavTab.ACTIVITY -> strings.tabActivity to Icons.Rounded.Notifications
                        MainNavTab.SETTINGS -> strings.tabSettings to Icons.Rounded.Settings
                    }
                    val isSelected = tab == selectedTab
                    val tint = if (isSelected) scheme.primary else semantic.subtleText
                    val pillColor = if (isSelected) semantic.accentContainer else Color.Transparent

                    Surface(
                        modifier = Modifier
                            .heightIn(min = MythenSpacing.minTouch)
                            .widthIn(min = MythenSpacing.minTouch)
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(
                                role = Role.Tab,
                                onClickLabel = label,
                                onClick = { onSelectTab(tab) },
                            )
                            .semantics {
                                contentDescription = label
                                semanticsSelected = isSelected
                            },
                        shape = RoundedCornerShape(22.dp),
                        color = pillColor,
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = if (isSelected) 12.dp else 10.dp,
                                vertical = 10.dp,
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (tab == MainNavTab.ACTIVITY && attentionActivityCount > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge(
                                            containerColor = semantic.warning,
                                            contentColor = scheme.surface,
                                        ) {
                                            Text(
                                                text = if (attentionActivityCount > 99) "99+" else "$attentionActivityCount",
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        }
                                    },
                                ) {
                                    Icon(imageVector = icon, contentDescription = null, tint = tint)
                                }
                            } else {
                                Icon(imageVector = icon, contentDescription = null, tint = tint)
                            }
                            AnimatedVisibility(
                                visible = isSelected,
                                enter = fadeIn() + expandHorizontally(),
                                exit = fadeOut() + shrinkHorizontally(),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 104.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

data class WorkspaceServerItem(
    val id: String,
    val label: String,
    val destination: String,
    val statusText: String,
    val statusIcon: ImageVector,
    val statusTone: StatusTone,
)

@Composable
fun HostRequiredEmptyScreen(
    title: String,
    strings: MythenStrings,
    onAddServer: () -> Unit,
    onTrySimulation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = MythenThemeDefaults.semanticColors
    MythenScaffold(
        modifier = modifier,
        title = title,
        showDivider = true,
        contentVerticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
    ) {
        SurfaceCard(
            contentPadding = PaddingValues(
                horizontal = MythenSpacing.lg,
                vertical = MythenSpacing.xl,
            ),
            contentSpacing = MythenSpacing.md,
        ) {
            Text(
                text = strings.noServerConfiguredTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = strings.noServerConfiguredBody,
                style = MaterialTheme.typography.bodyMedium,
                color = semantic.subtleText,
            )
            PrimaryButton(
                text = strings.addServer,
                icon = Icons.Rounded.Add,
                onClick = onAddServer,
            )
            SecondaryTonalButton(
                text = strings.trySimulation,
                icon = Icons.Rounded.Science,
                onClick = onTrySimulation,
            )
        }
    }
}

@Composable
fun HostContextPickerScreen(
    title: String,
    strings: MythenStrings,
    servers: List<WorkspaceServerItem>,
    selectedServerId: String?,
    onSelectServer: (String) -> Unit,
    onAddServer: () -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val scheme = MaterialTheme.colorScheme
    var revealedServerIds by rememberSaveable(
        stateSaver = listSaver(
            save = { it.toList() },
            restore = { it.toSet() },
        ),
    ) { mutableStateOf(emptySet<String>()) }

    val allServerIds = remember(servers) { servers.map { it.id }.toSet() }
    val allHostsVisible = allServerIds.isNotEmpty() && allServerIds.all { it in revealedServerIds }

    MythenScaffold(
        modifier = modifier,
        title = title,
        onBack = onBack,
        backLabel = strings.back,
        showDivider = true,
        contentVerticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
    ) {
        Text(
            text = strings.selectServerBody,
            style = MaterialTheme.typography.bodyMedium,
            color = semantic.subtleText,
        )

        SectionHeading(
            title = strings.selectServerTitle,
            trailing = {
                if (servers.isNotEmpty()) {
                    HostVisibilityToggleButton(
                        visible = allHostsVisible,
                        onToggle = {
                            revealedServerIds = if (allHostsVisible) emptySet() else allServerIds
                        },
                        showLabel = strings.showAllHosts,
                        hideLabel = strings.hideAllHosts,
                    )
                }
            },
        )

        servers.forEach { server ->
            val hostVisible = server.id in revealedServerIds
            val isSelected = server.id == selectedServerId
            SurfaceCard(
                onClick = { onSelectServer(server.id) },
                border = if (isSelected) BorderStroke(1.5.dp, scheme.primary) else null,
                contentPadding = PaddingValues(MythenSpacing.lg),
                contentSpacing = MythenSpacing.sm,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MythenSpacing.md),
                ) {
                    Surface(
                        modifier = Modifier.size(40.dp),
                        shape = RoundedCornerShape(MythenSpacing.controlRadius),
                        color = semantic.accentContainer,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Dns,
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = server.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        HostDestinationRow(
                            destination = server.destination,
                            visible = hostVisible,
                            onToggle = {
                                revealedServerIds = if (hostVisible) {
                                    revealedServerIds - server.id
                                } else {
                                    revealedServerIds + server.id
                                }
                            },
                            showLabel = strings.showHostAddress,
                            hideLabel = strings.hideHostAddress,
                        )
                    }
                }
                StatusPill(
                    text = server.statusText,
                    icon = server.statusIcon,
                    tone = server.statusTone,
                )
            }
        }

        SecondaryTonalButton(
            text = strings.addServer,
            icon = Icons.Rounded.Add,
            onClick = onAddServer,
        )
    }
}

// UI-10: Lock screen masks all protected content and never approves pending consent.
@Composable
fun LockScreen(
    state: UiState,
    strings: MythenStrings,
    deviceSecure: Boolean,
    onUnlockClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = MythenThemeDefaults.semanticColors
    MythenScaffold(
        modifier = modifier,
        contentVerticalArrangement = Arrangement.Center,
        contentHorizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(horizontal = MythenSpacing.xl, vertical = MythenSpacing.xl),
    ) {
        MythenBrandMark(
            size = 64.dp,
            contentDescription = strings.appTitle,
        )
        Spacer(modifier = Modifier.height(MythenSpacing.sm))
        Text(
            text = strings.lockTitle,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = strings.lockSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = semantic.subtleText,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp),
        )

        if (state.storageUnavailable) {
            Spacer(modifier = Modifier.height(MythenSpacing.sm))
            StatusBanner(
                text = strings.lockStorageUnavailable,
                icon = Icons.Rounded.ErrorOutline,
                tone = StatusTone.DANGER,
                politeLiveRegion = true,
                modifier = Modifier.widthIn(max = 420.dp),
            )
        }

        Spacer(modifier = Modifier.height(MythenSpacing.md))

        PrimaryButton(
            text = if (deviceSecure) strings.unlockButton else strings.setupScreenLock,
            enabled = !state.storageUnavailable,
            onClick = onUnlockClick,
            modifier = Modifier.widthIn(max = 360.dp),
        )

        if (!deviceSecure && !state.storageUnavailable) {
            Text(
                text = strings.lockNoDeviceCredentialHint,
                style = MaterialTheme.typography.bodySmall,
                color = semantic.subtleText,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .padding(top = MythenSpacing.sm),
            )
        }
    }
}

// UI-01: Welcome / onboarding with three clear actions and top-right locale toggle.
@Composable
fun OnboardingScreen(
    state: UiState,
    strings: MythenStrings,
    onStartSetup: () -> Unit,
    onTrySimulation: () -> Unit,
    onSkip: () -> Unit,
    onSelectLocale: (AppLocale) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val isIndonesian = strings.back == "Kembali"

    MythenScaffold(
        modifier = modifier,
        title = "",
        actions = {
            Row(
                modifier = Modifier.padding(end = MythenSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompactToggleChip(
                    label = "EN",
                    selected = !isIndonesian,
                    onClick = { onSelectLocale(AppLocale.EN) },
                )
                CompactToggleChip(
                    label = "ID",
                    selected = isIndonesian,
                    onClick = { onSelectLocale(AppLocale.ID) },
                )
            }
        },
        contentVerticalArrangement = Arrangement.Center,
        contentHorizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(horizontal = MythenSpacing.xl, vertical = MythenSpacing.lg),
    ) {
        MythenBrandMark(
            size = 72.dp,
            contentDescription = strings.appTitle,
        )
        Spacer(modifier = Modifier.height(MythenSpacing.sm))
        Text(
            text = strings.onboardingTitle,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = strings.onboardingSubtitle,
            style = MaterialTheme.typography.bodyLarge,
            color = semantic.subtleText,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 380.dp),
        )

        Spacer(modifier = Modifier.height(MythenSpacing.xl))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp),
            verticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
        ) {
            PrimaryButton(
                text = strings.startSetup,
                icon = Icons.Rounded.PlayArrow,
                onClick = onStartSetup,
            )
            SecondaryTonalButton(
                text = strings.trySimulation,
                icon = Icons.Rounded.Science,
                onClick = onTrySimulation,
            )
            QuietTextButton(
                text = strings.skip,
                onClick = onSkip,
            )
        }
    }
}

// UI-01/UI-02 isolated practice simulation and replay walkthrough.
@Composable
fun PracticeScreen(
    state: UiState,
    strings: MythenStrings,
    transcript: List<String>,
    totalSteps: Int,
    onNextStep: () -> Unit,
    onFinishPractice: () -> Unit,
    onExitPractice: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeTotalSteps = totalSteps.coerceAtLeast(1)
    val currentStep = (state.practiceStep + 1).coerceIn(1, safeTotalSteps)
    val isLastStep = state.practiceCompleted || currentStep >= safeTotalSteps
    val progress = currentStep.toFloat() / safeTotalSteps.toFloat()

    MythenScaffold(
        modifier = modifier,
        title = strings.practiceTitle,
        onBack = onExitPractice,
        backLabel = strings.exitPractice,
        contentVerticalArrangement = Arrangement.spacedBy(MythenSpacing.lg),
    ) {
        StatusPill(
            text = strings.practiceNotice,
            icon = Icons.Rounded.Science,
            tone = StatusTone.WARNING,
        )

        SurfaceCard(contentSpacing = MythenSpacing.md) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${strings.practiceStepLabel} $currentStep / $safeTotalSteps",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = "${(progress * 100).toInt()}%",
                    style = MythenMonospaceStyle.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MythenThemeDefaults.semanticColors.neutralContainer,
            )

            CodeBlock(
                text = if (transcript.isEmpty()) {
                    strings.practiceNotice
                } else {
                    transcript.joinToString("\n")
                },
            )

            PrimaryButton(
                text = if (isLastStep) strings.practiceFinish else strings.practiceNext,
                icon = if (isLastStep) Icons.Rounded.CheckCircle else Icons.Rounded.PlayArrow,
                onClick = { if (isLastStep) onFinishPractice() else onNextStep() },
            )
        }
    }
}

// UI-06: Home hub showing SSH servers or clean empty state, plus quiet collapsible draft note.
@Composable
fun WorkspaceScreen(
    state: UiState,
    strings: MythenStrings,
    onDraftChanged: (String) -> Unit,
    onAddServer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenConsentPreview: () -> Unit,
    modifier: Modifier = Modifier,
    servers: List<WorkspaceServerItem> = emptyList(),
    onSelectServer: (String) -> Unit = {},
    onTrySimulation: (() -> Unit)? = null,
    sessionSwitcher: (@Composable () -> Unit)? = null,
    showTopSettingsAction: Boolean = true,
) {
    val semantic = MythenThemeDefaults.semanticColors
    var draftExpanded by remember { mutableStateOf(state.liveSession.draftText.isNotEmpty()) }
    var revealedServerIds by rememberSaveable(
        stateSaver = listSaver(
            save = { it.toList() },
            restore = { it.toSet() },
        ),
    ) { mutableStateOf(emptySet<String>()) }

    MythenScaffold(
        modifier = modifier,
        titleContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MythenBrandMark(
                    size = 28.dp,
                    contentDescription = strings.appTitle,
                )
                Text(
                    text = strings.appTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() },
                )
            }
        },
        actions = {
            if (showTopSettingsAction) {
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = strings.openSettings,
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        },
        contentVerticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
    ) {
        if (sessionSwitcher != null) {
            sessionSwitcher()
        }
        if (servers.isEmpty()) {
            SurfaceCard(
                contentPadding = PaddingValues(
                    horizontal = MythenSpacing.lg,
                    vertical = MythenSpacing.xl,
                ),
                contentSpacing = MythenSpacing.md,
            ) {
                Text(
                    text = strings.workspaceTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = strings.emptyWorkspacePrompt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = semantic.subtleText,
                )
                Spacer(modifier = Modifier.height(MythenSpacing.xs))
                PrimaryButton(
                    text = strings.addServer,
                    icon = Icons.Rounded.Add,
                    onClick = onAddServer,
                )
                if (onTrySimulation != null) {
                    SecondaryTonalButton(
                        text = strings.trySimulation,
                        icon = Icons.Rounded.Science,
                        onClick = onTrySimulation,
                    )
                } else {
                    SecondaryTonalButton(
                        text = strings.openConsentPreview,
                        icon = Icons.Rounded.VerifiedUser,
                        onClick = onOpenConsentPreview,
                    )
                }
            }
        } else {
            val allServerIds = remember(servers) { servers.map { it.id }.toSet() }
            val allHostsVisible = allServerIds.isNotEmpty() && allServerIds.all { it in revealedServerIds }
            SectionHeading(
                title = strings.workspaceTitle,
                trailing = {
                    HostVisibilityToggleButton(
                        visible = allHostsVisible,
                        onToggle = {
                            revealedServerIds = if (allHostsVisible) emptySet() else allServerIds
                        },
                        showLabel = strings.showAllHosts,
                        hideLabel = strings.hideAllHosts,
                    )
                },
            )
            servers.forEach { server ->
                val hostVisible = server.id in revealedServerIds
                SurfaceCard(
                    onClick = { onSelectServer(server.id) },
                    contentPadding = PaddingValues(MythenSpacing.lg),
                    contentSpacing = MythenSpacing.sm,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MythenSpacing.md),
                    ) {
                        Surface(
                            modifier = Modifier.size(40.dp),
                            shape = RoundedCornerShape(MythenSpacing.controlRadius),
                            color = semantic.accentContainer,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Dns,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = server.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            HostDestinationRow(
                                destination = server.destination,
                                visible = hostVisible,
                                onToggle = {
                                    revealedServerIds = if (hostVisible) {
                                        revealedServerIds - server.id
                                    } else {
                                        revealedServerIds + server.id
                                    }
                                },
                                showLabel = strings.showHostAddress,
                                hideLabel = strings.hideHostAddress,
                            )
                        }
                    }
                    StatusPill(
                        text = server.statusText,
                        icon = server.statusIcon,
                        tone = server.statusTone,
                    )
                }
            }

            Spacer(modifier = Modifier.height(MythenSpacing.xs))
            PrimaryButton(
                text = strings.addServer,
                icon = Icons.Rounded.Add,
                onClick = onAddServer,
            )
        }

        // Quiet collapsible draft note preserves UI-12 replay verification without clutter.
        Spacer(modifier = Modifier.height(MythenSpacing.xs))
        SurfaceCard(
            contentPadding = PaddingValues(horizontal = MythenSpacing.lg, vertical = MythenSpacing.md),
            contentSpacing = MythenSpacing.sm,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .clickable(role = Role.Button) { draftExpanded = !draftExpanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                ) {
                    Text(
                        text = strings.draftLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = semantic.subtleText,
                    )
                    if (state.liveSession.draftText.isNotEmpty() && !draftExpanded) {
                        StatusPill(
                            text = "${state.liveSession.draftText.length}",
                            icon = Icons.Rounded.CheckCircle,
                            tone = StatusTone.ACCENT,
                        )
                    }
                }
                Icon(
                    imageVector = if (draftExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = semantic.subtleText,
                )
            }
            AnimatedVisibility(visible = draftExpanded) {
                OutlinedTextField(
                    value = state.liveSession.draftText,
                    onValueChange = onDraftChanged,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = MythenSpacing.xs)
                        .heightIn(min = 88.dp),
                    placeholder = {
                        Text(
                            text = strings.draftHint,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = semantic.borderSubtle,
                        focusedContainerColor = semantic.surfaceCode,
                        unfocusedContainerColor = semantic.surfaceCode,
                    ),
                    shape = RoundedCornerShape(MythenSpacing.controlRadius),
                )
            }
        }
    }
}

// UI-04 secondary preview sheet retained for explicit simulation / consent inspection.
@Composable
fun LiveSetupScreen(
    state: UiState,
    strings: MythenStrings,
    onPreviewSampleStep: () -> Unit,
    onSimulateDisconnect: () -> Unit,
    onRecoveryAction: (RecoveryAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lastResult = state.lastConsentResult

    MythenScaffold(
        modifier = modifier,
        title = strings.liveSetupTitle,
        onBack = onBack,
        backLabel = strings.back,
        contentVerticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
    ) {
        StatusBanner(
            text = strings.possibleCharge,
            icon = Icons.Rounded.WarningAmber,
            tone = StatusTone.WARNING,
        )

        SurfaceCard {
            Text(
                text = strings.liveSetupSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            PrimaryButton(
                text = strings.previewSampleStep,
                icon = Icons.Rounded.VerifiedUser,
                onClick = onPreviewSampleStep,
            )
            SecondaryTonalButton(
                text = strings.simulateDisconnect,
                icon = Icons.Rounded.LinkOff,
                onClick = onSimulateDisconnect,
            )
        }

        if (lastResult != null) {
            ConsentOutcomeCard(
                result = lastResult,
                strings = strings,
                onRecoveryAction = onRecoveryAction,
            )
        }
    }
}

@Composable
private fun ConsentOutcomeCard(
    result: ConsentResult,
    strings: MythenStrings,
    onRecoveryAction: (RecoveryAction) -> Unit,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val (label, icon, tone) = when (result.outcome) {
        ConsentOutcome.APPROVED -> Triple(strings.outcomeApproved, Icons.Rounded.CheckCircle, StatusTone.SUCCESS)
        ConsentOutcome.CANCELLED -> Triple(strings.outcomeCancelled, Icons.Rounded.Close, StatusTone.NEUTRAL)
        ConsentOutcome.REFUSED -> Triple(strings.outcomeRefused, Icons.Rounded.Cancel, StatusTone.DANGER)
        ConsentOutcome.EXPIRED -> Triple(strings.outcomeExpired, Icons.Rounded.Schedule, StatusTone.WARNING)
        ConsentOutcome.FAILED -> Triple(strings.outcomeFailed, Icons.Rounded.ErrorOutline, StatusTone.DANGER)
        ConsentOutcome.UNKNOWN -> Triple(strings.outcomeUnknown, Icons.Rounded.WarningAmber, StatusTone.WARNING)
        ConsentOutcome.PENDING -> Triple(strings.outcomePending, Icons.Rounded.Schedule, StatusTone.ACCENT)
    }

    val border = when (tone) {
        StatusTone.WARNING -> BorderStroke(1.dp, semantic.warning.copy(alpha = 0.45f))
        StatusTone.DANGER -> BorderStroke(1.dp, semantic.danger.copy(alpha = 0.5f))
        else -> null
    }

    SurfaceCard(border = border) {
        StatusPill(text = label, icon = icon, tone = tone)

        if (result.outcome == ConsentOutcome.UNKNOWN) {
            Text(
                text = strings.unknownDelivery,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        if (result.messageKey.isNotBlank()) {
            CodeBlock(
                text = "${result.messageKey} (id=${result.requestId}, effects=${result.effectCount ?: "unknown"})",
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
        ) {
            SecondaryTonalButton(
                text = strings.recoveryInspect,
                icon = Icons.Rounded.Refresh,
                onClick = { onRecoveryAction(RecoveryAction.INSPECT_TARGET) },
                modifier = Modifier.weight(1f),
            )
            SecondaryTonalButton(
                text = strings.recoveryRetry,
                icon = Icons.Rounded.Replay,
                onClick = { onRecoveryAction(RecoveryAction.RETRY_FRESH_PREVIEW) },
                modifier = Modifier.weight(1f),
            )
        }

        QuietTextButton(
            text = strings.recoveryDismiss,
            onClick = { onRecoveryAction(RecoveryAction.DISMISS) },
        )
    }
}

// UI-04 modal overlay: explicit single-step consent review with masked args and no auto-approval.
@Composable
fun ConsentPreviewSheet(
    request: ConsentRequest,
    strings: MythenStrings,
    onApprove: () -> Unit,
    onDecline: () -> Unit,
    onCancel: () -> Unit,
    onSimulateUnknown: () -> Unit,
    onSimulateChangedArgs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onCancel)
    val semantic = MythenThemeDefaults.semanticColors
    var showTestScenarios by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .safeDrawingPadding()
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(MythenSpacing.lg),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 2.dp,
            shadowElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(MythenSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = strings.consentTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { heading() },
                    )
                    IconButton(onClick = onCancel) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = strings.close,
                            tint = semantic.subtleText,
                        )
                    }
                }

                StatusBanner(
                    text = request.costNotice.ifBlank { strings.possibleCharge },
                    icon = Icons.Rounded.WarningAmber,
                    tone = StatusTone.WARNING,
                )

                SummaryRow(
                    label = strings.targetLabel,
                    value = "${request.host}\n${request.destination}\n${request.operation}",
                    monospace = true,
                )
                SummaryRow(
                    label = strings.accountLabel,
                    value = request.account,
                    monospace = true,
                )
                SummaryRow(
                    label = strings.effectLabel,
                    value = request.expectedEffect,
                )
                SummaryRow(
                    label = strings.privilegeLabel,
                    value = request.privilege,
                )

                CodeBlock(
                    label = strings.argsLabel,
                    text = request.maskedArguments,
                    scrollableHorizontally = true,
                )

                SummaryRow(
                    label = strings.recoveryLabel,
                    value = request.recoveryHint,
                )

                Spacer(modifier = Modifier.height(MythenSpacing.xs))

                PrimaryButton(
                    text = strings.approveStep,
                    icon = Icons.Rounded.CheckCircle,
                    onClick = onApprove,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                ) {
                    SecondaryTonalButton(
                        text = strings.decline,
                        onClick = onDecline,
                        containerColor = semantic.dangerContainer,
                        contentColor = semantic.danger,
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryTonalButton(
                        text = strings.cancel,
                        onClick = onCancel,
                        modifier = Modifier.weight(1f),
                    )
                }

                HorizontalDivider(color = semantic.borderSubtle)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 40.dp)
                        .clickable(role = Role.Button) { showTestScenarios = !showTestScenarios },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MythenSpacing.xs + 2.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Science,
                            contentDescription = null,
                            tint = semantic.subtleText,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (strings.back == "Kembali") "Skenario uji" else "Test scenarios",
                            style = MaterialTheme.typography.labelLarge,
                            color = semantic.subtleText,
                        )
                    }
                    Icon(
                        imageVector = if (showTestScenarios) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = semantic.subtleText,
                    )
                }

                AnimatedVisibility(visible = showTestScenarios) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                        modifier = Modifier.padding(top = MythenSpacing.xs),
                    ) {
                        Text(
                            text = strings.practiceNotice,
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.subtleText,
                        )
                        SecondaryTonalButton(
                            text = strings.simulateUnknown,
                            icon = Icons.Rounded.WarningAmber,
                            onClick = onSimulateUnknown,
                        )
                        SecondaryTonalButton(
                            text = strings.simulateChangedArgs,
                            icon = Icons.Rounded.ErrorOutline,
                            onClick = onSimulateChangedArgs,
                        )
                    }
                }
            }
        }
    }
}

// UI-12: Settings, app lock, backup/restore, retention limits, notifications, help/replay, and redacted log.
@Composable
fun SettingsHelpScreen(
    state: UiState,
    strings: MythenStrings,
    onSelectLocale: (AppLocale) -> Unit,
    onSetLockEnabled: (Boolean) -> Unit,
    onSelectLockTimeout: (LockTimeout) -> Unit,
    onReplayTutorial: () -> Unit,
    onBack: (() -> Unit)? = null,
    onOpenBackupRestore: (() -> Unit)? = null,
    onOpenNotifications: (() -> Unit)? = null,
    retentionSection: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val semantic = MythenThemeDefaults.semanticColors
    var eventsExpanded by remember { mutableStateOf(false) }

    MythenScaffold(
        modifier = modifier,
        title = strings.settingsTitle,
        onBack = onBack,
        backLabel = strings.back,
        showDivider = true,
        contentVerticalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
    ) {
        // Language section
        SectionHeading(title = strings.languageLabel)
        SurfaceCard(contentPadding = PaddingValues(MythenSpacing.md)) {
            SegmentedChipRow(
                options = listOf(
                    SegmentedOption(AppLocale.SYSTEM, strings.systemDefault),
                    SegmentedOption(AppLocale.EN, "EN"),
                    SegmentedOption(AppLocale.ID, "ID"),
                ),
                selected = state.locale,
                onSelect = onSelectLocale,
            )
        }

        // App lock section
        SectionHeading(title = strings.lockSettingLabel)
        SurfaceCard(contentSpacing = MythenSpacing.md) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clickable(role = Role.Switch) { onSetLockEnabled(!state.lockEnabled) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = strings.lockEnabledLabel,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = state.lockEnabled,
                    onCheckedChange = onSetLockEnabled,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (state.lockEnabled) 1f else 0.45f),
                verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                ) {
                    TimeoutOptionChip(
                        label = strings.timeoutImmediate,
                        selected = state.lockTimeout == LockTimeout.IMMEDIATE,
                        enabled = state.lockEnabled,
                        onClick = { onSelectLockTimeout(LockTimeout.IMMEDIATE) },
                        modifier = Modifier.weight(1f),
                    )
                    TimeoutOptionChip(
                        label = strings.timeoutOneMin,
                        selected = state.lockTimeout == LockTimeout.ONE_MINUTE,
                        enabled = state.lockEnabled,
                        onClick = { onSelectLockTimeout(LockTimeout.ONE_MINUTE) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                ) {
                    TimeoutOptionChip(
                        label = strings.timeoutFiveMin,
                        selected = state.lockTimeout == LockTimeout.FIVE_MINUTES,
                        enabled = state.lockEnabled,
                        onClick = { onSelectLockTimeout(LockTimeout.FIVE_MINUTES) },
                        modifier = Modifier.weight(1f),
                    )
                    TimeoutOptionChip(
                        label = strings.timeoutOff,
                        selected = state.lockTimeout == LockTimeout.OFF,
                        enabled = state.lockEnabled,
                        onClick = { onSelectLockTimeout(LockTimeout.OFF) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Backup, restore, and notifications links (UI-15, UI-16)
        if (onOpenBackupRestore != null || onOpenNotifications != null) {
            SectionHeading(title = strings.dataAndAlertsSectionTitle)
            SurfaceCard(contentSpacing = MythenSpacing.md) {
                if (onOpenBackupRestore != null) {
                    Text(
                        text = strings.backupRestoreSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = semantic.subtleText,
                    )
                    SecondaryTonalButton(
                        text = strings.openBackupRestore,
                        icon = Icons.Rounded.Lock,
                        onClick = onOpenBackupRestore,
                    )
                }
                if (onOpenBackupRestore != null && onOpenNotifications != null) {
                    HorizontalDivider(color = semantic.borderSubtle)
                }
                if (onOpenNotifications != null) {
                    Text(
                        text = strings.notificationsSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = semantic.subtleText,
                    )
                    SecondaryTonalButton(
                        text = strings.openNotificationsSettings,
                        icon = Icons.Rounded.Notifications,
                        onClick = onOpenNotifications,
                    )
                }
            }
        }

        // Inline personal history retention & cleanup section (UI-12; flat, zero nested cards)
        if (retentionSection != null) {
            retentionSection()
        }

        // Help & replay section
        SectionHeading(title = strings.helpSectionTitle)
        SurfaceCard {
            Text(
                text = strings.replayDescription,
                style = MaterialTheme.typography.bodyMedium,
                color = semantic.subtleText,
            )
            SecondaryTonalButton(
                text = strings.replayTutorial,
                icon = Icons.Rounded.Replay,
                onClick = onReplayTutorial,
            )
        }

        // Free access section
        Spacer(modifier = Modifier.height(MythenSpacing.xs))
        SurfaceCard {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(MythenSpacing.md),
            ) {
                Icon(
                    imageVector = Icons.Rounded.FavoriteBorder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(20.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs)) {
                    Text(
                        text = strings.freeAccessNote,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = strings.donationOfflineLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.subtleText,
                    )
                }
            }
        }

        // Compact expandable redacted event log
        Spacer(modifier = Modifier.height(MythenSpacing.xs))
        SurfaceCard(
            contentPadding = PaddingValues(horizontal = MythenSpacing.lg, vertical = MythenSpacing.md),
            contentSpacing = MythenSpacing.sm,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .clickable(role = Role.Button) { eventsExpanded = !eventsExpanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${strings.redactedEventsLabel}: ${state.redactedEvents.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = semantic.subtleText,
                )
                Icon(
                    imageVector = if (eventsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = semantic.subtleText,
                )
            }
            AnimatedVisibility(visible = eventsExpanded && state.redactedEvents.isNotEmpty()) {
                CodeBlock(
                    text = state.redactedEvents.takeLast(12).joinToString("\n") { event: RedactedEvent ->
                        "[${event.scope}] ${event.event}: ${event.reason}"
                    },
                    modifier = Modifier.padding(top = MythenSpacing.xs),
                )
            }
        }
    }
}

@Composable
private fun TimeoutOptionChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = MythenThemeDefaults.semanticColors
    Surface(
        modifier = modifier
            .heightIn(min = 42.dp)
            .clip(RoundedCornerShape(MythenSpacing.controlRadius))
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(MythenSpacing.controlRadius),
        color = if (selected) semantic.accentContainer else semantic.surfaceSubtle,
        border = if (selected) BorderStroke(1.dp, scheme.primary.copy(alpha = 0.45f)) else null,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = MythenSpacing.sm, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) scheme.primary else semantic.subtleText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}
