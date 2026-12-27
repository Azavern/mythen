package com.mythen.android.recovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.mythen.android.ui.DangerTextButton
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
import com.mythen.core.recovery.BackupCategory
import com.mythen.core.recovery.MythenArchiveCodec
import com.mythen.core.recovery.CleanupCommitStatus
import com.mythen.core.recovery.RestoreCommitResult
import com.mythen.core.recovery.RestoreConflictPolicy

/**
 * UI-12 embeddable section for personal Chat retention limits and cleanup consent.
 * Avoids nested SurfaceCards; uses flat sections separated by subtle dividers.
 */
@Composable
fun RetentionCleanupSection(
    state: RecoveryUiState,
    isIndonesian: Boolean,
    onSelectStore: (String) -> Unit,
    onAgeDraftChanged: (Boolean, String) -> Unit,
    onSizeDraftChanged: (Boolean, String) -> Unit,
    onApplyLimits: () -> Unit,
    onToggleAutoCleanup: (Boolean) -> Unit,
    onRunAutoCleanup: () -> Unit = {},
    onPreviewCleanup: () -> Unit,
    onConfirmCleanup: () -> Unit,
    onCancelPreview: () -> Unit,
    storeDisplayNames: Map<String, String> = emptyMap(),
    modifier: Modifier = Modifier,
) {
    val labels = remember(isIndonesian) { RecoveryLabels(isIndonesian) }
    val semantic = MythenThemeDefaults.semanticColors
    fun friendlyStoreName(storeId: String): String =
        storeDisplayNames[storeId] ?: when {
            storeId == "device-store" -> if (isIndonesian) "Perangkat ini" else "This device"
            storeId.startsWith("vps:") -> if (isIndonesian) "Riwayat VPS" else "VPS history"
            else -> storeId
        }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MythenSpacing.md),
    ) {
        SectionHeading(title = labels.retentionHeading)

        SurfaceCard {
            Text(
                text = labels.retentionIntro,
                style = MaterialTheme.typography.bodyMedium,
                color = semantic.subtleText,
            )

            if (state.availableStores.size > 1) {
                SegmentedChipRow(
                    options = state.availableStores.map { SegmentedOption(it, friendlyStoreName(it)) },
                    selected = state.selectedStoreId,
                    onSelect = onSelectStore,
                )
            } else {
                SummaryRow(label = labels.storeLabel, value = friendlyStoreName(state.selectedStoreId))
            }

            StatusPill(
                text = if (state.hostConnected) labels.hostOnlinePill else labels.hostOfflinePill,
                icon = if (state.hostConnected) Icons.Rounded.CheckCircle else Icons.Rounded.CloudOff,
                tone = if (state.hostConnected) StatusTone.SUCCESS else StatusTone.WARNING,
                politeLiveRegion = true,
            )

            HorizontalDivider(color = semantic.borderSubtle)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = labels.ageLimitLabel,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = state.ageLimitEnabled,
                    onCheckedChange = { onAgeDraftChanged(it, state.ageDaysInput) },
                )
            }
            if (state.ageLimitEnabled) {
                OutlinedTextField(
                    value = state.ageDaysInput,
                    onValueChange = { onAgeDraftChanged(true, it) },
                    label = { Text(labels.ageLimitHint) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = labels.sizeLimitLabel,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = state.sizeLimitEnabled,
                    onCheckedChange = { onSizeDraftChanged(it, state.sizeMbInput) },
                )
            }
            if (state.sizeLimitEnabled) {
                OutlinedTextField(
                    value = state.sizeMbInput,
                    onValueChange = { onSizeDraftChanged(true, it) },
                    label = { Text(labels.sizeLimitHint) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (state.policy.maxAgeDays == null && state.policy.maxTotalBytes == null) {
                StatusBanner(
                    text = labels.limitsOffSummary,
                    icon = Icons.Rounded.Security,
                    tone = StatusTone.NEUTRAL,
                )
            }

            if (state.retentionErrorKey != null) {
                StatusBanner(
                    text = labels.retentionErrorText(state.retentionErrorKey),
                    icon = Icons.Rounded.ErrorOutline,
                    tone = StatusTone.DANGER,
                    politeLiveRegion = true,
                )
            }

            SecondaryTonalButton(
                text = labels.saveLimits,
                onClick = onApplyLimits,
            )

            HorizontalDivider(color = semantic.borderSubtle)

            Text(
                text = labels.cleanupModeLabel,
                style = MaterialTheme.typography.labelLarge,
                color = semantic.subtleText,
            )
            SegmentedChipRow(
                options = listOf(
                    SegmentedOption(false, labels.askEveryTime),
                    SegmentedOption(true, labels.automaticCleanup),
                ),
                selected = state.autoGrantActive,
                onSelect = onToggleAutoCleanup,
            )
            if (state.autoGrantActive) {
                StatusBanner(
                    text = labels.autoCleanupWarning,
                    icon = Icons.Rounded.WarningAmber,
                    tone = StatusTone.WARNING,
                )
                SecondaryTonalButton(
                    text = labels.runAutoCleanupNow,
                    onClick = onRunAutoCleanup,
                    icon = Icons.Rounded.DeleteSweep,
                )
                DangerTextButton(
                    text = labels.revokeAutoNow,
                    onClick = { onToggleAutoCleanup(false) },
                )
            }

            PrimaryButton(
                text = labels.previewCleanup,
                onClick = onPreviewCleanup,
                icon = Icons.Rounded.DeleteSweep,
            )
        }

        val preview = state.cleanupPreview
        if (preview != null) {
            SurfaceCard {
                Text(
                    text = labels.previewTitle,
                    style = MaterialTheme.typography.titleMedium,
                )
                if (preview.estimateStale || preview.uncertaintyReason != null) {
                    val reasonText = preview.uncertaintyReason?.let { labels.rejectionReasonText(it) } ?: labels.hostOfflinePill
                    StatusBanner(
                        text = reasonText,
                        icon = Icons.Rounded.WarningAmber,
                        tone = StatusTone.WARNING,
                        politeLiveRegion = true,
                    )
                }
                SummaryRow(
                    label = labels.selectedChatsCount,
                    value = preview.selected.size.toString(),
                )
                SummaryRow(
                    label = labels.totalUsage,
                    value = labels.formatMb(preview.totalBytesInScope),
                )
                SummaryRow(
                    label = labels.recoverableSpace,
                    value = labels.formatMb(preview.recoverableBytes),
                )
                SummaryRow(
                    label = labels.projectedRemaining,
                    value = labels.formatMb(preview.projectedRemainingBytes),
                )
                if (preview.unresolvedExcessBytes > 0L) {
                    SummaryRow(
                        label = labels.unresolvedExcess,
                        value = labels.formatMb(preview.unresolvedExcessBytes),
                        valueColor = semantic.warning,
                    )
                }
                if (preview.selected.isEmpty()) {
                    Text(
                        text = labels.noEligibleChats,
                        style = MaterialTheme.typography.bodyMedium,
                        color = semantic.subtleText,
                    )
                } else {
                    PrimaryButton(
                        text = labels.confirmDeleteBatch,
                        onClick = onConfirmCleanup,
                        enabled = !preview.estimateStale && preview.uncertaintyReason == null,
                    )
                }
                QuietTextButton(
                    text = labels.cancel,
                    onClick = onCancelPreview,
                )
            }
        }

        val lastResult = state.lastCleanupResult
        if (lastResult != null) {
            SurfaceCard {
                Text(
                    text = labels.lastResultHeading,
                    style = MaterialTheme.typography.titleMedium,
                )
                StatusBanner(
                    text = labels.cleanupStatusText(lastResult.status),
                    icon = if (lastResult.status == CleanupCommitStatus.COMMITTED) {
                        Icons.Rounded.CheckCircle
                    } else {
                        Icons.Rounded.WarningAmber
                    },
                    tone = when (lastResult.status) {
                        CleanupCommitStatus.COMMITTED,
                        CleanupCommitStatus.NO_ELIGIBLE,
                        -> StatusTone.SUCCESS
                        CleanupCommitStatus.PARTIAL_REVOKED,
                        CleanupCommitStatus.PARTIAL_INTERRUPTED,
                        -> StatusTone.WARNING
                        else -> StatusTone.DANGER
                    },
                    politeLiveRegion = true,
                )
                SummaryRow(label = labels.confirmedLabel, value = lastResult.confirmedCount.toString())
                SummaryRow(label = labels.retainedLabel, value = lastResult.retainedCount.toString())
                SummaryRow(label = labels.unknownLabel, value = lastResult.unknownCount.toString())
            }
        }
    }
}

/**
 * UI-15 full screen for selective encrypted personal backups and safe restore.
 * Collect the passphrase only after the system picker returns.
 */
@Composable
internal fun ArchivePasswordDialog(
    isIndonesian: Boolean,
    exporting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (CharArray) -> Unit,
) {
    val labels = remember(isIndonesian) { RecoveryLabels(isIndonesian) }
    var input by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exporting) labels.exportButton else labels.openArchiveButton) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
            ) {
                OutlinedTextField(
                    value = input, onValueChange = { input = it },
                    label = { Text(labels.passphraseLabel) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                )
                if (exporting) {
                    OutlinedTextField(
                        value = repeat, onValueChange = { repeat = it },
                        label = { Text(if (isIndonesian) "Ulangi frasa sandi" else "Repeat passphrase") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                    )
                    val min = MythenArchiveCodec.MIN_PASSPHRASE_LENGTH
                    Text(if (isIndonesian) "Minimal $min karakter." else "At least $min characters.")
                    Text(labels.passphraseLostWarning, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(
                enabled = input.isNotEmpty() && (!exporting ||
                    (repeat == input && input.length >= MythenArchiveCodec.MIN_PASSPHRASE_LENGTH)),
                onClick = {
                    val chars = input.toCharArray()
                    input = ""
                    repeat = ""
                    onConfirm(chars)
                },
            ) { Text(if (isIndonesian) "Lanjutkan" else "Continue") }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text(if (isIndonesian) "Batal" else "Cancel")
            }
        },
    )
}

@Composable
fun BackupRestoreScreen(
    state: RecoveryUiState,
    isIndonesian: Boolean,
    onBack: () -> Unit,
    onToggleExportCategory: (BackupCategory) -> Unit,
    onRequestExportSaf: () -> Unit,
    onSelectConflictPolicy: (RestoreConflictPolicy) -> Unit,
    onRequestImportSaf: () -> Unit,
    onToggleRestoreCategory: (BackupCategory) -> Unit,
    onConfirmRestore: () -> Unit,
    onCancelRestore: () -> Unit,
) {
    val labels = remember(isIndonesian) { RecoveryLabels(isIndonesian) }
    val semantic = MythenThemeDefaults.semanticColors
    var showSecurityInfo by remember { mutableStateOf(false) }

    if (showSecurityInfo) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showSecurityInfo = false },
            title = {
                Text(if (isIndonesian) "Enkripsi & pengecualian" else "Encryption & exclusions")
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                ) {
                    Text(labels.createBackupIntro, style = MaterialTheme.typography.bodyMedium)
                    Text(labels.excludedSummaryNote, style = MaterialTheme.typography.bodySmall, color = semantic.subtleText)
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { showSecurityInfo = false }) {
                    Text(if (isIndonesian) "Tutup" else "Close")
                }
            },
        )
    }

    MythenScaffold(
        title = labels.backupScreenTitle,
        onBack = onBack,
        backLabel = labels.back,
        showDivider = true,
    ) {
        if (state.backupErrorKey != null) {
            val message = state.lastArchiveError?.let { labels.archiveErrorText(it) }
                ?: state.backupErrorKey
            StatusBanner(
                text = message,
                icon = Icons.Rounded.ErrorOutline,
                tone = StatusTone.DANGER,
                politeLiveRegion = true,
            )
        }
        if (state.partialFileMayExist) {
            StatusBanner(
                text = labels.partialFileWarning,
                icon = Icons.Rounded.WarningAmber,
                tone = StatusTone.WARNING,
                politeLiveRegion = true,
            )
        }
        if (state.backupStatusKey == "export_success") {
            StatusBanner(
                text = labels.exportSuccessNote,
                icon = Icons.Rounded.CheckCircle,
                tone = StatusTone.SUCCESS,
                politeLiveRegion = true,
            )
        }
        if (state.lastRestoreResult != null) {
            val isCommitted = state.lastRestoreResult is RestoreCommitResult.Committed
            StatusBanner(
                text = if (isCommitted) labels.restoreSuccessNote else labels.restoreCancelledNote,
                icon = if (isCommitted) Icons.Rounded.CheckCircle else Icons.Rounded.Security,
                tone = if (isCommitted) StatusTone.SUCCESS else StatusTone.NEUTRAL,
                politeLiveRegion = true,
            )
        }

        // Section 1: Create encrypted backup
        SurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = labels.createBackupHeading,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                androidx.compose.material3.IconButton(onClick = { showSecurityInfo = true }) {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = if (isIndonesian) "Enkripsi dan pengecualian" else "Encryption and exclusions",
                        tint = semantic.subtleText,
                    )
                }
            }
            Text(
                text = if (isIndonesian) {
                    "Dienkripsi di perangkat tanpa menyertakan kunci, pin host, atau kredensial."
                } else {
                    "Encrypted on device. Keys, host pins, and credentials are never included."
                },
                style = MaterialTheme.typography.bodySmall,
                color = semantic.subtleText,
            )
            Text(
                text = labels.categoryLabel,
                style = MaterialTheme.typography.labelLarge,
                color = semantic.subtleText,
            )
            BackupCategory.entries.forEach { category ->
                val checked = category in state.selectedExportCategories
                val countText = when (category) {
                    BackupCategory.SETTINGS -> if (state.hasSettingsToExport) "1" else "0"
                    BackupCategory.SSH_PROFILES -> state.activeStoreProfilesCount.toString()
                    BackupCategory.DEVICE_CHATS -> state.exportChats.size.toString()
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                ) {
                    Checkbox(
                        checked = checked,
                        enabled = !state.busy,
                        onCheckedChange = { onToggleExportCategory(category) },
                    )
                    Text(
                        text = "${labels.categoryTitle(category)} ($countText)",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Text(
                text = labels.localChatsUncheckedNote,
                style = MaterialTheme.typography.bodySmall,
                color = semantic.subtleText,
            )
            if (BackupCategory.DEVICE_CHATS in state.selectedExportCategories) {
                StatusBanner(
                    text = labels.sensitiveTextWarning,
                    icon = Icons.Rounded.WarningAmber,
                    tone = StatusTone.WARNING,
                    politeLiveRegion = true,
                )
            }
            if (state.selectedExportCategories.isEmpty()) {
                Text(
                    text = labels.restoreEmptyHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.warning,
                )
            }
            PrimaryButton(
                text = if (state.busy) labels.exportingText else labels.exportButton,
                enabled = state.selectedExportCategories.isNotEmpty() && !state.busy,
                loading = state.busy && state.backupStatusKey == "export_in_progress",
                icon = Icons.Rounded.Lock,
                onClick = onRequestExportSaf,
            )
        }

        // Section 2: Open and validate encrypted backup
        SurfaceCard {
            Text(
                text = labels.restoreHeading,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = labels.restoreIntro,
                style = MaterialTheme.typography.bodyMedium,
                color = semantic.subtleText,
            )
            Text(
                text = labels.conflictPolicyLabel,
                style = MaterialTheme.typography.labelLarge,
                color = semantic.subtleText,
            )
            SegmentedChipRow(
                options = RestoreConflictPolicy.entries.map {
                    SegmentedOption(it, labels.conflictPolicyTitle(it))
                },
                selected = state.conflictPolicy,
                enabled = !state.busy,
                onSelect = onSelectConflictPolicy,
            )
            SecondaryTonalButton(
                text = if (state.busy) labels.validatingText else labels.openArchiveButton,
                enabled = !state.busy,
                icon = Icons.Rounded.Restore,
                onClick = onRequestImportSaf,
            )
        }

        // Section 3: Restore preview before atomic commit
        val preview = state.restorePreview
        if (preview != null) {
            SurfaceCard {
                Text(
                    text = labels.reviewRestoreTitle,
                    style = MaterialTheme.typography.titleMedium,
                )
                SummaryRow(
                    label = labels.restoreCountsLabel,
                    value = if (isIndonesian) {
                        "Pengaturan: ${preview.manifest.settingsCount} · VPS: ${preview.manifest.sshProfilesCount} · Chat: ${preview.manifest.deviceChatsCount}"
                    } else {
                        "Settings: ${preview.manifest.settingsCount} · VPS: ${preview.manifest.sshProfilesCount} · Chats: ${preview.manifest.deviceChatsCount}"
                    },
                )
                preview.manifest.selectedCategories.forEach { category ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MythenSpacing.sm),
                    ) {
                        Checkbox(
                            checked = category in state.restoreRequestedCategories,
                            onCheckedChange = { onToggleRestoreCategory(category) },
                        )
                        Text(
                            text = labels.categoryTitle(category),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (preview.manifest.excludedSummary.isNotEmpty()) {
                    SummaryRow(
                        label = labels.restoreExclusionsLabel,
                        value = preview.manifest.excludedSummary.joinToString(", ") { labels.exclusionLabel(it) },
                    )
                }
                if (preview.strippedForbiddenFields.isNotEmpty()) {
                    SummaryRow(
                        label = labels.strippedFieldsLabel,
                        value = preview.strippedForbiddenFields.joinToString(", "),
                        monospace = true,
                        valueColor = semantic.warning,
                    )
                }
                if (preview.conflicts.isNotEmpty()) {
                    SummaryRow(
                        label = labels.collisionsLabel,
                        value = preview.conflicts.joinToString("; ") { "${it.label} (${labels.conflictResolutionLabel(it.resolution)})" },
                    )
                }
                StatusBanner(
                    text = labels.safetyGuaranteeNote,
                    icon = Icons.Rounded.Security,
                    tone = StatusTone.ACCENT,
                )
                PrimaryButton(
                    text = labels.confirmRestore,
                    enabled = state.restoreRequestedCategories.isNotEmpty(),
                    onClick = onConfirmRestore,
                )
                QuietTextButton(
                    text = labels.cancel,
                    onClick = onCancelRestore,
                )
            }
        }
    }
}
