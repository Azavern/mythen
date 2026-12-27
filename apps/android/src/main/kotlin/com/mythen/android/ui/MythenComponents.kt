package com.mythen.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mythen.app.R

enum class StatusTone {
    NEUTRAL,
    SUCCESS,
    WARNING,
    DANGER,
    ACCENT,
}

private data class TonePalette(
    val container: Color,
    val content: Color,
    val icon: Color,
    val border: Color,
)

@Composable
private fun tonePalette(tone: StatusTone): TonePalette {
    val semantic = MythenThemeDefaults.semanticColors
    val scheme = MaterialTheme.colorScheme
    return when (tone) {
        StatusTone.NEUTRAL -> TonePalette(
            container = semantic.neutralContainer,
            content = semantic.onNeutralContainer,
            icon = semantic.subtleText,
            border = semantic.borderSubtle,
        )
        StatusTone.SUCCESS -> TonePalette(
            container = semantic.successContainer,
            content = scheme.onSurface,
            icon = semantic.success,
            border = semantic.success.copy(alpha = 0.4f),
        )
        StatusTone.WARNING -> TonePalette(
            container = semantic.warningContainer,
            content = scheme.onSurface,
            icon = semantic.warning,
            border = semantic.warning.copy(alpha = 0.45f),
        )
        StatusTone.DANGER -> TonePalette(
            container = semantic.dangerContainer,
            content = scheme.onSurface,
            icon = semantic.danger,
            border = semantic.danger.copy(alpha = 0.5f),
        )
        StatusTone.ACCENT -> TonePalette(
            container = semantic.accentContainer,
            content = semantic.onAccentContainer,
            icon = scheme.primary,
            border = scheme.primary.copy(alpha = 0.35f),
        )
    }
}

val LocalBottomOverlayPadding = staticCompositionLocalOf { 0.dp }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MythenScaffold(
    modifier: Modifier = Modifier,
    title: String? = null,
    titleContent: (@Composable () -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    backLabel: String = "Back",
    showDivider: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    scrollable: Boolean = true,
    contentVerticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(MythenSpacing.md),
    contentHorizontalAlignment: Alignment.Horizontal = Alignment.Start,
    contentPadding: PaddingValues = PaddingValues(
        horizontal = MythenSpacing.lg,
        vertical = MythenSpacing.md,
    ),
    content: @Composable ColumnScope.() -> Unit,
) {
    if (onBack != null) {
        BackHandler(onBack = onBack)
    }

    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.background)
            .safeDrawingPadding()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (title != null || titleContent != null || onBack != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(scheme.background),
                contentAlignment = Alignment.Center,
            ) {
                TopAppBar(
                    modifier = Modifier.widthIn(max = MythenSpacing.maxContentWidth),
                    title = {
                        when {
                            titleContent != null -> titleContent()
                            title != null -> Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge,
                                color = scheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                    },
                    navigationIcon = {
                        if (onBack != null) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = backLabel,
                                    tint = scheme.onBackground,
                                )
                            }
                        }
                    },
                    actions = actions,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = scheme.background,
                        scrolledContainerColor = scheme.background,
                        titleContentColor = scheme.onBackground,
                        navigationIconContentColor = scheme.onBackground,
                        actionIconContentColor = scheme.onBackground,
                    ),
                )
            }
            if (showDivider) {
                HorizontalDivider(
                    color = MythenThemeDefaults.semanticColors.borderSubtle,
                    thickness = 1.dp,
                )
            }
        }

        val bottomOverlay = LocalBottomOverlayPadding.current
        val bodyModifier = Modifier
            .widthIn(max = MythenSpacing.maxContentWidth)
            .fillMaxWidth()
            .weight(1f)
            .let { base ->
                if (scrollable) base.verticalScroll(rememberScrollState()) else base
            }
            .padding(contentPadding)

        Column(
            modifier = bodyModifier,
            verticalArrangement = contentVerticalArrangement,
            horizontalAlignment = contentHorizontalAlignment,
        ) {
            content()
            if (bottomOverlay > 0.dp) {
                Spacer(modifier = Modifier.height(bottomOverlay))
            }
        }
    }
}

@Composable
fun MythenBrandMark(
    size: Dp,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.size(size),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp,
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_mythen_mark),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape),
        )
    }
}

@Composable
fun SectionHeading(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    if (trailing == null) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MythenThemeDefaults.semanticColors.subtleText,
            modifier = modifier
                .fillMaxWidth()
                .padding(top = MythenSpacing.sm, bottom = MythenSpacing.xs)
                .semantics { heading() },
        )
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(top = MythenSpacing.sm, bottom = MythenSpacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MythenThemeDefaults.semanticColors.subtleText,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            trailing()
        }
    }
}

@Composable
fun HostVisibilityToggleButton(
    visible: Boolean,
    onToggle: () -> Unit,
    showLabel: String,
    hideLabel: String,
    modifier: Modifier = Modifier,
) {
    val semantic = MythenThemeDefaults.semanticColors
    IconButton(
        onClick = onToggle,
        modifier = modifier.size(MythenSpacing.minTouch),
    ) {
        Icon(
            imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
            contentDescription = if (visible) hideLabel else showLabel,
            tint = semantic.subtleText,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
fun HostDestinationRow(
    destination: String,
    visible: Boolean,
    onToggle: () -> Unit,
    showLabel: String,
    hideLabel: String,
    modifier: Modifier = Modifier,
    hiddenPlaceholder: String = "••••••••",
) {
    val semantic = MythenThemeDefaults.semanticColors
    val toggleLabel = if (visible) hideLabel else showLabel
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
    ) {
        Box(
            modifier = Modifier
                .size(MythenSpacing.minTouch)
                .clip(CircleShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = toggleLabel,
                    onClick = onToggle,
                )
                .semantics { contentDescription = toggleLabel },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = null,
                tint = semantic.subtleText,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = if (visible) destination else hiddenPlaceholder,
            style = MythenMonospaceStyle,
            color = semantic.subtleText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
fun SurfaceCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    border: BorderStroke? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(MythenSpacing.lg),
    contentSpacing: Dp = MythenSpacing.md,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(MythenSpacing.cardRadius)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = containerColor,
            border = border,
            tonalElevation = 1.dp,
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                verticalArrangement = Arrangement.spacedBy(contentSpacing),
                content = content,
            )
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = containerColor,
            border = border,
            tonalElevation = 1.dp,
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                verticalArrangement = Arrangement.spacedBy(contentSpacing),
                content = content,
            )
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    icon: ImageVector,
    tone: StatusTone = StatusTone.NEUTRAL,
    modifier: Modifier = Modifier,
    politeLiveRegion: Boolean = false,
) {
    val palette = tonePalette(tone)
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = text
            if (politeLiveRegion) {
                liveRegion = LiveRegionMode.Polite
            }
        },
        shape = RoundedCornerShape(999.dp),
        color = palette.container,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.icon,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = palette.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun StatusBanner(
    text: String,
    icon: ImageVector,
    tone: StatusTone = StatusTone.WARNING,
    modifier: Modifier = Modifier,
    politeLiveRegion: Boolean = false,
) {
    val palette = tonePalette(tone)
    val border = if (tone == StatusTone.WARNING || tone == StatusTone.DANGER) {
        BorderStroke(1.dp, palette.border)
    } else {
        null
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = text
                if (politeLiveRegion) {
                    liveRegion = LiveRegionMode.Polite
                }
            },
        shape = RoundedCornerShape(MythenSpacing.controlRadius),
        color = palette.container,
        border = border,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = MythenSpacing.md, vertical = MythenSpacing.md),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm + 2.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.icon,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(18.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.content,
            )
        }
    }
}

@Composable
fun CodeBlock(
    text: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    scrollableHorizontally: Boolean = false,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    val semantic = MythenThemeDefaults.semanticColors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (label != null || trailingAction != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (label != null) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = semantic.subtleText,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                trailingAction?.invoke()
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(MythenSpacing.controlRadius),
            color = semantic.surfaceCode,
        ) {
            val textModifier = Modifier
                .fillMaxWidth()
                .let { base ->
                    if (scrollableHorizontally) base.horizontalScroll(rememberScrollState()) else base
                }
                .padding(horizontal = MythenSpacing.md, vertical = 10.dp)
            Text(
                text = text,
                style = MythenMonospaceStyle,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = textModifier,
            )
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = MythenSpacing.minTouch),
        shape = RoundedCornerShape(MythenSpacing.controlRadius),
        contentPadding = PaddingValues(horizontal = MythenSpacing.lg, vertical = MythenSpacing.md),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MythenThemeDefaults.semanticColors.neutralContainer,
            disabledContentColor = MythenThemeDefaults.semanticColors.subtleText.copy(alpha = 0.65f),
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            disabledElevation = 0.dp,
        ),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(MythenSpacing.sm))
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(MythenSpacing.sm))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SecondaryTonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    containerColor: Color = MythenThemeDefaults.semanticColors.neutralContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = MythenSpacing.minTouch),
        shape = RoundedCornerShape(MythenSpacing.controlRadius),
        contentPadding = PaddingValues(horizontal = MythenSpacing.lg, vertical = MythenSpacing.md),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = containerColor.copy(alpha = 0.5f),
            disabledContentColor = contentColor.copy(alpha = 0.45f),
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            disabledElevation = 0.dp,
        ),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(MythenSpacing.sm))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun DangerTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val danger = MythenThemeDefaults.semanticColors.danger
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = MythenSpacing.minTouch),
        shape = RoundedCornerShape(MythenSpacing.controlRadius),
        colors = ButtonDefaults.textButtonColors(
            contentColor = danger,
            disabledContentColor = danger.copy(alpha = 0.45f),
        ),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(MythenSpacing.sm))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun QuietTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    contentColor: Color = MythenThemeDefaults.semanticColors.subtleText,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = MythenSpacing.minTouch),
        shape = RoundedCornerShape(MythenSpacing.controlRadius),
        colors = ButtonDefaults.textButtonColors(
            contentColor = contentColor,
            disabledContentColor = contentColor.copy(alpha = 0.45f),
        ),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(MythenSpacing.sm))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SummaryRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    monospace: Boolean = false,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MythenThemeDefaults.semanticColors.subtleText,
        )
        Text(
            text = value,
            style = if (monospace) MythenMonospaceStyle else MaterialTheme.typography.bodyMedium,
            color = valueColor,
        )
    }
}

data class SegmentedOption<T>(
    val value: T,
    val label: String,
)

@Composable
fun <T> SegmentedChipRow(
    options: List<SegmentedOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.48f)
            .selectableGroup(),
        shape = RoundedCornerShape(MythenSpacing.controlRadius),
        color = semantic.surfaceSubtle,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { option ->
                val isSelected = option.value == selected
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = MythenSpacing.minTouch)
                        .clip(RoundedCornerShape(8.dp))
                        .selectable(
                            selected = isSelected,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = { onSelect(option.value) },
                        ),
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSelected) scheme.surfaceContainer else Color.Transparent,
                    shadowElevation = if (isSelected) 1.dp else 0.dp,
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) scheme.primary else semantic.subtleText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CompactToggleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = MythenThemeDefaults.semanticColors
    Surface(
        modifier = modifier
            .heightIn(min = MythenSpacing.minTouch)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) scheme.primary else semantic.neutralContainer,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) scheme.onPrimary else semantic.onNeutralContainer,
            )
        }
    }
}
