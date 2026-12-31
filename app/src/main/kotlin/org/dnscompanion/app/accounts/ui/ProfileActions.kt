// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.ProfileAction
import org.dnscompanion.app.accounts.domain.ProfileRole

@Composable
internal fun ProfileEditActions(
    role: ProfileRole?,
    busy: Boolean,
    onAction: (ProfileAction) -> Unit,
) {
    if (role == null) return
    val actions = listOf(ProfileAction.RENAME, ProfileAction.DELETE, ProfileAction.LEAVE)
    actions.filter { it.permits(role) }.forEach { action ->
        TextButton(onClick = { onAction(action) }, enabled = !busy) {
            Text(stringResource(action.title()))
        }
    }
}

@Composable
internal fun ProfileActionDialog(
    dialog: ProfileDialog,
    busy: Boolean,
    onSaveName: (String) -> Unit,
    onConfirmRemoval: () -> Unit,
    onClose: () -> Unit,
) {
    val review = dialog.review
    val target = review?.target ?: dialog.target
    val destructive = dialog.action == ProfileAction.DELETE || dialog.action == ProfileAction.LEAVE
    var name by rememberSaveable(dialog.accountId.value, target?.scope?.profileId?.value, dialog.action.name) {
        mutableStateOf(target?.name.orEmpty())
    }
    val requiresNewReview =
        dialog.error in
            listOf(
                AccountError.PROFILE_CHANGED,
                AccountError.PROFILE_UNAVAILABLE,
                AccountError.FORBIDDEN,
            )
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(dialog.action.title())) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.profiles_account, review?.accountLabel ?: dialog.accountLabel))
                if (target != null) {
                    Text(target.name ?: stringResource(R.string.unnamed_profile), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.profile_details, stringResource(target.role.label()), target.scope.profileId.value))
                }
                if (destructive) {
                    Text(
                        stringResource(
                            if (dialog.action ==
                                ProfileAction.DELETE
                            ) {
                                R.string.delete_profile_consequence
                            } else {
                                R.string.leave_profile_consequence
                            },
                        ),
                    )
                    if (review?.snapshot != null) Text(stringResource(R.string.profile_role_rechecked))
                } else {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.profile_name)) },
                        supportingText = { Text(stringResource(R.string.profile_name_hint)) },
                        singleLine = true,
                        enabled = !busy && !requiresNewReview,
                    )
                }
                dialog.error?.let { AccountErrorText(it) }
                if (busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(stringResource(R.string.checking_profile_action), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
            }
        },
        confirmButton = {
            if (destructive) {
                if (review != null) {
                    TextButton(
                        onClick = onConfirmRemoval,
                        enabled = !busy,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(
                            stringResource(
                                if (dialog.action ==
                                    ProfileAction.DELETE
                                ) {
                                    R.string.confirm_delete_profile
                                } else {
                                    R.string.confirm_leave_profile
                                },
                            ),
                        )
                    }
                }
            } else if (!requiresNewReview) {
                TextButton(onClick = { onSaveName(name) }, enabled = !busy) {
                    Text(
                        stringResource(
                            if (dialog.action ==
                                ProfileAction.CREATE
                            ) {
                                R.string.confirm_create_profile
                            } else {
                                R.string.confirm_rename_profile
                            },
                        ),
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onClose, enabled = !busy) {
                Text(stringResource(if (dialog.error != null) R.string.close_profile_action else R.string.cancel))
            }
        },
    )
}

@Composable
internal fun ProfileEditNotice(notice: ProfileNotice) {
    val text =
        when {
            !notice.verified -> R.string.profile_change_unverified
            notice.localSelectionError -> R.string.profile_removed_local_warning
            notice.action == ProfileAction.CREATE -> R.string.profile_created_verified
            notice.action == ProfileAction.RENAME -> R.string.profile_name_verified
            else -> R.string.profile_removed_verified
        }
    Text(stringResource(text), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

@StringRes
private fun ProfileAction.title(): Int =
    when (this) {
        ProfileAction.CREATE -> R.string.create_profile
        ProfileAction.RENAME -> R.string.rename_profile
        ProfileAction.DELETE -> R.string.delete_profile
        ProfileAction.LEAVE -> R.string.leave_profile
    }
