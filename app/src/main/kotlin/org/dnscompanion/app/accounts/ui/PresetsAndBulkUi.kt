// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.BulkExecutionSummary
import org.dnscompanion.app.accounts.domain.BulkTargetPreflight
import org.dnscompanion.app.accounts.domain.BulkTargetStatus
import org.dnscompanion.app.accounts.domain.MAX_BACKUP_BYTES
import org.dnscompanion.app.accounts.domain.MutationStepStatus
import org.dnscompanion.app.accounts.domain.PlannedPresetOperation
import org.dnscompanion.app.accounts.domain.PresetImportResult
import org.dnscompanion.app.accounts.domain.PresetManifest
import org.dnscompanion.app.accounts.domain.PresetOperation
import org.dnscompanion.app.accounts.domain.PresetPreview
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.RestorationOutcome
import org.dnscompanion.app.ui.DashboardSectionCard
import org.dnscompanion.app.ui.FullScreenToolSurface
import org.dnscompanion.app.ui.StatusPill

@Composable
internal fun PresetsDialog(
    presets: List<PresetManifest>,
    canEdit: Boolean,
    busy: Boolean,
    outcome: RestorationOutcome?,
    onPreview: (PresetManifest) -> PresetPreview,
    onExportJson: (PresetManifest) -> String,
    onImportJson: (String) -> PresetImportResult,
    onApply: (PresetPreview, Set<Int>) -> Unit,
    onDismiss: () -> Unit,
    operationError: AccountError? = null,
    fullScreen: Boolean = false,
    profileLabel: String? = null,
    accountLabel: String? = null,
) {
    val context = LocalContext.current
    var selectedManifest by remember { mutableStateOf<PresetManifest?>(null) }
    var preview by remember { mutableStateOf<PresetPreview?>(null) }
    var selectedIndices by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var strippedSecrets by remember { mutableStateOf<List<String>>(emptyList()) }
    var localError by remember { mutableStateOf<AccountError?>(null) }
    var exportedNotice by remember { mutableStateOf(false) }
    val reviewPosition = remember { BringIntoViewRequester() }

    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            val manifest = selectedManifest
            if (uri != null && manifest != null) {
                try {
                    val json = onExportJson(manifest)
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.encodeToByteArray())
                    }
                    exportedNotice = true
                    localError = null
                } catch (_: Exception) {
                    localError = AccountError.LOCAL_STORAGE
                }
            }
        }
    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                try {
                    val raw =
                        context.contentResolver
                            .openInputStream(uri)
                            ?.let { stream -> readBoundedUtf8(stream, MAX_BACKUP_BYTES) }
                            ?: throw AccountFailure(AccountError.LOCAL_STORAGE)
                    val imported = onImportJson(raw)
                    val computed = onPreview(imported.manifest)
                    selectedManifest = imported.manifest
                    preview = computed
                    selectedIndices = computed.planned.map { it.index }.toSet()
                    strippedSecrets = imported.strippedSecretKeys
                    localError = null
                } catch (failure: AccountFailure) {
                    localError = failure.error
                } catch (_: Exception) {
                    localError = AccountError.LOCAL_STORAGE
                }
            }
        }

    val body: @Composable () -> Unit = {
        Column(
            modifier =
                if (fullScreen) {
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)
                } else {
                    Modifier.verticalScroll(rememberScrollState())
                },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilledTonalButton(onClick = { importLauncher.launch(arrayOf("application/json")) }, enabled = !busy) {
                Text(stringResource(R.string.presets_import))
            }
            presets.forEach { preset ->
                DashboardSectionCard(contentPadding = 14.dp) {
                    Text(preset.title, style = MaterialTheme.typography.titleMedium)
                    StatusPill(
                        text = stringResource(R.string.presets_variant_revision, preset.variant, preset.revision),
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    val source = preset.source
                    if (source.author != null && source.commit != null) {
                        PresetLink(
                            stringResource(R.string.presets_source_revision, source.author, source.commit.take(8)),
                            source.url,
                        )
                    }
                    preset.source.license?.let { license ->
                        PresetLink(stringResource(R.string.presets_license, license), source.licenseUrl)
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilledTonalButton(
                            onClick = {
                                val computed = onPreview(preset)
                                selectedManifest = preset
                                preview = computed
                                selectedIndices = computed.planned.map { it.index }.toSet()
                                strippedSecrets = emptyList()
                                exportedNotice = false
                            },
                            enabled = !busy,
                        ) {
                            Text(stringResource(R.string.snapshots_restore_preview))
                        }
                        OutlinedButton(
                            onClick = {
                                selectedManifest = preset
                                exportLauncher.launch("${preset.id}.json")
                            },
                            enabled = !busy,
                        ) {
                            Text(stringResource(R.string.presets_export))
                        }
                    }
                }
            }
            if (exportedNotice) {
                Text(stringResource(R.string.presets_exported))
            }
            val err = localError ?: operationError
            if (err != null) {
                AccountErrorText(err)
            }
            if (strippedSecrets.isNotEmpty()) {
                Text(
                    stringResource(R.string.snapshots_stripped_secrets, strippedSecrets.joinToString(", ")),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            val currentPreview = preview
            if (currentPreview != null) {
                Text(
                    currentPreview.manifest.title,
                    modifier = Modifier.bringIntoViewRequester(reviewPosition),
                    style = MaterialTheme.typography.titleMedium,
                )
                LaunchedEffect(currentPreview) {
                    if (fullScreen) reviewPosition.bringIntoView()
                }
                if (profileLabel != null && accountLabel != null) {
                    Text(stringResource(R.string.presets_review_target, profileLabel, accountLabel))
                }
                val matches = currentPreview.skipped.count { it.alreadyMatches }
                Text(
                    stringResource(
                        R.string.presets_review_summary,
                        currentPreview.planned.size,
                        matches,
                        currentPreview.skipped.size - matches,
                    ),
                )
                currentPreview.highRiskReasons.forEach { reason ->
                    Text(reason, color = MaterialTheme.colorScheme.error)
                }
                Text(
                    stringResource(R.string.presets_planned_count, currentPreview.planned.size),
                    style = MaterialTheme.typography.titleSmall,
                )
                if (currentPreview.planned.isEmpty()) {
                    Text(stringResource(R.string.presets_no_changes))
                } else {
                    DashboardSectionCard(contentPadding = 12.dp) {
                        currentPreview.planned.forEachIndexed { index, step ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Checkbox(
                                    checked = step.index in selectedIndices,
                                    onCheckedChange = { checked ->
                                        selectedIndices =
                                            if (checked) {
                                                selectedIndices + step.index
                                            } else {
                                                selectedIndices - step.index
                                            }
                                    },
                                    enabled = canEdit && !busy,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    StatusPill(
                                        text = stringResource(R.string.diff_badge_planned),
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    PresetChangeText(step)
                                }
                            }
                            if (index < currentPreview.planned.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            }
                        }
                    }
                }
                if (currentPreview.skipped.isNotEmpty()) {
                    Text(
                        stringResource(R.string.presets_skipped_heading, currentPreview.skipped.size),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    DashboardSectionCard(contentPadding = 12.dp) {
                        currentPreview.skipped.forEachIndexed { index, skipped ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                val badge =
                                    if (skipped.alreadyMatches) {
                                        R.string.presets_review_already_matches
                                    } else {
                                        R.string.diff_badge_skipped
                                    }
                                StatusPill(
                                    text = stringResource(badge),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    "${skipped.description} — ${skipped.reason}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (index < currentPreview.skipped.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            }
                        }
                    }
                }
                if (canEdit && selectedIndices.isNotEmpty()) {
                    FilledTonalButton(
                        onClick = { onApply(currentPreview, selectedIndices) },
                        enabled = !busy,
                    ) {
                        Text(stringResource(R.string.presets_apply_confirm))
                    }
                }
            }
            if (outcome != null) {
                outcome.steps.forEach { step ->
                    val statusLabel =
                        stringResource(
                            when (step.status) {
                                MutationStepStatus.VERIFIED -> R.string.snapshots_step_verified
                                MutationStepStatus.UNVERIFIED -> R.string.snapshots_step_unverified
                                MutationStepStatus.FAILED -> R.string.snapshots_step_failed
                            },
                        )
                    Text(stringResource(R.string.snapshots_restore_step, step.label, statusLabel))
                }
            }
        }
    }
    if (fullScreen) {
        FullScreenToolSurface(titleRes = R.string.presets_title, onDismiss = onDismiss, busy = busy) { body() }
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.presets_title)) },
            text = body,
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = onDismiss, enabled = !busy) {
                    Text(stringResource(R.string.close_profile_action))
                }
            },
        )
    }
}

@Composable
private fun PresetLink(
    label: String,
    url: String?,
) {
    val color = MaterialTheme.colorScheme.primary
    val text =
        buildAnnotatedString {
            if (url == null) {
                append(label)
            } else {
                val styles = TextLinkStyles(style = SpanStyle(color = color, textDecoration = TextDecoration.Underline))
                withLink(LinkAnnotation.Url(url, styles)) { append(label) }
            }
        }
    Text(text, style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun BulkEditDialog(
    profiles: List<ProfileRef>,
    presets: List<PresetManifest>,
    preflight: List<BulkTargetPreflight>?,
    summary: BulkExecutionSummary?,
    busy: Boolean,
    onPreflight: (List<ProfileRef>, PresetManifest) -> Unit,
    onExecute: (List<ProfileRef>, PresetManifest) -> Unit,
    onDismiss: () -> Unit,
    operationError: AccountError? = null,
    fullScreen: Boolean = false,
    accountLabel: String? = null,
) {
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedPreset by remember { mutableStateOf(presets.firstOrNull()) }
    val chosenProfiles = profiles.filter { it.scope.profileId.value in selectedIds }
    val reviewed =
        preflight?.takeIf { entries ->
            entries.map { it.profile.scope }.toSet() == chosenProfiles.map { it.scope }.toSet() &&
                entries.all { it.preview == null || it.preview.manifest == selectedPreset }
        }

    val body: @Composable () -> Unit = {
        Column(
            modifier =
                if (fullScreen) {
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)
                } else {
                    Modifier.verticalScroll(rememberScrollState())
                },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DashboardSectionCard(
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                contentPadding = 12.dp,
            ) {
                Text(
                    stringResource(R.string.bulk_no_rollback_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            if (operationError != null) {
                DashboardSectionCard(contentPadding = 12.dp) {
                    AccountErrorText(operationError)
                }
            }
            DashboardSectionCard(contentPadding = 12.dp) {
                Text(stringResource(R.string.bulk_select_targets), style = MaterialTheme.typography.titleSmall)
                profiles.forEachIndexed { index, profile ->
                    val id = profile.scope.profileId.value
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = id in selectedIds,
                            onCheckedChange = { checked ->
                                selectedIds = if (checked) selectedIds + id else selectedIds - id
                            },
                            enabled = !busy,
                        )
                        Column {
                            Text(profile.name ?: stringResource(R.string.unnamed_profile), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                stringResource(R.string.profile_details, stringResource(profile.role.label()), id),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (index < profiles.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    }
                }
            }
            DashboardSectionCard(contentPadding = 12.dp) {
                Text(stringResource(R.string.bulk_select_preset), style = MaterialTheme.typography.titleSmall)
                presets.forEachIndexed { index, preset ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selectedPreset?.id == preset.id,
                            onClick = { selectedPreset = preset },
                            enabled = !busy,
                        )
                        Text(preset.title, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (index < presets.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    }
                }
            }
            val preset = selectedPreset
            if (preset != null && chosenProfiles.isNotEmpty()) {
                FilledTonalButton(onClick = { onPreflight(chosenProfiles, preset) }, enabled = !busy) {
                    Text(stringResource(R.string.bulk_preflight))
                }
            }
            if (reviewed != null) {
                DashboardSectionCard(contentPadding = 12.dp) {
                    reviewed.forEachIndexed { index, entry ->
                        val name = entry.profile.name ?: entry.profile.scope.profileId.value
                        val preview = entry.preview
                        var showDetails by remember(reviewed, entry.profile.scope) { mutableStateOf(false) }
                        val badgeText =
                            if (entry.canApply) {
                                stringResource(R.string.presets_planned_count, entry.preview?.planned?.size ?: 0)
                            } else {
                                stringResource(R.string.bulk_status_skipped)
                            }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    accountLabel?.let { stringResource(R.string.presets_review_target, name, it) } ?: name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                StatusPill(
                                    text = badgeText,
                                    containerColor =
                                        if (entry.canApply) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                    contentColor =
                                        if (entry.canApply) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                )
                            }
                            if (!entry.canApply && !entry.skipReason.isNullOrBlank()) {
                                Text(
                                    entry.skipReason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (preview != null) {
                                val matches = preview.skipped.count { it.alreadyMatches }
                                Text(
                                    stringResource(
                                        R.string.presets_review_summary,
                                        preview.planned.size,
                                        matches,
                                        preview.skipped.size - matches,
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                TextButton(onClick = { showDetails = !showDetails }) {
                                    Text(stringResource(if (showDetails) R.string.bulk_hide_review else R.string.bulk_show_review))
                                }
                                if (showDetails) {
                                    preview.highRiskReasons.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
                                    preview.planned.forEach { PresetChangeText(it) }
                                    preview.skipped.forEach {
                                        Text("${it.description} — ${it.reason}", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                        if (index < reviewed.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                    }
                }
                if (preset != null && summary == null && reviewed.any { it.canApply }) {
                    FilledTonalButton(onClick = { onExecute(chosenProfiles, preset) }, enabled = !busy) {
                        Text(stringResource(R.string.bulk_apply_confirm))
                    }
                }
            }
            if (summary != null) {
                DashboardSectionCard(contentPadding = 12.dp) {
                    summary.outcomes.forEachIndexed { index, outcome ->
                        val (statusRes, container, content) =
                            when (outcome.status) {
                                BulkTargetStatus.VERIFIED ->
                                    Triple(
                                        R.string.bulk_status_verified,
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                BulkTargetStatus.PARTIAL ->
                                    Triple(
                                        R.string.bulk_status_partial,
                                        MaterialTheme.colorScheme.tertiaryContainer,
                                        MaterialTheme.colorScheme.onTertiaryContainer,
                                    )
                                BulkTargetStatus.SKIPPED ->
                                    Triple(
                                        R.string.bulk_status_skipped,
                                        MaterialTheme.colorScheme.surfaceContainerHigh,
                                        MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                BulkTargetStatus.FAILED ->
                                    Triple(
                                        R.string.bulk_status_failed,
                                        MaterialTheme.colorScheme.errorContainer,
                                        MaterialTheme.colorScheme.onErrorContainer,
                                    )
                            }
                        val name = outcome.profileName ?: outcome.scope.profileId.value
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            StatusPill(
                                text = stringResource(statusRes),
                                containerColor = container,
                                contentColor = content,
                            )
                        }
                        if (index < summary.outcomes.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                    }
                }
            }
        }
    }
    if (fullScreen) {
        FullScreenToolSurface(titleRes = R.string.bulk_title, onDismiss = onDismiss, busy = busy) { body() }
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.bulk_title)) },
            text = body,
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = onDismiss, enabled = !busy) {
                    Text(stringResource(R.string.close_profile_action))
                }
            },
        )
    }
}

@Composable
private fun PresetChangeText(step: PlannedPresetOperation) {
    val operation = step.operation
    if (operation is PresetOperation.SetBoolean) {
        Text(operation.path, style = MaterialTheme.typography.bodySmall)
        val before =
            when (step.previousBoolean) {
                true -> R.string.config_enabled
                false -> R.string.config_disabled
                null -> R.string.presets_review_unknown
            }
        val after = if (operation.value) R.string.config_enabled else R.string.config_disabled
        Text(stringResource(R.string.presets_review_transition, stringResource(before), stringResource(after)))
    } else {
        Text(step.summary, style = MaterialTheme.typography.bodySmall)
    }
}
