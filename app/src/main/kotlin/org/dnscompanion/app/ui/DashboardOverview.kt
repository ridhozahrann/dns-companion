// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AnalyticsDimension
import org.dnscompanion.app.accounts.domain.AnalyticsEntry
import org.dnscompanion.app.accounts.domain.AnalyticsPage
import org.dnscompanion.app.accounts.domain.AnalyticsQuery
import org.dnscompanion.app.accounts.domain.LogEntry
import org.dnscompanion.app.accounts.domain.LogPage
import org.dnscompanion.app.accounts.domain.LogsQuery
import org.dnscompanion.app.accounts.domain.ProfileConfiguration
import org.dnscompanion.app.accounts.domain.ProfileGroup
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.ProfileSetting
import org.dnscompanion.app.accounts.domain.canEditConfiguration
import org.dnscompanion.app.accounts.ui.AccountErrorText
import org.dnscompanion.app.accounts.ui.AccountsUiState
import org.dnscompanion.app.accounts.ui.SettingUpdateOutcome
import java.text.DateFormat
import java.text.NumberFormat
import java.time.Instant
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.util.Date

private sealed interface OverviewState {
    data object Loading : OverviewState

    data class Ready(
        val entries: List<AnalyticsEntry>,
    ) : OverviewState

    data object Failed : OverviewState
}

private sealed interface RecentBlockedState {
    data object Loading : RecentBlockedState

    data class Ready(
        val entries: List<LogEntry>,
    ) : RecentBlockedState

    data object Failed : RecentBlockedState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomePage(
    state: AccountsUiState,
    onAddAccount: () -> Unit,
    onSelectProfile: () -> Unit,
    onConfig: () -> Unit,
    onAnalytics: () -> Unit,
    onSetup: () -> Unit,
    onPresets: () -> Unit,
    onSnapshots: () -> Unit,
    onRetry: () -> Unit,
    readAnalytics: suspend (ProfileRef, AnalyticsQuery) -> AnalyticsPage,
    cachedOverview: List<AnalyticsEntry>? = null,
    onOverviewLoaded: (List<AnalyticsEntry>) -> Unit = {},
    readRecentBlocked: (suspend (ProfileRef, LogsQuery) -> LogPage)? = null,
    onAllowDomain: (suspend (ProfileRef, String) -> SettingUpdateOutcome)? = null,
    onViewBlockedLogs: () -> Unit = {},
    onInspectBlocked: ((LogEntry) -> Unit)? = null,
    cachedRecentBlocked: List<LogEntry>? = null,
    onRecentBlockedLoaded: (List<LogEntry>) -> Unit = {},
    readConfigSummary: (suspend (ProfileRef) -> ProfileConfiguration?)? = null,
    cachedConfig: ProfileConfiguration? = null,
    onConfigLoaded: (ProfileConfiguration) -> Unit = {},
    readTopReasons: (suspend (ProfileRef, AnalyticsQuery) -> AnalyticsPage)? = null,
    cachedTopReasons: List<AnalyticsEntry>? = null,
    onTopReasonsLoaded: (List<AnalyticsEntry>) -> Unit = {},
    onQuickSwitchProfile: (() -> Unit)? = null,
    onShowMessage: (String) -> Unit = {},
) {
    val account = state.workspace?.activeAccount
    val profile = state.selectedProfile
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var refreshEpoch by remember(profile?.scope) { mutableIntStateOf(0) }
    var isRefreshing by remember(profile?.scope) { mutableStateOf(false) }
    val useCached = refreshEpoch == 0
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            if (!isRefreshing) {
                isRefreshing = true
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (profile != null) {
                    refreshEpoch++
                } else {
                    onRetry()
                }
                scope.launch {
                    delay(450)
                    isRefreshing = false
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (account != null) {
                PageHeading(R.string.tab_home)
            }
            state.error?.let { AccountErrorText(it) }
            when {
                profile != null && account != null -> {
                    val wideLayout = LocalConfiguration.current.screenWidthDp >= 600
                    ProfileHeaderCard(
                        profile = profile,
                        accountLabel = account.label,
                        onSelectProfile = onSelectProfile,
                        enabled = !state.busy,
                        onQuickSwitch = onQuickSwitchProfile,
                    )
                    key(refreshEpoch) {
                        if (readConfigSummary != null) {
                            ProfileHealthChipsRow(
                                profile = profile,
                                readConfigSummary = readConfigSummary,
                                cachedConfig = if (useCached) cachedConfig else null,
                                onLoaded = onConfigLoaded,
                                onOpenConfig = onConfig,
                            )
                        }
                        if (wideLayout && readRecentBlocked != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                QuickOverviewCard(
                                    profile = profile,
                                    readAnalytics = readAnalytics,
                                    onViewAnalytics = onAnalytics,
                                    cachedEntries = if (useCached) cachedOverview else null,
                                    onLoaded = onOverviewLoaded,
                                    modifier = Modifier.weight(1f),
                                )
                                RecentlyBlockedCard(
                                    profile = profile,
                                    readRecentBlocked = readRecentBlocked,
                                    onAllowDomain = onAllowDomain,
                                    onViewAllBlocked = onViewBlockedLogs,
                                    onInspect = onInspectBlocked,
                                    cachedEntries = if (useCached) cachedRecentBlocked else null,
                                    onLoaded = onRecentBlockedLoaded,
                                    onShowMessage = onShowMessage,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        } else {
                            QuickOverviewCard(
                                profile = profile,
                                readAnalytics = readAnalytics,
                                onViewAnalytics = onAnalytics,
                                cachedEntries = if (useCached) cachedOverview else null,
                                onLoaded = onOverviewLoaded,
                            )
                            if (readRecentBlocked != null) {
                                RecentlyBlockedCard(
                                    profile = profile,
                                    readRecentBlocked = readRecentBlocked,
                                    onAllowDomain = onAllowDomain,
                                    onViewAllBlocked = onViewBlockedLogs,
                                    onInspect = onInspectBlocked,
                                    cachedEntries = if (useCached) cachedRecentBlocked else null,
                                    onLoaded = onRecentBlockedLoaded,
                                    onShowMessage = onShowMessage,
                                )
                            }
                        }
                        if (readTopReasons != null) {
                            TopBlockingReasonsCard(
                                profile = profile,
                                readTopReasons = readTopReasons,
                                onViewAnalytics = onAnalytics,
                                cachedEntries = if (useCached) cachedTopReasons else null,
                                onLoaded = onTopReasonsLoaded,
                            )
                        }
                    }
                    GroupLabel(R.string.home_quick_actions)
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            QuickActionTile(
                                title = R.string.home_action_config,
                                iconRes = R.drawable.ic_ui_settings,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                onClick = onConfig,
                                modifier = Modifier.weight(1f),
                            )
                            QuickActionTile(
                                title = R.string.home_action_setup,
                                iconRes = R.drawable.ic_ui_dns,
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                onClick = onSetup,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            QuickActionTile(
                                title = R.string.home_action_presets,
                                iconRes = R.drawable.ic_ui_presets,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                onClick = onPresets,
                                modifier = Modifier.weight(1f),
                            )
                            QuickActionTile(
                                title = R.string.home_action_snapshots,
                                iconRes = R.drawable.ic_ui_snapshot,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                onClick = onSnapshots,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                account != null -> {
                    DashboardSectionCard {
                        Text(
                            stringResource(R.string.profiles_account, account.label),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ProfilePrompt(state, onSelectProfile)
                }
                else -> {
                    WelcomeHeroCard(
                        state = state,
                        onAddAccount = onAddAccount,
                        onRetry = onRetry,
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomeHeroCard(
    state: AccountsUiState,
    onAddAccount: () -> Unit,
    onRetry: () -> Unit,
) {
    Spacer(Modifier.height(4.dp))
    DashboardSectionCard(contentPadding = 24.dp) {
        DnsShieldArtwork(size = 84.dp)
        Spacer(Modifier.height(4.dp))
        StatusPill(
            text = stringResource(R.string.home_independent_badge),
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        )
        Text(
            text = stringResource(R.string.welcome_heading),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.welcome_description),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                WelcomeHighlightRow(R.drawable.ic_ui_dns, R.string.welcome_feature_dns)
                WelcomeHighlightRow(R.drawable.ic_ui_live, R.string.welcome_feature_logs)
                WelcomeHighlightRow(R.drawable.ic_ui_presets, R.string.welcome_feature_presets)
            }
        }
        Spacer(Modifier.height(4.dp))
        if (state.workspace != null) {
            Button(
                onClick = onAddAccount,
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.add_account))
            }
        } else if (state.error != null) {
            Button(
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.retry))
            }
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun WelcomeHighlightRow(
    @DrawableRes iconRes: Int,
    @StringRes textRes: Int,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TonalIconBadge(
            iconRes = iconRes,
            size = 30.dp,
            iconSize = 16.dp,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        )
        Text(
            text = stringResource(textRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun QuickOverviewCard(
    profile: ProfileRef,
    readAnalytics: suspend (ProfileRef, AnalyticsQuery) -> AnalyticsPage,
    onViewAnalytics: () -> Unit,
    modifier: Modifier = Modifier,
    cachedEntries: List<AnalyticsEntry>? = null,
    onLoaded: (List<AnalyticsEntry>) -> Unit = {},
) {
    var refreshKey by remember(profile.scope) { mutableIntStateOf(0) }
    var overview by remember(profile.scope) {
        mutableStateOf<OverviewState>(
            if (cachedEntries != null) OverviewState.Ready(cachedEntries) else OverviewState.Loading,
        )
    }
    LaunchedEffect(profile.scope, refreshKey) {
        if (refreshKey == 0 && cachedEntries != null) {
            overview = OverviewState.Ready(cachedEntries)
            return@LaunchedEffect
        }
        overview = OverviewState.Loading
        val now = Instant.now()
        val query =
            AnalyticsQuery(
                dimension = AnalyticsDimension.STATUS,
                from = now.minus(24, ChronoUnit.HOURS).toString(),
                to = now.toString(),
            )
        overview =
            try {
                val entries = readAnalytics(profile, query).entries
                onLoaded(entries)
                OverviewState.Ready(entries)
            } catch (_: AccountFailure) {
                OverviewState.Failed
            }
    }
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val noData = stringResource(R.string.home_metric_no_data)

    DashboardSectionCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_overview_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.home_overview_period),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onViewAnalytics) {
                Text(stringResource(R.string.home_view_analytics))
            }
        }
        when (val current = overview) {
            OverviewState.Loading -> LoadingSkeletonCard(rows = 2)
            OverviewState.Failed -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.home_overview_error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { refreshKey++ }) {
                        Text(stringResource(R.string.retry))
                    }
                }
            }
            is OverviewState.Ready -> {
                val counts = current.entries.mapNotNull { it.queries }
                if (counts.isEmpty()) {
                    Text(
                        text = noData,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val total = counts.sum()
                    val blocked =
                        current.entries
                            .firstOrNull { it.id.equals("blocked", ignoreCase = true) }
                            ?.queries
                    val allowed =
                        current.entries
                            .firstOrNull { it.id.equals("allowed", ignoreCase = true) }
                            ?.queries
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        QueryDonutChart(
                            blocked = blocked,
                            allowed = allowed,
                            total = total,
                            size = 104.dp,
                            strokeWidth = 12.dp,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            MetricTile(
                                label = stringResource(R.string.home_metric_total),
                                value = formatter.format(total),
                                modifier = Modifier.fillMaxWidth(),
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                MetricTile(
                                    label = stringResource(R.string.home_metric_blocked),
                                    value = if (blocked != null) formatter.format(blocked) else noData,
                                    modifier = Modifier.weight(1f),
                                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                    labelColor = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                                )
                                MetricTile(
                                    label = stringResource(R.string.home_metric_allowed),
                                    value = if (allowed != null) formatter.format(allowed) else noData,
                                    modifier = Modifier.weight(1f),
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    labelColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                )
                            }
                        }
                    }
                    DonutLegendRow(blocked = blocked, allowed = allowed, total = total)
                }
            }
        }
    }
}

@Composable
internal fun RecentlyBlockedCard(
    profile: ProfileRef,
    readRecentBlocked: suspend (ProfileRef, LogsQuery) -> LogPage,
    onAllowDomain: (suspend (ProfileRef, String) -> SettingUpdateOutcome)?,
    onViewAllBlocked: () -> Unit,
    onInspect: ((LogEntry) -> Unit)? = null,
    modifier: Modifier = Modifier,
    cachedEntries: List<LogEntry>? = null,
    onLoaded: (List<LogEntry>) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val locale = LocalConfiguration.current.locales[0]
    val allowedMessage = stringResource(R.string.config_setting_verified)
    val canEdit = profile.role.canEditConfiguration() && onAllowDomain != null
    var refreshKey by remember(profile.scope) { mutableIntStateOf(0) }
    var state by remember(profile.scope) {
        mutableStateOf<RecentBlockedState>(
            if (cachedEntries != null) RecentBlockedState.Ready(cachedEntries) else RecentBlockedState.Loading,
        )
    }
    var pendingDomain by remember(profile.scope) { mutableStateOf<String?>(null) }
    var allowingDomain by remember(profile.scope) { mutableStateOf<String?>(null) }
    var allowedDomains by remember(profile.scope) { mutableStateOf<Set<String>>(emptySet()) }
    var allowError by remember(profile.scope) { mutableStateOf<AccountError?>(null) }

    LaunchedEffect(profile.scope, refreshKey) {
        if (refreshKey == 0 && cachedEntries != null) {
            state = RecentBlockedState.Ready(cachedEntries)
            return@LaunchedEffect
        }
        state = RecentBlockedState.Loading
        allowError = null
        state =
            try {
                val entries =
                    readRecentBlocked(profile, LogsQuery(status = "blocked", limit = 5))
                        .entries
                        .filter { !it.domain.isNullOrBlank() }
                        .distinctBy { it.domain }
                        .take(5)
                onLoaded(entries)
                RecentBlockedState.Ready(entries)
            } catch (_: AccountFailure) {
                RecentBlockedState.Failed
            }
    }

    DashboardSectionCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.home_recently_blocked_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Row {
                TextButton(onClick = { refreshKey++ }, enabled = state !is RecentBlockedState.Loading) {
                    Text(stringResource(R.string.logs_refresh))
                }
                TextButton(onClick = onViewAllBlocked) {
                    Text(stringResource(R.string.home_recently_blocked_view_all))
                }
            }
        }
        val currentError = allowError
        if (currentError != null) {
            AccountErrorText(currentError)
        }
        when (val current = state) {
            RecentBlockedState.Loading -> LoadingSkeletonCard(rows = 2)
            RecentBlockedState.Failed -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.home_recently_blocked_error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { refreshKey++ }) { Text(stringResource(R.string.retry)) }
                }
            }
            is RecentBlockedState.Ready -> {
                if (current.entries.isEmpty()) {
                    EmptyStateCard(
                        iconRes = R.drawable.ic_ui_shield,
                        titleRes = R.string.home_recently_blocked_empty,
                        showArtwork = true,
                        mascotMood = MascotMood.CALM,
                    )
                } else {
                    current.entries.forEachIndexed { index, entry ->
                        val domain = entry.domain ?: return@forEachIndexed
                        val formattedTime =
                            remember(entry.timestamp, locale) {
                                try {
                                    DateFormat
                                        .getTimeInstance(DateFormat.SHORT, locale)
                                        .format(Date.from(Instant.parse(entry.timestamp)))
                                } catch (_: DateTimeParseException) {
                                    entry.timestamp
                                }
                            }
                        val meta = listOfNotNull(entry.deviceName, formattedTime).joinToString(" · ")
                        val isAllowed = domain in allowedDomains
                        val isPending = pendingDomain == domain
                        val isSaving = allowingDomain == domain

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier =
                                        Modifier.weight(1f).then(
                                            if (onInspect == null) {
                                                Modifier
                                            } else {
                                                Modifier
                                                    .heightIn(min = 48.dp)
                                                    .clickable(role = Role.Button) { onInspect(entry) }
                                            },
                                        ),
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        text = domain,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (isAllowed) {
                                    StatusPill(
                                        text = stringResource(R.string.home_recently_blocked_allowed),
                                        iconRes = R.drawable.ic_ui_allowlist,
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                } else if (canEdit && !isPending) {
                                    FilledTonalButton(
                                        onClick = {
                                            allowError = null
                                            pendingDomain = domain
                                        },
                                        enabled = allowingDomain == null,
                                    ) {
                                        Text(stringResource(R.string.home_recently_blocked_allow))
                                    }
                                }
                            }
                            AnimatedVisibility(
                                visible = isPending && canEdit && onAllowDomain != null,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut(),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.home_recently_blocked_confirm, domain),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                        if (isSaving) LinearProgressIndicator(Modifier.fillMaxWidth())
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            FilledTonalButton(
                                                onClick = {
                                                    if (onAllowDomain == null) return@FilledTonalButton
                                                    allowingDomain = domain
                                                    allowError = null
                                                    scope.launch {
                                                        try {
                                                            when (val result = onAllowDomain(profile, domain)) {
                                                                is SettingUpdateOutcome.Updated -> {
                                                                    allowedDomains = allowedDomains + domain
                                                                    pendingDomain = null
                                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    onShowMessage(allowedMessage)
                                                                }
                                                                SettingUpdateOutcome.Unverified -> {
                                                                    pendingDomain = null
                                                                    allowError = AccountError.API_RESPONSE
                                                                }
                                                                is SettingUpdateOutcome.Failed -> {
                                                                    allowError = result.error
                                                                }
                                                            }
                                                        } finally {
                                                            allowingDomain = null
                                                        }
                                                    }
                                                },
                                                enabled = !isSaving,
                                            ) {
                                                Text(stringResource(R.string.logs_quick_rule_confirm_allow))
                                            }
                                            TextButton(
                                                onClick = { pendingDomain = null },
                                                enabled = !isSaving,
                                            ) {
                                                Text(stringResource(R.string.cancel))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (index < current.entries.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileHealthChipsRow(
    profile: ProfileRef,
    readConfigSummary: suspend (ProfileRef) -> ProfileConfiguration?,
    cachedConfig: ProfileConfiguration?,
    onLoaded: (ProfileConfiguration) -> Unit,
    onOpenConfig: () -> Unit,
) {
    var config by remember(profile.scope) { mutableStateOf(cachedConfig) }
    LaunchedEffect(profile.scope) {
        if (cachedConfig != null) {
            config = cachedConfig
            return@LaunchedEffect
        }
        val loaded =
            try {
                readConfigSummary(profile)
            } catch (_: AccountFailure) {
                null
            }
        if (loaded != null) {
            config = loaded
            onLoaded(loaded)
        }
    }
    val current = config ?: return
    val securityKeys = remember { ProfileSetting.entries.filter { it.group == ProfileGroup.SECURITY } }
    val securityOn = securityKeys.count { current.settings[it] == true }
    val hasSecurity = ProfileGroup.SECURITY in current.availableGroups
    val blocklistCount = current.blocklists?.size
    val loggingOn = current.settings[ProfileSetting.LOGGING]
    if (!hasSecurity && blocklistCount == null && loggingOn == null) return

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (hasSecurity) {
            HealthChip(
                text = stringResource(R.string.home_chip_security, securityOn, securityKeys.size),
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                onClick = onOpenConfig,
            )
        }
        if (blocklistCount != null) {
            HealthChip(
                text = stringResource(R.string.home_chip_blocklists, blocklistCount),
                containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                onClick = onOpenConfig,
            )
        }
        if (loggingOn != null) {
            HealthChip(
                text =
                    stringResource(
                        if (loggingOn) R.string.home_chip_logging_on else R.string.home_chip_logging_off,
                    ),
                containerColor =
                    if (loggingOn) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                contentColor =
                    if (loggingOn) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                onClick = onOpenConfig,
            )
        }
    }
}

@Composable
private fun HealthChip(
    text: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(100),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.tabular(),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TopBlockingReasonsCard(
    profile: ProfileRef,
    readTopReasons: suspend (ProfileRef, AnalyticsQuery) -> AnalyticsPage,
    onViewAnalytics: () -> Unit,
    cachedEntries: List<AnalyticsEntry>? = null,
    onLoaded: (List<AnalyticsEntry>) -> Unit = {},
) {
    var entries by remember(profile.scope) { mutableStateOf(cachedEntries) }
    LaunchedEffect(profile.scope) {
        if (cachedEntries != null) {
            entries = cachedEntries
            return@LaunchedEffect
        }
        val now = Instant.now()
        val query =
            AnalyticsQuery(
                dimension = AnalyticsDimension.REASONS,
                from = now.minus(24, ChronoUnit.HOURS).toString(),
                to = now.toString(),
                limit = 5,
            )
        val loaded =
            try {
                readTopReasons(profile, query).entries.take(5)
            } catch (_: AccountFailure) {
                null
            }
        if (loaded != null) {
            entries = loaded
            onLoaded(loaded)
        }
    }
    val current = entries?.filter { (it.queries ?: 0L) > 0L }.orEmpty()
    if (current.isEmpty()) return
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val maxQueries = current.mapNotNull { it.queries }.maxOrNull()?.coerceAtLeast(1L) ?: 1L

    DashboardSectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_top_reasons_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.home_top_reasons_period),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onViewAnalytics) {
                Text(stringResource(R.string.home_view_analytics))
            }
        }
        current.forEachIndexed { index, entry ->
            val queries = entry.queries ?: 0L
            ProportionBarRow(
                label = entry.label ?: entry.id,
                countText = formatter.format(queries),
                fraction = (queries.toFloat() / maxQueries.toFloat()).coerceIn(0f, 1f),
                barColor = MaterialTheme.colorScheme.error,
            )
            if (index < current.lastIndex) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    @StringRes title: Int,
    @DrawableRes iconRes: Int,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DashboardSectionCard(
        modifier = modifier.heightIn(min = 92.dp),
        onClick = onClick,
        contentPadding = 14.dp,
    ) {
        TonalIconBadge(
            iconRes = iconRes,
            containerColor = containerColor,
            contentColor = contentColor,
            size = 36.dp,
            iconSize = 18.dp,
        )
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun ProfileRequiredPage(
    state: AccountsUiState,
    @StringRes title: Int,
    onSelectProfile: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageHeading(title)
        state.error?.let { AccountErrorText(it) }
        ProfilePrompt(state, onSelectProfile)
    }
}

@Composable
private fun ProfilePrompt(
    state: AccountsUiState,
    onSelectProfile: () -> Unit,
) {
    when {
        state.loadingProfiles || (state.workspace == null && state.error == null) -> {
            DashboardSectionCard {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(stringResource(R.string.dashboard_loading_profiles))
            }
        }
        else -> {
            EmptyProfilePromptCard(
                body =
                    if (state.workspace?.activeAccount == null) {
                        R.string.dashboard_account_required
                    } else {
                        R.string.choose_profile
                    },
                onSelectProfile = onSelectProfile,
                enabled = !state.busy,
            )
        }
    }
}

@Composable
internal fun ActiveProfileCard(
    profile: ProfileRef,
    accountLabel: String,
    onSelectProfile: () -> Unit,
    enabled: Boolean = true,
) {
    ProfileHeaderCard(
        profile = profile,
        accountLabel = accountLabel,
        onSelectProfile = onSelectProfile,
        enabled = enabled,
    )
}

@Composable
internal fun AboutPage(onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BackActionButton(onClick = onBack)
        PageHeading(R.string.about_heading)
        DashboardSectionCard {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TonalIconBadge(
                    iconRes = R.drawable.ic_ui_shield,
                    size = 44.dp,
                    iconSize = 22.dp,
                )
                Column {
                    Text(
                        stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    StatusPill(
                        text = stringResource(R.string.home_independent_badge),
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
            Text(
                stringResource(R.string.about_description),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                stringResource(R.string.about_privacy),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun PageHeading(
    @StringRes label: Int,
) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.semantics { heading() },
    )
}
