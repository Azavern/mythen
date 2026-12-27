package com.mythen.android.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Verified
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mythen.android.ui.CodeBlock
import com.mythen.android.ui.MythenMonospaceStyle
import com.mythen.android.ui.MythenScaffold
import com.mythen.android.ui.MythenSpacing
import com.mythen.android.ui.MythenThemeDefaults
import com.mythen.android.ui.PrimaryButton
import com.mythen.android.ui.QuietTextButton
import com.mythen.android.ui.SecondaryTonalButton
import com.mythen.android.ui.SectionHeading
import com.mythen.android.ui.SegmentedChipRow
import com.mythen.android.ui.SegmentedOption
import com.mythen.android.ui.StatusBanner
import com.mythen.android.ui.StatusPill
import com.mythen.android.ui.StatusTone
import com.mythen.android.ui.SummaryRow
import com.mythen.android.ui.SurfaceCard
import com.mythen.core.chat.ChatRole
import com.mythen.core.chat.ChatScope
import com.mythen.core.chat.ChatStoreKind
import com.mythen.core.chat.VpsStepKind
import com.mythen.core.chat.InferencePreview
import com.mythen.core.chat.LocalModelCatalog
import com.mythen.core.chat.ModelRouteProfile
import com.mythen.core.chat.OriginCheckResult
import com.mythen.core.chat.OriginValidator
import com.mythen.core.chat.ProviderPreset
import com.mythen.core.chat.SaveState
import com.mythen.core.chat.StepDisposition
import com.mythen.core.chat.VpsModelPlanOutcome
import com.mythen.core.chat.VpsModelStep
import com.mythen.core.chat.VpsWriterMode

private const val MIB_BYTES = 1024L * 1024L

private val fencedCodeRegex = Regex("```(?:[a-zA-Z0-9_-]+)?\\n([\\s\\S]*?)```")

private fun extractInertCodeSnippets(plainText: String): List<String> {
    if (plainText.isBlank()) return emptyList()
    return fencedCodeRegex.findAll(plainText)
        .map { it.groupValues[1].trim() }
        .filter { it.isNotEmpty() }
        .toList()
}

private fun copyPlainText(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun noticeToneToStatusTone(tone: ChatNoticeTone): StatusTone = when (tone) {
    ChatNoticeTone.INFO -> StatusTone.ACCENT
    ChatNoticeTone.WARNING -> StatusTone.WARNING
    ChatNoticeTone.DANGER -> StatusTone.DANGER
    ChatNoticeTone.SUCCESS -> StatusTone.SUCCESS
}

private fun noticeIcon(tone: ChatNoticeTone): ImageVector = when (tone) {
    ChatNoticeTone.INFO -> Icons.Outlined.Info
    ChatNoticeTone.WARNING -> Icons.Rounded.WarningAmber
    ChatNoticeTone.DANGER -> Icons.Rounded.ErrorOutline
    ChatNoticeTone.SUCCESS -> Icons.Rounded.CheckCircle
}

private fun storeKindIcon(kind: ChatStoreKind): ImageVector = when (kind) {
    ChatStoreKind.VPS_SQLITE -> Icons.Rounded.Dns
    ChatStoreKind.DEVICE_ENCRYPTED -> Icons.Rounded.Shield
    ChatStoreKind.VOLATILE -> Icons.Rounded.Schedule
}

/**
 * UI-08: Tool-free text Chat screen.
 * Displays processing destination and history storage location separately, enforces inert
 * rendering of model output (FR-018, SEC-010), and surfaces `Retry save` on unresolved writes
 * without repeating inference.
 */
@Composable
fun ChatScreen(
    state: ChatUiState,
    isIndonesian: Boolean,
    onBack: (() -> Unit)? = null,
    onRefresh: () -> Unit,
    onLoadVpsHistory: () -> Unit,
    onOpenProviders: () -> Unit,
    onSelectConversation: (ChatScope) -> Unit,
    onCreateConversation: (title: String?, storeKind: ChatStoreKind) -> Unit,
    onSetDefaultStorePreference: (ChatStoreKind) -> Unit,
    onDraftChange: (conversationId: String, text: String) -> Unit,
    onSendMessage: () -> Unit,
    onCloseConversation: (ChatScope) -> Unit,
    onRetrySave: (conversationId: String, messageId: String) -> Unit,
    onSwitchServer: (() -> Unit)? = null,
    onOpenSessions: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val labels = remember(isIndonesian) { ChatLabels(isIndonesian) }
    val semantic = MythenThemeDefaults.semanticColors
    val context = LocalContext.current

    var showNewChatDialog by remember(state.profileId) { mutableStateOf(false) }
    var copiedSnippetText by remember(state.selectedConversationScope) { mutableStateOf<String?>(null) }

    val selectedRoute = remember(state.routes, state.selectedRouteId) {
        state.routes.firstOrNull { it.id == state.selectedRouteId } ?: state.routes.firstOrNull()
    }
    val activeScope = state.selectedConversationScope
    val activeStoreKind = activeScope?.storeKind ?: state.defaultStoreKind
    val selected = state.conversations.firstOrNull { it.scope == activeScope }
    val restored = activeScope?.profileId == "local-device"
    val readOnly = restored || selected?.active == false
    val currentDraft = if (readOnly) "" else activeScope?.let { state.draftByConversation[it.conversationId] }.orEmpty()

    MythenScaffold(
        modifier = modifier,
        title = labels.chatTitle,
        onBack = onBack,
        backLabel = labels.back,
        showDivider = true,
        scrollable = false,
        contentPadding = PaddingValues(horizontal = MythenSpacing.lg, vertical = MythenSpacing.sm),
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
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.size(MythenSpacing.minTouch),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = labels.refresh,
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            IconButton(
                onClick = onOpenProviders,
                modifier = Modifier.size(MythenSpacing.minTouch),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = labels.configureRoutes,
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
        },
    ) {
        // Scrollable message & status region above the fixed composer.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
        ) {
            if (state.profileId == null) {
                StatusBanner(
                    text = labels.noProfileSelected,
                    icon = Icons.Rounded.WarningAmber,
                    tone = StatusTone.WARNING,
                )
                if (onOpenSessions != null) {
                    SecondaryTonalButton(
                        text = if (isIndonesian) "Buka Sesi" else "Open Sessions",
                        icon = Icons.Rounded.Dns,
                        onClick = onOpenSessions,
                    )
                }
                if (state.conversations.isEmpty()) return@Column
            }

            // Explicit destination & storage card (UI-08, FR-035, SEC-010).
            if (state.profileId != null) SurfaceCard(contentSpacing = MythenSpacing.sm) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusPill(
                        text = labels.toolFreeBadge,
                        icon = Icons.Rounded.Security,
                        tone = StatusTone.ACCENT,
                    )
                    StatusPill(
                        text = labels.vpsWriterStatusLabel(state.vpsWriterMode, state.vpsConnected),
                        icon = if (state.vpsConnected) Icons.Rounded.Dns else Icons.Rounded.CloudOff,
                        tone = when {
                            !state.vpsConnected -> StatusTone.WARNING
                            state.vpsWriterMode == VpsWriterMode.WRITER_AVAILABLE -> StatusTone.SUCCESS
                            state.vpsWriterMode == VpsWriterMode.READ_ONLY_WRITER_MISSING -> StatusTone.WARNING
                            state.vpsWriterMode == VpsWriterMode.INCOMPATIBLE_SCHEMA -> StatusTone.DANGER
                            else -> StatusTone.NEUTRAL
                        },
                    )
                }

                SummaryRow(
                    label = labels.executionAndDestinationLabel,
                    value = if (selectedRoute != null) {
                        "${state.hostLabel ?: state.profileId} -> ${labels.presetLabel(selectedRoute.preset)} (${selectedRoute.model})"
                    } else {
                        "${state.hostLabel ?: state.profileId} -> ${labels.unverifiedBadge}"
                    },
                )

                SummaryRow(
                    label = labels.storageLocationLabel,
                    value = labels.storeKindLabel(activeStoreKind),
                )

                if (state.historyRequest != null) {
                    SecondaryTonalButton(
                        text = labels.loadVpsHistory + " · " + state.historyDestination.orEmpty(),
                        icon = Icons.Rounded.Dns,
                        enabled = !state.loadingConversations && !state.sendingMessage,
                        onClick = onLoadVpsHistory,
                    )
                }

                Text(
                    text = labels.toolFreeHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.subtleText,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                ) {
                    if (state.conversations.isNotEmpty() || activeScope != null) {
                        SecondaryTonalButton(
                            text = labels.newConversation,
                            onClick = { showNewChatDialog = true },
                            icon = Icons.Rounded.Add,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    SecondaryTonalButton(
                        text = labels.configureRoutes,
                        onClick = onOpenProviders,
                        icon = Icons.Rounded.NetworkCheck,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (state.lastNotice != null) {
                StatusBanner(
                    text = labels.noticeText(state.lastNotice.messageKey, state.lastNotice.detail),
                    icon = noticeIcon(state.lastNotice.tone),
                    tone = noticeToneToStatusTone(state.lastNotice.tone),
                    politeLiveRegion = true,
                )
            }

            if (state.profileId != null && !state.vpsConnected) {
                StatusBanner(
                    text = labels.vpsOfflineNotice,
                    icon = Icons.Rounded.CloudOff,
                    tone = StatusTone.WARNING,
                    politeLiveRegion = true,
                )
                if (onOpenSessions != null) {
                    QuietTextButton(
                        text = if (isIndonesian) "Buka Sesi untuk menghubungkan" else "Open Sessions to connect",
                        icon = Icons.Rounded.Dns,
                        onClick = onOpenSessions,
                    )
                }
            }

            if (state.profileId != null && selectedRoute == null) {
                StatusBanner(
                    text = labels.noRouteSelected,
                    icon = Icons.Rounded.WarningAmber,
                    tone = StatusTone.WARNING,
                )
            }

            // Conversation chips selector.
            if (state.conversations.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                ) {
                    state.conversations.forEach { conv ->
                        key(conv.scope) {
                            val selected = conv.scope == activeScope
                            Surface(
                                onClick = { onSelectConversation(conv.scope) },
                                shape = RoundedCornerShape(MythenSpacing.controlRadius),
                                color = if (selected) semantic.accentContainer else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = when {
                                        conv.hasUnresolvedSave -> semantic.danger
                                        selected -> MaterialTheme.colorScheme.primary
                                        else -> semantic.borderSubtle
                                    },
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = MythenSpacing.md, vertical = MythenSpacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = storeKindIcon(conv.scope.storeKind),
                                        contentDescription = null,
                                        tint = if (conv.hasUnresolvedSave) semantic.danger else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Column {
                                        Text(
                                            text = conv.title.ifBlank { labels.chatTitle },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = if (conv.scope.profileId == "local-device") {
                                                if (isIndonesian) "Dipulihkan di perangkat" else "Restored on device"
                                            } else labels.storeKindLabel(conv.scope.storeKind),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = semantic.subtleText,
                                            maxLines = 1,
                                        )
                                    }
                                    if (conv.hasUnresolvedSave) {
                                        Icon(
                                            imageVector = Icons.Rounded.WarningAmber,
                                            contentDescription = labels.saveStateLabel(SaveState.UNRESOLVED_SAVE),
                                            tint = semantic.danger,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (readOnly) {
                Text(
                    text = if (isIndonesian) "Hanya baca. Buat percakapan baru untuk mengirim pesan."
                        else "Read only. Start a new conversation to send a message.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (activeScope != null && selected?.active == true && !selected.hasUnresolvedSave &&
                !state.sendingMessage && currentDraft.isBlank() && state.selectedConversationRevision > 0
            ) {
                QuietTextButton(
                    text = if (isIndonesian) "Tutup percakapan dan jadikan hanya baca"
                        else "Close conversation and make it read-only",
                    onClick = { onCloseConversation(activeScope) },
                )
            }

            if (state.loadingConversations) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = MythenSpacing.md),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(MythenSpacing.sm))
                    Text(
                        text = labels.loadingConversations,
                        style = MaterialTheme.typography.bodyMedium,
                        color = semantic.subtleText,
                    )
                }
            } else if (state.conversations.isEmpty() && activeScope == null) {
                SurfaceCard {
                    Text(
                        text = labels.emptyConversationsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = labels.emptyConversationsBody,
                        style = MaterialTheme.typography.bodyMedium,
                        color = semantic.subtleText,
                    )
                    PrimaryButton(
                        text = labels.newConversation,
                        onClick = { showNewChatDialog = true },
                        icon = Icons.Rounded.Add,
                    )
                }
            } else if (state.selectedMessages.isEmpty()) {
                SurfaceCard {
                    Text(
                        text = state.selectedConversationTitle ?: labels.chatTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = labels.emptyMessagesHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = semantic.subtleText,
                    )
                }
            } else {
                state.selectedMessages.forEach { display ->
                    key(display.message.messageId) {
                        val msg = display.message
                        val isUser = msg.role == ChatRole.USER
                        SurfaceCard(
                            containerColor = if (isUser) {
                                semantic.surfaceSubtle
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            border = if (msg.saveState == SaveState.UNRESOLVED_SAVE) {
                                BorderStroke(1.dp, semantic.danger)
                            } else {
                                null
                            },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (isUser) labels.youLabel else labels.servingModelConfirmedPrefix,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                if (!isUser) {
                                    val modelPill = msg.reportedModelId ?: labels.servingModelUnconfirmed
                                    StatusPill(
                                        text = modelPill,
                                        icon = if (msg.reportedModelId != null) Icons.Rounded.Verified else Icons.Outlined.Info,
                                        tone = if (msg.reportedModelId != null) StatusTone.SUCCESS else StatusTone.NEUTRAL,
                                    )
                                }
                            }

                            // Strictly inert plain text display (FR-018, SEC-007, SEC-010).
                            SelectionContainer {
                                Text(
                                    text = display.inertOutput.plainText,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }

                            // Any suggested commands render inertly with Copy only (zero execution).
                            val snippets = remember(display.inertOutput.plainText) {
                                extractInertCodeSnippets(display.inertOutput.plainText)
                            }
                            snippets.forEach { code ->
                                CodeBlock(
                                    text = code,
                                    label = labels.suggestedCommandLabel,
                                    scrollableHorizontally = true,
                                    trailingAction = {
                                        TextButton(
                                            onClick = {
                                                copyPlainText(context, "mythen-snippet", code)
                                                copiedSnippetText = code
                                            },
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = labels.copy,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(if (copiedSnippetText == code) labels.copied else labels.copy)
                                        }
                                    },
                                )
                            }

                            if (display.inertOutput.strippedClipboardRequests > 0 ||
                                display.inertOutput.strippedLinks > 0 ||
                                display.inertOutput.strippedControlSequences > 0
                            ) {
                                Text(
                                    text = labels.strippedControlsNotice(
                                        display.inertOutput.strippedClipboardRequests,
                                        display.inertOutput.strippedLinks,
                                        display.inertOutput.strippedControlSequences,
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantic.subtleText,
                                )
                            }

                            if (msg.saveState == SaveState.INCOMPLETE_STREAM) {
                                StatusBanner(
                                    text = labels.incompleteStreamBanner,
                                    icon = Icons.Rounded.WarningAmber,
                                    tone = StatusTone.WARNING,
                                )
                            }

                            if (msg.saveState == SaveState.UNRESOLVED_SAVE) {
                                val targetConvId = activeScope?.conversationId ?: display.unresolvedRecord?.scope?.conversationId
                                StatusBanner(
                                    text = "${labels.unresolvedSaveBanner}\n${labels.unresolvedSaveDetail}",
                                    icon = Icons.Rounded.ErrorOutline,
                                    tone = StatusTone.DANGER,
                                    politeLiveRegion = true,
                                )
                                if (targetConvId != null) {
                                    val isRetrying = state.retryingSaveMessageId == msg.messageId
                                    PrimaryButton(
                                        text = if (isRetrying) labels.retryingSave else labels.retrySave,
                                        loading = isRetrying,
                                        onClick = { onRetrySave(targetConvId, msg.messageId) },
                                        icon = Icons.Rounded.Refresh,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Fixed bottom composer bound to active conversation scope.
        HorizontalDivider(color = semantic.borderSubtle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = MythenSpacing.sm),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
        ) {
            val composerScopeId = activeScope?.conversationId ?: "pending"
            OutlinedTextField(
                value = currentDraft,
                onValueChange = { onDraftChange(composerScopeId, it) },
                modifier = Modifier.weight(1f),
                enabled = !readOnly && !state.sendingMessage && state.profileId != null && selectedRoute != null,
                placeholder = { Text(labels.promptPlaceholder) },
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (currentDraft.isNotBlank() && !state.sendingMessage) {
                            onSendMessage()
                        }
                    },
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = semantic.borderSubtle,
                ),
            )
            FilledIconButton(
                onClick = onSendMessage,
                enabled = currentDraft.isNotBlank() && !state.sendingMessage && state.profileId != null && selectedRoute != null && state.vpsConnected,
                modifier = Modifier.size(MythenSpacing.minTouch),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                if (state.sendingMessage) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = labels.send,
                    )
                }
            }
        }
    }

    if (showNewChatDialog) {
        NewConversationDialog(
            defaultStoreKind = state.defaultStoreKind,
            labels = labels,
            onDismiss = { showNewChatDialog = false },
            onCreate = { title, kind, makeDefault ->
                if (makeDefault && kind != state.defaultStoreKind) {
                    onSetDefaultStorePreference(kind)
                }
                onCreateConversation(title, kind)
                showNewChatDialog = false
            },
        )
    }
}

@Composable
private fun NewConversationDialog(
    defaultStoreKind: ChatStoreKind,
    labels: ChatLabels,
    onDismiss: () -> Unit,
    onCreate: (title: String?, kind: ChatStoreKind, makeDefault: Boolean) -> Unit,
) {
    var titleText by remember { mutableStateOf("") }
    var chosenKindName by rememberSaveable { mutableStateOf(defaultStoreKind.name) }
    var makeDefault by rememberSaveable { mutableStateOf(false) }

    val chosenKind = remember(chosenKindName) {
        ChatStoreKind.entries.firstOrNull { it.name == chosenKindName } ?: ChatStoreKind.VPS_SQLITE
    }
    val options = remember(labels) {
        listOf(
            SegmentedOption(ChatStoreKind.VPS_SQLITE, labels.storeKindLabel(ChatStoreKind.VPS_SQLITE)),
            SegmentedOption(ChatStoreKind.DEVICE_ENCRYPTED, labels.storeKindLabel(ChatStoreKind.DEVICE_ENCRYPTED)),
            SegmentedOption(ChatStoreKind.VOLATILE, labels.storeKindLabel(ChatStoreKind.VOLATILE)),
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(labels.newConversationTitle) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
            ) {
                OutlinedTextField(
                    value = titleText,
                    onValueChange = { titleText = it },
                    label = { Text(labels.conversationTitleHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = labels.storageLocationLabel,
                    style = MaterialTheme.typography.labelLarge,
                )
                SegmentedChipRow(
                    options = options,
                    selected = chosenKind,
                    onSelect = { chosenKindName = it.name },
                )
                Text(
                    text = labels.storeKindDescription(chosenKind),
                    style = MaterialTheme.typography.bodySmall,
                    color = MythenThemeDefaults.semanticColors.subtleText,
                )
                QuietTextButton(
                    text = if (makeDefault) {
                        "${labels.setAsFutureDefault}: ${labels.enabledTag}"
                    } else {
                        labels.setAsFutureDefault
                    },
                    onClick = { makeDefault = !makeDefault },
                    icon = if (makeDefault) Icons.Rounded.CheckCircle else Icons.Rounded.Storage,
                )
                Text(
                    text = labels.futureOnlyPreferenceNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MythenThemeDefaults.semanticColors.subtleText,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(titleText.takeIf { it.isNotBlank() }, chosenKind, makeDefault) }) {
                Text(labels.createConversationAction)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(labels.cancel)
            }
        },
    )
}

/**
 * UI-09: Model routes configuration, SEC-011 origin validation, FR-026 pre-test preview,
 * and FR-022 Ollama VPS capacity planner.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatProvidersScreen(
    state: ChatUiState,
    isIndonesian: Boolean,
    onBack: () -> Unit,
    onSelectRoute: (String) -> Unit,
    onSaveRoute: (routeId: String?, preset: ProviderPreset, baseUrl: String, model: String, credentialRef: String?) -> Boolean,
    onPrepareTestPreview: (String) -> InferencePreview?,
    onCancelTestPreview: (String) -> Unit,
    onApproveAndRunTest: (previewId: String, routeId: String) -> Unit,
    onSelectOllamaTargetModel: (String) -> Unit,
    onInspectOllamaCapacity: (String) -> Unit,
    onApproveAndRunOllamaStep: (VpsModelStep) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels = remember(isIndonesian) { ChatLabels(isIndonesian) }
    val semantic = MythenThemeDefaults.semanticColors

    var editingRouteId by remember(state.profileId) { mutableStateOf<String?>(null) }
    var showEditSheet by remember(state.profileId) { mutableStateOf(false) }
    var previewRouteId by remember(state.profileId) { mutableStateOf<String?>(null) }

    val routeBeingEdited = remember(editingRouteId, state.routes) {
        editingRouteId?.let { id -> state.routes.firstOrNull { it.id == id } }
    }

    MythenScaffold(
        modifier = modifier,
        title = labels.providersTitle,
        onBack = onBack,
        backLabel = labels.back,
        showDivider = true,
    ) {
        if (state.lastNotice != null) {
            StatusBanner(
                text = labels.noticeText(state.lastNotice.messageKey, state.lastNotice.detail),
                icon = noticeIcon(state.lastNotice.tone),
                tone = noticeToneToStatusTone(state.lastNotice.tone),
                politeLiveRegion = true,
            )
        }

        if (!state.vpsConnected) {
            StatusBanner(
                text = labels.vpsOfflineNotice,
                icon = Icons.Rounded.CloudOff,
                tone = StatusTone.WARNING,
                politeLiveRegion = true,
            )
        }
        if (state.lastTestResult != null) {
            val res = state.lastTestResult
            StatusBanner(
                text = labels.inferenceOutcomeMessage(res.outcome),
                icon = if (res.verified) Icons.Rounded.Verified else Icons.Rounded.WarningAmber,
                tone = if (res.verified) StatusTone.SUCCESS else StatusTone.WARNING,
                politeLiveRegion = true,
            )
        }

        SectionHeading(
            title = labels.activeRouteLabel,
            trailing = {
                TextButton(
                    onClick = {
                        editingRouteId = null
                        showEditSheet = true
                    },
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(labels.addCustomRoute)
                }
            },
        )

        state.routes.forEach { route ->
            key(route.id) {
                val isSelected = route.id == state.selectedRouteId
                SurfaceCard(
                    onClick = { onSelectRoute(route.id) },
                    border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = labels.presetLabel(route.preset),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        StatusPill(
                            text = if (route.verifiedAtMs != null) labels.verifiedBadge else labels.unverifiedBadge,
                            icon = if (route.verifiedAtMs != null) Icons.Rounded.Verified else Icons.Outlined.Info,
                            tone = if (route.verifiedAtMs != null) StatusTone.SUCCESS else StatusTone.NEUTRAL,
                        )
                    }

                    SummaryRow(label = labels.endpointUrlLabel, value = route.baseUrl, monospace = true)
                    SummaryRow(label = labels.modelIdLabel, value = route.model, monospace = true)
                    if (route.credentialRefName != null) {
                        SummaryRow(
                            label = labels.credentialRefLabel,
                            value = "<ref:${route.credentialRefName}>",
                            monospace = true,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                    ) {
                        SecondaryTonalButton(
                            text = labels.editRoute,
                            onClick = {
                                editingRouteId = route.id
                                showEditSheet = true
                            },
                            modifier = Modifier.weight(1f),
                        )
                        SecondaryTonalButton(
                            text = labels.testConnectionAction,
                            enabled = !(state.testingRoute && previewRouteId == route.id),
                            onClick = {
                                previewRouteId = route.id
                                onPrepareTestPreview(route.id)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // FR-022: Ollama VPS capacity check and independently approved setup steps.
        SectionHeading(title = labels.ollamaPlannerTitle)
        SurfaceCard {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            ) {
                LocalModelCatalog.curatedModels.forEach { spec ->
                    val chosen = spec.modelName.equals(state.ollamaTargetModel, ignoreCase = true)
                    Surface(
                        onClick = { onSelectOllamaTargetModel(spec.modelName) },
                        shape = RoundedCornerShape(MythenSpacing.controlRadius),
                        color = if (chosen) semantic.accentContainer else semantic.surfaceSubtle,
                        border = BorderStroke(
                            1.dp,
                            if (chosen) MaterialTheme.colorScheme.primary else semantic.borderSubtle,
                        ),
                    ) {
                        Text(
                            text = "${spec.modelName} (${spec.downloadBytes / 1_000_000L} MB)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = MythenSpacing.md, vertical = MythenSpacing.sm),
                        )
                    }
                }
            }

            PrimaryButton(
                text = if (state.ollamaInspecting) labels.inspectingCapacity else labels.inspectCapacity,
                loading = state.ollamaInspecting,
                enabled = state.vpsConnected && !state.ollamaInspecting,
                onClick = { onInspectOllamaCapacity(state.ollamaTargetModel) },
                icon = Icons.Rounded.NetworkCheck,
            )

            val insp = state.ollamaInspection
            if (insp != null) {
                SummaryRow(
                    label = labels.archLabel,
                    value = "${insp.arch.rawArch} (${insp.arch.normalized.name})",
                    monospace = true,
                )
                SummaryRow(
                    label = labels.ramAvailableLabel,
                    value = "${insp.memory.availableBytes / MIB_BYTES} MiB / ${insp.memory.totalBytes / MIB_BYTES} MiB",
                    monospace = true,
                )
                SummaryRow(
                    label = labels.diskFreeLabel,
                    value = "${insp.disk.availableBytes / MIB_BYTES} MiB (${insp.disk.mountPoint})",
                    monospace = true,
                )
                SummaryRow(
                    label = labels.runtimeLabel,
                    value = labels.ollamaRuntimeSummary(
                        installed = insp.runtime.installed,
                        version = insp.runtime.version,
                        running = insp.runtime.daemonRunning,
                    ),
                    monospace = true,
                )
                if (insp.installedModels.isNotEmpty()) {
                    SummaryRow(
                        label = labels.installedModelsLabel,
                        value = insp.installedModels.joinToString(", ") { it.name },
                        monospace = true,
                    )
                }
            }

            if (state.ollamaInterruptionRecovery != null) {
                val rec = state.ollamaInterruptionRecovery
                StatusBanner(
                    text = "${labels.interruptedDownloadTitle}: ${rec.note}",
                    icon = Icons.Rounded.WarningAmber,
                    tone = StatusTone.WARNING,
                    politeLiveRegion = true,
                )
            }

            when (val plan = state.ollamaPlan) {
                is VpsModelPlanOutcome.Blocked -> {
                    StatusBanner(
                        text = "${labels.blockReasonLabel(plan.reason)}: ${plan.explanation}",
                        icon = Icons.Rounded.ErrorOutline,
                        tone = StatusTone.DANGER,
                        politeLiveRegion = true,
                    )
                    if (plan.smallerAlternatives.isNotEmpty()) {
                        Text(
                            text = labels.smallerAlternativesTitle,
                            style = MaterialTheme.typography.labelLarge,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                        ) {
                            plan.smallerAlternatives.forEach { alt ->
                                Surface(
                                    onClick = { onSelectOllamaTargetModel(alt.modelName) },
                                    shape = RoundedCornerShape(MythenSpacing.controlRadius),
                                    color = semantic.successContainer,
                                ) {
                                    Text(
                                        text = "${alt.modelName} (${alt.downloadBytes / 1_000_000L} MB)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = MythenSpacing.md, vertical = MythenSpacing.sm),
                                    )
                                }
                            }
                        }
                    }
                    if (plan.recommendAlternateRoute) {
                        Text(
                            text = labels.recommendAnotherRoute,
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.subtleText,
                        )
                    }
                }
                is VpsModelPlanOutcome.Ready -> {
                    val nextStep = plan.steps.firstOrNull { it.disposition == StepDisposition.APPROVAL_REQUIRED }
                    plan.steps.forEach { step ->
                        key(step.stepId) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(MythenSpacing.controlRadius),
                                color = semantic.surfaceSubtle,
                                border = BorderStroke(1.dp, semantic.borderSubtle),
                            ) {
                                Column(
                                    modifier = Modifier.padding(MythenSpacing.md),
                                    verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = labels.stepKindLabel(step.kind),
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.weight(1f),
                                        )
                                        StatusPill(
                                            text = if (step.disposition == StepDisposition.REUSE_EXISTING) {
                                                labels.reuseExistingPill
                                            } else {
                                                labels.approvalRequiredPill
                                            },
                                            icon = if (step.disposition == StepDisposition.REUSE_EXISTING) {
                                                Icons.Rounded.CheckCircle
                                            } else {
                                                Icons.Rounded.Shield
                                            },
                                            tone = if (step.disposition == StepDisposition.REUSE_EXISTING) {
                                                StatusTone.SUCCESS
                                            } else {
                                                StatusTone.WARNING
                                            },
                                        )
                                    }
                                    val manual = step.kind == VpsStepKind.RUNTIME_CHECK_OR_INSTALL ||
                                        step.kind == VpsStepKind.SERVICE_IMPACT_AND_PRIVACY
                                    if (manual && step.disposition == StepDisposition.APPROVAL_REQUIRED) {
                                        Text(
                                            text = if (isIndonesian)
                                                "Ikuti panduan Linux di https://docs.ollama.com/linux pada VPS Anda. Periksa sumber dan izin sebelum instalasi. Batasi layanan ke 127.0.0.1:11434 tanpa mengganggu sesi aktif, lalu periksa kapasitas lagi."
                                            else
                                                "Follow https://docs.ollama.com/linux on your VPS. Review the source and privileges before installing. Keep the service on 127.0.0.1:11434 without interrupting active sessions, then check capacity again.",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    } else {
                                        Text(text = step.title, style = MaterialTheme.typography.bodyMedium)
                                        Text(text = step.effectSummary, style = MaterialTheme.typography.bodySmall)
                                        val cmdPreview = step.commandPreview
                                        if (!cmdPreview.isNullOrBlank()) {
                                            CodeBlock(text = cmdPreview, scrollableHorizontally = true)
                                        }
                                    }
                                    if (!manual && step === nextStep && !step.disruptiveToExistingSessions) {
                                        val running = state.ollamaRunningStepId == step.stepId
                                        PrimaryButton(
                                            text = labels.approveThisStep,
                                            loading = running,
                                            enabled = state.vpsConnected && !state.ollamaInspecting && state.ollamaRunningStepId == null,
                                            onClick = { onApproveAndRunOllamaStep(step) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                null -> Unit
            }
        }
    }

    if (showEditSheet) {
        ProviderSetupSheet(
            initialRoute = routeBeingEdited,
            labels = labels,
            onDismiss = { showEditSheet = false },
            onSave = { preset, url, model, credRef ->
                val ok = onSaveRoute(routeBeingEdited?.id, preset, url, model, credRef)
                if (ok) {
                    showEditSheet = false
                }
            },
        )
    }

    val preview = state.activeTestPreview
    if (preview != null) {
        val targetRouteId = previewRouteId ?: state.routes.firstOrNull { route ->
            route.model == preview.model &&
                (OriginValidator.validate(route.baseUrl, route.preset) as? OriginCheckResult.Valid)?.origin?.originString == preview.processingDestination
        }?.id ?: state.selectedRouteId.orEmpty()
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { onCancelTestPreview(preview.previewId) },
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
                Text(
                    text = labels.previewTestTitle,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
                SummaryRow(label = labels.executionHostLabel, value = preview.executionHost)
                SummaryRow(label = labels.executionAndDestinationLabel, value = preview.processingDestination, monospace = true)
                SummaryRow(label = labels.modelIdLabel, value = preview.model, monospace = true)
                SummaryRow(label = labels.credentialOwnerLabel, value = preview.credentialOwner)
                SummaryRow(label = labels.promptSummaryLabel, value = labels.promptSummaryText(preview.promptSummary))
                StatusBanner(
                    text = if (preview.possibleCharge) labels.possibleChargeWarning else labels.localNoChargeNote,
                    icon = if (preview.possibleCharge) Icons.Rounded.WarningAmber else Icons.Outlined.Info,
                    tone = if (preview.possibleCharge) StatusTone.WARNING else StatusTone.NEUTRAL,
                )
                PrimaryButton(
                    text = labels.approveOneTest,
                    loading = state.testingRoute,
                    onClick = { onApproveAndRunTest(preview.previewId, targetRouteId) },
                    icon = Icons.Rounded.CheckCircle,
                )
                SecondaryTonalButton(
                    text = labels.cancelTest,
                    onClick = { onCancelTestPreview(preview.previewId) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ProviderSetupSheet(
    initialRoute: ModelRouteProfile?,
    labels: ChatLabels,
    onDismiss: () -> Unit,
    onSave: (ProviderPreset, String, String, String?) -> Unit,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var presetName by remember(initialRoute?.id) {
        mutableStateOf((initialRoute?.preset ?: ProviderPreset.CUSTOM_COMPATIBLE).name)
    }
    var baseUrl by remember(initialRoute?.id) {
        mutableStateOf(initialRoute?.baseUrl ?: "https://")
    }
    var model by remember(initialRoute?.id) {
        mutableStateOf(initialRoute?.model ?: "")
    }
    var credRef by remember(initialRoute?.id) {
        mutableStateOf(initialRoute?.credentialRefName ?: "")
    }

    val selectedPreset = remember(presetName) {
        ProviderPreset.entries.firstOrNull { it.name == presetName } ?: ProviderPreset.CUSTOM_COMPATIBLE
    }
    val originCheck = remember(baseUrl, selectedPreset) {
        OriginValidator.validate(baseUrl, selectedPreset)
    }
    val oldOrigin = remember(initialRoute) {
        initialRoute?.let { OriginValidator.validate(it.baseUrl, it.preset) as? OriginCheckResult.Valid }?.origin
    }
    val originChangedFromSaved = oldOrigin != null &&
        originCheck is OriginCheckResult.Valid &&
        originCheck.origin != oldOrigin

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = MythenSpacing.lg)
                .padding(bottom = MythenSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
        ) {
            Text(
                text = if (initialRoute != null) labels.editRoute else labels.addCustomRoute,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            ) {
                ProviderPreset.entries.forEach { preset ->
                    val active = preset == selectedPreset
                    Surface(
                        onClick = { presetName = preset.name },
                        shape = RoundedCornerShape(MythenSpacing.controlRadius),
                        color = if (active) semantic.accentContainer else semantic.surfaceSubtle,
                        border = BorderStroke(
                            1.dp,
                            if (active) MaterialTheme.colorScheme.primary else semantic.borderSubtle,
                        ),
                    ) {
                        Text(
                            text = labels.presetLabel(preset),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = MythenSpacing.md, vertical = MythenSpacing.sm),
                        )
                    }
                }
            }

            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text(labels.endpointUrlLabel) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (originCheck is OriginCheckResult.Rejected) {
                StatusBanner(
                    text = labels.originRejectionMessage(originCheck.reason),
                    icon = Icons.Rounded.ErrorOutline,
                    tone = StatusTone.DANGER,
                    politeLiveRegion = true,
                )
            } else if (originChangedFromSaved && initialRoute?.credentialRefName != null) {
                StatusBanner(
                    text = labels.originChangeWarning,
                    icon = Icons.Rounded.WarningAmber,
                    tone = StatusTone.WARNING,
                    politeLiveRegion = true,
                )
            }

            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text(labels.modelIdLabel) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = credRef,
                onValueChange = { credRef = it },
                label = { Text(labels.credentialRefLabel) },
                supportingText = { Text(labels.credentialRefHint) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            PrimaryButton(
                text = labels.save,
                enabled = originCheck is OriginCheckResult.Valid && model.isNotBlank(),
                onClick = {
                    onSave(
                        selectedPreset,
                        baseUrl,
                        model,
                        credRef.trim().takeIf { it.isNotEmpty() },
                    )
                },
            )
            QuietTextButton(
                text = labels.cancel,
                onClick = onDismiss,
            )
        }
    }
}
