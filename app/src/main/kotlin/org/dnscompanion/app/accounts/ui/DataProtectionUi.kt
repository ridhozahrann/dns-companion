// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.BackupImportResult
import org.dnscompanion.app.accounts.domain.ConfigurationComparison
import org.dnscompanion.app.accounts.domain.MAX_BACKUP_BYTES
import org.dnscompanion.app.accounts.domain.MutationStepStatus
import org.dnscompanion.app.accounts.domain.ProfileConfiguration
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.ProfileSnapshot
import org.dnscompanion.app.accounts.domain.RestorationOutcome
import org.dnscompanion.app.accounts.domain.compareConfigurations

@Composable
internal fun SnapshotsDialog(
    currentConfig: ProfileConfiguration,
    snapshots: List<ProfileSnapshot>,
    canEdit: Boolean,
    busy: Boolean,
    restorationOutcome: RestorationOutcome?,
    onSaveSnapshot: () -> Unit,
    onDeleteSnapshot: (String) -> Unit,
    onExportJson: () -> String,
    onImportJson: (String) -> BackupImportResult,
    onRestore: (ProfileConfiguration) -> Unit,
    onDismiss: () -> Unit,
    operationError: AccountError? = null,
) {
    val context = LocalContext.current
    var previewTarget by remember { mutableStateOf<ProfileConfiguration?>(null) }
    var strippedSecrets by remember { mutableStateOf<List<String>>(emptyList()) }
    var localError by remember { mutableStateOf<AccountError?>(null) }
    var exportedNotice by remember { mutableStateOf(false) }

    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) {
                try {
                    val json = onExportJson()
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
                    previewTarget = imported.configuration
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
        title = { Text(stringResource(R.string.snapshots_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.snapshots_export_warning), style = MaterialTheme.typography.bodySmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilledTonalButton(onClick = onSaveSnapshot, enabled = !busy) {
                        Text(stringResource(R.string.snapshots_save))
                    }
                    TextButton(onClick = { exportLauncher.launch("dns-companion-backup.json") }, enabled = !busy) {
                        Text(stringResource(R.string.snapshots_export))
                    }
                    TextButton(onClick = { importLauncher.launch(arrayOf("application/json")) }, enabled = !busy) {
                        Text(stringResource(R.string.snapshots_import))
                    }
                }
                if (exportedNotice) {
                    Text(stringResource(R.string.snapshots_exported))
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
                val target = previewTarget
                if (target != null) {
                    val comparison = compareConfigurations(currentConfig, target)
                    Text(stringResource(R.string.snapshots_restore_non_atomic), style = MaterialTheme.typography.bodySmall)
                    ComparisonBody(comparison = comparison, changedOnly = true)
                    if (canEdit) {
                        TextButton(
                            onClick = {
                                onRestore(target)
                                previewTarget = null
                            },
                            enabled = !busy,
                        ) {
                            Text(stringResource(R.string.snapshots_restore_confirm))
                        }
                    }
                }
                if (restorationOutcome != null) {
                    restorationOutcome.steps.forEach { step ->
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
                if (snapshots.isEmpty()) {
                    Text(stringResource(R.string.snapshots_empty))
                } else {
                    snapshots.forEach { snapshot ->
                        Column(Modifier.fillMaxWidth()) {
                            Text(snapshot.createdAt.toString(), style = MaterialTheme.typography.bodyMedium)
                            Text(snapshot.fingerprint.take(16), style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = {
                                        previewTarget = snapshot.configuration
                                        strippedSecrets = emptyList()
                                    },
                                    enabled = !busy,
                                ) {
                                    Text(stringResource(R.string.snapshots_restore_preview))
                                }
                                TextButton(
                                    onClick = { onDeleteSnapshot(snapshot.snapshotId) },
                                    enabled = !busy,
                                ) {
                                    Text(stringResource(R.string.config_privacy_remove))
                                }
                            }
                        }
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
internal fun CompareProfilesDialog(
    candidates: List<ProfileRef>,
    comparison: ConfigurationComparison?,
    error: AccountError?,
    onSelectCandidate: (ProfileRef) -> Unit,
    onDismiss: () -> Unit,
) {
    var changedOnly by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text(stringResource(R.string.compare_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (candidates.isEmpty()) {
                    Text(stringResource(R.string.compare_no_other_profiles))
                } else {
                    candidates.forEach { candidate ->
                        TextButton(onClick = { onSelectCandidate(candidate) }) {
                            Text(candidate.name ?: candidate.scope.profileId.value)
                        }
                    }
                }
                if (error != null) {
                    AccountErrorText(error)
                }
                if (comparison != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(stringResource(R.string.compare_changed_only))
                        Switch(checked = changedOnly, onCheckedChange = { changedOnly = it })
                    }
                    ComparisonBody(comparison = comparison, changedOnly = changedOnly)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close_profile_action))
            }
        },
    )
}

@Composable
private fun ComparisonBody(
    comparison: ConfigurationComparison,
    changedOnly: Boolean,
) {
    val missing = stringResource(R.string.configuration_unavailable)
    val fields = if (changedOnly) comparison.fieldDiffs.filter { it.changed } else comparison.fieldDiffs
    val lists =
        if (changedOnly) {
            comparison.listDiffs.filter { it.added.isNotEmpty() || it.removed.isNotEmpty() }
        } else {
            comparison.listDiffs
        }
    if (fields.isEmpty() && lists.isEmpty()) {
        Text(stringResource(R.string.compare_no_differences))
    } else {
        fields.forEach { diff ->
            Text(
                stringResource(
                    R.string.compare_field_row,
                    diff.key,
                    diff.leftValue ?: missing,
                    diff.rightValue ?: missing,
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        lists.forEach { list ->
            Text(
                stringResource(
                    R.string.compare_list_summary,
                    list.key,
                    list.added.size,
                    list.removed.size,
                    list.unchangedCount,
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
