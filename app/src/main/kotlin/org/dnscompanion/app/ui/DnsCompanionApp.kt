// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AnalyticsEntry
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.ProfileScope
import org.dnscompanion.app.accounts.ui.AccountsScreen
import org.dnscompanion.app.accounts.ui.AccountsUiState
import org.dnscompanion.app.accounts.ui.AccountsViewModel
import org.dnscompanion.app.accounts.ui.ProfileSetupScreen
import org.dnscompanion.app.accounts.ui.ProfileSetupState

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

@Composable
fun DnsCompanionApp(accounts: AccountsViewModel) {
    val navController = rememberNavController()
    val entry by navController.currentBackStackEntryAsState()
    val state by accounts.state.collectAsStateWithLifecycle()
    val route = entry?.destination?.route
    val tab = DashboardTab.entries.firstOrNull { it.route == route }
    var writeInProgress by remember { mutableStateOf(false) }
    var pendingMoreTool by remember { mutableStateOf<MoreTool?>(null) }
    val homeOverviewCache = remember { mutableStateMapOf<ProfileScope, List<AnalyticsEntry>>() }
    val selectProfile = { navController.navigate(ACCOUNTS) { launchSingleTop = true } }
    val openSetup = { navController.navigate(PROFILE_SETUP) { launchSingleTop = true } }

    fun selectTab(destination: DashboardTab) {
        if (writeInProgress || route == destination.route) return
        navController.navigate(destination.route) {
            popUpTo(DashboardTab.HOME.route)
            launchSingleTop = true
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (tab != null) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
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
        },
    ) { insets ->
        Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
            NavHost(
                navController = navController,
                startDestination = DashboardTab.HOME.route,
                modifier = Modifier.widthIn(max = 760.dp).fillMaxSize(),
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
                    )
                }
                composable(DashboardTab.CONFIG.route) {
                    ActiveProfilePage(state, R.string.tab_config, selectProfile) { profile, label ->
                        ConfigPage(accounts, profile, label, selectProfile) { writeInProgress = it }
                    }
                }
                composable(DashboardTab.ANALYTICS.route) {
                    ActiveProfilePage(state, R.string.analytics_open, selectProfile) { profile, label ->
                        AnalyticsTab(profile, label, selectProfile) { accounts.readAnalytics(profile.scope, it) }
                    }
                }
                composable(DashboardTab.LOGS.route) {
                    ActiveProfilePage(state, R.string.logs_open, selectProfile) { profile, label ->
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
                        )
                    }
                }
                composable(DashboardTab.MORE.route) {
                    key(state.workspace?.activeAccountId, state.selectedScope) {
                        MorePage(
                            state = state,
                            accounts = accounts,
                            onAccounts = selectProfile,
                            onSetup = openSetup,
                            onAbout = { navController.navigate(ABOUT) { launchSingleTop = true } },
                            initialTool = pendingMoreTool,
                            onInitialToolConsumed = { pendingMoreTool = null },
                            onLocalDataCleared = {
                                homeOverviewCache.clear()
                                selectTab(DashboardTab.HOME)
                            },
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
    BackHandler(enabled = writeInProgress) { }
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
