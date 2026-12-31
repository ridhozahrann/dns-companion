// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AnalyticsDimension
import org.dnscompanion.app.accounts.domain.AnalyticsPage
import org.dnscompanion.app.accounts.domain.AnalyticsQuery
import org.dnscompanion.app.accounts.domain.LiveLogBuffer
import org.dnscompanion.app.accounts.domain.LogEntry
import org.dnscompanion.app.accounts.domain.LogPage
import org.dnscompanion.app.accounts.domain.LogsQuery
import org.dnscompanion.app.accounts.domain.ProfileMember
import org.dnscompanion.app.accounts.domain.ProfileRole
import org.dnscompanion.app.accounts.domain.SharedRole

@Composable
internal fun AnalyticsDialog(
    loading: Boolean,
    page: AnalyticsPage?,
    error: AccountError?,
    onLoad: (AnalyticsQuery) -> Unit,
    onDismiss: () -> Unit,
) {
    val ranges = listOf("-1h", "-24h", "-7d", "-30d")
    var dimension by remember { mutableStateOf(AnalyticsDimension.STATUS) }
    var from by remember { mutableStateOf("-24h") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.analytics_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ranges.forEach { range ->
                        TextButton(onClick = { from = range }, enabled = !loading) {
                            Text(if (from == range) "[$range]" else range)
                        }
                    }
                }
                AnalyticsDimension.entries.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { dim ->
                            TextButton(onClick = { dimension = dim }, enabled = !loading) {
                                Text(if (dimension == dim) "[${dim.path}]" else dim.path)
                            }
                        }
                    }
                }
                TextButton(
                    onClick = { onLoad(AnalyticsQuery(dimension = dimension, from = from)) },
                    enabled = !loading,
                ) {
                    Text(stringResource(R.string.analytics_load))
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (error != null) AccountErrorText(error)
                if (page != null) {
                    if (page.entries.isEmpty()) {
                        Text(stringResource(R.string.analytics_empty))
                    } else {
                        val noData = stringResource(R.string.analytics_no_data)
                        page.entries.forEach { entry ->
                            val label = entry.label ?: entry.id
                            val count = entry.queries?.toString() ?: noData
                            Text(stringResource(R.string.analytics_entry_count, label, count))
                        }
                    }
                    val cursor = page.nextCursor
                    if (cursor != null) {
                        TextButton(
                            onClick = {
                                onLoad(AnalyticsQuery(dimension = dimension, from = from, cursor = cursor))
                            },
                            enabled = !loading,
                        ) {
                            Text(stringResource(R.string.analytics_load_more))
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close_profile_action)) }
        },
    )
}

@Composable
internal fun LogsDialog(
    canEdit: Boolean,
    loading: Boolean,
    page: LogPage?,
    error: AccountError?,
    onLoad: (LogsQuery) -> Unit,
    onStream: (String?) -> Flow<LogEntry>,
    onDownloadCsv: suspend () -> String,
    onClearLogs: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("") }
    var liveJob by remember { mutableStateOf<Job?>(null) }
    var liveEntries by remember { mutableStateOf<List<LogEntry>>(emptyList()) }
    var localError by remember { mutableStateOf<AccountError?>(null) }
    var exportedNotice by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { liveJob?.cancel() }
    }

    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            if (uri != null) {
                scope.launch {
                    try {
                        val csv = onDownloadCsv()
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(csv.encodeToByteArray())
                        }
                        exportedNotice = true
                        localError = null
                    } catch (failure: AccountFailure) {
                        localError = failure.error
                    } catch (_: Exception) {
                        localError = AccountError.LOCAL_STORAGE
                    }
                }
            }
        }

    AlertDialog(
        onDismissRequest = {
            liveJob?.cancel()
            onDismiss()
        },
        title = { Text(stringResource(R.string.logs_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text(stringResource(R.string.logs_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            onLoad(
                                LogsQuery(
                                    search = search.ifBlank { null },
                                    status = statusFilter.ifBlank { null },
                                ),
                            )
                        },
                        enabled = !loading,
                    ) {
                        Text(stringResource(R.string.logs_refresh))
                    }
                    TextButton(
                        onClick = {
                            val active = liveJob
                            if (active != null && active.isActive) {
                                active.cancel()
                                liveJob = null
                            } else {
                                liveJob =
                                    scope.launch {
                                        try {
                                            onStream(page?.streamId).collect { entry ->
                                                liveEntries = LiveLogBuffer.append(liveEntries, entry)
                                            }
                                        } catch (failure: AccountFailure) {
                                            localError = failure.error
                                        } finally {
                                            liveJob = null
                                        }
                                    }
                            }
                        },
                    ) {
                        Text(
                            stringResource(
                                if (liveJob?.isActive == true) R.string.logs_live_stop else R.string.logs_live_start,
                            ),
                        )
                    }
                }
                Text(stringResource(R.string.logs_export_note), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { exportLauncher.launch("nextdns-logs.csv") }, enabled = !loading) {
                        Text(stringResource(R.string.logs_export_csv))
                    }
                    if (canEdit) {
                        TextButton(
                            onClick = { showClearConfirm = true },
                            enabled = !loading,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        ) {
                            Text(stringResource(R.string.logs_clear))
                        }
                    }
                }
                if (exportedNotice) Text(stringResource(R.string.logs_exported))
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                val activeError = localError ?: error
                if (activeError != null) AccountErrorText(activeError)

                val display = if (liveEntries.isNotEmpty()) liveEntries else page?.entries.orEmpty()
                if (display.isEmpty()) {
                    Text(stringResource(R.string.logs_empty))
                } else {
                    display.forEach { entry ->
                        val parts =
                            listOfNotNull(
                                entry.domain,
                                entry.status,
                                entry.clientIp,
                                entry.deviceName,
                            )
                        Column(Modifier.fillMaxWidth()) {
                            Text(entry.timestamp, style = MaterialTheme.typography.bodySmall)
                            if (parts.isNotEmpty()) {
                                Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                val cursor = page?.nextCursor
                if (cursor != null) {
                    TextButton(
                        onClick = {
                            onLoad(
                                LogsQuery(
                                    cursor = cursor,
                                    search = search.ifBlank { null },
                                    status = statusFilter.ifBlank { null },
                                ),
                            )
                        },
                        enabled = !loading,
                    ) {
                        Text(stringResource(R.string.analytics_load_more))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = {
                    liveJob?.cancel()
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.close_profile_action))
            }
        },
    )
    if (showClearConfirm) {
        ClearLogsDialog(
            busy = loading,
            onConfirm = {
                showClearConfirm = false
                liveJob?.cancel()
                liveEntries = emptyList()
                onClearLogs()
            },
            onDismiss = { showClearConfirm = false },
        )
    }
}

@Composable
internal fun ClearLogsDialog(
    busy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.logs_clear_title)) },
        text = { Text(stringResource(R.string.logs_clear_warning)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !busy,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(R.string.logs_clear_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
internal fun SharingDialog(
    role: ProfileRole,
    members: List<ProfileMember>?,
    busy: Boolean,
    error: AccountError?,
    onInvite: (String, SharedRole) -> Unit,
    onUpdateRole: (String, SharedRole) -> Unit,
    onRevoke: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val isOwner = role == ProfileRole.OWNER
    var email by remember { mutableStateOf("") }
    var inviteRole by remember { mutableStateOf(SharedRole.VIEWER) }
    var revokeTarget by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sharing_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!isOwner) {
                    Text(stringResource(R.string.sharing_owner_only))
                } else {
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text(stringResource(R.string.sharing_email)) },
                        singleLine = true,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = inviteRole == SharedRole.VIEWER,
                            onClick = { inviteRole = SharedRole.VIEWER },
                            enabled = !busy,
                        )
                        Text(stringResource(R.string.role_viewer))
                        RadioButton(
                            selected = inviteRole == SharedRole.EDITOR,
                            onClick = { inviteRole = SharedRole.EDITOR },
                            enabled = !busy,
                        )
                        Text(stringResource(R.string.role_editor))
                    }
                    TextButton(
                        onClick = {
                            onInvite(email, inviteRole)
                            email = ""
                        },
                        enabled = !busy && email.isNotBlank(),
                    ) {
                        Text(stringResource(R.string.sharing_invite))
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (error != null) AccountErrorText(error)
                if (members != null) {
                    if (members.isEmpty()) {
                        Text(stringResource(R.string.sharing_empty))
                    } else {
                        members.forEach { member ->
                            Column(Modifier.fillMaxWidth()) {
                                Text(member.email, style = MaterialTheme.typography.bodyLarge)
                                Text(stringResource(member.role.label()), style = MaterialTheme.typography.bodySmall)
                                if (member.pending) {
                                    Text(stringResource(R.string.sharing_pending), style = MaterialTheme.typography.bodySmall)
                                }
                                if (isOwner) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(
                                            onClick = {
                                                val next =
                                                    if (member.role == ProfileRole.EDITOR) {
                                                        SharedRole.VIEWER
                                                    } else {
                                                        SharedRole.EDITOR
                                                    }
                                                onUpdateRole(member.email, next)
                                            },
                                            enabled = !busy,
                                        ) {
                                            Text(stringResource(R.string.sharing_switch_role))
                                        }
                                        TextButton(
                                            onClick = { revokeTarget = member.email },
                                            enabled = !busy,
                                            colors =
                                                ButtonDefaults.textButtonColors(
                                                    contentColor = MaterialTheme.colorScheme.error,
                                                ),
                                        ) {
                                            Text(stringResource(R.string.sharing_revoke))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close_profile_action)) }
        },
    )
    val targetEmail = revokeTarget
    if (targetEmail != null) {
        AlertDialog(
            onDismissRequest = { revokeTarget = null },
            title = { Text(stringResource(R.string.sharing_revoke_title)) },
            text = { Text(stringResource(R.string.sharing_revoke_warning, targetEmail)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        revokeTarget = null
                        onRevoke(targetEmail)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.sharing_revoke))
                }
            },
            dismissButton = {
                TextButton(onClick = { revokeTarget = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
