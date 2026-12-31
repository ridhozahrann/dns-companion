// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AnalyticsDimension
import org.dnscompanion.app.accounts.domain.AnalyticsEntry
import org.dnscompanion.app.accounts.domain.AnalyticsPage
import org.dnscompanion.app.accounts.domain.AnalyticsQuery
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.ui.AccountErrorText
import org.dnscompanion.app.accounts.ui.AccountsUiState
import java.text.NumberFormat
import java.time.Instant
import java.time.temporal.ChronoUnit

private sealed interface OverviewState {
    data object Loading : OverviewState

    data class Ready(
        val entries: List<AnalyticsEntry>,
    ) : OverviewState

    data object Failed : OverviewState
}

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
) {
    val account = state.workspace?.activeAccount
    val profile = state.selectedProfile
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
                ProfileHeaderCard(
                    profile = profile,
                    accountLabel = account.label,
                    onSelectProfile = onSelectProfile,
                    enabled = !state.busy,
                )
                QuickOverviewCard(
                    profile = profile,
                    readAnalytics = readAnalytics,
                    onViewAnalytics = onAnalytics,
                    cachedEntries = cachedOverview,
                    onLoaded = onOverviewLoaded,
                )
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

@Composable
private fun WelcomeHeroCard(
    state: AccountsUiState,
    onAddAccount: () -> Unit,
    onRetry: () -> Unit,
) {
    Spacer(Modifier.height(8.dp))
    DashboardSectionCard(contentPadding = 24.dp) {
        TonalIconBadge(
            iconRes = R.drawable.ic_ui_shield,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            size = 56.dp,
            iconSize = 28.dp,
        )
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
internal fun QuickOverviewCard(
    profile: ProfileRef,
    readAnalytics: suspend (ProfileRef, AnalyticsQuery) -> AnalyticsPage,
    onViewAnalytics: () -> Unit,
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

    DashboardSectionCard {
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
            OverviewState.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MetricTile(
                            label = stringResource(R.string.home_metric_total),
                            value = formatter.format(total),
                            modifier = Modifier.weight(1f),
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        )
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
                    if (total > 0L && blocked != null) {
                        val blockedFraction = (blocked.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(100))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                        ) {
                            if (blockedFraction > 0f) {
                                Box(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth(blockedFraction)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(100))
                                            .background(MaterialTheme.colorScheme.error),
                                )
                            }
                        }
                    }
                }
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
