package com.mythen.android.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import com.mythen.android.ssh.LoginMethod
import com.mythen.android.ssh.ProfileConnectionState
import com.mythen.android.ssh.ProfileView
import com.mythen.android.ssh.SshActions
import com.mythen.android.ssh.SshScreenState
import com.mythen.core.ssh.HostPin
import com.mythen.core.ssh.HostReport
import com.mythen.core.ssh.KeyBoundaryStatus
import com.mythen.core.ssh.ProfileCatalog
import com.mythen.core.ssh.SshProblem
import com.mythen.core.ssh.SshProfile
import com.mythen.core.ssh.SshTarget
import com.mythen.core.ssh.resolveHostChain
import kotlinx.coroutines.delay

internal fun SshTarget.destination(): String {
    val address = if (':' in host && !host.startsWith("[")) "[$host]" else host
    return "$account@$address:$port"
}

internal data class ProfileStatusMeta(
    val text: String,
    val icon: ImageVector,
    val tone: StatusTone,
)

internal fun profileStatusMeta(view: ProfileView, labels: SshLabels): ProfileStatusMeta = when (view.state) {
    ProfileConnectionState.CONNECTED -> ProfileStatusMeta(
        text = labels.connected,
        icon = Icons.Rounded.CheckCircle,
        tone = StatusTone.SUCCESS,
    )
    ProfileConnectionState.PROBING,
    ProfileConnectionState.CONNECTING,
    -> ProfileStatusMeta(
        text = labels.working,
        icon = Icons.Rounded.Sync,
        tone = StatusTone.ACCENT,
    )
    ProfileConnectionState.HOST_CHANGED -> ProfileStatusMeta(
        text = labels.changed,
        icon = Icons.Rounded.GppBad,
        tone = StatusTone.DANGER,
    )
    ProfileConnectionState.NEEDS_VERIFY -> ProfileStatusMeta(
        text = labels.unverified,
        icon = Icons.Rounded.Shield,
        tone = StatusTone.WARNING,
    )
    ProfileConnectionState.DISCONNECTED -> ProfileStatusMeta(
        text = labels.offline,
        icon = Icons.Rounded.CloudOff,
        tone = StatusTone.NEUTRAL,
    )
}

@Composable
internal fun SshScreens(
    state: SshScreenState,
    isIndonesian: Boolean,
    actions: SshActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenTerminal: ((com.mythen.core.ssh.SshProfile) -> Unit)? = null,
    onOpenAiTools: ((com.mythen.core.ssh.SshProfile) -> Unit)? = null,
) {
    val labels = remember(isIndonesian) { SshLabels(isIndonesian) }
    val selected = state.profiles.firstOrNull { it.profile.id == state.selectedProfileId }
    val editing = state.editingProfileId?.let { editId ->
        state.profiles.firstOrNull { it.profile.id == editId }
    }

    when {
        editing != null -> ProfileFormScreen(
            state = state,
            editingProfile = editing.profile,
            labels = labels,
            actions = actions,
            modifier = modifier,
        )
        selected != null -> ProfileDetailsScreen(
            state = state,
            view = selected,
            labels = labels,
            actions = actions,
            onOpenTerminal = onOpenTerminal,
            onOpenAiTools = onOpenAiTools,
            modifier = modifier,
        )
        state.showAddForm -> ProfileFormScreen(
            state = state,
            editingProfile = null,
            labels = labels,
            actions = actions,
            modifier = modifier,
        )
        state.showVpsGuide -> VpsGuideScreen(
            labels = labels,
            onCloseGuide = actions::toggleVpsGuide,
            onUseExistingVps = {
                actions.toggleVpsGuide()
                actions.openAddForm()
            },
            modifier = modifier,
        )
        else -> ProfileListScreen(
            state = state,
            labels = labels,
            actions = actions,
            onBack = onBack,
            modifier = modifier,
        )
    }
}

@Composable
private fun OnPause(clear: () -> Unit) {
    val lifecycle = LocalView.current.findViewTreeLifecycleOwner()?.lifecycle
    val current by rememberUpdatedState(clear)
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                current()
            }
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileListScreen(
    state: SshScreenState,
    labels: SshLabels,
    actions: SshActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = MythenThemeDefaults.semanticColors
    var revealedProfileIds by rememberSaveable(
        stateSaver = listSaver(
            save = { it.toList() },
            restore = { it.toSet() },
        ),
    ) { mutableStateOf(emptySet<String>()) }
    MythenScaffold(
        modifier = modifier,
        title = labels.servers,
        onBack = onBack,
        backLabel = labels.back,
        actions = {
            IconButton(
                onClick = actions::openAddForm,
                enabled = !state.storageUnavailable,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = labels.add,
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
        },
        contentVerticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
    ) {
        if (state.storageUnavailable) {
            StatusBanner(
                text = labels.problem(SshProblem.STORAGE),
                icon = Icons.Rounded.ErrorOutline,
                tone = StatusTone.DANGER,
                politeLiveRegion = true,
            )
        } else if (state.globalProblem != null) {
            StatusBanner(
                text = labels.problem(state.globalProblem),
                icon = Icons.Rounded.ErrorOutline,
                tone = StatusTone.DANGER,
                politeLiveRegion = true,
            )
        }

        if (state.profiles.isEmpty()) {
            SurfaceCard(
                contentPadding = PaddingValues(
                    horizontal = MythenSpacing.lg,
                    vertical = MythenSpacing.xl,
                ),
                contentSpacing = MythenSpacing.md,
            ) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = RoundedCornerShape(MythenSpacing.controlRadius),
                    color = semantic.accentContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Dns,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Text(
                    text = labels.empty,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(MythenSpacing.xs))
                PrimaryButton(
                    text = labels.existing,
                    icon = Icons.Rounded.Add,
                    enabled = !state.storageUnavailable,
                    onClick = actions::openAddForm,
                )
                SecondaryTonalButton(
                    text = labels.guide,
                    icon = Icons.AutoMirrored.Rounded.HelpOutline,
                    onClick = actions::toggleVpsGuide,
                )
            }
        } else {
            val allProfileIds = remember(state.profiles) { state.profiles.map { it.profile.id }.toSet() }
            val allHostsVisible = allProfileIds.isNotEmpty() && allProfileIds.all { it in revealedProfileIds }
            SectionHeading(
                title = labels.servers,
                trailing = {
                    HostVisibilityToggleButton(
                        visible = allHostsVisible,
                        onToggle = {
                            revealedProfileIds = if (allHostsVisible) emptySet() else allProfileIds
                        },
                        showLabel = labels.showAllHosts,
                        hideLabel = labels.hideAllHosts,
                    )
                },
            )
            state.profiles.forEach { view ->
                key(view.profile.id) {
                    val hostVisible = view.profile.id in revealedProfileIds
                    val status = profileStatusMeta(view, labels)
                    SurfaceCard(
                        onClick = { actions.selectProfile(view.profile.id) },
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
                                    text = view.profile.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                HostDestinationRow(
                                    destination = view.profile.target.destination(),
                                    visible = hostVisible,
                                    onToggle = {
                                        revealedProfileIds = if (hostVisible) {
                                            revealedProfileIds - view.profile.id
                                        } else {
                                            revealedProfileIds + view.profile.id
                                        }
                                    },
                                    showLabel = labels.showHostAddress,
                                    hideLabel = labels.hideHostAddress,
                                )
                            }
                        }
                        val jumpLabel = view.profile.jumpProfileId?.let { jumpId ->
                            state.profiles.firstOrNull { it.profile.id == jumpId }?.profile?.label
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
                        ) {
                            StatusPill(
                                text = status.text,
                                icon = status.icon,
                                tone = status.tone,
                            )
                            if (jumpLabel != null) {
                                StatusPill(
                                    text = labels.jumpVia(jumpLabel),
                                    icon = Icons.Rounded.Hub,
                                    tone = StatusTone.NEUTRAL,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(MythenSpacing.xs))
            SecondaryTonalButton(
                text = labels.guide,
                icon = Icons.AutoMirrored.Rounded.HelpOutline,
                onClick = actions::toggleVpsGuide,
            )
        }
    }
}

// UI-02: Structured VPS setup guide with numbered steps and direct return to existing server form.
@Composable
private fun VpsGuideScreen(
    labels: SshLabels,
    onCloseGuide: () -> Unit,
    onUseExistingVps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val stepTitles = remember(labels) {
        if (labels.back == "Kembali") {
            listOf(
                "Periksa biaya dan syarat",
                "Pilih sistem operasi",
                "Amankan akun penyedia",
                "Buat server satu kali",
                "Hubungkan di Mythen",
            )
        } else {
            listOf(
                "Check cost and terms",
                "Pick the right OS",
                "Secure your provider account",
                "Create the server once",
                "Return and verify identity",
            )
        }
    }

    MythenScaffold(
        modifier = modifier,
        title = labels.guide,
        onBack = onCloseGuide,
        backLabel = labels.back,
        contentVerticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
    ) {
        SurfaceCard(contentSpacing = MythenSpacing.md) {
            labels.steps.forEachIndexed { index, body ->
                if (index > 0) {
                    HorizontalDivider(color = semantic.borderSubtle)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(MythenSpacing.md),
                ) {
                    Surface(
                        modifier = Modifier.size(28.dp),
                        shape = CircleShape,
                        color = semantic.accentContainer,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = (index + 1).toString(),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        val title = stepTitles.getOrNull(index)
                        if (title != null) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = semantic.subtleText,
                        )
                    }
                }
            }
        }

        PrimaryButton(
            text = labels.existing,
            icon = Icons.Rounded.Add,
            onClick = onUseExistingVps,
        )
    }
}

private fun candidateJumpProfiles(
    allProfiles: List<ProfileView>,
    editingProfileId: String?,
): List<ProfileView> {
    if (allProfiles.isEmpty()) return emptyList()
    if (editingProfileId == null) return allProfiles
    val catalog = runCatching {
        ProfileCatalog(profiles = allProfiles.map { it.profile })
    }.getOrNull()
    return allProfiles.filter { candidate ->
        if (candidate.profile.id == editingProfileId) return@filter false
        if (catalog == null) return@filter candidate.profile.jumpProfileId != editingProfileId
        val chain = runCatching { resolveHostChain(catalog, candidate.profile.id) }.getOrNull()
        chain != null && chain.none { it.id == editingProfileId } && chain.size < 4
    }
}

private fun normalizedHostForCompare(raw: String): String {
    val trimmed = raw.trim()
    val unwrapped = if (trimmed.startsWith('[') && trimmed.endsWith(']') && ':' in trimmed) {
        trimmed.substring(1, trimmed.length - 1).trim()
    } else {
        trimmed
    }
    return unwrapped.lowercase()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileFormScreen(
    state: SshScreenState,
    editingProfile: SshProfile?,
    labels: SshLabels,
    actions: SshActions,
    modifier: Modifier = Modifier,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val focusManager = LocalFocusManager.current
    val formKey = editingProfile?.id ?: "new"
    var label by remember(formKey) { mutableStateOf(editingProfile?.label.orEmpty()) }
    var host by remember(formKey) { mutableStateOf(editingProfile?.target?.host.orEmpty()) }
    var port by remember(formKey) { mutableStateOf(editingProfile?.target?.port?.toString() ?: "22") }
    var account by remember(formKey) { mutableStateOf(editingProfile?.target?.account.orEmpty()) }
    var jumpProfileId by remember(formKey) { mutableStateOf(editingProfile?.jumpProfileId) }
    var showJumpPicker by remember(formKey) { mutableStateOf(false) }

    val jumpCandidates = remember(state.profiles, editingProfile?.id) {
        candidateJumpProfiles(state.profiles, editingProfile?.id)
    }
    val selectedJump = remember(jumpProfileId, state.profiles) {
        jumpProfileId?.let { id -> state.profiles.firstOrNull { it.profile.id == id } }
    }

    val parsedPort = port.trim().toIntOrNull()?.takeIf { it in 1..65535 }
    val portError = port.isNotEmpty() && parsedPort == null
    val canSubmit = label.isNotBlank() && host.isNotBlank() && account.isNotBlank() && parsedPort != null

    val endpointWillResetPin = remember(editingProfile, host, parsedPort) {
        editingProfile != null &&
            editingProfile.pin != null &&
            (normalizedHostForCompare(host) != editingProfile.target.normalizedHost ||
                (parsedPort != null && parsedPort != editingProfile.target.port))
    }

    val submit: () -> Unit = {
        if (canSubmit) {
            if (editingProfile != null) {
                actions.updateProfile(
                    id = editingProfile.id,
                    label = label.trim(),
                    host = host.trim(),
                    portText = port.trim(),
                    account = account.trim(),
                    jumpProfileId = jumpProfileId,
                )
            } else {
                actions.addProfile(
                    label = label.trim(),
                    host = host.trim(),
                    portText = port.trim(),
                    account = account.trim(),
                    jumpProfileId = jumpProfileId,
                )
            }
        }
    }

    val onBackAction = if (editingProfile != null) actions::closeEditForm else actions::closeAddForm

    MythenScaffold(
        modifier = modifier,
        title = if (editingProfile != null) labels.editProfile else labels.newProfile,
        onBack = onBackAction,
        backLabel = labels.back,
        contentVerticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
    ) {
        Text(
            text = labels.localOnly,
            style = MaterialTheme.typography.bodyMedium,
            color = semantic.subtleText,
        )

        if (state.globalProblem != null) {
            StatusBanner(
                text = labels.problem(state.globalProblem),
                icon = Icons.Rounded.ErrorOutline,
                tone = StatusTone.DANGER,
                politeLiveRegion = true,
            )
        }

        if (endpointWillResetPin) {
            StatusBanner(
                text = labels.editPinResetWarning,
                icon = Icons.Rounded.WarningAmber,
                tone = StatusTone.WARNING,
                politeLiveRegion = true,
            )
        }

        SurfaceCard(contentSpacing = MythenSpacing.md) {
            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = semantic.borderSubtle,
                focusedContainerColor = semantic.surfaceCode,
                unfocusedContainerColor = semantic.surfaceCode,
            )
            val fieldShape = RoundedCornerShape(MythenSpacing.controlRadius)

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(labels.label) },
                placeholder = { Text("Production VPS") },
                singleLine = true,
                shape = fieldShape,
                colors = fieldColors,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                ),
            )
            OutlinedTextField(
                value = host,
                onValueChange = { host = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(labels.host) },
                placeholder = { Text("vps.example.invalid") },
                singleLine = true,
                shape = fieldShape,
                colors = fieldColors,
                textStyle = MythenMonospaceStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                ),
            )
            OutlinedTextField(
                value = port,
                onValueChange = { port = it.filter { ch -> ch.isDigit() }.take(5) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(labels.port) },
                singleLine = true,
                isError = portError,
                supportingText = if (portError) {
                    { Text("1-65535") }
                } else {
                    null
                },
                shape = fieldShape,
                colors = fieldColors,
                textStyle = MythenMonospaceStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                ),
            )
            OutlinedTextField(
                value = account,
                onValueChange = { account = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(labels.account) },
                placeholder = { Text("deploy") },
                singleLine = true,
                shape = fieldShape,
                colors = fieldColors,
                textStyle = MythenMonospaceStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        focusManager.clearFocus()
                        submit()
                    },
                ),
            )

            if (jumpCandidates.isNotEmpty() || selectedJump != null) {
                Column(verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs)) {
                    Text(
                        text = labels.jumpHostLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = semantic.subtleText,
                    )
                    Surface(
                        onClick = { showJumpPicker = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = MythenSpacing.minTouch),
                        shape = fieldShape,
                        color = semantic.surfaceCode,
                        border = BorderStroke(1.dp, semantic.borderSubtle),
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = MythenSpacing.md,
                                vertical = MythenSpacing.sm + 2.dp,
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Hub,
                                contentDescription = null,
                                tint = if (selectedJump != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    semantic.subtleText
                                },
                                modifier = Modifier.size(20.dp),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = selectedJump?.profile?.label ?: labels.jumpNone,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selectedJump != null) FontWeight.SemiBold else FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (selectedJump != null) {
                                    Text(
                                        text = selectedJump.profile.target.destination(),
                                        style = MythenMonospaceStyle,
                                        color = semantic.subtleText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = semantic.subtleText,
                            )
                        }
                    }
                    Text(
                        text = labels.jumpHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.subtleText,
                    )
                }
            }

            Spacer(modifier = Modifier.height(MythenSpacing.xs))
            PrimaryButton(
                text = if (editingProfile != null) labels.saveChanges else labels.save,
                enabled = canSubmit,
                onClick = submit,
            )
        }
    }

    if (showJumpPicker) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showJumpPicker = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = MythenSpacing.lg)
                    .padding(bottom = MythenSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
            ) {
                Text(
                    text = labels.jumpChooseTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .padding(bottom = MythenSpacing.xs)
                        .semantics { heading() },
                )
                if (editingProfile != null && state.profiles.size > jumpCandidates.size + 1) {
                    Text(
                        text = labels.jumpCycleFiltered,
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.subtleText,
                        modifier = Modifier.padding(bottom = MythenSpacing.xs),
                    )
                }
                val directSelected = jumpProfileId == null
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .clip(RoundedCornerShape(MythenSpacing.controlRadius))
                        .clickable(role = Role.Button) {
                            jumpProfileId = null
                            showJumpPicker = false
                        }
                        .padding(horizontal = MythenSpacing.sm, vertical = MythenSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MythenSpacing.md),
                ) {
                    Surface(
                        modifier = Modifier.size(36.dp),
                        shape = CircleShape,
                        color = if (directSelected) semantic.accentContainer else semantic.neutralContainer,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Dns,
                                contentDescription = null,
                                tint = if (directSelected) MaterialTheme.colorScheme.primary else semantic.subtleText,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Text(
                        text = labels.jumpNone,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (directSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (directSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                jumpCandidates.forEach { option ->
                    val isSelected = option.profile.id == jumpProfileId
                    val pinReady = option.profile.pin != null
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .clip(RoundedCornerShape(MythenSpacing.controlRadius))
                            .clickable(role = Role.Button) {
                                jumpProfileId = option.profile.id
                                showJumpPicker = false
                            }
                            .padding(horizontal = MythenSpacing.sm, vertical = MythenSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MythenSpacing.md),
                    ) {
                        Surface(
                            modifier = Modifier.size(36.dp),
                            shape = CircleShape,
                            color = if (isSelected) semantic.accentContainer else semantic.neutralContainer,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Hub,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else semantic.subtleText,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = option.profile.label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (pinReady) labels.jumpPinReady else labels.unverified,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (pinReady) semantic.success else semantic.warning,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun ProfileView.needsVerification(): Boolean =
    state == ProfileConnectionState.NEEDS_VERIFY ||
        state == ProfileConnectionState.HOST_CHANGED ||
        profile.pin == null ||
        (observedPin != null && observedPin != profile.pin)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileDetailsScreen(
    state: SshScreenState,
    view: ProfileView,
    labels: SshLabels,
    actions: SshActions,
    onOpenTerminal: ((com.mythen.core.ssh.SshProfile) -> Unit)? = null,
    onOpenAiTools: ((com.mythen.core.ssh.SshProfile) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val id = view.profile.id
    val status = profileStatusMeta(view, labels)
    val jumpView = remember(view.profile.jumpProfileId, state.profiles) {
        view.profile.jumpProfileId?.let { jumpId ->
            state.profiles.firstOrNull { it.profile.id == jumpId }
        }
    }
    var removing by remember(id) { mutableStateOf(false) }

    OnPause { removing = false }

    MythenScaffold(
        modifier = modifier,
        titleContent = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = view.profile.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = view.profile.target.destination(),
                    style = MythenMonospaceStyle,
                    color = semantic.subtleText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        onBack = actions::backToList,
        backLabel = labels.back,
        actions = {
            IconButton(
                onClick = { actions.openEditForm(id) },
                enabled = !view.busy,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = labels.editAction,
                    tint = if (view.busy) {
                        semantic.subtleText.copy(alpha = 0.4f)
                    } else {
                        MaterialTheme.colorScheme.onBackground
                    },
                )
            }
            IconButton(
                onClick = { removing = true },
                enabled = !view.busy,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = labels.remove,
                    tint = if (view.busy) semantic.subtleText.copy(alpha = 0.4f) else semantic.danger,
                )
            }
        },
        contentVerticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
        ) {
            StatusPill(
                text = status.text,
                icon = status.icon,
                tone = status.tone,
                politeLiveRegion = true,
            )
            if (jumpView != null) {
                StatusPill(
                    text = labels.jumpVia(jumpView.profile.label),
                    icon = Icons.Rounded.Hub,
                    tone = if (jumpView.profile.pin != null) StatusTone.ACCENT else StatusTone.WARNING,
                )
            }
        }

        if (jumpView != null && jumpView.profile.pin == null) {
            StatusBanner(
                text = labels.jumpPinMissing,
                icon = Icons.Rounded.Shield,
                tone = StatusTone.WARNING,
                politeLiveRegion = true,
            )
        }

        view.problem?.takeUnless { it == SshProblem.HOST_CHANGED }?.let { problem ->
            StatusBanner(
                text = labels.problem(problem),
                icon = Icons.Rounded.ErrorOutline,
                tone = StatusTone.DANGER,
                politeLiveRegion = true,
            )
        }

        if (view.busy) {
            SurfaceCard(contentSpacing = MythenSpacing.md) {
                Text(
                    text = labels.working,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = semantic.neutralContainer,
                )
                SecondaryTonalButton(
                    text = labels.cancelButton,
                    icon = Icons.Rounded.Close,
                    onClick = { actions.cancelAttempt(id) },
                )
            }
        } else {
            key(view.profile.id, view.profile.pin, view.observedPin, view.state) {
                when {
                    view.needsVerification() -> VerifyHostSection(view, labels, actions)
                    view.state == ProfileConnectionState.CONNECTED -> ConnectedHostSection(
                        view = view,
                        labels = labels,
                        actions = actions,
                        onOpenTerminal = onOpenTerminal,
                        onOpenAiTools = onOpenAiTools,
                    )
                    else -> SignInSection(view, labels, actions)
                }
            }
        }

        if (removing) {
            AlertDialog(
                onDismissRequest = { removing = false },
                title = {
                    Text(
                        text = labels.remove,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
                    ) {
                        CodeBlock(text = view.profile.target.destination(), scrollableHorizontally = true)
                        Text(
                            text = labels.removeNote,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (removing) {
                                removing = false
                                actions.deleteProfile(id)
                            }
                        },
                    ) {
                        Text(
                            text = labels.remove,
                            color = semantic.danger,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { removing = false }) {
                        Text(labels.cancelButton, style = MaterialTheme.typography.labelLarge)
                    }
                },
            )
        }
    }
}

private val sha256Pattern = Regex("""SHA256:[A-Za-z0-9+/]{43}=?""")

private fun extractSha256Fingerprint(raw: String): String? {
    val match = sha256Pattern.find(raw.trim()) ?: return null
    return match.value.trimEnd('=')
}

private fun verifyHostCommand(algorithm: String, useSudo: Boolean = false): String {
    val algo = algorithm.lowercase()
    val file = when {
        algo.contains("ed25519") -> "/etc/ssh/ssh_host_ed25519_key.pub"
        algo.contains("ecdsa") -> "/etc/ssh/ssh_host_ecdsa_key.pub"
        algo.contains("rsa") -> "/etc/ssh/ssh_host_rsa_key.pub"
        else -> "/etc/ssh/ssh_host_*_key.pub"
    }
    val prefix = if (useSudo) "sudo " else ""
    return "${prefix}ssh-keygen -lf $file"
}

private fun verifyHostAlgoLabel(algorithm: String): String {
    val algo = algorithm.lowercase()
    return when {
        algo.contains("ecdsa") -> "ECDSA"
        algo.contains("rsa") -> "RSA"
        else -> "ED25519"
    }
}

@Composable
private fun StepBadge(number: Int) {
    val semantic = MythenThemeDefaults.semanticColors
    Surface(
        modifier = Modifier.size(24.dp),
        shape = CircleShape,
        color = semantic.accentContainer,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = number.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun VerifyHostSection(
    view: ProfileView,
    labels: SshLabels,
    actions: SshActions,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val context = LocalContext.current
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    val isIndonesian = labels.back == "Kembali"
    val id = view.profile.id
    val savedPin = view.profile.pin
    val observed = view.observedPin
    val hostChanged = savedPin != null && (observed != null && observed != savedPin || view.state == ProfileConnectionState.HOST_CHANGED)

    if (observed == null || (savedPin != null && observed == savedPin)) {
        SurfaceCard {
            Text(
                text = labels.probeNote,
                style = MaterialTheme.typography.bodyMedium,
                color = semantic.subtleText,
            )
            PrimaryButton(
                text = labels.probe,
                icon = Icons.Rounded.Shield,
                onClick = { actions.probeHost(id) },
            )
        }
        return
    }

    val focusRequester = remember { FocusRequester() }
    var independent by remember(observed) { mutableStateOf("") }
    var useSudo by remember(observed) { mutableStateOf(false) }
    var cmdCopied by remember(observed) { mutableStateOf(false) }
    OnPause { independent = "" }

    val command = remember(observed.algorithm, useSudo) { verifyHostCommand(observed.algorithm, useSudo) }
    val algoLabel = remember(observed.algorithm) { verifyHostAlgoLabel(observed.algorithm) }
    val extracted = extractSha256Fingerprint(independent)
    val matches = extracted != null && extracted == observed.fingerprint
    val mismatch = extracted != null && extracted != observed.fingerprint
    val missingFormat = independent.isNotBlank() && extracted == null && independent.trim().length >= 16

    if (hostChanged) {
        StatusBanner(
            text = labels.hostChangedWarning,
            icon = Icons.Rounded.GppBad,
            tone = StatusTone.DANGER,
            politeLiveRegion = true,
        )
    }

    val cardBorder = if (hostChanged) {
        BorderStroke(1.dp, semantic.danger.copy(alpha = 0.55f))
    } else {
        BorderStroke(1.dp, semantic.warning.copy(alpha = 0.45f))
    }

    SurfaceCard(border = cardBorder, contentSpacing = MythenSpacing.md) {
        Text(
            text = labels.unverified,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .focusRequester(focusRequester)
                .semantics { heading() }
                .focusable(),
        )

        Text(
            text = if (isIndonesian) {
                "Langkah ini memastikan Anda terhubung ke VPS asli (bukan server palsu). Belum ada password atau key yang dikirim."
            } else {
                "This check confirms you reached your real VPS (not an impostor). No password or key has been sent yet."
            },
            style = MaterialTheme.typography.bodySmall,
            color = semantic.subtleText,
        )

        if (savedPin != null) {
            Text(
                text = labels.replaceNote,
                style = MaterialTheme.typography.bodyMedium,
                color = semantic.subtleText,
            )
            PinCodeBlock(label = labels.savedPinLabel, pin = savedPin)
        }

        HorizontalDivider(color = semantic.borderSubtle)

        // Step 1: Run exact command on VPS console
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
        ) {
            StepBadge(1)
            Text(
                text = if (isIndonesian) "Jalankan perintah ini di konsol VPS" else "Run this command on your VPS console",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        CompactToggleChip(
            label = if (isIndonesian) {
                "Tambahkan sudo (jika Permission denied)"
            } else {
                "Add sudo (if Permission denied)"
            },
            selected = useSudo,
            onClick = {
                useSudo = !useSudo
                cmdCopied = false
            },
        )
        CodeBlock(
            text = command,
            scrollableHorizontally = true,
            trailingAction = {
                TextButton(
                    onClick = {
                        clipboard?.setPrimaryClip(
                            ClipData.newPlainText("SSH host key check", command),
                        )
                        cmdCopied = true
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Icon(
                        imageVector = if (cmdCopied) Icons.Rounded.CheckCircle else Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(
                        text = if (cmdCopied) {
                            if (isIndonesian) "Disalin" else "Copied"
                        } else {
                            if (isIndonesian) "Salin" else "Copy"
                        },
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            },
        )
        Text(
            text = if (isIndonesian) {
                "Bisa dijalankan oleh root, user dengan sudo, maupun user biasa tanpa sudo karena .pub adalah kunci publik. Aktifkan sudo di atas jika muncul Permission denied. Jika tidak punya sudo atau tidak punya akses shell (misalnya SFTP-only), cek lewat konsol/boot log penyedia VPS atau minta fingerprint ke admin server."
            } else {
                "Works for root, sudo, and regular users without sudo on standard servers because .pub is a public key. Turn on sudo above if you get Permission denied. If you have no sudo or no shell access (such as SFTP-only), check the VPS provider console/boot log or ask your server administrator."
            },
            style = MaterialTheme.typography.bodySmall,
            color = semantic.subtleText,
        )

        // Step 2: Compare fingerprint shown by server
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
        ) {
            StepBadge(2)
            Text(
                text = if (isIndonesian) "Cocokkan dengan sidik jari dari server" else "Compare with what the server sent",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        PinCodeBlock(label = labels.observedPinLabel, pin = observed)

        // Step 3: Paste SHA256 or entire ssh-keygen output line
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
        ) {
            StepBadge(3)
            Text(
                text = if (isIndonesian) "Tempel hasil dari konsol ke sini" else "Paste the console output here",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        OutlinedTextField(
            value = independent,
            onValueChange = { independent = it },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            maxLines = 4,
            textStyle = MythenMonospaceStyle.copy(color = MaterialTheme.colorScheme.onSurface),
            shape = RoundedCornerShape(MythenSpacing.controlRadius),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = semantic.borderSubtle,
                focusedContainerColor = semantic.surfaceCode,
                unfocusedContainerColor = semantic.surfaceCode,
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Done,
            ),
            label = {
                Text(
                    if (isIndonesian) "SHA256:... atau seluruh baris output" else "SHA256:... or full output line",
                )
            },
            placeholder = { Text("256 SHA256:... server-host ($algoLabel)") },
            supportingText = {
                Text(
                    if (isIndonesian) {
                        "Boleh tempel satu baris penuh hasil ssh-keygen -lf (komentar di ujung bebas), atau hanya bagian SHA256:... saja. Mythen mengambil SHA256 otomatis."
                    } else {
                        "Paste the full ssh-keygen -lf output line (trailing comment does not matter), or just SHA256:...; Mythen extracts SHA256 automatically."
                    },
                )
            },
            isError = mismatch,
        )

        if (matches) {
            StatusPill(
                text = if (isIndonesian) "Cocok dengan server. Siap disimpan." else "Matches server. Ready to save.",
                icon = Icons.Rounded.CheckCircle,
                tone = StatusTone.SUCCESS,
                politeLiveRegion = true,
            )
        } else if (mismatch) {
            StatusBanner(
                text = labels.problem(SshProblem.WRONG_PIN),
                icon = Icons.Rounded.ErrorOutline,
                tone = StatusTone.DANGER,
                politeLiveRegion = true,
            )
        } else if (missingFormat) {
            StatusBanner(
                text = if (isIndonesian) {
                    "Belum ditemukan format SHA256:... (43 karakter setelah SHA256:). Pastikan seluruh baris tersalin."
                } else {
                    "No SHA256:... fingerprint found yet (43 characters after SHA256:). Make sure the full line is copied."
                },
                icon = Icons.Rounded.Info,
                tone = StatusTone.WARNING,
                politeLiveRegion = true,
            )
        }

        PrimaryButton(
            text = if (savedPin == null) labels.trust else labels.replace,
            icon = Icons.Rounded.VerifiedUser,
            enabled = matches,
            onClick = {
                val verified = extracted ?: return@PrimaryButton
                independent = ""
                actions.verifyHostPin(id, verified)
            },
        )
    }

    SecondaryTonalButton(
        text = labels.probe,
        icon = Icons.Rounded.Sync,
        onClick = { actions.probeHost(id) },
    )

    LaunchedEffect(observed) {
        focusRequester.requestFocus()
    }
}

@Composable
private fun PinCodeBlock(label: String, pin: HostPin) {
    CodeBlock(
        label = label,
        text = "${pin.algorithm}\n${pin.fingerprint}",
        scrollableHorizontally = true,
    )
}

private val strictEcdsaPublicKeyPattern = Regex("^ecdsa-sha2-nistp256 [A-Za-z0-9+/=]+$")

private fun buildAuthorizedKeysCommand(publicKey: String): String? {
    val trimmed = publicKey.trim()
    if (!strictEcdsaPublicKeyPattern.matches(trimmed)) return null
    return "mkdir -p ~/.ssh && chmod 700 ~/.ssh && grep -qxF '$trimmed' ~/.ssh/authorized_keys 2>/dev/null || printf '%s\\n' '$trimmed' >> ~/.ssh/authorized_keys && chmod 600 ~/.ssh/authorized_keys"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignInSection(
    view: ProfileView,
    labels: SshLabels,
    actions: SshActions,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val context = LocalContext.current
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    val id = view.profile.id
    val savedKeyUri = view.profile.savedKeyUri
    val hasSavedKey = !savedKeyUri.isNullOrBlank()
    val hasDeviceKey = view.hasDeviceKey
    val hasQuickSignIn = hasSavedKey || hasDeviceKey

    var method by remember(id) {
        mutableStateOf(if (hasQuickSignIn) LoginMethod.QUICK else LoginMethod.DEVICE)
    }
    var showMethodSheet by remember(id) { mutableStateOf(false) }
    var quickShowPassphrase by remember(id) { mutableStateOf(false) }
    var showSavedPin by remember(id) { mutableStateOf(false) }
    var passphrase by remember(id) { mutableStateOf("") }
    var passphraseVisible by remember(id) { mutableStateOf(false) }
    var password by remember(id) { mutableStateOf("") }
    var passwordVisible by remember(id) { mutableStateOf(false) }

    LaunchedEffect(hasQuickSignIn) {
        if (!hasQuickSignIn && method == LoginMethod.QUICK) {
            method = LoginMethod.DEVICE
        }
    }

    OnPause {
        passphrase = ""
        password = ""
        passphraseVisible = false
        passwordVisible = false
        quickShowPassphrase = false
        showMethodSheet = false
    }

    val availableMethods = remember(hasQuickSignIn) {
        buildList {
            if (hasQuickSignIn) add(LoginMethod.QUICK)
            add(LoginMethod.DEVICE)
            add(LoginMethod.FILE)
            add(LoginMethod.PASSWORD)
        }
    }

    val selectMethod: (LoginMethod) -> Unit = { next ->
        if (next != method) {
            passphrase = ""
            password = ""
            passphraseVisible = false
            passwordVisible = false
            quickShowPassphrase = false
            method = next
        }
        showMethodSheet = false
    }

    AnimatedContent(
        targetState = method,
        transitionSpec = {
            (fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 16 })
                .togetherWith(fadeOut(tween(120)))
        },
        label = "sign-in-method",
    ) { activeMethod ->
        when (activeMethod) {
            LoginMethod.QUICK -> {
                val useSavedFile = hasSavedKey
                SurfaceCard(
                    contentPadding = PaddingValues(MythenSpacing.lg),
                    contentSpacing = MythenSpacing.md,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MythenSpacing.md),
                    ) {
                        Surface(
                            modifier = Modifier.size(40.dp),
                            shape = CircleShape,
                            color = semantic.accentContainer,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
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
                                text = labels.method(LoginMethod.QUICK),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.semantics { heading() },
                            )
                            Text(
                                text = labels.methodSubtitle(
                                    LoginMethod.QUICK,
                                    view.profile.savedKeyName,
                                    hasDeviceKey,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.subtleText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    val keyError = view.importedKeyError
                    if (useSavedFile && keyError != null && keyError != KeyBoundaryStatus.OK) {
                        StatusBanner(
                            text = labels.savedKeyUnavailable,
                            icon = Icons.Rounded.WarningAmber,
                            tone = StatusTone.DANGER,
                            politeLiveRegion = true,
                        )
                    }

                    if (useSavedFile) {
                        AnimatedVisibility(visible = quickShowPassphrase) {
                            SecretTextField(
                                value = passphrase,
                                onValueChange = { passphrase = it },
                                label = labels.passphraseOptional,
                                visible = passphraseVisible,
                                onToggleVisible = { passphraseVisible = !passphraseVisible },
                                showLabel = labels.showPassword,
                                hideLabel = labels.hidePassword,
                            )
                        }
                    }

                    PrimaryButton(
                        text = labels.connectButton,
                        onClick = {
                            if (useSavedFile) {
                                val chars = if (passphrase.isEmpty()) null else passphrase.toCharArray()
                                passphrase = ""
                                passphraseVisible = false
                                quickShowPassphrase = false
                                actions.connectImportedKey(id, chars)
                            } else {
                                actions.connectDeviceKey(id)
                            }
                        },
                    )

                    if (useSavedFile) {
                        QuietTextButton(
                            text = labels.quickEncryptedHint,
                            onClick = { quickShowPassphrase = !quickShowPassphrase },
                        )
                    }
                }
            }

            LoginMethod.DEVICE -> {
                var confirmDeleteKey by remember(id) { mutableStateOf(false) }
                var showRawPublicKey by remember(id) { mutableStateOf(false) }
                OnPause { confirmDeleteKey = false }

                SurfaceCard(
                    contentPadding = PaddingValues(MythenSpacing.lg),
                    contentSpacing = MythenSpacing.md,
                ) {
                    Text(
                        text = labels.method(LoginMethod.DEVICE),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = labels.deviceNote,
                        style = MaterialTheme.typography.bodyMedium,
                        color = semantic.subtleText,
                    )

                    val pubKey = view.devicePublicKey
                    if (view.hasDeviceKey && !pubKey.isNullOrBlank()) {
                        val enrollCommand = remember(pubKey) { buildAuthorizedKeysCommand(pubKey) }
                        var cmdCopied by remember(pubKey) { mutableStateOf(false) }

                        if (enrollCommand != null) {
                            CodeBlock(
                                label = labels.enrollCommandTitle,
                                text = enrollCommand,
                                scrollableHorizontally = true,
                                trailingAction = {
                                    TextButton(
                                        onClick = {
                                            clipboard?.setPrimaryClip(
                                                ClipData.newPlainText(
                                                    "SSH authorized_keys command",
                                                    enrollCommand,
                                                ),
                                            )
                                            cmdCopied = true
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (cmdCopied) Icons.Rounded.CheckCircle else Icons.Rounded.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text(
                                            text = if (cmdCopied) labels.copiedCommand else labels.copyCommand,
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                },
                            )
                            Text(
                                text = labels.enrollCommandHint(view.profile.target.account),
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.subtleText,
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(MythenSpacing.controlRadius))
                                .clickable(role = Role.Button) { showRawPublicKey = !showRawPublicKey }
                                .heightIn(min = MythenSpacing.minTouch)
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = labels.publicKeyOnlyTitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = semantic.subtleText,
                            )
                            Icon(
                                imageVector = if (showRawPublicKey) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = semantic.subtleText,
                            )
                        }

                        AnimatedVisibility(visible = showRawPublicKey) {
                            CodeBlock(
                                text = pubKey,
                                scrollableHorizontally = true,
                                trailingAction = {
                                    TextButton(
                                        onClick = { actions.copyDevicePublicKey(id) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text(
                                            text = if (view.copiedPublicKeyNotice) labels.copiedNotice else labels.copyPublicKey,
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                },
                            )
                        }

                        PrimaryButton(
                            text = labels.connectButton,
                            onClick = { actions.connectDeviceKey(id) },
                        )
                        DangerTextButton(
                            text = labels.deleteDeviceKey,
                            icon = Icons.Rounded.DeleteOutline,
                            onClick = { confirmDeleteKey = true },
                        )
                    } else {
                        PrimaryButton(
                            text = labels.generate,
                            icon = Icons.Rounded.Key,
                            onClick = { actions.generateDeviceKey(id) },
                        )
                    }
                }

                if (confirmDeleteKey) {
                    AlertDialog(
                        onDismissRequest = { confirmDeleteKey = false },
                        title = { Text(labels.deleteDeviceKey, style = MaterialTheme.typography.titleLarge) },
                        text = { Text(labels.removeNote, style = MaterialTheme.typography.bodyMedium) },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    confirmDeleteKey = false
                                    actions.deleteDeviceKey(id)
                                },
                            ) {
                                Text(
                                    text = labels.deleteDeviceKey,
                                    color = semantic.danger,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { confirmDeleteKey = false }) {
                                Text(labels.cancelButton, style = MaterialTheme.typography.labelLarge)
                            }
                        },
                    )
                }
            }

            LoginMethod.FILE -> {
                var rememberKeyFile by remember(id) { mutableStateOf(true) }
                val keyName = view.importedKeyName
                val hasImportedKey = !keyName.isNullOrBlank()
                val displayedKeyName = keyName ?: view.profile.savedKeyName

                SurfaceCard(
                    contentPadding = PaddingValues(MythenSpacing.lg),
                    contentSpacing = MythenSpacing.md,
                ) {
                    Text(
                        text = labels.method(LoginMethod.FILE),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = labels.file,
                        style = MaterialTheme.typography.bodyMedium,
                        color = semantic.subtleText,
                    )

                    SecondaryTonalButton(
                        text = if (hasImportedKey || hasSavedKey) labels.changeKeyFile else labels.pickKeyFile,
                        icon = Icons.Rounded.UploadFile,
                        onClick = { actions.requestPickKeyFile(id, rememberKeyFile) },
                    )

                    if (!displayedKeyName.isNullOrBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = semantic.success,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = displayedKeyName,
                                style = MythenMonospaceStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (hasSavedKey) {
                                TextButton(
                                    onClick = { actions.forgetSavedKey(id) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = labels.forgetSavedKey,
                                        color = semantic.danger,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(MythenSpacing.controlRadius))
                            .toggleable(
                                value = rememberKeyFile,
                                role = Role.Checkbox,
                                onValueChange = { rememberKeyFile = it },
                            )
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                    ) {
                        Checkbox(
                            checked = rememberKeyFile,
                            onCheckedChange = null,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = labels.rememberKeyFile,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = labels.rememberKeyFileHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.subtleText,
                            )
                        }
                    }

                    val keyError = view.importedKeyError
                    if (keyError != null && keyError != KeyBoundaryStatus.OK) {
                        StatusBanner(
                            text = labels.keyBoundaryError(keyError),
                            icon = Icons.Rounded.WarningAmber,
                            tone = StatusTone.DANGER,
                            politeLiveRegion = true,
                        )
                    }

                    SecretTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = labels.passphraseOptional,
                        visible = passphraseVisible,
                        onToggleVisible = { passphraseVisible = !passphraseVisible },
                        showLabel = labels.showPassword,
                        hideLabel = labels.hidePassword,
                    )

                    PrimaryButton(
                        text = labels.connectButton,
                        enabled = hasImportedKey || hasSavedKey,
                        onClick = {
                            val chars = if (passphrase.isEmpty()) null else passphrase.toCharArray()
                            passphrase = ""
                            passphraseVisible = false
                            actions.connectImportedKey(id, chars)
                        },
                    )
                }
            }

            LoginMethod.PASSWORD -> {
                SurfaceCard(
                    contentPadding = PaddingValues(MythenSpacing.lg),
                    contentSpacing = MythenSpacing.md,
                ) {
                    Text(
                        text = labels.method(LoginMethod.PASSWORD),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = labels.transient,
                        style = MaterialTheme.typography.bodyMedium,
                        color = semantic.subtleText,
                    )

                    SecretTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = labels.password,
                        visible = passwordVisible,
                        onToggleVisible = { passwordVisible = !passwordVisible },
                        showLabel = labels.showPassword,
                        hideLabel = labels.hidePassword,
                    )

                    PrimaryButton(
                        text = labels.connectButton,
                        enabled = password.isNotEmpty(),
                        onClick = {
                            val chars = password.toCharArray()
                            password = ""
                            passwordVisible = false
                            actions.connectPassword(id, chars)
                        },
                    )
                }
            }
        }
    }

    TextButton(
        onClick = { showMethodSheet = true },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp),
    ) {
        Text(
            text = labels.tryAnotherWay,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }

    Text(
        text = labels.noFallback,
        style = MaterialTheme.typography.bodySmall,
        color = semantic.subtleText,
        modifier = Modifier.padding(horizontal = MythenSpacing.xs),
    )

    view.profile.pin?.let { savedPin ->
        SurfaceCard(contentPadding = PaddingValues(horizontal = MythenSpacing.md, vertical = MythenSpacing.sm)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .clickable(role = Role.Button) { showSavedPin = !showSavedPin },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = labels.showSavedFingerprint,
                    style = MaterialTheme.typography.labelLarge,
                    color = semantic.subtleText,
                )
                Icon(
                    imageVector = if (showSavedPin) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = semantic.subtleText,
                )
            }
            AnimatedVisibility(visible = showSavedPin) {
                Box(modifier = Modifier.padding(top = MythenSpacing.xs)) {
                    PinCodeBlock(label = savedPin.algorithm, pin = savedPin)
                }
            }
        }
    }

    if (showMethodSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showMethodSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MythenSpacing.lg)
                    .padding(bottom = MythenSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
            ) {
                Text(
                    text = labels.chooseSignInMethod,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .padding(bottom = MythenSpacing.sm)
                        .semantics { heading() },
                )
                availableMethods.forEach { option ->
                    val isSelected = option == method
                    val optionIcon = when (option) {
                        LoginMethod.QUICK -> Icons.Rounded.Bolt
                        LoginMethod.DEVICE -> Icons.Rounded.Key
                        LoginMethod.FILE -> Icons.Rounded.UploadFile
                        LoginMethod.PASSWORD -> Icons.Rounded.Password
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .clip(RoundedCornerShape(MythenSpacing.controlRadius))
                            .clickable(role = Role.Button) { selectMethod(option) }
                            .padding(horizontal = MythenSpacing.sm, vertical = MythenSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MythenSpacing.md),
                    ) {
                        Surface(
                            modifier = Modifier.size(38.dp),
                            shape = CircleShape,
                            color = if (isSelected) semantic.accentContainer else semantic.neutralContainer,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = optionIcon,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else semantic.subtleText,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = labels.method(option),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = labels.methodSubtitle(
                                    option,
                                    view.profile.savedKeyName,
                                    hasDeviceKey,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.subtleText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SecretTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    visible: Boolean,
    onToggleVisible: () -> Unit,
    showLabel: String,
    hideLabel: String,
) {
    val semantic = MythenThemeDefaults.semanticColors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(MythenSpacing.controlRadius),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = semantic.borderSubtle,
            focusedContainerColor = semantic.surfaceCode,
            unfocusedContainerColor = semantic.surfaceCode,
        ),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
        ),
        trailingIcon = {
            IconButton(onClick = onToggleVisible) {
                Icon(
                    imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (visible) hideLabel else showLabel,
                    tint = semantic.subtleText,
                )
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectedHostSection(
    view: ProfileView,
    labels: SshLabels,
    actions: SshActions,
    onOpenTerminal: ((com.mythen.core.ssh.SshProfile) -> Unit)? = null,
    onOpenAiTools: ((com.mythen.core.ssh.SshProfile) -> Unit)? = null,
) {
    val semantic = MythenThemeDefaults.semanticColors
    val id = view.profile.id
    val expiresAt = view.pendingInspectionExpiresAtMs
    var nowMs by remember(expiresAt) { mutableLongStateOf(System.currentTimeMillis()) }
    var showInspectInfo by remember(id) { mutableStateOf(false) }

    LaunchedEffect(expiresAt) {
        if (expiresAt != null) {
            while (true) {
                val current = System.currentTimeMillis()
                nowMs = current
                if (current >= expiresAt) break
                delay(1000L)
            }
        }
    }

    val pendingActive = expiresAt != null && nowMs < expiresAt
    val pendingExpired = expiresAt != null && nowMs >= expiresAt
    val remainingSec = if (expiresAt != null && nowMs < expiresAt) {
        ((expiresAt - nowMs) / 1000L).coerceAtLeast(1L)
    } else {
        0L
    }

    // Connection summary header
    SurfaceCard(contentSpacing = MythenSpacing.md) {
        CodeBlock(
            text = view.profile.target.destination(),
            scrollableHorizontally = true,
        )
        if (onOpenTerminal != null) {
            PrimaryButton(
                text = if (labels.back == "Kembali") "Buka terminal" else "Open terminal",
                icon = Icons.Rounded.Terminal,
                onClick = { onOpenTerminal(view.profile) },
            )
        }
        if (onOpenAiTools != null) {
            SecondaryTonalButton(
                text = if (labels.back == "Kembali") "CLI AI & agen" else "AI CLI & agents",
                icon = Icons.Rounded.SmartToy,
                onClick = { onOpenAiTools(view.profile) },
            )
        }
        SecondaryTonalButton(
            text = labels.disconnectButton,
            icon = Icons.Rounded.LinkOff,
            onClick = { actions.disconnect(id) },
        )
    }

    // Inspection consent card
    SurfaceCard(
        border = if (pendingActive) BorderStroke(1.dp, semantic.warning.copy(alpha = 0.5f)) else null,
        contentSpacing = MythenSpacing.md,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = labels.inspectPreviewButton,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MythenSpacing.xs),
            ) {
                if (pendingActive) {
                    StatusPill(
                        text = "${remainingSec}s",
                        icon = Icons.Rounded.Schedule,
                        tone = StatusTone.WARNING,
                    )
                }
                IconButton(
                    onClick = { showInspectInfo = true },
                    modifier = Modifier.size(MythenSpacing.minTouch),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = labels.inspectInfo,
                        tint = semantic.subtleText,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        if (pendingActive) {
            PrimaryButton(
                text = labels.approveInspect,
                icon = Icons.Rounded.CheckCircle,
                onClick = { actions.approveInspection(id) },
            )
            SecondaryTonalButton(
                text = labels.declineInspect,
                onClick = { actions.declineInspection(id) },
            )
        } else {
            if (pendingExpired) {
                StatusPill(
                    text = labels.expired,
                    icon = Icons.Rounded.Schedule,
                    tone = StatusTone.WARNING,
                    politeLiveRegion = true,
                )
            }
            PrimaryButton(
                text = labels.inspectPreviewButton,
                icon = Icons.Rounded.VerifiedUser,
                onClick = { actions.requestInspectionPreview(id) },
            )
        }
    }

    if (showInspectInfo) {
        AlertDialog(
            onDismissRequest = { showInspectInfo = false },
            title = {
                Text(
                    text = labels.inspectPreviewButton,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(MythenSpacing.md)) {
                    Text(
                        text = labels.inspectNote,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = labels.inspectLimit,
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.subtleText,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showInspectInfo = false }) {
                    Text(
                        text = labels.close,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            },
        )
    }

    // Structured HostReport card
    view.report?.let { report ->
        HostReportCard(report = report, labels = labels)
    }

    // Concise lost-phone revocation guidance
    Text(
        text = labels.revocationHint,
        style = MaterialTheme.typography.bodySmall,
        color = semantic.subtleText,
        modifier = Modifier.padding(horizontal = MythenSpacing.xs),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HostReportCard(
    report: HostReport,
    labels: SshLabels,
) {
    SurfaceCard(contentSpacing = MythenSpacing.md) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = labels.report,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
        }

        StatusPill(
            text = if (report.guidedSupported) labels.guidedModeLabel else labels.manualModeLabel,
            icon = if (report.guidedSupported) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
            tone = if (report.guidedSupported) StatusTone.SUCCESS else StatusTone.WARNING,
        )

        SummaryRow(
            label = labels.os,
            value = listOf(report.os, report.version).filter { it.isNotBlank() }.joinToString(" "),
        )
        SummaryRow(
            label = labels.arch,
            value = report.arch,
            monospace = true,
        )
        SummaryRow(
            label = labels.account,
            value = report.account,
            monospace = true,
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
        ) {
            CapabilityChip(
                name = labels.capabilityShell,
                available = report.shellUsable,
                labels = labels,
            )
            CapabilityChip(
                name = labels.capabilityPackage,
                available = report.packageReadUsable,
                labels = labels,
            )
            CapabilityChip(
                name = labels.capabilitySftp,
                available = report.sftp,
                labels = labels,
            )
        }
    }
}

@Composable
private fun CapabilityChip(
    name: String,
    available: Boolean,
    labels: SshLabels,
) {
    StatusPill(
        text = "$name: ${if (available) labels.capabilityAvailable else labels.capabilityUnavailable}",
        icon = if (available) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
        tone = if (available) StatusTone.SUCCESS else StatusTone.WARNING,
    )
}
