// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import org.dnscompanion.app.ACTION_LIVE_LOGS
import org.dnscompanion.app.ACTION_RECENTLY_BLOCKED
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AnalyticsDimension
import org.dnscompanion.app.accounts.domain.AnalyticsEntry
import org.dnscompanion.app.accounts.domain.AnalyticsQuery
import org.dnscompanion.app.accounts.domain.DomainListKind
import org.dnscompanion.app.accounts.domain.LogEntry
import org.dnscompanion.app.accounts.domain.LogsQuery
import org.dnscompanion.app.accounts.domain.ProfileConfiguration
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.ProfileScope
import org.dnscompanion.app.accounts.ui.AccountsScreen
import org.dnscompanion.app.accounts.ui.AccountsUiState
import org.dnscompanion.app.accounts.ui.AccountsViewModel
import org.dnscompanion.app.accounts.ui.ProfileDetailsState
import org.dnscompanion.app.accounts.ui.ProfileSetupScreen
import org.dnscompanion.app.accounts.ui.ProfileSetupState
import org.dnscompanion.app.accounts.ui.label
import java.time.Instant
import java.time.temporal.ChronoUnit

private const val ACCOUNTS = "accounts"
private const val ABOUT = "about"
private const val PROFILE_SETUP = "profile-setup"

private enum class DashboardTab(
    val route: String,
    @get:StringRes val label: Int,
    @get:DrawableRes val icon: Int,
) {
    HOME("home", R.string.tab_home, R.drawable.ic_nav_home),
    CONFIG("config", R.string.tab_config, R.drawable.ic_nav_config),
    ANALYTICS("analytics", R.string.analytics_open, R.drawable.ic_nav_analytics),
    LOGS("logs", R.string.logs_open, R.drawable.ic_nav_logs),
    MORE("more", R.string.tab_more, R.drawable.ic_nav_more),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DnsCompanionApp(
    accounts: AccountsViewModel,
    appearance: AppearanceSettings = AppearanceSettings(),
    onAppearanceChange: (AppearanceSettings) -> Unit = {},
    shortcutAction: String? = null,
    onShortcutConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val entry by navController.currentBackStackEntryAsState()
    val state by accounts.state.collectAsStateWithLifecycle()
    val route = entry?.destination?.route
    val tab = DashboardTab.entries.firstOrNull { it.route == route }
    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()
    val undoLabel = stringResource(R.string.action_undo)
    var profileColorTags by remember { mutableStateOf(AppearancePreferences.loadProfileTags(context)) }
    var writeInProgress by remember { mutableStateOf(false) }
    var pendingMoreTool by remember { mutableStateOf<MoreTool?>(null) }
    var pendingLogsBlockedFilter by remember { mutableStateOf(false) }
    var pendingInvestigation by remember { mutableStateOf<Pair<ProfileScope, LogsQuery>?>(null) }
    var homeQueryDetail by remember(state.selectedScope) { mutableStateOf<LogEntry?>(null) }
    var pendingLogsAutoLive by remember { mutableStateOf(false) }
    var pendingConfigCategory by remember { mutableStateOf<Int?>(null) }
    var showProfileSwitcher by remember { mutableStateOf(false) }
    val homeOverviewCache = remember { mutableStateMapOf<ProfileScope, List<AnalyticsEntry>>() }
    val recentBlockedCache = remember { mutableStateMapOf<ProfileScope, List<LogEntry>>() }
    val homeConfigCache = remember { mutableStateMapOf<ProfileScope, ProfileConfiguration>() }
    val homeTopReasonsCache = remember { mutableStateMapOf<ProfileScope, List<AnalyticsEntry>>() }
    val selectProfile = { navController.navigate(ACCOUNTS) { launchSingleTop = true } }
    val openSetup = { navController.navigate(PROFILE_SETUP) { launchSingleTop = true } }
    val accountProfiles = state.activeProfiles?.profiles.orEmpty()
    val knownAccounts = state.workspace?.accounts?.map { it.id }
    LaunchedEffect(knownAccounts) {
        if (knownAccounts != null) LogFavoritePreferences.retainAccounts(context, knownAccounts)
    }
    val quickSwitchCallback: (() -> Unit)? =
        if (accountProfiles.isNotEmpty()) {
            { showProfileSwitcher = true }
        } else {
            null
        }
    val showMessage: (String) -> Unit = { message ->
        uiScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }
    val showUndo: (String, () -> Unit) -> Unit = { message, onUndo ->
        uiScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result =
                snackbarHostState.showSnackbar(
                    message = message,
                    actionLabel = undoLabel,
                    duration = SnackbarDuration.Short,
                )
            if (result == SnackbarResult.ActionPerformed) {
                onUndo()
            }
        }
    }
    val updateProfileTag: (ProfileScope, ProfileColorTag) -> Unit = { scope, tag ->
        val key = profileTagStorageKey(scope)
        AppearancePreferences.saveProfileTag(context, key, tag)
        profileColorTags =
            if (tag == ProfileColorTag.NONE) {
                profileColorTags - key
            } else {
                profileColorTags + (key to tag)
            }
    }
    val loadDevices: suspend (ProfileRef) -> List<AnalyticsEntry> = { target ->
        val now = Instant.now()
        accounts
            .readAnalytics(
                target.scope,
                AnalyticsQuery(
                    dimension = AnalyticsDimension.DEVICES,
                    from = now.minus(7, ChronoUnit.DAYS).toString(),
                    to = now.toString(),
                    limit = 50,
                ),
            ).entries
    }

    fun selectTab(destination: DashboardTab) {
        if (writeInProgress || route == destination.route) return
        navController.navigate(destination.route) {
            popUpTo(DashboardTab.HOME.route)
            launchSingleTop = true
        }
    }

    LaunchedEffect(shortcutAction) {
        when (shortcutAction) {
            ACTION_RECENTLY_BLOCKED -> {
                pendingInvestigation = null
                pendingLogsBlockedFilter = true
                onShortcutConsumed()
                if (!writeInProgress) selectTab(DashboardTab.LOGS)
            }
            ACTION_LIVE_LOGS -> {
                pendingLogsAutoLive = true
                onShortcutConsumed()
                if (!writeInProgress) selectTab(DashboardTab.LOGS)
            }
        }
    }

    CompositionLocalProvider(LocalProfileColorTags provides profileColorTags) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (tab != null) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            tonalElevation = 0.dp,
                        ) {
                            DashboardTab.entries.forEach { destination ->
                                NavigationBarItem(
                                    selected = destination == tab,
                                    enabled = !writeInProgress,
                                    onClick = { selectTab(destination) },
                                    icon = { Icon(painterResource(destination.icon), contentDescription = null) },
                                    label = {
                                        Text(stringResource(destination.label), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    },
                                    colors =
                                        NavigationBarItemDefaults.colors(
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                    modifier = Modifier.testTag("tab-${destination.route}"),
                                )
                            }
                        }
                    }
                }
            },
        ) { insets ->
            Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
                NavHost(
                    navController = navController,
                    startDestination = DashboardTab.HOME.route,
                    modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
                    enterTransition = { fadeIn(animationSpec = tween(150)) },
                    exitTransition = { fadeOut(animationSpec = tween(120)) },
                ) {
                    composable(DashboardTab.HOME.route) {
                        val activeScope = state.selectedScope
                        HomePage(
                            state = state,
                            onAddAccount = {
                                accounts.startAdding()
                                selectProfile()
                            },
                            onSelectProfile = selectProfile,
                            onConfig = { selectTab(DashboardTab.CONFIG) },
                            onAnalytics = { selectTab(DashboardTab.ANALYTICS) },
                            onSetup = openSetup,
                            onPresets = {
                                pendingMoreTool = MoreTool.PRESETS
                                selectTab(DashboardTab.MORE)
                            },
                            onSnapshots = {
                                pendingMoreTool = MoreTool.SNAPSHOTS
                                selectTab(DashboardTab.MORE)
                            },
                            onRetry = accounts::loadWorkspace,
                            readAnalytics = { target, query -> accounts.readAnalytics(target.scope, query) },
                            cachedOverview = activeScope?.let { homeOverviewCache[it] },
                            onOverviewLoaded = { entries ->
                                if (activeScope != null) {
                                    homeOverviewCache[activeScope] = entries
                                }
                            },
                            readRecentBlocked = { target, query -> accounts.readLogs(target.scope, query) },
                            onAllowDomain = { target, domain ->
                                accounts.addDomainRule(target.scope, DomainListKind.ALLOWLIST, domain)
                            },
                            onViewBlockedLogs = {
                                pendingInvestigation = null
                                pendingLogsBlockedFilter = true
                                selectTab(DashboardTab.LOGS)
                            },
                            onInspectBlocked = { homeQueryDetail = it },
                            cachedRecentBlocked = activeScope?.let { recentBlockedCache[it] },
                            onRecentBlockedLoaded = { entries ->
                                if (activeScope != null) {
                                    recentBlockedCache[activeScope] = entries
                                }
                            },
                            readConfigSummary = { target ->
                                (accounts.profileDetails(target.scope).firstOrNull() as? ProfileDetailsState.Ready)
                                    ?.details
                                    ?.configuration
                            },
                            cachedConfig = activeScope?.let { homeConfigCache[it] },
                            onConfigLoaded = { config ->
                                if (activeScope != null) {
                                    homeConfigCache[activeScope] = config
                                }
                            },
                            readTopReasons = { target, query -> accounts.readAnalytics(target.scope, query) },
                            cachedTopReasons = activeScope?.let { homeTopReasonsCache[it] },
                            onTopReasonsLoaded = { entries ->
                                if (activeScope != null) {
                                    homeTopReasonsCache[activeScope] = entries
                                }
                            },
                            onQuickSwitchProfile = quickSwitchCallback,
                            onShowMessage = showMessage,
                        )
                        val detail = homeQueryDetail
                        if (detail != null && activeScope != null) {
                            ModalBottomSheet(
                                onDismissRequest = { homeQueryDetail = null },
                                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                            ) {
                                LogDetailSheetContent(
                                    entry = detail,
                                    onFilterByDomain = { domain ->
                                        homeQueryDetail = null
                                        if (state.selectedScope == activeScope) {
                                            pendingInvestigation = activeScope to LogsQuery(search = domain)
                                            pendingLogsBlockedFilter = true
                                            selectTab(DashboardTab.LOGS)
                                        }
                                    },
                                    onClose = { homeQueryDetail = null },
                                    onShowMessage = showMessage,
                                )
                            }
                        }
                    }
                    composable(DashboardTab.CONFIG.route) {
                        ActiveProfilePage(state, R.string.tab_config, selectProfile) { profile, label ->
                            ConfigPage(
                                accounts = accounts,
                                profile = profile,
                                accountLabel = label,
                                onSelectProfile = selectProfile,
                                onQuickSwitchProfile = quickSwitchCallback,
                                initialCategoryRes = pendingConfigCategory,
                                onInitialCategoryConsumed = { pendingConfigCategory = null },
                                onShowUndo = showUndo,
                            ) { writeInProgress = it }
                        }
                    }
                    composable(DashboardTab.ANALYTICS.route) {
                        ActiveProfilePage(state, R.string.analytics_open, selectProfile) { profile, label ->
                            AnalyticsTab(
                                profile = profile,
                                accountLabel = label,
                                onSelectProfile = selectProfile,
                                read = { accounts.readAnalytics(profile.scope, it) },
                                readDevices = { loadDevices(profile) },
                                readDeviceLogs = { accounts.readLogs(profile.scope, it) },
                                onQuickSwitchProfile = quickSwitchCallback,
                                onOpenBucket = { history ->
                                    if (state.selectedScope == profile.scope) {
                                        pendingInvestigation = profile.scope to history
                                        pendingLogsBlockedFilter = true
                                        selectTab(DashboardTab.LOGS)
                                    }
                                },
                            )
                        }
                    }
                    composable(DashboardTab.LOGS.route) {
                        ActiveProfilePage(state, R.string.logs_open, selectProfile) { profile, label ->
                            val investigation = pendingInvestigation
                            val matchesProfile = investigation == null || investigation.first == profile.scope
                            LaunchedEffect(profile.scope, investigation) {
                                if (!matchesProfile) {
                                    pendingInvestigation = null
                                    pendingLogsBlockedFilter = false
                                }
                            }
                            LogsTab(
                                profile = profile,
                                accountLabel = label,
                                onSelectProfile = selectProfile,
                                onWriteInProgress = { writeInProgress = it },
                                read = { accounts.readLogs(profile.scope, it) },
                                stream = { accounts.streamLogs(profile.scope, it) },
                                downloadCsv = { accounts.downloadLogsCsv(profile.scope) },
                                clear = { accounts.clearLogs(profile.scope) },
                                onAddDomainRule = { kind, domain -> accounts.addDomainRule(profile.scope, kind, domain) },
                                initialBlockedFilter = pendingLogsBlockedFilter && matchesProfile,
                                initialHistory = investigation?.takeIf { it.first == profile.scope }?.second,
                                onInitialFilterConsumed = {
                                    pendingLogsBlockedFilter = false
                                    pendingInvestigation = null
                                },
                                readDevices = { loadDevices(profile) },
                                initialAutoLive = pendingLogsAutoLive,
                                onInitialAutoLiveConsumed = { pendingLogsAutoLive = false },
                                onQuickSwitchProfile = quickSwitchCallback,
                                onOpenConfigCategory = { categoryRes ->
                                    pendingConfigCategory = categoryRes
                                    selectTab(DashboardTab.CONFIG)
                                },
                                onShowMessage = showMessage,
                                readDeviceAnalytics = { accounts.readAnalytics(profile.scope, it) },
                            )
                        }
                    }
                    composable(DashboardTab.MORE.route) {
                        key(state.workspace?.activeAccountId, state.selectedScope) {
                            MorePage(
                                state = state,
                                accounts = accounts,
                                onQuickSwitchProfile = quickSwitchCallback,
                                onAccounts = selectProfile,
                                onSetup = openSetup,
                                onAbout = { navController.navigate(ABOUT) { launchSingleTop = true } },
                                initialTool = pendingMoreTool,
                                onInitialToolConsumed = { pendingMoreTool = null },
                                onLocalDataCleared = {
                                    homeOverviewCache.clear()
                                    recentBlockedCache.clear()
                                    homeConfigCache.clear()
                                    homeTopReasonsCache.clear()
                                    AppearancePreferences.clearProfileTags(context)
                                    profileColorTags = emptyMap()
                                    selectTab(DashboardTab.HOME)
                                },
                                appearance = appearance,
                                onAppearanceChange = onAppearanceChange,
                            )
                        }
                    }
                    composable(ACCOUNTS) {
                        AccountsScreen(
                            state = state,
                            actions = accounts,
                            onBack = { navController.popBackStack() },
                            onOpenDetails = { selectTab(DashboardTab.CONFIG) },
                        )
                        BackHandler(enabled = state.busy) { }
                    }
                    composable(PROFILE_SETUP) {
                        ActiveProfilePage(state, R.string.setup_heading, selectProfile) { profile, label ->
                            var refresh by remember { mutableIntStateOf(0) }
                            val setup =
                                key(refresh) {
                                    val updates = remember { accounts.profileSetup(profile.scope) }
                                    updates.collectAsStateWithLifecycle(initialValue = ProfileSetupState.Loading).value
                                }
                            ProfileSetupScreen(profile, label, setup, { refresh++ }) { navController.popBackStack() }
                        }
                    }
                    composable(ABOUT) {
                        AboutPage(onBack = { navController.popBackStack() })
                    }
                }
            }
        }
        if (showProfileSwitcher) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showProfileSwitcher = false },
                sheetState = sheetState,
            ) {
                ProfileQuickSwitcherSheet(
                    profiles = accountProfiles,
                    selectedScope = state.selectedScope,
                    onSelect = { scope ->
                        showProfileSwitcher = false
                        accounts.selectProfile(scope)
                    },
                    onUpdateTag = updateProfileTag,
                    onManageAll = {
                        showProfileSwitcher = false
                        selectProfile()
                    },
                )
            }
        }
    }
    BackHandler(enabled = writeInProgress) { }
}

@Composable
private fun ProfileQuickSwitcherSheet(
    profiles: List<ProfileRef>,
    selectedScope: ProfileScope?,
    onSelect: (ProfileScope) -> Unit,
    onUpdateTag: (ProfileScope, ProfileColorTag) -> Unit,
    onManageAll: () -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val tags = LocalProfileColorTags.current
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            stringResource(R.string.profile_switcher_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        DashboardSectionCard(contentPadding = 0.dp) {
            profiles.forEachIndexed { index, target ->
                val isSelected = target.scope == selectedScope
                val (tagContainer, tagContent) = resolveProfileTagColors(target.scope)
                val hasCustomTag = tags.containsKey(profileTagStorageKey(target.scope))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        CategoryRowItem(
                            iconRes = R.drawable.ic_ui_shield,
                            title = target.name ?: stringResource(R.string.unnamed_profile),
                            subtitle =
                                stringResource(
                                    R.string.profile_details,
                                    stringResource(target.role.label()),
                                    target.scope.profileId.value,
                                ),
                            iconContainerColor =
                                when {
                                    hasCustomTag -> tagContainer
                                    isSelected -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                            iconContentColor =
                                when {
                                    hasCustomTag -> tagContent
                                    isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            onClick = { onSelect(target.scope) },
                        )
                    }
                }
                if (index < profiles.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 70.dp, end = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                }
            }
        }
        if (selectedScope != null) {
            val activeTag = tags[profileTagStorageKey(selectedScope)] ?: ProfileColorTag.NONE
            DashboardSectionCard(contentPadding = 12.dp) {
                Text(
                    stringResource(R.string.profile_tag_title),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    stringResource(R.string.profile_tag_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ProfileColorTag.entries.forEach { tag ->
                        val selected = tag == activeTag
                        val label =
                            stringResource(
                                when (tag) {
                                    ProfileColorTag.NONE -> R.string.profile_tag_none
                                    ProfileColorTag.BLUE -> R.string.profile_tag_blue
                                    ProfileColorTag.TEAL -> R.string.profile_tag_teal
                                    ProfileColorTag.AMBER -> R.string.profile_tag_amber
                                    ProfileColorTag.CORAL -> R.string.profile_tag_coral
                                    ProfileColorTag.PURPLE -> R.string.profile_tag_purple
                                },
                            )
                        val swatchColor =
                            (if (isDark) tag.darkContent else tag.lightContent)
                                ?: MaterialTheme.colorScheme.primary
                        Box(
                            modifier =
                                Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.RadioButton) { onUpdateTag(selectedScope, tag) }
                                    .semantics { contentDescription = label },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor.copy(alpha = if (tag == ProfileColorTag.NONE) 0.25f else 1f))
                                        .border(
                                            border =
                                                BorderStroke(
                                                    width = if (selected) 3.dp else 1.dp,
                                                    color =
                                                        if (selected) {
                                                            MaterialTheme.colorScheme.onSurface
                                                        } else {
                                                            MaterialTheme.colorScheme.outlineVariant
                                                        },
                                                ),
                                            shape = CircleShape,
                                        ),
                            )
                        }
                    }
                }
            }
        }
        FilledTonalButton(
            onClick = onManageAll,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp),
        ) {
            Text(stringResource(R.string.profile_switcher_manage))
        }
    }
}

@Composable
private fun ActiveProfilePage(
    state: AccountsUiState,
    @StringRes title: Int,
    onSelectProfile: () -> Unit,
    content: @Composable (ProfileRef, String) -> Unit,
) {
    val profile = state.selectedProfile
    val account = state.workspace?.activeAccount
    if (profile != null && account != null) {
        key(profile.scope) { content(profile, account.label) }
    } else {
        ProfileRequiredPage(state, title, onSelectProfile)
    }
}
