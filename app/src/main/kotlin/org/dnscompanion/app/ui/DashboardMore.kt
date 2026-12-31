// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.BulkExecutionSummary
import org.dnscompanion.app.accounts.domain.BulkTargetPreflight
import org.dnscompanion.app.accounts.domain.ConfigurationComparison
import org.dnscompanion.app.accounts.domain.ProfileConfiguration
import org.dnscompanion.app.accounts.domain.ProfileMember
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.ProfileRole
import org.dnscompanion.app.accounts.domain.ProfileSnapshot
import org.dnscompanion.app.accounts.domain.RestorationOutcome
import org.dnscompanion.app.accounts.domain.canEditConfiguration
import org.dnscompanion.app.accounts.ui.AccountErrorText
import org.dnscompanion.app.accounts.ui.AccountsUiState
import org.dnscompanion.app.accounts.ui.AccountsViewModel
import org.dnscompanion.app.accounts.ui.BulkEditDialog
import org.dnscompanion.app.accounts.ui.CompareProfilesDialog
import org.dnscompanion.app.accounts.ui.PresetsDialog
import org.dnscompanion.app.accounts.ui.ProfileDetailsState
import org.dnscompanion.app.accounts.ui.SharingDialog
import org.dnscompanion.app.accounts.ui.SnapshotsDialog

private enum class MoreTool(
    @get:StringRes val label: Int,
) {
    SHARING(R.string.sharing_open),
    PRESETS(R.string.presets_open),
    SNAPSHOTS(R.string.snapshots_open),
    COMPARE(R.string.compare_open),
    BULK(R.string.bulk_open),
}

@Composable
internal fun MorePage(
    state: AccountsUiState,
    accounts: AccountsViewModel,
    onAccounts: () -> Unit,
    onSetup: () -> Unit,
    onAbout: () -> Unit,
) {
    val profile = state.selectedProfile
    val account = state.workspace?.activeAccount
    val profiles = state.activeProfiles?.profiles.orEmpty()
    var selectedTool by remember { mutableStateOf<MoreTool?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageTitle(R.string.tab_more)
        MoreGroup(R.string.dashboard_manage_group)
        MoreAction(R.string.dashboard_manage_profiles, enabled = !state.busy, onClick = onAccounts)
        MoreAction(R.string.setup_open_action, enabled = profile != null, onClick = onSetup)
        HorizontalDivider()
        MoreGroup(R.string.dashboard_tools_group)
        if (profile == null) {
            Text(
                stringResource(R.string.dashboard_tools_profile_required),
                Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        MoreTool.entries.forEach { tool ->
            val enabled =
                when (tool) {
                    MoreTool.BULK -> profiles.isNotEmpty()
                    MoreTool.COMPARE -> profile != null && profiles.any { it.scope != profile.scope }
                    else -> profile != null
                }
            MoreAction(tool.label, enabled && !state.busy) { selectedTool = tool }
        }
        HorizontalDivider()
        MoreAction(R.string.about_action, onClick = onAbout)
    }
    selectedTool?.let { tool ->
        key(tool) {
            val close = { selectedTool = null }
            if (tool == MoreTool.BULK && account != null) {
                BulkTool(accounts, account.id, profiles, close)
            } else if (profile != null && account != null) {
                when (tool) {
                    MoreTool.SHARING -> SharingTool(accounts, profile, close)
                    MoreTool.COMPARE -> CompareTool(accounts, profile, profiles.filter { it.scope != profile.scope }, close)
                    MoreTool.SNAPSHOTS, MoreTool.PRESETS -> ConfigurationTool(accounts, profile, account.label, tool, close)
                    MoreTool.BULK -> Unit
                }
            }
        }
    }
}

@Composable
private fun PageTitle(
    @StringRes title: Int,
) {
    Column(Modifier.padding(16.dp)) { PageHeading(title) }
}

@Composable
private fun MoreGroup(
    @StringRes title: Int,
) {
    Text(
        stringResource(title),
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun MoreAction(
    @StringRes title: Int,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = {
            Text(
                stringResource(title),
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            )
        },
        modifier = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    )
}

@Composable
private fun ConfigurationTool(
    accounts: AccountsViewModel,
    profile: ProfileRef,
    accountLabel: String,
    tool: MoreTool,
    onClose: () -> Unit,
) {
    var refresh by remember { mutableStateOf(0) }
    val details =
        key(refresh) {
            val updates = remember { accounts.profileDetails(profile.scope) }
            updates.collectAsStateWithLifecycle(initialValue = ProfileDetailsState.Loading).value
        }
    when (details) {
        ProfileDetailsState.Loading -> ConfigurationToolProgress(tool, error = null, onRetry = { refresh++ }, onClose = onClose)
        is ProfileDetailsState.Failed -> ConfigurationToolProgress(tool, details.error, { refresh++ }, onClose)
        is ProfileDetailsState.Ready -> {
            val config = details.details.configuration
            if (tool == MoreTool.SNAPSHOTS) {
                SnapshotsTool(accounts, profile, accountLabel, config, onClose)
            } else {
                PresetTool(accounts, profile, accountLabel, config, onClose)
            }
        }
    }
}

@Composable
private fun ConfigurationToolProgress(
    tool: MoreTool,
    error: AccountError?,
    onRetry: () -> Unit,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(tool.label)) },
        text = {
            if (error == null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.loading_profile_details))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            } else {
                AccountErrorText(error)
            }
        },
        confirmButton = {
            if (error != null) TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close_profile_action)) } },
    )
}

@Composable
private fun SnapshotsTool(
    accounts: AccountsViewModel,
    profile: ProfileRef,
    accountLabel: String,
    initialConfig: ProfileConfiguration,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf(initialConfig) }
    var snapshots by remember { mutableStateOf<List<ProfileSnapshot>>(emptyList()) }
    var outcome by remember { mutableStateOf<RestorationOutcome?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AccountError?>(null) }

    fun run(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                action()
            } catch (failure: AccountFailure) {
                error = failure.error
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(Unit) { run { snapshots = accounts.listSnapshots(profile.scope) } }
    SnapshotsDialog(
        currentConfig = config,
        snapshots = snapshots,
        canEdit = profile.role.canEditConfiguration(),
        busy = busy,
        restorationOutcome = outcome,
        onSaveSnapshot = {
            run {
                accounts.captureSnapshot(profile.scope, accountLabel, config)
                snapshots = accounts.listSnapshots(profile.scope)
            }
        },
        onDeleteSnapshot = { snapshotId ->
            run {
                accounts.deleteSnapshot(profile.scope, snapshotId)
                snapshots = accounts.listSnapshots(profile.scope)
            }
        },
        onExportJson = { accounts.exportBackupJson(config, accountLabel) },
        onImportJson = { raw -> accounts.importBackupJson(raw, profile.scope) },
        onRestore = { target ->
            run {
                val result = accounts.restoreConfiguration(profile.scope, config, target)
                outcome = result
                result.finalDetails?.configuration?.let { config = it }
            }
        },
        onDismiss = { if (!busy) onClose() },
        operationError = error,
    )
}

@Composable
private fun PresetTool(
    accounts: AccountsViewModel,
    profile: ProfileRef,
    accountLabel: String,
    initialConfig: ProfileConfiguration,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf(initialConfig) }
    var outcome by remember { mutableStateOf<RestorationOutcome?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AccountError?>(null) }

    PresetsDialog(
        presets = accounts.curatedPresets(),
        canEdit = profile.role.canEditConfiguration(),
        busy = busy,
        outcome = outcome,
        onPreview = { accounts.previewPreset(it, config) },
        onExportJson = accounts::exportPresetJson,
        onImportJson = accounts::importPresetJson,
        onApply = { preview, selected ->
            if (!busy) {
                busy = true
                error = null
                scope.launch {
                    try {
                        val result = accounts.applyPreset(profile.scope, accountLabel, config, preview, selected)
                        outcome = result
                        result.finalDetails?.configuration?.let { config = it }
                    } catch (failure: AccountFailure) {
                        error = failure.error
                    } finally {
                        busy = false
                    }
                }
            }
        },
        onDismiss = { if (!busy) onClose() },
        operationError = error,
    )
}

@Composable
private fun CompareTool(
    accounts: AccountsViewModel,
    profile: ProfileRef,
    candidates: List<ProfileRef>,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var comparison by remember { mutableStateOf<ConfigurationComparison?>(null) }
    var error by remember { mutableStateOf<AccountError?>(null) }
    var job by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    CompareProfilesDialog(
        candidates = candidates,
        comparison = comparison,
        error = error,
        onSelectCandidate = { other ->
            job?.cancel()
            comparison = null
            error = null
            job =
                scope.launch {
                    try {
                        comparison = accounts.compareWithProfile(profile.scope, other.scope)
                    } catch (failure: AccountFailure) {
                        error = failure.error
                    }
                }
        },
        onDismiss = onClose,
    )
}

@Composable
private fun SharingTool(
    accounts: AccountsViewModel,
    profile: ProfileRef,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var members by remember { mutableStateOf<List<ProfileMember>?>(null) }
    var error by remember { mutableStateOf<AccountError?>(null) }

    fun run(action: suspend () -> List<ProfileMember>) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                members = action()
            } catch (failure: AccountFailure) {
                error = failure.error
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(Unit) {
        if (profile.role == ProfileRole.OWNER) run { accounts.listMembers(profile.scope) }
    }
    SharingDialog(
        role = profile.role,
        members = members,
        busy = busy,
        error = error,
        onInvite = { email, role -> run { accounts.inviteMember(profile.scope, members.orEmpty().size, email, role) } },
        onUpdateRole = { email, role -> run { accounts.updateMemberRole(profile.scope, email, role) } },
        onRevoke = { email -> run { accounts.revokeMember(profile.scope, email) } },
        onDismiss = { if (!busy) onClose() },
    )
}

@Composable
private fun BulkTool(
    accounts: AccountsViewModel,
    accountId: AccountId,
    profiles: List<ProfileRef>,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var preflight by remember { mutableStateOf<List<BulkTargetPreflight>?>(null) }
    var summary by remember { mutableStateOf<BulkExecutionSummary?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AccountError?>(null) }

    fun run(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                action()
            } catch (failure: AccountFailure) {
                error = failure.error
            } finally {
                busy = false
            }
        }
    }

    BulkEditDialog(
        profiles = profiles,
        presets = accounts.curatedPresets(),
        preflight = preflight,
        summary = summary,
        busy = busy,
        onPreflight = { targets, manifest ->
            preflight = null
            summary = null
            run { preflight = accounts.preflightBulkPreset(accountId, targets, manifest) }
        },
        onExecute = { targets, manifest -> run { summary = accounts.executeBulkPreset(accountId, targets, manifest) } },
        onDismiss = { if (!busy) onClose() },
        operationError = error,
    )
}
