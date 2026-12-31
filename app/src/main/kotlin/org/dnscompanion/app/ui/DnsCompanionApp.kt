// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.launch
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AnalyticsDimension
import org.dnscompanion.app.accounts.domain.AnalyticsPage
import org.dnscompanion.app.accounts.domain.AnalyticsQuery
import org.dnscompanion.app.accounts.domain.BulkExecutionSummary
import org.dnscompanion.app.accounts.domain.BulkTargetPreflight
import org.dnscompanion.app.accounts.domain.ConfigurationComparison
import org.dnscompanion.app.accounts.domain.DomainListKind
import org.dnscompanion.app.accounts.domain.LogPage
import org.dnscompanion.app.accounts.domain.LogsQuery
import org.dnscompanion.app.accounts.domain.ParentalCatalogKind
import org.dnscompanion.app.accounts.domain.PrivacyCatalogKind
import org.dnscompanion.app.accounts.domain.ProfileMember
import org.dnscompanion.app.accounts.domain.ProfileSetting
import org.dnscompanion.app.accounts.domain.ProfileSnapshot
import org.dnscompanion.app.accounts.domain.RestorationOutcome
import org.dnscompanion.app.accounts.domain.canEditConfiguration
import org.dnscompanion.app.accounts.ui.AccountsScreen
import org.dnscompanion.app.accounts.ui.AccountsViewModel
import org.dnscompanion.app.accounts.ui.AnalyticsDialog
import org.dnscompanion.app.accounts.ui.BulkEditDialog
import org.dnscompanion.app.accounts.ui.CatalogState
import org.dnscompanion.app.accounts.ui.CompareProfilesDialog
import org.dnscompanion.app.accounts.ui.LogsDialog
import org.dnscompanion.app.accounts.ui.PresetsDialog
import org.dnscompanion.app.accounts.ui.ProfileDetailsScreen
import org.dnscompanion.app.accounts.ui.ProfileDetailsState
import org.dnscompanion.app.accounts.ui.ProfileSetupScreen
import org.dnscompanion.app.accounts.ui.ProfileSetupState
import org.dnscompanion.app.accounts.ui.SettingUpdateOutcome
import org.dnscompanion.app.accounts.ui.SharingDialog
import org.dnscompanion.app.accounts.ui.SnapshotsDialog

private const val WELCOME = "welcome"
private const val ABOUT = "about"
private const val PROFILE_DETAILS = "profile-details"
private const val PROFILE_SETUP = "profile-setup"

@Composable
fun DnsCompanionApp(accounts: AccountsViewModel) {
    val navController = rememberNavController()

    Scaffold { insets ->
        NavHost(
            navController = navController,
            startDestination = WELCOME,
            modifier = Modifier.padding(insets),
        ) {
            composable(WELCOME) {
                val state by accounts.state.collectAsStateWithLifecycle()
                var showBulk by remember { mutableStateOf(false) }
                var bulkBusy by remember { mutableStateOf(false) }
                var bulkPreflight by remember { mutableStateOf<List<BulkTargetPreflight>?>(null) }
                var bulkSummary by remember { mutableStateOf<BulkExecutionSummary?>(null) }
                val bulkScope = rememberCoroutineScope()
                AccountsScreen(
                    state = state,
                    actions = accounts,
                    onAbout = { navController.navigate(ABOUT) { launchSingleTop = true } },
                    onOpenDetails = { navController.navigate(PROFILE_DETAILS) { launchSingleTop = true } },
                    onOpenSetup = { navController.navigate(PROFILE_SETUP) { launchSingleTop = true } },
                    onOpenBulk = {
                        bulkPreflight = null
                        bulkSummary = null
                        showBulk = true
                    },
                )
                val activeAccountId = state.workspace?.activeAccountId
                if (showBulk && activeAccountId != null) {
                    BulkEditDialog(
                        profiles = state.activeProfiles?.profiles.orEmpty(),
                        presets = accounts.curatedPresets(),
                        preflight = bulkPreflight,
                        summary = bulkSummary,
                        busy = bulkBusy,
                        onPreflight = { targets, manifest ->
                            bulkBusy = true
                            bulkScope.launch {
                                try {
                                    bulkPreflight = accounts.preflightBulkPreset(activeAccountId, targets, manifest)
                                } finally {
                                    bulkBusy = false
                                }
                            }
                        },
                        onExecute = { targets, manifest ->
                            bulkBusy = true
                            bulkScope.launch {
                                try {
                                    bulkSummary = accounts.executeBulkPreset(activeAccountId, targets, manifest)
                                } finally {
                                    bulkBusy = false
                                }
                            }
                        },
                        onDismiss = { showBulk = false },
                    )
                }
            }
            composable(PROFILE_DETAILS) {
                val state by accounts.state.collectAsStateWithLifecycle()
                val profile = state.selectedProfile
                val account = state.workspace?.activeAccount
                if (profile != null && account != null) {
                    var refresh by remember(profile.scope) { mutableIntStateOf(0) }
                    var details by remember(profile.scope, refresh) {
                        mutableStateOf<ProfileDetailsState>(ProfileDetailsState.Loading)
                    }
                    var pendingSetting by remember(profile.scope) { mutableStateOf<ProfileSetting?>(null) }
                    var busyAction by remember(profile.scope) { mutableStateOf(false) }
                    var settingNotice by remember(profile.scope, refresh) { mutableStateOf<Int?>(null) }
                    var settingError by remember(profile.scope, refresh) { mutableStateOf<AccountError?>(null) }
                    var blocklistCatalog by remember(profile.scope) { mutableStateOf<CatalogState>(CatalogState.Idle) }
                    var nativeCatalog by remember(profile.scope) { mutableStateOf<CatalogState>(CatalogState.Idle) }
                    var servicesCatalog by remember(profile.scope) { mutableStateOf<CatalogState>(CatalogState.Idle) }
                    var categoriesCatalog by remember(profile.scope) { mutableStateOf<CatalogState>(CatalogState.Idle) }
                    var showSnapshots by remember(profile.scope) { mutableStateOf(false) }
                    var savedSnapshots by remember(profile.scope) { mutableStateOf<List<ProfileSnapshot>>(emptyList()) }
                    var restorationOutcome by remember(profile.scope) { mutableStateOf<RestorationOutcome?>(null) }
                    var showCompare by remember(profile.scope) { mutableStateOf(false) }
                    var comparison by remember(profile.scope) { mutableStateOf<ConfigurationComparison?>(null) }
                    var compareError by remember(profile.scope) { mutableStateOf<AccountError?>(null) }
                    var showPresets by remember(profile.scope) { mutableStateOf(false) }
                    var presetOutcome by remember(profile.scope) { mutableStateOf<RestorationOutcome?>(null) }
                    var showAnalytics by remember(profile.scope) { mutableStateOf(false) }
                    var analyticsLoading by remember(profile.scope) { mutableStateOf(false) }
                    var analyticsPage by remember(profile.scope) { mutableStateOf<AnalyticsPage?>(null) }
                    var analyticsError by remember(profile.scope) { mutableStateOf<AccountError?>(null) }
                    var showLogs by remember(profile.scope) { mutableStateOf(false) }
                    var logsLoading by remember(profile.scope) { mutableStateOf(false) }
                    var logsPage by remember(profile.scope) { mutableStateOf<LogPage?>(null) }
                    var logsError by remember(profile.scope) { mutableStateOf<AccountError?>(null) }
                    var showSharing by remember(profile.scope) { mutableStateOf(false) }
                    var sharingBusy by remember(profile.scope) { mutableStateOf(false) }
                    var members by remember(profile.scope) { mutableStateOf<List<ProfileMember>?>(null) }
                    var sharingError by remember(profile.scope) { mutableStateOf<AccountError?>(null) }
                    val coroutineScope = rememberCoroutineScope()
                    val runMutation: (ProfileSetting?, suspend () -> SettingUpdateOutcome) -> Unit = { setting, call ->
                        if (pendingSetting == null && !busyAction) {
                            pendingSetting = setting
                            busyAction = setting == null
                            settingNotice = null
                            settingError = null
                            coroutineScope.launch {
                                when (val outcome = call()) {
                                    is SettingUpdateOutcome.Updated -> {
                                        details = ProfileDetailsState.Ready(outcome.details)
                                        settingNotice =
                                            if (outcome.verified) {
                                                R.string.config_setting_verified
                                            } else {
                                                R.string.config_setting_unverified
                                            }
                                    }
                                    SettingUpdateOutcome.Unverified -> {
                                        settingNotice = R.string.config_setting_unverified
                                    }
                                    is SettingUpdateOutcome.Failed -> {
                                        settingError = outcome.error
                                    }
                                }
                                pendingSetting = null
                                busyAction = false
                            }
                        }
                    }
                    LaunchedEffect(profile.scope, refresh) {
                        accounts.profileDetails(profile.scope).collect { details = it }
                    }
                    key(profile.scope) {
                        ProfileDetailsScreen(
                            profile = profile,
                            accountLabel = account.label,
                            state = details,
                            onRefresh = { refresh++ },
                            onBack = { navController.popBackStack() },
                            pendingSetting = pendingSetting,
                            busyAction = busyAction,
                            settingNotice = settingNotice,
                            settingError = settingError,
                            blocklistCatalog = blocklistCatalog,
                            nativeCatalog = nativeCatalog,
                            servicesCatalog = servicesCatalog,
                            categoriesCatalog = categoriesCatalog,
                            onToggleSecurity = { setting, enabled ->
                                runMutation(setting) { accounts.updateSecurity(profile.scope, setting, enabled) }
                            },
                            onTogglePrivacy = { setting, enabled ->
                                runMutation(setting) { accounts.updatePrivacy(profile.scope, setting, enabled) }
                            },
                            onToggleParental = { setting, enabled ->
                                runMutation(setting) { accounts.updateParental(profile.scope, setting, enabled) }
                            },
                            onLoadCatalog = { kind ->
                                if (kind == PrivacyCatalogKind.BLOCKLISTS) {
                                    blocklistCatalog = CatalogState.Loading
                                } else {
                                    nativeCatalog = CatalogState.Loading
                                }
                                coroutineScope.launch {
                                    val loaded = accounts.loadCatalog(profile.scope, kind)
                                    if (kind == PrivacyCatalogKind.BLOCKLISTS) {
                                        blocklistCatalog = loaded
                                    } else {
                                        nativeCatalog = loaded
                                    }
                                }
                            },
                            onAddPrivacyItem = { kind, entryId ->
                                runMutation(null) { accounts.addPrivacyItem(profile.scope, kind, entryId) }
                            },
                            onRemovePrivacyItem = { kind, entryId ->
                                runMutation(null) { accounts.removePrivacyItem(profile.scope, kind, entryId) }
                            },
                            onLoadParentalCatalog = { kind ->
                                if (kind == ParentalCatalogKind.SERVICES) {
                                    servicesCatalog = CatalogState.Loading
                                } else {
                                    categoriesCatalog = CatalogState.Loading
                                }
                                coroutineScope.launch {
                                    val loaded = accounts.loadParentalCatalog(profile.scope, kind)
                                    if (kind == ParentalCatalogKind.SERVICES) {
                                        servicesCatalog = loaded
                                    } else {
                                        categoriesCatalog = loaded
                                    }
                                }
                            },
                            onAddParentalRule = { kind, entryId ->
                                runMutation(null) {
                                    accounts.addParentalRule(profile.scope, kind, entryId, active = true, recreation = false)
                                }
                            },
                            onUpdateParentalRule = { kind, entryId, active, recreation ->
                                runMutation(null) {
                                    accounts.updateParentalRule(profile.scope, kind, entryId, active, recreation)
                                }
                            },
                            onRemoveParentalRule = { kind, entryId ->
                                runMutation(null) { accounts.removeParentalRule(profile.scope, kind, entryId) }
                            },
                            onUpdateRecreation = { schedule ->
                                runMutation(null) { accounts.updateRecreationSchedule(profile.scope, schedule) }
                            },
                            onAddDomainRule = { kind, domain ->
                                runMutation(null) { accounts.addDomainRule(profile.scope, kind, domain) }
                            },
                            onToggleDomainRule = { kind, domain, active ->
                                runMutation(null) { accounts.setDomainRuleActive(profile.scope, kind, domain, active) }
                            },
                            onRemoveDomainRule = { kind, domain ->
                                runMutation(null) { accounts.removeDomainRule(profile.scope, kind, domain) }
                            },
                            onReplaceDomainList = { kind, entries ->
                                runMutation(null) { accounts.replaceDomainList(profile.scope, kind, entries) }
                            },
                            onAddRewrite = { existing, name, content ->
                                runMutation(null) { accounts.addRewrite(profile.scope, existing, name, content) }
                            },
                            onReplaceRewrite = { existing, oldId, name, content ->
                                runMutation(null) { accounts.replaceRewrite(profile.scope, existing, oldId, name, content) }
                            },
                            onRemoveRewrite = { rewriteId ->
                                runMutation(null) { accounts.removeRewrite(profile.scope, rewriteId) }
                            },
                            onToggleSettings = { setting, enabled ->
                                runMutation(setting) { accounts.updateSettingsToggle(profile.scope, setting, enabled) }
                            },
                            onUpdateRetention = { seconds ->
                                runMutation(null) { accounts.updateLogRetention(profile.scope, seconds) }
                            },
                            onUpdateLogLocation = { location ->
                                runMutation(null) { accounts.updateLogLocation(profile.scope, location) }
                            },
                            onOpenSnapshots = {
                                showSnapshots = true
                                restorationOutcome = null
                                coroutineScope.launch {
                                    savedSnapshots = accounts.listSnapshots(profile.scope)
                                }
                            },
                            onOpenCompare = {
                                showCompare = true
                                comparison = null
                                compareError = null
                            },
                            onOpenPresets = {
                                showPresets = true
                                presetOutcome = null
                            },
                            onOpenAnalytics = {
                                showAnalytics = true
                                analyticsError = null
                                analyticsLoading = true
                                coroutineScope.launch {
                                    try {
                                        analyticsPage =
                                            accounts.readAnalytics(
                                                profile.scope,
                                                AnalyticsQuery(AnalyticsDimension.STATUS),
                                            )
                                    } catch (failure: AccountFailure) {
                                        analyticsError = failure.error
                                    } finally {
                                        analyticsLoading = false
                                    }
                                }
                            },
                            onOpenLogs = {
                                showLogs = true
                                logsError = null
                                logsLoading = true
                                coroutineScope.launch {
                                    try {
                                        logsPage = accounts.readLogs(profile.scope, LogsQuery())
                                    } catch (failure: AccountFailure) {
                                        logsError = failure.error
                                    } finally {
                                        logsLoading = false
                                    }
                                }
                            },
                            onOpenSharing = {
                                showSharing = true
                                sharingError = null
                                sharingBusy = true
                                coroutineScope.launch {
                                    try {
                                        members = accounts.listMembers(profile.scope)
                                    } catch (failure: AccountFailure) {
                                        sharingError = failure.error
                                    } finally {
                                        sharingBusy = false
                                    }
                                }
                            },
                        )
                        val readyConfig = (details as? ProfileDetailsState.Ready)?.details?.configuration
                        if (showSnapshots && readyConfig != null) {
                            SnapshotsDialog(
                                currentConfig = readyConfig,
                                snapshots = savedSnapshots,
                                canEdit = profile.role.canEditConfiguration(),
                                busy = busyAction,
                                restorationOutcome = restorationOutcome,
                                onSaveSnapshot = {
                                    coroutineScope.launch {
                                        accounts.captureSnapshot(profile.scope, account.label, readyConfig)
                                        savedSnapshots = accounts.listSnapshots(profile.scope)
                                    }
                                },
                                onDeleteSnapshot = { snapshotId ->
                                    coroutineScope.launch {
                                        accounts.deleteSnapshot(profile.scope, snapshotId)
                                        savedSnapshots = accounts.listSnapshots(profile.scope)
                                    }
                                },
                                onExportJson = { accounts.exportBackupJson(readyConfig, account.label) },
                                onImportJson = { raw -> accounts.importBackupJson(raw, profile.scope) },
                                onRestore = { target ->
                                    busyAction = true
                                    coroutineScope.launch {
                                        try {
                                            val outcome = accounts.restoreConfiguration(profile.scope, readyConfig, target)
                                            restorationOutcome = outcome
                                            val finalDetails = outcome.finalDetails
                                            if (finalDetails != null) {
                                                details = ProfileDetailsState.Ready(finalDetails)
                                            }
                                        } catch (failure: AccountFailure) {
                                            settingError = failure.error
                                        } finally {
                                            busyAction = false
                                        }
                                    }
                                },
                                onDismiss = { showSnapshots = false },
                            )
                        }
                        if (showCompare) {
                            val candidates =
                                state.activeProfiles
                                    ?.profiles
                                    .orEmpty()
                                    .filter { it.scope != profile.scope }
                            CompareProfilesDialog(
                                candidates = candidates,
                                comparison = comparison,
                                error = compareError,
                                onSelectCandidate = { other ->
                                    compareError = null
                                    coroutineScope.launch {
                                        try {
                                            comparison = accounts.compareWithProfile(profile.scope, other.scope)
                                        } catch (failure: AccountFailure) {
                                            compareError = failure.error
                                        }
                                    }
                                },
                                onDismiss = { showCompare = false },
                            )
                        }
                        if (showPresets && readyConfig != null) {
                            PresetsDialog(
                                presets = accounts.curatedPresets(),
                                canEdit = profile.role.canEditConfiguration(),
                                busy = busyAction,
                                outcome = presetOutcome,
                                onPreview = { manifest ->
                                    accounts.previewPreset(manifest, readyConfig)
                                },
                                onExportJson = { manifest -> accounts.exportPresetJson(manifest) },
                                onImportJson = { raw -> accounts.importPresetJson(raw) },
                                onApply = { preview, selected ->
                                    busyAction = true
                                    coroutineScope.launch {
                                        try {
                                            val result =
                                                accounts.applyPreset(
                                                    profile.scope,
                                                    account.label,
                                                    readyConfig,
                                                    preview,
                                                    selected,
                                                )
                                            presetOutcome = result
                                            val finalDetails = result.finalDetails
                                            if (finalDetails != null) {
                                                details = ProfileDetailsState.Ready(finalDetails)
                                            }
                                        } catch (failure: AccountFailure) {
                                            settingError = failure.error
                                        } finally {
                                            busyAction = false
                                        }
                                    }
                                },
                                onDismiss = { showPresets = false },
                            )
                        }
                        if (showAnalytics) {
                            AnalyticsDialog(
                                loading = analyticsLoading,
                                page = analyticsPage,
                                error = analyticsError,
                                onLoad = { query ->
                                    analyticsLoading = true
                                    analyticsError = null
                                    coroutineScope.launch {
                                        try {
                                            analyticsPage = accounts.readAnalytics(profile.scope, query)
                                        } catch (failure: AccountFailure) {
                                            analyticsError = failure.error
                                        } finally {
                                            analyticsLoading = false
                                        }
                                    }
                                },
                                onDismiss = { showAnalytics = false },
                            )
                        }
                        if (showLogs) {
                            LogsDialog(
                                canEdit = profile.role.canEditConfiguration(),
                                loading = logsLoading,
                                page = logsPage,
                                error = logsError,
                                onLoad = { query ->
                                    logsLoading = true
                                    logsError = null
                                    coroutineScope.launch {
                                        try {
                                            logsPage = accounts.readLogs(profile.scope, query)
                                        } catch (failure: AccountFailure) {
                                            logsError = failure.error
                                        } finally {
                                            logsLoading = false
                                        }
                                    }
                                },
                                onStream = { lastEventId -> accounts.streamLogs(profile.scope, lastEventId) },
                                onDownloadCsv = { accounts.downloadLogsCsv(profile.scope) },
                                onClearLogs = {
                                    logsLoading = true
                                    logsError = null
                                    coroutineScope.launch {
                                        try {
                                            accounts.clearLogs(profile.scope)
                                            logsPage = accounts.readLogs(profile.scope, LogsQuery())
                                        } catch (failure: AccountFailure) {
                                            logsError = failure.error
                                        } finally {
                                            logsLoading = false
                                        }
                                    }
                                },
                                onDismiss = { showLogs = false },
                            )
                        }
                        if (showSharing) {
                            SharingDialog(
                                role = profile.role,
                                members = members,
                                busy = sharingBusy,
                                error = sharingError,
                                onInvite = { email, memberRole ->
                                    sharingBusy = true
                                    sharingError = null
                                    coroutineScope.launch {
                                        try {
                                            members =
                                                accounts.inviteMember(
                                                    profile.scope,
                                                    members?.size ?: 0,
                                                    email,
                                                    memberRole,
                                                )
                                        } catch (failure: AccountFailure) {
                                            sharingError = failure.error
                                        } finally {
                                            sharingBusy = false
                                        }
                                    }
                                },
                                onUpdateRole = { email, memberRole ->
                                    sharingBusy = true
                                    sharingError = null
                                    coroutineScope.launch {
                                        try {
                                            members = accounts.updateMemberRole(profile.scope, email, memberRole)
                                        } catch (failure: AccountFailure) {
                                            sharingError = failure.error
                                        } finally {
                                            sharingBusy = false
                                        }
                                    }
                                },
                                onRevoke = { email ->
                                    sharingBusy = true
                                    sharingError = null
                                    coroutineScope.launch {
                                        try {
                                            members = accounts.revokeMember(profile.scope, email)
                                        } catch (failure: AccountFailure) {
                                            sharingError = failure.error
                                        } finally {
                                            sharingBusy = false
                                        }
                                    }
                                },
                                onDismiss = { showSharing = false },
                            )
                        }
                    }
                } else {
                    InformationScreen(R.string.open_profile_details) {
                        Text(
                            stringResource(
                                if (state.busy || state.loadingProfiles || (state.workspace == null && state.error == null)) {
                                    R.string.loading_profile_details
                                } else {
                                    R.string.error_profile_unavailable
                                },
                            ),
                        )
                        TextButton(onClick = { navController.popBackStack() }) { Text(stringResource(R.string.navigate_back)) }
                    }
                }
            }
            composable(PROFILE_SETUP) {
                val state by accounts.state.collectAsStateWithLifecycle()
                val profile = state.selectedProfile
                val account = state.workspace?.activeAccount
                if (profile != null && account != null) {
                    var refresh by remember(profile.scope) { mutableIntStateOf(0) }
                    val setup =
                        key(profile.scope, refresh) {
                            val updates = remember { accounts.profileSetup(profile.scope) }
                            updates.collectAsStateWithLifecycle(initialValue = ProfileSetupState.Loading).value
                        }
                    key(profile.scope) {
                        ProfileSetupScreen(profile, account.label, setup, { refresh++ }) { navController.popBackStack() }
                    }
                } else {
                    InformationScreen(R.string.setup_heading) {
                        Text(stringResource(R.string.error_profile_unavailable))
                        TextButton(onClick = { navController.popBackStack() }) { Text(stringResource(R.string.navigate_back)) }
                    }
                }
            }
            composable(ABOUT) {
                InformationScreen(R.string.about_heading) {
                    Text(stringResource(R.string.about_description))
                    Text(stringResource(R.string.about_privacy))
                    TextButton(onClick = { navController.popBackStack() }) {
                        Text(stringResource(R.string.navigate_back))
                    }
                }
            }
        }
    }
}

@Composable
private fun InformationScreen(
    @StringRes headingRes: Int,
    content: @Composable () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(headingRes),
            modifier = Modifier.fillMaxWidth().semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
        )
        content()
    }
}
