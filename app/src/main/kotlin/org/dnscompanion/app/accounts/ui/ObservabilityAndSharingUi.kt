// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.ProfileMember
import org.dnscompanion.app.accounts.domain.ProfileRole
import org.dnscompanion.app.accounts.domain.SharedRole
import org.dnscompanion.app.ui.DashboardSectionCard
import org.dnscompanion.app.ui.EmptyStateCard
import org.dnscompanion.app.ui.FullScreenToolSurface
import org.dnscompanion.app.ui.InitialAvatarBadge
import org.dnscompanion.app.ui.StatusPill

@Composable
internal fun ClearLogsDialog(
    busy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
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
    fullScreen: Boolean = false,
) {
    val isOwner = role == ProfileRole.OWNER
    var email by remember { mutableStateOf("") }
    var inviteRole by remember { mutableStateOf(SharedRole.VIEWER) }
    var revokeTarget by remember { mutableStateOf<String?>(null) }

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
            if (!isOwner) {
                Text(stringResource(R.string.sharing_owner_only))
            } else {
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text(stringResource(R.string.sharing_email)) },
                    singleLine = true,
                    enabled = !busy,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val roleOptions =
                        listOf(
                            SharedRole.VIEWER to R.string.role_viewer,
                            SharedRole.EDITOR to R.string.role_editor,
                        )
                    roleOptions.forEach { (option, labelRes) ->
                        Row(
                            modifier =
                                Modifier
                                    .heightIn(min = 48.dp)
                                    .selectable(
                                        selected = inviteRole == option,
                                        enabled = !busy,
                                        role = Role.RadioButton,
                                        onClick = { inviteRole = option },
                                    ).padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = inviteRole == option,
                                onClick = null,
                                enabled = !busy,
                            )
                            Text(stringResource(labelRes))
                        }
                    }
                }
                FilledTonalButton(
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
                    EmptyStateCard(
                        iconRes = R.drawable.ic_ui_share,
                        titleRes = R.string.sharing_empty,
                        subtitleRes = R.string.empty_sharing_hint,
                    )
                } else {
                    members.forEach { member ->
                        DashboardSectionCard(contentPadding = 12.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                InitialAvatarBadge(text = member.email)
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(member.email, style = MaterialTheme.typography.titleSmall)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusPill(
                                            text = stringResource(member.role.label()),
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                        if (member.pending) {
                                            StatusPill(
                                                text = stringResource(R.string.sharing_pending),
                                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                            )
                                        }
                                    }
                                }
                            }
                            if (isOwner) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
    }
    if (fullScreen) {
        FullScreenToolSurface(titleRes = R.string.sharing_title, onDismiss = onDismiss, busy = busy) { body() }
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.sharing_title)) },
            text = body,
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.close_profile_action)) }
            },
        )
    }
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
