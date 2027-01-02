// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.ui

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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

internal enum class MoreTool(
    @get:StringRes val label: Int,
    @get:StringRes val description: Int,
    @get:DrawableRes val icon: Int,
) {
    SHARING(R.string.sharing_open, R.string.more_desc_sharing, R.drawable.ic_ui_share),
    PRESETS(R.string.presets_open, R.string.more_desc_presets, R.drawable.ic_ui_presets),
    SNAPSHOTS(R.string.snapshots_open, R.string.more_desc_snapshots, R.drawable.ic_ui_snapshot),
    COMPARE(R.string.compare_open, R.string.more_desc_compare, R.drawable.ic_ui_compare),
    BULK(R.string.bulk_open, R.string.more_desc_bulk, R.drawable.ic_ui_bulk),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MorePage(
    state: AccountsUiState,
    accounts: AccountsViewModel,
    onAccounts: () -> Unit,
    onSetup: () -> Unit,
    onAbout: () -> Unit,
    initialTool: MoreTool? = null,
    onInitialToolConsumed: () -> Unit = {},
    onLocalDataCleared: () -> Unit = {},
    appearance: AppearanceSettings = AppearanceSettings(),
    onAppearanceChange: (AppearanceSettings) -> Unit = {},
    onQuickSwitchProfile: (() -> Unit)? = null,
) {
    val profile = state.selectedProfile
    val account = state.workspace?.activeAccount
    val profiles = state.activeProfiles?.profiles.orEmpty()
    var selectedTool by remember { mutableStateOf<MoreTool?>(null) }
    var confirmClearAll by remember { mutableStateOf(false) }
    var showAppearance by remember { mutableStateOf(false) }

    LaunchedEffect(initialTool, profile) {
        if (initialTool != null && profile != null) {
            selectedTool = initialTool
            onInitialToolConsumed()
        } else if (initialTool != null && !state.loadingProfiles) {
            onInitialToolConsumed()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageHeading(R.string.tab_more)
        if (profile != null && account != null) {
            CompactProfileBar(profile, account.label, onAccounts, enabled = !state.busy, onQuickSwitch = onQuickSwitchProfile)
        }
        GroupLabel(R.string.dashboard_manage_group)
        DashboardSectionCard(contentPadding = 0.dp) {
            if (profile == null || account == null) {
                CategoryRowItem(
                    iconRes = R.drawable.ic_ui_accounts,
                    title = stringResource(R.string.dashboard_manage_profiles),
                    subtitle = stringResource(R.string.more_desc_accounts),
                    enabled = !state.busy,
                    iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    iconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    onClick = onAccounts,
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 70.dp, end = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                )
            }
            CategoryRowItem(
                iconRes = R.drawable.ic_ui_dns,
                title = stringResource(R.string.setup_open_action),
                subtitle = stringResource(R.string.more_desc_setup),
                enabled = profile != null,
                iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                iconContentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                onClick = onSetup,
            )
        }
        GroupLabel(R.string.dashboard_tools_group)
        if (profile == null) {
            Text(
                stringResource(R.string.dashboard_tools_profile_required),
                modifier = Modifier.padding(horizontal = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DashboardSectionCard(contentPadding = 0.dp) {
            MoreTool.entries.forEachIndexed { index, tool ->
                val enabled =
                    when (tool) {
                        MoreTool.BULK -> profiles.isNotEmpty()
                        MoreTool.COMPARE -> profile != null && profiles.any { it.scope != profile.scope }
                        else -> profile != null
                    }
                val iconColors =
                    when (tool) {
                        MoreTool.SHARING ->
                            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                        MoreTool.PRESETS ->
                            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                        MoreTool.SNAPSHOTS ->
                            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                        MoreTool.COMPARE ->
                            MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurface
                        MoreTool.BULK ->
                            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                    }
                CategoryRowItem(
                    iconRes = tool.icon,
                    title = stringResource(tool.label),
                    subtitle = stringResource(tool.description),
                    enabled = enabled && !state.busy,
                    iconContainerColor = iconColors.first,
                    iconContentColor = iconColors.second,
                    onClick = { selectedTool = tool },
                )
                if (index < MoreTool.entries.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 70.dp, end = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                }
            }
        }
        GroupLabel(R.string.more_app_group)
        DashboardSectionCard(contentPadding = 0.dp) {
            CategoryRowItem(
                iconRes = R.drawable.ic_ui_settings,
                title = stringResource(R.string.appearance_title),
                subtitle = stringResource(R.string.more_desc_appearance),
                iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                iconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                onClick = { showAppearance = true },
            )
            HorizontalDivider(
                modifier = Modifier.padding(start = 70.dp, end = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            )
            CategoryRowItem(
                iconRes = R.drawable.ic_ui_info,
                title = stringResource(R.string.about_action),
                subtitle = stringResource(R.string.more_desc_about),
                iconContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                iconContentColor = MaterialTheme.colorScheme.onSurface,
                onClick = onAbout,
            )
            if (state.workspace?.accounts?.isNotEmpty() == true) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 70.dp, end = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                )
                CategoryRowItem(
                    iconRes = R.drawable.ic_ui_denylist,
                    title = stringResource(R.string.clear_all_local_data),
                    subtitle = stringResource(R.string.more_desc_clear_all),
                    enabled = !state.busy,
                    iconContainerColor = MaterialTheme.colorScheme.errorContainer,
                    iconContentColor = MaterialTheme.colorScheme.onErrorContainer,
                    onClick = { confirmClearAll = true },
                )
            }
        }
        if (state.localDataClearedNotice) {
            DashboardSectionCard(contentPadding = 12.dp) {
                Text(
                    stringResource(R.string.clear_all_local_data_done),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
    if (showAppearance) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAppearance = false },
            sheetState = sheetState,
        ) {
            AppearanceSheetContent(
                appearance = appearance,
                onAppearanceChange = onAppearanceChange,
                onClose = { showAppearance = false },
            )
        }
    }
    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { if (!state.busy) confirmClearAll = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.clear_all_local_data_title)) },
            text = { Text(stringResource(R.string.clear_all_local_data_warning)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearAll = false
                        accounts.clearAllLocalData(onCleared = onLocalDataCleared)
                    },
                    enabled = !state.busy,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.clear_all_local_data_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }, enabled = !state.busy) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
    val activeTool = selectedTool
    if (activeTool != null) {
        key(activeTool) {
            val close = { selectedTool = null }
            if (activeTool == MoreTool.BULK && account != null) {
                BulkTool(accounts, account.id, account.label, profiles, close)
            } else if (profile != null && account != null) {
                when (activeTool) {
                    MoreTool.SHARING -> SharingTool(accounts, profile, close)
                    MoreTool.COMPARE -> CompareTool(accounts, profile, profiles.filter { it.scope != profile.scope }, close)
                    MoreTool.SNAPSHOTS, MoreTool.PRESETS ->
                        ConfigurationTool(accounts, profile, account.label, activeTool, close)
                    MoreTool.BULK -> Unit
                }
            }
        }
    }
}

@Composable
private fun AppearanceSheetContent(
    appearance: AppearanceSettings,
    onAppearanceChange: (AppearanceSettings) -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.appearance_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            stringResource(R.string.appearance_theme_mode),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(
                ThemeMode.SYSTEM to R.string.appearance_system,
                ThemeMode.LIGHT to R.string.appearance_light,
                ThemeMode.DARK to R.string.appearance_dark,
            ).forEach { (mode, labelRes) ->
                FilterChip(
                    selected = appearance.themeMode == mode,
                    onClick = { onAppearanceChange(appearance.copy(themeMode = mode)) },
                    label = { Text(stringResource(labelRes)) },
                )
            }
        }
        DashboardSectionCard(contentPadding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.appearance_amoled), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(R.string.appearance_amoled_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = appearance.amoledBlack,
                    onCheckedChange = { onAppearanceChange(appearance.copy(amoledBlack = it)) },
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(stringResource(R.string.appearance_dynamic_color), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(R.string.appearance_dynamic_color_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = appearance.dynamicColor,
                        onCheckedChange = { onAppearanceChange(appearance.copy(dynamicColor = it)) },
                    )
                }
            }
        }
        FilledTonalButton(
            onClick = onClose,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp),
        ) {
            Text(stringResource(R.string.close_profile_action))
        }
    }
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
    FullScreenToolSurface(titleRes = tool.label, onDismiss = onClose) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (error == null) {
                DashboardSectionCard {
                    Text(stringResource(R.string.loading_profile_details))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            } else {
                DashboardSectionCard {
                    AccountErrorText(error)
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
                }
            }
        }
    }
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
        fullScreen = true,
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
        profileLabel = profile.name ?: profile.scope.profileId.value,
        accountLabel = accountLabel,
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
        fullScreen = true,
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
        fullScreen = true,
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
        fullScreen = true,
    )
}

@Composable
private fun BulkTool(
    accounts: AccountsViewModel,
    accountId: AccountId,
    accountLabel: String,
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
        accountLabel = accountLabel,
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
        fullScreen = true,
    )
}
