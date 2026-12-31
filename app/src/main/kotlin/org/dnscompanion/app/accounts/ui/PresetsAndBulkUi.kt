// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import org.dnscompanion.app.accounts.domain.PresetImportResult
import org.dnscompanion.app.accounts.domain.PresetManifest
import org.dnscompanion.app.accounts.domain.PresetPreview
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.RestorationOutcome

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
) {
    val context = LocalContext.current
    var selectedManifest by remember { mutableStateOf<PresetManifest?>(null) }
    var preview by remember { mutableStateOf<PresetPreview?>(null) }
    var selectedIndices by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var strippedSecrets by remember { mutableStateOf<List<String>>(emptyList()) }
    var localError by remember { mutableStateOf<AccountError?>(null) }
    var exportedNotice by remember { mutableStateOf(false) }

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

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text(stringResource(R.string.presets_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(onClick = { importLauncher.launch(arrayOf("application/json")) }, enabled = !busy) {
                    Text(stringResource(R.string.presets_import))
                }
                presets.forEach { preset ->
                    Column(Modifier.fillMaxWidth()) {
                        Text(preset.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(R.string.presets_variant_revision, preset.variant, preset.revision),
                            style = MaterialTheme.typography.bodySmall,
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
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
                            TextButton(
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
                        currentPreview.planned.forEach { step ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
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
                                Text(step.summary, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (currentPreview.skipped.isNotEmpty()) {
                        Text(
                            stringResource(R.string.presets_skipped_heading, currentPreview.skipped.size),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        currentPreview.skipped.forEach { skipped ->
                            Text("${skipped.description} — ${skipped.reason}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (canEdit && selectedIndices.isNotEmpty()) {
                        TextButton(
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
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.close_profile_action))
            }
        },
    )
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
) {
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedPreset by remember { mutableStateOf(presets.firstOrNull()) }
    val chosenProfiles = profiles.filter { it.scope.profileId.value in selectedIds }
    val reviewed =
        preflight?.takeIf { entries ->
            entries.map { it.profile.scope }.toSet() == chosenProfiles.map { it.scope }.toSet() &&
                entries.all { it.preview == null || it.preview.manifest == selectedPreset }
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text(stringResource(R.string.bulk_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.bulk_no_rollback_note), style = MaterialTheme.typography.bodySmall)
                operationError?.let { AccountErrorText(it) }
                Text(stringResource(R.string.bulk_select_targets), style = MaterialTheme.typography.titleSmall)
                profiles.forEach { profile ->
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
                            Text(profile.name ?: stringResource(R.string.unnamed_profile))
                            Text(
                                stringResource(R.string.profile_details, stringResource(profile.role.label()), id),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
                Text(stringResource(R.string.bulk_select_preset), style = MaterialTheme.typography.titleSmall)
                presets.forEach { preset ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selectedPreset?.id == preset.id,
                            onClick = { selectedPreset = preset },
                            enabled = !busy,
                        )
                        Text(preset.title, style = MaterialTheme.typography.bodySmall)
                    }
                }
                val preset = selectedPreset
                if (preset != null && chosenProfiles.isNotEmpty()) {
                    TextButton(onClick = { onPreflight(chosenProfiles, preset) }, enabled = !busy) {
                        Text(stringResource(R.string.bulk_preflight))
                    }
                }
                if (reviewed != null) {
                    reviewed.forEach { entry ->
                        val name = entry.profile.name ?: entry.profile.scope.profileId.value
                        val detail =
                            if (entry.canApply) {
                                stringResource(R.string.presets_planned_count, entry.preview?.planned?.size ?: 0)
                            } else {
                                "${stringResource(R.string.bulk_status_skipped)} (${entry.skipReason.orEmpty()})"
                            }
                        Text("$name — $detail", style = MaterialTheme.typography.bodySmall)
                    }
                    if (preset != null && summary == null && reviewed.any { it.canApply }) {
                        TextButton(onClick = { onExecute(chosenProfiles, preset) }, enabled = !busy) {
                            Text(stringResource(R.string.bulk_apply_confirm))
                        }
                    }
                }
                if (summary != null) {
                    summary.outcomes.forEach { outcome ->
                        val statusLabel =
                            stringResource(
                                when (outcome.status) {
                                    BulkTargetStatus.VERIFIED -> R.string.bulk_status_verified
                                    BulkTargetStatus.PARTIAL -> R.string.bulk_status_partial
                                    BulkTargetStatus.SKIPPED -> R.string.bulk_status_skipped
                                    BulkTargetStatus.FAILED -> R.string.bulk_status_failed
                                },
                            )
                        val name = outcome.profileName ?: outcome.scope.profileId.value
                        Text("$name: $statusLabel", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.close_profile_action))
            }
        },
    )
}
