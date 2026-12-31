// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountRef
import org.dnscompanion.app.accounts.domain.ProfileAction
import org.dnscompanion.app.accounts.domain.ProfileRole
import org.dnscompanion.app.ui.BackActionButton
import org.dnscompanion.app.ui.DashboardSectionCard
import org.dnscompanion.app.ui.GroupLabel
import org.dnscompanion.app.ui.NumberedStepRow
import org.dnscompanion.app.ui.StatusPill
import org.dnscompanion.app.ui.TonalIconBadge

@Composable
fun AccountsScreen(
    state: AccountsUiState,
    actions: AccountsViewModel,
    onBack: () -> Unit,
    onOpenDetails: () -> Unit,
) {
    if (state.adding) {
        BackHandler { actions.cancelAdding() }
        AddAccountForm(state.busy, state.formError, actions::addAccount, actions::cancelAdding)
        return
    }
    val workspace = state.workspace
    val account = workspace?.activeAccount
    val profiles = state.activeProfiles?.profiles

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            BackActionButton(onClick = onBack, enabled = !state.busy)
            SectionHeading(if (account == null) R.string.welcome_heading else R.string.accounts_heading)
            if (account == null) {
                Text(
                    stringResource(R.string.welcome_description),
                    modifier = Modifier.padding(top = 6.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (workspace == null && state.error != null) {
            item { TextButton(onClick = actions::loadWorkspace) { Text(stringResource(R.string.retry)) } }
        }
        if (workspace != null) {
            item {
                DashboardSectionCard {
                    Button(
                        onClick = actions::startAdding,
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.add_account))
                    }
                    if (workspace.accounts.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        Column(Modifier.selectableGroup()) {
                            workspace.accounts.forEach { entry ->
                                ChoiceRow(
                                    title = entry.label,
                                    selected = entry.id == workspace.activeAccountId,
                                    enabled = !state.busy,
                                    onClick = { actions.switchAccount(entry.id) },
                                )
                            }
                        }
                        if (account != null) {
                            TextButton(
                                onClick = { actions.requestRemoveAccount(account.id) },
                                enabled = !state.busy,
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            ) {
                                Text(stringResource(R.string.remove_account))
                            }
                        }
                    }
                }
            }
        }
        state.error?.let { error ->
            item {
                DashboardSectionCard(contentPadding = 12.dp) { AccountErrorText(error) }
            }
        }
        if (state.accountRemovedNotice) {
            item {
                DashboardSectionCard(contentPadding = 12.dp) {
                    Text(
                        stringResource(R.string.account_removed_notice),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        }
        if (state.localDataClearedNotice) {
            item {
                DashboardSectionCard(contentPadding = 12.dp) {
                    Text(
                        stringResource(R.string.clear_all_local_data_done),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        }
        state.profileNotice?.let { notice ->
            item {
                DashboardSectionCard(contentPadding = 12.dp) { ProfileEditNotice(notice) }
            }
        }
        if (state.loadingProfiles || state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (account != null) {
            item {
                GroupLabel(R.string.profiles_heading)
                DashboardSectionCard {
                    Text(
                        stringResource(R.string.profiles_account, account.label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilledTonalButton(
                            onClick = actions::refreshProfiles,
                            enabled = !state.busy && !state.loadingProfiles,
                        ) {
                            Text(stringResource(R.string.refresh_profiles))
                        }
                        FilledTonalButton(
                            onClick = { actions.openProfileAction(ProfileAction.CREATE) },
                            enabled = !state.busy && !state.loadingProfiles,
                        ) {
                            Text(stringResource(R.string.create_profile))
                        }
                    }
                    if (state.selectedProfile != null) {
                        Button(
                            onClick = onOpenDetails,
                            enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.open_profile_details))
                        }
                        ProfileEditActions(state.selectedProfile?.role, state.busy, actions::openProfileAction)
                    }
                }
            }
            if (profiles?.isEmpty() == true) {
                item {
                    DashboardSectionCard {
                        Text(
                            stringResource(R.string.empty_profiles),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else if (profiles != null) {
                item {
                    Text(
                        stringResource(
                            if (state.selectedScope == null) R.string.choose_profile else R.string.active_profile_help,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
                items(profiles, key = { it.scope.accountId.value to it.scope.profileId.value }) { profile ->
                    DashboardSectionCard(
                        contentPadding = 4.dp,
                        containerColor =
                            if (state.selectedScope == profile.scope) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                    ) {
                        ChoiceRow(
                            title = profile.name ?: stringResource(R.string.unnamed_profile),
                            details =
                                stringResource(
                                    R.string.profile_details,
                                    stringResource(profile.role.label()),
                                    profile.scope.profileId.value,
                                ),
                            badgeText = stringResource(profile.role.label()),
                            selected = state.selectedScope == profile.scope,
                            enabled = !state.busy,
                            onClick = { actions.selectProfile(profile.scope) },
                        )
                    }
                }
            }
        }
    }
    state.profileDialog?.let { dialog ->
        ProfileActionDialog(
            dialog,
            state.busy,
            actions::saveProfileName,
            actions::confirmProfileRemoval,
            actions::closeProfileAction,
        )
    }
    state.removeAccountTarget?.let { target ->
        RemoveAccountDialog(
            account = target,
            busy = state.busy,
            onConfirm = actions::confirmRemoveAccount,
            onDismiss = actions::cancelRemoveAccount,
        )
    }
}

@Composable
internal fun RemoveAccountDialog(
    account: AccountRef,
    busy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.remove_account_title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.profiles_account, account.label))
                Text(stringResource(R.string.remove_account_consequence))
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !busy,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(R.string.confirm_remove_account))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddAccountForm(
    submitting: Boolean,
    error: AccountError?,
    onSubmit: (String, String) -> Unit,
    onCancel: () -> Unit,
) {
    var label by rememberSaveable { mutableStateOf("") }
    var browserUnavailable by remember { mutableStateOf(false) }
    val apiKey = remember { TextFieldState() }
    val uriHandler = LocalUriHandler.current
    val focusManager = LocalFocusManager.current

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DashboardSectionCard(contentPadding = 20.dp) {
            TonalIconBadge(
                iconRes = R.drawable.ic_ui_accounts,
                size = 48.dp,
                iconSize = 24.dp,
            )
            SectionHeading(R.string.add_account)
            Text(
                stringResource(R.string.add_account_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        stringResource(R.string.add_account_steps_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    NumberedStepRow("1", R.string.add_account_step_1)
                    NumberedStepRow("2", R.string.add_account_step_2)
                    NumberedStepRow("3", R.string.add_account_step_3)
                }
            }
            FilledTonalButton(
                onClick = {
                    browserUnavailable =
                        try {
                            uriHandler.openUri("https://my.nextdns.io/account")
                            false
                        } catch (_: IllegalArgumentException) {
                            true
                        }
                },
                enabled = !submitting,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.open_nextdns_account))
            }
            if (browserUnavailable) Text(stringResource(R.string.error_browser_unavailable))
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text(stringResource(R.string.account_label)) },
                singleLine = true,
                enabled = !submitting,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedSecureTextField(
                state = apiKey,
                label = { Text(stringResource(R.string.api_key)) },
                textObfuscationMode = TextObfuscationMode.Hidden,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                enabled = !submitting,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            error?.let { AccountErrorText(it) }
            if (submitting) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(stringResource(R.string.validating_account))
            }
            Button(
                onClick = {
                    focusManager.clearFocus()
                    val enteredKey = apiKey.text.toString()
                    apiKey.clearText()
                    onSubmit(label, enteredKey)
                },
                enabled = !submitting && label.isNotBlank() && apiKey.text.isNotBlank(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.connect_account))
            }
            TextButton(
                onClick = onCancel,
                enabled = !submitting,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    }
}

@Composable
private fun ChoiceRow(
    title: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    details: String? = null,
    badgeText: String? = null,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (details != null) {
                Text(
                    details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (badgeText != null) {
                StatusPill(
                    text = badgeText,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

@Composable
private fun SectionHeading(
    @StringRes label: Int,
) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
internal fun AccountErrorText(error: AccountError) {
    val label =
        when (error) {
            AccountError.LABEL_REQUIRED -> R.string.error_label_required
            AccountError.LABEL_TOO_LONG -> R.string.error_label_too_long
            AccountError.DUPLICATE_LABEL -> R.string.error_duplicate_label
            AccountError.INVALID_KEY_INPUT -> R.string.error_key_input
            AccountError.AUTHENTICATION -> R.string.error_authentication
            AccountError.FORBIDDEN -> R.string.error_forbidden
            AccountError.PROFILE_UNAVAILABLE -> R.string.error_profile_unavailable
            AccountError.PROFILE_CHANGED -> R.string.error_profile_changed
            AccountError.PROFILE_NAME_INVALID -> R.string.error_profile_name
            AccountError.DUPLICATE_PROFILE_NAME -> R.string.error_duplicate_profile_name
            AccountError.DUPLICATE_ENTRY -> R.string.error_duplicate_entry
            AccountError.PROFILE_WRITE_REJECTED -> R.string.error_profile_write_rejected
            AccountError.RATE_LIMITED -> R.string.error_rate_limited
            AccountError.NETWORK -> R.string.error_network
            AccountError.SERVICE_UNAVAILABLE -> R.string.error_unavailable
            AccountError.API_RESPONSE -> R.string.error_api_response
            AccountError.KEY_UNAVAILABLE -> R.string.error_key_unavailable
            AccountError.LOCAL_STORAGE -> R.string.error_local_storage
            AccountError.UNSUPPORTED_BACKUP_VERSION -> R.string.error_unsupported_backup_version
            AccountError.TAMPERED_BACKUP -> R.string.error_tampered_backup
        }
    Text(
        stringResource(label),
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@StringRes
internal fun ProfileRole.label(): Int =
    when (this) {
        ProfileRole.OWNER -> R.string.role_owner
        ProfileRole.EDITOR -> R.string.role_editor
        ProfileRole.VIEWER -> R.string.role_viewer
        ProfileRole.UNKNOWN -> R.string.role_unknown
    }
