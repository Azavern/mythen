package com.mythen.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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

@Composable
private fun ScreenContainer(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = MythenSpacing.lg, vertical = MythenSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
        content = content,
    )
}

@Composable
private fun MythenCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(MythenSpacing.cardRadius),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(MythenSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            content = content,
        )
    }
}

@Composable
private fun StatusBanner(
    icon: ImageVector,
    text: String,
    accentColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier,
    contentDescriptionText: String = text,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = contentDescriptionText
            },
        shape = RoundedCornerShape(MythenSpacing.cardRadius),
        color = containerColor,
        border = BorderStroke(1.dp, accentColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = MythenSpacing.md, vertical = MythenSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun OfflineBadge(
    label: String,
    modifier: Modifier = Modifier,
) {
    val semanticColors = MythenThemeDefaults.semanticColors
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = label
        },
        shape = RoundedCornerShape(MythenSpacing.cardRadius),
        color = semanticColors.accentContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = MythenSpacing.md, vertical = MythenSpacing.xs + 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.xs + 2.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = semanticColors.onAccentContainer,
            )
        }
    }
}

@Composable
private fun PrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = MythenSpacing.minTouch),
        shape = RoundedCornerShape(MythenSpacing.cardRadius),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(MythenSpacing.sm))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun SecondaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = MythenSpacing.minTouch),
        shape = RoundedCornerShape(MythenSpacing.cardRadius),
        border = BorderStroke(1.dp, if (enabled) borderColor else MaterialTheme.colorScheme.outlineVariant),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(MythenSpacing.sm))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ScreenTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backLabel: String = "",
    trailingContent: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.sizeIn(
                    minWidth = MythenSpacing.minTouch,
                    minHeight = MythenSpacing.minTouch,
                ),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = backLabel,
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        trailingContent?.invoke()
    }
}

@Composable
private fun LabeledValueBlock(
    label: String,
    value: String,
    monospace: Boolean = false,
    highlightColor: Color? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = highlightColor ?: MythenThemeDefaults.semanticColors.subtleText,
        )
        Text(
            text = value,
            style = if (monospace) MythenMonospaceStyle else MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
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
    val semanticColors = MythenThemeDefaults.semanticColors

    ScreenContainer(modifier = modifier) {
        Spacer(modifier = Modifier.height(MythenSpacing.lg))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = strings.appTitle,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        MythenCard(
            borderColor = if (state.storageUnavailable) semanticColors.danger else MaterialTheme.colorScheme.outline,
        ) {
            Text(
                text = strings.lockTitle,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = strings.lockSubtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = semanticColors.subtleText,
            )

            if (state.storageUnavailable) {
                StatusBanner(
                    icon = Icons.Rounded.ErrorOutline,
                    text = strings.lockStorageUnavailable,
                    accentColor = semanticColors.danger,
                    containerColor = semanticColors.dangerContainer,
                )
            }

            if (!deviceSecure && !state.storageUnavailable) {
                StatusBanner(
                    icon = Icons.Rounded.WarningAmber,
                    text = strings.lockNoDeviceCredentialHint,
                    accentColor = semanticColors.warning,
                    containerColor = semanticColors.warningContainer,
                )
            }

            Spacer(modifier = Modifier.height(MythenSpacing.xs))

            PrimaryActionButton(
                text = strings.unlockButton,
                icon = Icons.Rounded.LockOpen,
                enabled = !state.storageUnavailable,
                onClick = onUnlockClick,
            )
        }

        OfflineBadge(label = strings.noLiveNetworkBadge)
    }
}

// UI-01: Welcome / onboarding with three choices and immediate locale switcher.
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
    ScreenContainer(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
        ) {
            Text(
                text = strings.appTitle,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            LocaleTogglePill(
                currentLocale = state.locale,
                onSelectLocale = onSelectLocale,
                languageLabel = strings.languageLabel,
            )
        }

        OfflineBadge(label = strings.noLiveNetworkBadge)

        MythenCard {
            Text(
                text = strings.onboardingTitle,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = strings.onboardingSubtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MythenThemeDefaults.semanticColors.subtleText,
            )

            Spacer(modifier = Modifier.height(MythenSpacing.sm))

            PrimaryActionButton(
                text = strings.startSetup,
                icon = Icons.Rounded.PlayArrow,
                onClick = onStartSetup,
            )
            SecondaryActionButton(
                text = strings.trySimulation,
                icon = Icons.Rounded.Science,
                borderColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.primary,
                onClick = onTrySimulation,
            )
            TextButton(
                onClick = onSkip,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = MythenSpacing.minTouch),
            ) {
                Text(
                    text = strings.skip,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun LocaleTogglePill(
    currentLocale: AppLocale,
    onSelectLocale: (AppLocale) -> Unit,
    languageLabel: String,
) {
    Row(
        modifier = Modifier.semantics { contentDescription = languageLabel },
        horizontalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.Translate,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        LocaleChipButton(
            label = "EN",
            selected = currentLocale == AppLocale.EN,
            onClick = { onSelectLocale(AppLocale.EN) },
        )
        LocaleChipButton(
            label = "ID",
            selected = currentLocale == AppLocale.ID,
            onClick = { onSelectLocale(AppLocale.ID) },
        )
    }
}

@Composable
private fun LocaleChipButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val container = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val content = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val border = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Surface(
        modifier = Modifier
            .heightIn(min = MythenSpacing.minTouch)
            .semantics { contentDescription = label }
            .clickable(role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(MythenSpacing.cardRadius),
        color = container,
        border = BorderStroke(1.dp, border),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = MythenSpacing.md, vertical = MythenSpacing.sm),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = content,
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
    val semanticColors = MythenThemeDefaults.semanticColors
    val safeTotalSteps = totalSteps.coerceAtLeast(1)
    val currentStep = (state.practiceStep + 1).coerceIn(1, safeTotalSteps)
    val isLastStep = state.practiceCompleted || currentStep >= safeTotalSteps

    ScreenContainer(modifier = modifier) {
        ScreenTopBar(
            title = strings.practiceTitle,
            onBack = onExitPractice,
            backLabel = strings.exitPractice,
        )

        StatusBanner(
            icon = Icons.Rounded.Science,
            text = strings.practiceNotice,
            accentColor = semanticColors.warning,
            containerColor = semanticColors.warningContainer,
        )

        MythenCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Science,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "${strings.practiceStepLabel}: $currentStep / $safeTotalSteps",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(MythenSpacing.sm),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(MythenSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs + 2.dp),
                ) {
                    if (transcript.isEmpty()) {
                        Text(
                            text = strings.practiceNotice,
                            style = MythenMonospaceStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        transcript.forEach { line ->
                            Text(
                                text = line,
                                style = MythenMonospaceStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(MythenSpacing.xs))

            PrimaryActionButton(
                text = if (isLastStep) strings.practiceFinish else strings.practiceNext,
                icon = if (isLastStep) Icons.Rounded.CheckCircle else Icons.Rounded.PlayArrow,
                onClick = { if (isLastStep) onFinishPractice() else onNextStep() },
            )
            SecondaryActionButton(
                text = strings.exitPractice,
                icon = Icons.Rounded.Close,
                onClick = onExitPractice,
            )
        }
    }
}

// UI-06: Empty workspace and draft editor used to verify replay preserves live state.
@Composable
fun WorkspaceScreen(
    state: UiState,
    strings: MythenStrings,
    onDraftChanged: (String) -> Unit,
    onAddServer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenConsentPreview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = MythenThemeDefaults.semanticColors

    ScreenContainer(modifier = modifier) {
        ScreenTopBar(
            title = strings.workspaceTitle,
            trailingContent = {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.sizeIn(
                        minWidth = MythenSpacing.minTouch,
                        minHeight = MythenSpacing.minTouch,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = strings.openSettings,
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            },
        )

        OfflineBadge(label = strings.noLiveNetworkBadge)

        MythenCard {
            Text(
                text = strings.emptyWorkspacePrompt,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            PrimaryActionButton(
                text = strings.addServer,
                icon = Icons.Rounded.Add,
                onClick = onAddServer,
            )
            SecondaryActionButton(
                text = strings.openConsentPreview,
                icon = Icons.Rounded.VerifiedUser,
                onClick = onOpenConsentPreview,
            )
        }

        MythenCard {
            Text(
                text = strings.draftLabel,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            OutlinedTextField(
                value = state.liveSession.draftText,
                onValueChange = onDraftChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp),
                placeholder = {
                    Text(
                        text = strings.draftHint,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                ),
                shape = RoundedCornerShape(MythenSpacing.sm),
            )
        }

        MythenCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = strings.completedStepsLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = semanticColors.subtleText,
                )
                Text(
                    text = state.liveSession.completedSetupSteps.size.toString(),
                    style = MythenMonospaceStyle.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = strings.liveEffectsLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = semanticColors.subtleText,
                )
                Text(
                    text = state.liveSetupEffectCount.toString(),
                    style = MythenMonospaceStyle.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        SecondaryActionButton(
            text = strings.openSettings,
            icon = Icons.Rounded.Settings,
            onClick = onOpenSettings,
        )
    }
}

// UI-04 launcher: Live setup step inspection, disconnect simulation, and last outcome recovery.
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
    val semanticColors = MythenThemeDefaults.semanticColors
    val lastResult = state.lastConsentResult

    ScreenContainer(modifier = modifier) {
        ScreenTopBar(
            title = strings.liveSetupTitle,
            onBack = onBack,
            backLabel = strings.back,
        )

        OfflineBadge(label = strings.noLiveNetworkBadge)

        StatusBanner(
            icon = Icons.Rounded.WarningAmber,
            text = strings.possibleCharge,
            accentColor = semanticColors.warning,
            containerColor = semanticColors.warningContainer,
        )

        MythenCard {
            Text(
                text = strings.liveSetupSubtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Spacer(modifier = Modifier.height(MythenSpacing.xs))

            PrimaryActionButton(
                text = strings.previewSampleStep,
                icon = Icons.Rounded.VerifiedUser,
                onClick = onPreviewSampleStep,
            )

            SecondaryActionButton(
                text = strings.simulateDisconnect,
                icon = Icons.Rounded.LinkOff,
                borderColor = semanticColors.warning,
                contentColor = MaterialTheme.colorScheme.onSurface,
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

        SecondaryActionButton(
            text = strings.back,
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            onClick = onBack,
        )
    }
}

@Composable
private fun ConsentOutcomeCard(
    result: ConsentResult,
    strings: MythenStrings,
    onRecoveryAction: (RecoveryAction) -> Unit,
) {
    val semanticColors = MythenThemeDefaults.semanticColors
    val (label, icon, accent, container) = when (result.outcome) {
        ConsentOutcome.APPROVED -> OutcomeVisual(
            label = strings.outcomeApproved,
            icon = Icons.Rounded.CheckCircle,
            accent = MaterialTheme.colorScheme.primary,
            container = semanticColors.accentContainer,
        )
        ConsentOutcome.CANCELLED -> OutcomeVisual(
            label = strings.outcomeCancelled,
            icon = Icons.Rounded.Close,
            accent = semanticColors.subtleText,
            container = MaterialTheme.colorScheme.surfaceVariant,
        )
        ConsentOutcome.REFUSED -> OutcomeVisual(
            label = strings.outcomeRefused,
            icon = Icons.Rounded.Cancel,
            accent = semanticColors.danger,
            container = semanticColors.dangerContainer,
        )
        ConsentOutcome.EXPIRED -> OutcomeVisual(
            label = strings.outcomeExpired,
            icon = Icons.Rounded.Schedule,
            accent = semanticColors.warning,
            container = semanticColors.warningContainer,
        )
        ConsentOutcome.FAILED -> OutcomeVisual(
            label = strings.outcomeFailed,
            icon = Icons.Rounded.ErrorOutline,
            accent = semanticColors.danger,
            container = semanticColors.dangerContainer,
        )
        ConsentOutcome.UNKNOWN -> OutcomeVisual(
            label = strings.outcomeUnknown,
            icon = Icons.Rounded.WarningAmber,
            accent = semanticColors.warning,
            container = semanticColors.warningContainer,
        )
        ConsentOutcome.PENDING -> OutcomeVisual(
            label = strings.outcomePending,
            icon = Icons.Rounded.Schedule,
            accent = MaterialTheme.colorScheme.primary,
            container = semanticColors.accentContainer,
        )
    }

    MythenCard(borderColor = accent) {
        StatusBanner(
            icon = icon,
            text = label,
            accentColor = accent,
            containerColor = container,
        )

        if (result.outcome == ConsentOutcome.UNKNOWN) {
            Text(
                text = strings.unknownDelivery,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        if (result.messageKey.isNotBlank()) {
            Text(
                text = "${result.messageKey} (id=${result.requestId}, effects=${result.effectCount ?: "unknown"})",
                style = MythenMonospaceStyle,
                color = semanticColors.subtleText,
            )
        }

        Spacer(modifier = Modifier.height(MythenSpacing.xs))

        SecondaryActionButton(
            text = strings.recoveryInspect,
            icon = Icons.Rounded.Refresh,
            borderColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.primary,
            onClick = { onRecoveryAction(RecoveryAction.INSPECT_TARGET) },
        )
        SecondaryActionButton(
            text = strings.recoveryRetry,
            icon = Icons.Rounded.Replay,
            onClick = { onRecoveryAction(RecoveryAction.RETRY_FRESH_PREVIEW) },
        )
        TextButton(
            onClick = { onRecoveryAction(RecoveryAction.DISMISS) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = MythenSpacing.minTouch),
        ) {
            Text(
                text = strings.recoveryDismiss,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

private data class OutcomeVisual(
    val label: String,
    val icon: ImageVector,
    val accent: Color,
    val container: Color,
)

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
    val semanticColors = MythenThemeDefaults.semanticColors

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
                .fillMaxWidth()
                .padding(MythenSpacing.lg),
            shape = RoundedCornerShape(MythenSpacing.cardRadius),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shadowElevation = 4.dp,
            tonalElevation = 0.dp,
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
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = strings.consentTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { heading() },
                    )
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.sizeIn(
                            minWidth = MythenSpacing.minTouch,
                            minHeight = MythenSpacing.minTouch,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = strings.close,
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                StatusBanner(
                    icon = Icons.Rounded.WarningAmber,
                    text = request.costNotice.ifBlank { strings.possibleCharge },
                    accentColor = semanticColors.warning,
                    containerColor = semanticColors.warningContainer,
                )

                LabeledValueBlock(
                    label = strings.targetLabel,
                    value = "${request.host}\n${request.destination}\n${request.operation}",
                    monospace = true,
                )
                LabeledValueBlock(
                    label = strings.accountLabel,
                    value = request.account,
                    monospace = true,
                )
                LabeledValueBlock(
                    label = strings.effectLabel,
                    value = request.expectedEffect,
                )
                LabeledValueBlock(
                    label = strings.privilegeLabel,
                    value = request.privilege,
                )
                LabeledValueBlock(
                    label = strings.costLabel,
                    value = request.costNotice.ifBlank { strings.possibleCharge },
                    highlightColor = semanticColors.warning,
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
                ) {
                    Text(
                        text = strings.argsLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = semanticColors.subtleText,
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(MythenSpacing.sm),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Text(
                            text = request.maskedArguments,
                            style = MythenMonospaceStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(MythenSpacing.md),
                        )
                    }
                }

                LabeledValueBlock(
                    label = strings.recoveryLabel,
                    value = request.recoveryHint,
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                PrimaryActionButton(
                    text = strings.approveStep,
                    icon = Icons.Rounded.CheckCircle,
                    onClick = onApprove,
                )
                SecondaryActionButton(
                    text = strings.decline,
                    icon = Icons.Rounded.Cancel,
                    borderColor = semanticColors.danger,
                    contentColor = semanticColors.danger,
                    onClick = onDecline,
                )
                SecondaryActionButton(
                    text = strings.cancel,
                    icon = Icons.Rounded.Close,
                    onClick = onCancel,
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MythenSpacing.xs + 2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Science,
                        contentDescription = null,
                        tint = semanticColors.warning,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = strings.practiceNotice,
                        style = MaterialTheme.typography.bodySmall,
                        color = semanticColors.subtleText,
                    )
                }

                SecondaryActionButton(
                    text = strings.simulateUnknown,
                    icon = Icons.Rounded.WarningAmber,
                    borderColor = semanticColors.warning,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    onClick = onSimulateUnknown,
                )
                SecondaryActionButton(
                    text = strings.simulateChangedArgs,
                    icon = Icons.Rounded.ErrorOutline,
                    borderColor = semanticColors.warning,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    onClick = onSimulateChangedArgs,
                )
            }
        }
    }
}

// UI-12: Settings, app lock, help/replay, free access, and read-only redacted event summary.
@Composable
fun SettingsHelpScreen(
    state: UiState,
    strings: MythenStrings,
    onSelectLocale: (AppLocale) -> Unit,
    onSetLockEnabled: (Boolean) -> Unit,
    onSelectLockTimeout: (LockTimeout) -> Unit,
    onReplayTutorial: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = MythenThemeDefaults.semanticColors

    ScreenContainer(modifier = modifier) {
        ScreenTopBar(
            title = strings.settingsTitle,
            onBack = onBack,
            backLabel = strings.back,
        )

        // Language section
        MythenCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Translate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = strings.languageLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
            }

            SelectableOptionRow(
                label = strings.systemDefault,
                selected = state.locale == AppLocale.SYSTEM,
                onClick = { onSelectLocale(AppLocale.SYSTEM) },
            )
            SelectableOptionRow(
                label = "English",
                selected = state.locale == AppLocale.EN,
                onClick = { onSelectLocale(AppLocale.EN) },
            )
            SelectableOptionRow(
                label = "Bahasa Indonesia",
                selected = state.locale == AppLocale.ID,
                onClick = { onSelectLocale(AppLocale.ID) },
            )
        }

        // App Lock section
        MythenCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = strings.lockSettingLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = MythenSpacing.minTouch)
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            SelectableOptionRow(
                label = strings.timeoutImmediate,
                selected = state.lockTimeout == LockTimeout.IMMEDIATE,
                onClick = { onSelectLockTimeout(LockTimeout.IMMEDIATE) },
            )
            SelectableOptionRow(
                label = strings.timeoutOneMin,
                selected = state.lockTimeout == LockTimeout.ONE_MINUTE,
                onClick = { onSelectLockTimeout(LockTimeout.ONE_MINUTE) },
            )
            SelectableOptionRow(
                label = strings.timeoutFiveMin,
                selected = state.lockTimeout == LockTimeout.FIVE_MINUTES,
                onClick = { onSelectLockTimeout(LockTimeout.FIVE_MINUTES) },
            )
            SelectableOptionRow(
                label = strings.timeoutOff,
                selected = state.lockTimeout == LockTimeout.OFF,
                onClick = { onSelectLockTimeout(LockTimeout.OFF) },
            )
        }

        // Help & replay section
        MythenCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Replay,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = strings.helpSectionTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
            }
            Text(
                text = strings.replayDescription,
                style = MaterialTheme.typography.bodyMedium,
                color = semanticColors.subtleText,
            )
            PrimaryActionButton(
                text = strings.replayTutorial,
                icon = Icons.Rounded.Replay,
                onClick = onReplayTutorial,
            )
        }

        // Free access / offline donation note
        MythenCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            ) {
                Icon(
                    imageVector = Icons.Rounded.FavoriteBorder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = strings.freeAccessNote,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = strings.donationOfflineLabel,
                style = MaterialTheme.typography.bodySmall,
                color = semanticColors.subtleText,
            )
        }

        // Read-only redacted event log summary
        MythenCard {
            Text(
                text = "${strings.redactedEventsLabel}: ${state.redactedEvents.size}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            if (state.redactedEvents.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(MythenSpacing.sm),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(MythenSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
                    ) {
                        state.redactedEvents.takeLast(12).forEach { event: RedactedEvent ->
                            Text(
                                text = "[${event.scope}] ${event.event}: ${event.reason}",
                                style = MythenMonospaceStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }

        SecondaryActionButton(
            text = strings.back,
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            onClick = onBack,
        )
    }
}

@Composable
private fun SelectableOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MythenSpacing.minTouch)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(vertical = MythenSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
    ) {
        Icon(
            imageVector = if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
