// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AnalyticsDimension
import org.dnscompanion.app.accounts.domain.AnalyticsEntry
import org.dnscompanion.app.accounts.domain.AnalyticsPage
import org.dnscompanion.app.accounts.domain.AnalyticsQuery
import org.dnscompanion.app.accounts.domain.BlockedQueryBucket
import org.dnscompanion.app.accounts.domain.DomainListKind
import org.dnscompanion.app.accounts.domain.LiveLogBuffer
import org.dnscompanion.app.accounts.domain.LogEntry
import org.dnscompanion.app.accounts.domain.LogPage
import org.dnscompanion.app.accounts.domain.LogsQuery
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.canEditConfiguration
import org.dnscompanion.app.accounts.ui.AccountErrorText
import org.dnscompanion.app.accounts.ui.ClearLogsDialog
import org.dnscompanion.app.accounts.ui.SettingUpdateOutcome
import java.io.IOException
import java.text.DateFormat
import java.text.NumberFormat
import java.time.Instant
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.util.Date

private enum class AnalyticsRange(
    val hours: Long,
    @get:StringRes val label: Int,
) {
    HOUR(1, R.string.analytics_last_hour),
    DAY(24, R.string.analytics_last_day),
    WEEK(168, R.string.analytics_last_week),
    MONTH(720, R.string.analytics_last_month),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AnalyticsTab(
    profile: ProfileRef,
    accountLabel: String,
    onSelectProfile: () -> Unit,
    read: suspend (AnalyticsQuery) -> AnalyticsPage,
    readDevices: (suspend () -> List<AnalyticsEntry>)? = null,
    onQuickSwitchProfile: (() -> Unit)? = null,
    onOpenBucket: ((LogsQuery) -> Unit)? = null,
    readDeviceLogs: (suspend (LogsQuery) -> LogPage)? = null,
) {
    val scope = rememberCoroutineScope()
    var range by remember { mutableStateOf(AnalyticsRange.DAY) }
    var dimension by remember { mutableStateOf(AnalyticsDimension.STATUS) }
    var devices by remember(profile.scope) { mutableStateOf<List<AnalyticsEntry>>(emptyList()) }
    var selectedDeviceId by remember(profile.scope) { mutableStateOf<String?>(null) }
    var showDeviceActivity by remember(profile.scope, selectedDeviceId) { mutableStateOf(false) }
    var query by remember { mutableStateOf<AnalyticsQuery?>(null) }
    var page by remember { mutableStateOf<AnalyticsPage?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AccountError?>(null) }
    var trendRetry by remember { mutableIntStateOf(0) }
    val trendQuery =
        query?.takeIf { onOpenBucket != null }?.copy(
            dimension = AnalyticsDimension.STATUS,
            cursor = null,
            limit = null,
            blockedIntervalSeconds =
                when (range) {
                    AnalyticsRange.HOUR -> 300
                    AnalyticsRange.DAY -> 7200
                    AnalyticsRange.WEEK, AnalyticsRange.MONTH -> 86400
                },
        )
    var trend by remember(trendQuery, trendRetry) { mutableStateOf<List<BlockedQueryBucket>?>(null) }
    var trendError by remember(trendQuery, trendRetry) { mutableStateOf<AccountError?>(null) }

    LaunchedEffect(trendQuery, trendRetry) {
        if (trendQuery != null) {
            try {
                trend = read(trendQuery).blockedBuckets
            } catch (failure: AccountFailure) {
                trendError = failure.error
            }
        }
    }

    fun load(request: AnalyticsQuery) {
        if (loading) return
        query = request
        page = null
        error = null
        loading = true
        scope.launch {
            try {
                page = read(request)
            } catch (failure: AccountFailure) {
                error = failure.error
            } finally {
                loading = false
            }
        }
    }

    fun refresh(deviceOverride: String? = selectedDeviceId) {
        val now = Instant.now().truncatedTo(ChronoUnit.SECONDS)
        load(
            AnalyticsQuery(
                dimension = dimension,
                from = now.minus(range.hours, ChronoUnit.HOURS).toString(),
                to = now.toString(),
                device = deviceOverride,
            ),
        )
    }

    LaunchedEffect(profile.scope) {
        if (readDevices != null) {
            devices =
                try {
                    readDevices().filter { it.id.isNotBlank() }
                } catch (_: AccountFailure) {
                    emptyList()
                }
        }
    }
    LaunchedEffect(Unit) { refresh() }
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val percentFormatter = remember(locale) { NumberFormat.getPercentInstance(locale).apply { maximumFractionDigits = 1 } }

    PullToRefreshBox(
        isRefreshing = loading,
        onRefresh = { refresh() },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { PageHeading(R.string.analytics_open) }
            item {
                CompactProfileBar(
                    profile = profile,
                    accountLabel = accountLabel,
                    onSelectProfile = onSelectProfile,
                    onQuickSwitch = onQuickSwitchProfile,
                )
            }
            item {
                DashboardSectionCard(contentPadding = 12.dp) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AnalyticsRange.entries.forEach { option ->
                            FilterChip(
                                selected = range == option,
                                enabled = !loading,
                                onClick = {
                                    if (range != option) {
                                        range = option
                                        refresh()
                                    }
                                },
                                label = { Text(stringResource(option.label)) },
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        DashboardMenu(dimension, AnalyticsDimension.entries, AnalyticsDimension::label, !loading) {
                            if (dimension != it) {
                                dimension = it
                                refresh()
                            }
                        }
                        if (devices.isNotEmpty()) {
                            DeviceFilterMenu(
                                devices = devices,
                                selectedDeviceId = selectedDeviceId,
                                enabled = !loading,
                                onSelect = { deviceId ->
                                    if (selectedDeviceId != deviceId) {
                                        selectedDeviceId = deviceId
                                        refresh(deviceOverride = deviceId)
                                    }
                                },
                            )
                        }
                        if (selectedDeviceId != null && readDeviceLogs != null && onOpenBucket != null) {
                            TextButton(onClick = { showDeviceActivity = true }) {
                                Text(stringResource(R.string.device_activity_title))
                            }
                        }
                        TextButton(onClick = { refresh() }, enabled = !loading) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ui_refresh),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.analytics_refresh))
                        }
                    }
                }
            }
            if (loading && page == null) item { LoadingSkeletonCard(rows = 3) }
            val currentError = error
            if (currentError != null) {
                item {
                    DashboardSectionCard {
                        AccountErrorText(currentError)
                        TextButton(onClick = { query?.let(::load) }) { Text(stringResource(R.string.retry)) }
                    }
                }
            }
            val result = page
            if (result != null) {
                if (result.entries.isEmpty()) {
                    item {
                        EmptyStateCard(
                            iconRes = R.drawable.ic_nav_analytics,
                            titleRes = R.string.analytics_empty,
                            subtitleRes = R.string.empty_analytics_hint,
                            showArtwork = true,
                            mascotMood = MascotMood.CURIOUS,
                        )
                    }
                } else {
                    val maxQueries =
                        result.entries
                            .mapNotNull { it.queries }
                            .maxOrNull()
                            ?.coerceAtLeast(1L) ?: 1L
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (result.dimension == AnalyticsDimension.STATUS) {
                                AnalyticsStatusSummaryCard(result.entries, formatter, percentFormatter)
                            }
                            DashboardSectionCard {
                                result.entries.forEachIndexed { index, entry ->
                                    val count =
                                        if (entry.queries != null) {
                                            formatter.format(entry.queries)
                                        } else {
                                            stringResource(R.string.analytics_no_data)
                                        }
                                    val fraction =
                                        if (entry.queries != null) {
                                            (entry.queries.toFloat() / maxQueries.toFloat()).coerceIn(0f, 1f)
                                        } else {
                                            0f
                                        }
                                    val barColor =
                                        when {
                                            result.dimension == AnalyticsDimension.STATUS &&
                                                entry.id.equals("blocked", ignoreCase = true) -> MaterialTheme.colorScheme.error
                                            result.dimension == AnalyticsDimension.STATUS &&
                                                entry.id.equals("allowed", ignoreCase = true) -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.tertiary
                                        }
                                    ProportionBarRow(
                                        label = entry.label ?: entry.id,
                                        countText = count,
                                        fraction = fraction,
                                        barColor = barColor,
                                    )
                                    if (index < result.entries.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                    }
                                }
                            }
                        }
                    }
                }
                val nextCursor = result.nextCursor?.takeUnless { it == query?.cursor }
                if (nextCursor != null) {
                    item {
                        FilledTonalButton(
                            onClick = { query?.copy(cursor = nextCursor)?.let(::load) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.dashboard_next_page))
                        }
                    }
                }
            }
            if (trendQuery != null && onOpenBucket != null) {
                item {
                    BlockedTrendCard(
                        buckets = trend,
                        error = trendError,
                        daily = trendQuery.blockedIntervalSeconds == 86400L,
                        onRetry = { trendRetry++ },
                        onOpen = { bucket ->
                            onOpenBucket(
                                LogsQuery(
                                    from = bucket.from.toString(),
                                    to = bucket.to.toString(),
                                    device = trendQuery.device,
                                    status = LogStatus.BLOCKED.parameter,
                                    raw = true,
                                ),
                            )
                        },
                    )
                }
            }
        }
    }
    val activityDevice = selectedDeviceId
    if (showDeviceActivity && activityDevice != null && readDeviceLogs != null && onOpenBucket != null) {
        DeviceActivitySheet(
            deviceId = activityDevice,
            deviceLabel = devices.firstOrNull { it.id == activityDevice }?.label ?: activityDevice,
            readAnalytics = read,
            readLogs = readDeviceLogs,
            onOpenHistory = { request ->
                showDeviceActivity = false
                onOpenBucket(request)
            },
            onDismiss = { showDeviceActivity = false },
        )
    }
}

@Composable
private fun AnalyticsStatusSummaryCard(
    entries: List<AnalyticsEntry>,
    formatter: NumberFormat,
    percentFormatter: NumberFormat,
) {
    val counts = entries.mapNotNull { it.queries }
    if (counts.isEmpty()) return
    val total = counts.sum()
    val blocked = entries.firstOrNull { it.id.equals("blocked", ignoreCase = true) }?.queries
    val allowed = entries.firstOrNull { it.id.equals("allowed", ignoreCase = true) }?.queries
    val noData = stringResource(R.string.analytics_no_data)
    val blockRate =
        if (total > 0L && blocked != null) {
            percentFormatter.format(blocked.toDouble() / total.toDouble())
        } else {
            noData
        }
    DashboardSectionCard(contentPadding = 12.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QueryDonutChart(
                blocked = blocked,
                allowed = allowed,
                total = total,
                size = 86.dp,
                strokeWidth = 10.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MetricTile(
                    label = stringResource(R.string.home_metric_total),
                    value = formatter.format(total),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MetricTile(
                        label = stringResource(R.string.analytics_summary_blocked),
                        value = if (blocked != null) formatter.format(blocked) else noData,
                        modifier = Modifier.weight(1f),
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        labelColor = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                    )
                    MetricTile(
                        label = stringResource(R.string.analytics_summary_block_rate),
                        value = blockRate,
                        modifier = Modifier.weight(1f),
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        labelColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                    )
                }
            }
        }
        DonutLegendRow(blocked = blocked, allowed = allowed, total = total)
    }
}

internal enum class LogStatus(
    val parameter: String?,
    @get:StringRes val label: Int,
) {
    ALL(null, R.string.logs_all_statuses),
    BLOCKED("blocked", R.string.logs_status_blocked),
    ALLOWED("allowed", R.string.logs_status_allowed),
    DEFAULT("default", R.string.logs_status_default),
    ERROR("error", R.string.logs_status_error),
    REWRITTEN("rewritten", R.string.logs_status_rewritten),
    RELAYED("relayed", R.string.logs_status_relayed),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LogsTab(
    profile: ProfileRef,
    accountLabel: String,
    onSelectProfile: () -> Unit,
    onWriteInProgress: (Boolean) -> Unit,
    read: suspend (LogsQuery) -> LogPage,
    stream: (String?) -> Flow<LogEntry>,
    downloadCsv: suspend () -> String,
    clear: suspend () -> Unit,
    onAddDomainRule: (suspend (DomainListKind, String) -> SettingUpdateOutcome)? = null,
    initialBlockedFilter: Boolean = false,
    initialHistory: LogsQuery? = null,
    onInitialFilterConsumed: () -> Unit = {},
    readDevices: (suspend () -> List<AnalyticsEntry>)? = null,
    initialAutoLive: Boolean = false,
    onInitialAutoLiveConsumed: () -> Unit = {},
    onQuickSwitchProfile: (() -> Unit)? = null,
    onOpenConfigCategory: ((Int) -> Unit)? = null,
    onShowMessage: (String) -> Unit = {},
    readDeviceAnalytics: (suspend (AnalyticsQuery) -> AnalyticsPage)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exportedMessage = stringResource(R.string.logs_exported)
    val clearedMessage = stringResource(R.string.logs_cleared)
    var search by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(if (initialBlockedFilter) LogStatus.BLOCKED else LogStatus.ALL) }
    var devices by remember(profile.scope) { mutableStateOf<List<AnalyticsEntry>>(emptyList()) }
    var selectedDeviceId by remember(profile.scope) { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf<LogsQuery?>(null) }
    var page by remember { mutableStateOf<LogPage?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AccountError?>(null) }
    var liveJob by remember { mutableStateOf<Job?>(null) }
    var liveEntries by remember { mutableStateOf<List<LogEntry>>(emptyList()) }
    var exporting by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Int?>(null) }
    var showClear by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    var selectedEntry by remember { mutableStateOf<LogEntry?>(null) }
    var writingRule by remember { mutableStateOf(false) }
    var historyWindow by remember { mutableStateOf<LogsQuery?>(null) }
    var favorites by remember(profile.scope) { mutableStateOf(LogFavoritePreferences.load(context, profile.scope)) }
    var showDeviceActivity by remember(profile.scope, selectedDeviceId) { mutableStateOf(false) }

    fun saveFavorites(updated: List<LogFavorite>) {
        favorites = updated
        LogFavoritePreferences.save(context, profile.scope, updated)
    }

    fun stopLive() {
        val job = liveJob
        liveJob = null
        job?.cancel()
        liveEntries = emptyList()
    }

    fun newQuery(
        searchOverride: String = search,
        deviceOverride: String? = selectedDeviceId,
    ) = LogsQuery(
        from = historyWindow?.from,
        to = historyWindow?.to ?: Instant.now().toString(),
        device = deviceOverride,
        search = searchOverride.ifBlank { null },
        status = status.parameter,
        raw = historyWindow?.raw == true,
    )

    fun load(request: LogsQuery) {
        if (loading || clearing || writingRule) return
        selectedEntry = null
        query = request
        page = null
        error = null
        loading = true
        scope.launch {
            try {
                page = read(request)
            } catch (failure: AccountFailure) {
                error = failure.error
            } finally {
                loading = false
            }
        }
    }

    fun startLive() {
        error = null
        val streamId = page?.streamId?.takeIf { query?.search == null && query?.status == null && query?.cursor == null }
        val job =
            scope.launch(start = CoroutineStart.LAZY) {
                try {
                    stream(streamId).collect { entry ->
                        liveEntries = LiveLogBuffer.append(liveEntries, entry)
                    }
                } catch (failure: AccountFailure) {
                    error = failure.error
                } finally {
                    if (liveJob == coroutineContext[Job]) {
                        liveJob = null
                        liveEntries = emptyList()
                    }
                }
            }
        liveJob = job
        job.start()
    }

    LaunchedEffect(profile.scope) {
        if (readDevices != null) {
            devices =
                try {
                    readDevices().filter { it.id.isNotBlank() }
                } catch (_: AccountFailure) {
                    emptyList()
                }
        }
    }
    LaunchedEffect(initialBlockedFilter, initialHistory, loading, clearing) {
        if (initialBlockedFilter && !loading && !clearing) {
            stopLive()
            status = LogStatus.BLOCKED
            historyWindow = initialHistory?.takeIf { it.from != null && it.to != null }
            selectedDeviceId = initialHistory?.device
            search = initialHistory?.search.orEmpty()
            onInitialFilterConsumed()
            load(newQuery())
        }
    }
    LaunchedEffect(initialAutoLive) {
        if (initialAutoLive) {
            onInitialAutoLiveConsumed()
            if (liveJob == null && !clearing) {
                startLive()
            }
        }
    }
    LaunchedEffect(Unit) {
        if (query == null && !initialBlockedFilter && !initialAutoLive) load(newQuery())
    }
    LifecycleStartEffect(Unit) {
        onStopOrDispose { stopLive() }
    }

    val exporter =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            if (uri != null) {
                exporting = true
                error = null
                scope.launch {
                    try {
                        val csv = downloadCsv()
                        val output = context.contentResolver.openOutputStream(uri) ?: throw IOException()
                        output.use { it.write(csv.encodeToByteArray()) }
                        notice = R.string.logs_exported
                        onShowMessage(exportedMessage)
                    } catch (failure: AccountFailure) {
                        error = failure.error
                    } catch (_: IOException) {
                        error = AccountError.LOCAL_STORAGE
                    } catch (_: SecurityException) {
                        error = AccountError.LOCAL_STORAGE
                    } finally {
                        exporting = false
                    }
                }
            }
        }

    val live = liveJob != null
    val canFilter = !loading && !clearing && !live && !writingRule
    val hasFilters = query?.let { it.search != null || it.device != null || it.status != null || it.from != null } == true
    val entries = if (live) liveEntries else page?.entries.orEmpty()
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val showJumpToTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 4 }
    }
    var seenCountAtScroll by remember(live) { mutableIntStateOf(entries.size) }
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            focusManager.clearFocus()
        }
    }
    LaunchedEffect(showJumpToTop, live) {
        if (!showJumpToTop) {
            seenCountAtScroll = entries.size
        }
    }
    val newWhileScrolled = if (live && showJumpToTop) (entries.size - seenCountAtScroll).coerceAtLeast(0) else 0
    val detailContent: @Composable (LogEntry) -> Unit = { entry ->
        LogDetailSheetContent(
            entry = entry,
            canEdit = profile.role.canEditConfiguration() && onAddDomainRule != null,
            onAddRule =
                onAddDomainRule?.let { update ->
                    { kind, domain ->
                        writingRule = true
                        onWriteInProgress(true)
                        try {
                            update(kind, domain)
                        } finally {
                            writingRule = false
                            onWriteInProgress(false)
                        }
                    }
                },
            onFilterByDomain =
                if (canFilter) {
                    { domain ->
                        search = domain
                        load(newQuery(searchOverride = domain))
                    }
                } else {
                    null
                },
            onClose = { if (!writingRule) selectedEntry = null },
            onOpenConfigCategory = onOpenConfigCategory?.takeUnless { writingRule },
            onShowMessage = onShowMessage,
        )
    }
    LogHistoryLayout(
        selectedEntry = selectedEntry,
        canCloseDetail = !writingRule,
        onCloseDetail = { if (!writingRule) selectedEntry = null },
        detail = detailContent,
    ) {
        PullToRefreshBox(
            isRefreshing = loading && !clearing,
            onRefresh = { if (canFilter) load(newQuery()) },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item { PageHeading(R.string.logs_open) }
                item {
                    CompactProfileBar(
                        profile = profile,
                        accountLabel = accountLabel,
                        onSelectProfile = onSelectProfile,
                        enabled = !clearing && !writingRule,
                        onQuickSwitch = onQuickSwitchProfile,
                    )
                }
                item {
                    historyWindow?.let { history ->
                        if (!live) {
                            Text(
                                stringResource(
                                    R.string.logs_investigation_window,
                                    formatLogTimestamp(requireNotNull(history.from)),
                                    formatLogTimestamp(requireNotNull(history.to)),
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        label = { Text(stringResource(R.string.logs_search)) },
                        placeholder = { Text(stringResource(R.string.logs_search_placeholder)) },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_ui_search),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        trailingIcon =
                            if (search.isNotEmpty() && canFilter) {
                                {
                                    TextButton(onClick = { search = "" }) {
                                        Text(stringResource(R.string.clear_search))
                                    }
                                }
                            } else {
                                null
                            },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { if (canFilter) load(newQuery()) }),
                        singleLine = true,
                        enabled = canFilter,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LogStatus.entries.forEach { option ->
                            FilterChip(
                                selected = status == option,
                                enabled = canFilter,
                                onClick = {
                                    if (status != option) {
                                        status = option
                                        load(newQuery())
                                    }
                                },
                                label = { Text(stringResource(option.label)) },
                            )
                        }
                    }
                }
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { if (live) stopLive() else startLive() },
                            enabled = !loading && !clearing && !writingRule,
                            colors =
                                if (live) {
                                    ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                } else {
                                    ButtonDefaults.filledTonalButtonColors()
                                },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ui_live),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(if (live) R.string.logs_live_stop else R.string.logs_live_start))
                        }
                        OutlinedButton(onClick = { load(newQuery()) }, enabled = canFilter) {
                            Text(stringResource(R.string.logs_refresh))
                        }
                        if (hasFilters && !live) {
                            TextButton(
                                onClick = {
                                    search = ""
                                    status = LogStatus.ALL
                                    selectedDeviceId = null
                                    historyWindow = null
                                    load(newQuery())
                                },
                                enabled = canFilter,
                            ) { Text(stringResource(R.string.logs_reset_filters)) }
                        }
                        if (devices.isNotEmpty() || selectedDeviceId != null) {
                            DeviceFilterMenu(
                                devices = devices,
                                selectedDeviceId = selectedDeviceId,
                                enabled = canFilter,
                                onSelect = { deviceId ->
                                    if (selectedDeviceId != deviceId) {
                                        selectedDeviceId = deviceId
                                        load(newQuery(deviceOverride = deviceId))
                                    }
                                },
                            )
                        }
                        if (selectedDeviceId != null && readDeviceAnalytics != null) {
                            TextButton(onClick = { showDeviceActivity = true }, enabled = canFilter) {
                                Text(stringResource(R.string.device_activity_title))
                            }
                        }
                        val favorite =
                            query?.takeIf { it.status != null || it.device != null }?.let { applied ->
                                LogFavorite(LogStatus.entries.first { it.parameter == applied.status }, applied.device)
                            }
                        LogFavoriteControls(
                            favorites = favorites,
                            current = favorite,
                            devices = devices,
                            enabled = canFilter,
                            onSave = { saveFavorites(favorites + it) },
                            onApply = {
                                search = ""
                                historyWindow = null
                                status = it.status
                                selectedDeviceId = it.deviceId
                                load(newQuery())
                            },
                            onRemove = { saveFavorites(favorites - it) },
                        )
                        TextButton(
                            onClick = { exporter.launch("nextdns-logs.csv") },
                            enabled = !clearing && !exporting && !writingRule,
                        ) {
                            Text(stringResource(R.string.logs_export_csv))
                        }
                        if (profile.role.canEditConfiguration()) {
                            TextButton(
                                onClick = { showClear = true },
                                enabled = !loading && !clearing && !exporting && !writingRule,
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            ) {
                                Text(stringResource(R.string.logs_clear))
                            }
                        }
                    }
                }
                if (live) {
                    item {
                        DashboardSectionCard(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                            contentPadding = 12.dp,
                        ) {
                            Text(
                                stringResource(R.string.logs_live_unfiltered),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
                if (loading || clearing || exporting) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                val currentNotice = notice
                if (currentNotice != null) {
                    item {
                        DashboardSectionCard(contentPadding = 12.dp) {
                            Text(stringResource(currentNotice), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                val currentError = error
                if (currentError != null) {
                    item {
                        DashboardSectionCard(contentPadding = 12.dp) {
                            AccountErrorText(currentError)
                            TextButton(onClick = { query?.let(::load) }, enabled = canFilter && query != null) {
                                Text(stringResource(R.string.retry))
                            }
                        }
                    }
                }
                if (entries.isEmpty() && !loading && !clearing && error == null) {
                    item {
                        EmptyStateCard(
                            iconRes = if (live) R.drawable.ic_ui_live else R.drawable.ic_nav_logs,
                            titleRes =
                                when {
                                    live -> R.string.logs_waiting_live
                                    hasFilters -> R.string.logs_no_filter_matches
                                    else -> R.string.logs_empty
                                },
                            subtitleRes = if (live || hasFilters) null else R.string.empty_logs_hint,
                            showArtwork = !live,
                            mascotMood = MascotMood.CURIOUS,
                        )
                    }
                }
                items(entries) { entry ->
                    LogRow(entry = entry, onClick = { if (!writingRule) selectedEntry = entry })
                }
                if (!live && !loading && !clearing) {
                    val nextCursor = page?.nextCursor?.takeUnless { it == query?.cursor }
                    if (nextCursor != null) {
                        item {
                            FilledTonalButton(
                                onClick = { query?.copy(cursor = nextCursor)?.let(::load) },
                                enabled = !writingRule,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.dashboard_next_page))
                            }
                        }
                    }
                }
                item {
                    Text(
                        stringResource(R.string.logs_export_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = showJumpToTop,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp),
        ) {
            FilledTonalButton(
                onClick = {
                    scope.launch {
                        listState.animateScrollToItem(0)
                    }
                },
                shape = RoundedCornerShape(100),
            ) {
                Text(
                    text =
                        if (newWhileScrolled > 0) {
                            stringResource(R.string.logs_new_entries, newWhileScrolled)
                        } else {
                            "↑ " + stringResource(R.string.logs_back_to_top)
                        },
                )
            }
        }
    }

    val activityDevice = selectedDeviceId
    if (showDeviceActivity && activityDevice != null && readDeviceAnalytics != null) {
        DeviceActivitySheet(
            deviceId = activityDevice,
            deviceLabel = devices.firstOrNull { it.id == activityDevice }?.label ?: activityDevice,
            readAnalytics = readDeviceAnalytics,
            readLogs = read,
            onOpenHistory = { request ->
                showDeviceActivity = false
                selectedEntry = null
                historyWindow = request
                status = LogStatus.BLOCKED
                search = ""
                load(newQuery())
            },
            onDismiss = { showDeviceActivity = false },
        )
    }

    if (showClear) {
        ClearLogsDialog(
            busy = clearing,
            onConfirm = {
                showClear = false
                stopLive()
                clearing = true
                onWriteInProgress(true)
                error = null
                notice = null
                page = null
                scope.launch {
                    try {
                        clear()
                        notice = R.string.logs_cleared
                        onShowMessage(clearedMessage)
                        val request = newQuery()
                        query = request
                        page = read(request)
                    } catch (failure: AccountFailure) {
                        error = failure.error
                    } finally {
                        clearing = false
                        onWriteInProgress(false)
                    }
                }
            },
            onDismiss = { showClear = false },
        )
    }
}

@Composable
private fun LogRow(
    entry: LogEntry,
    onClick: () -> Unit,
) {
    val knownStatus = LogStatus.entries.firstOrNull { it.parameter != null && it.parameter == entry.status }
    val statusLabel = if (knownStatus == null) entry.status else stringResource(knownStatus.label)
    val pillColors =
        when (knownStatus) {
            LogStatus.BLOCKED, LogStatus.ERROR ->
                Triple(
                    MaterialTheme.colorScheme.errorContainer,
                    MaterialTheme.colorScheme.onErrorContainer,
                    R.drawable.ic_ui_denylist,
                )
            LogStatus.ALLOWED ->
                Triple(
                    MaterialTheme.colorScheme.primaryContainer,
                    MaterialTheme.colorScheme.onPrimaryContainer,
                    R.drawable.ic_ui_allowlist,
                )
            else ->
                Triple(
                    MaterialTheme.colorScheme.surfaceContainerHigh,
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    null,
                )
        }
    val meta = listOfNotNull(entry.deviceName, entry.clientIp).joinToString(" · ")
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = entry.domain ?: stringResource(R.string.logs_domain_unavailable),
                    style =
                        if (entry.domain != null) {
                            MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace)
                        } else {
                            MaterialTheme.typography.titleSmall
                        },
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!statusLabel.isNullOrBlank()) {
                    StatusPill(
                        text = statusLabel,
                        iconRes = pillColors.third,
                        containerColor = pillColors.first,
                        contentColor = pillColors.second,
                    )
                }
            }
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = formatLogTimestamp(entry.timestamp),
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun formatLogTimestamp(raw: String): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(raw, locale) {
        try {
            val instant = Instant.parse(raw)
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM, locale).format(Date.from(instant))
        } catch (_: DateTimeParseException) {
            raw
        }
    }
}

@Composable
internal fun LogDetailSheetContent(
    entry: LogEntry,
    canEdit: Boolean = false,
    onAddRule: (suspend (DomainListKind, String) -> SettingUpdateOutcome)? = null,
    onFilterByDomain: ((String) -> Unit)? = null,
    onClose: () -> Unit,
    onOpenConfigCategory: ((Int) -> Unit)? = null,
    onShowMessage: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val copiedMessage = stringResource(R.string.logs_domain_copied)
    val knownStatus = LogStatus.entries.firstOrNull { it.parameter != null && it.parameter == entry.status }
    val statusLabel = if (knownStatus == null) entry.status else stringResource(knownStatus.label)
    var pendingRule by remember(entry) { mutableStateOf<DomainListKind?>(null) }
    var savingRule by remember(entry) { mutableStateOf(false) }
    var ruleNotice by remember(entry) { mutableStateOf<Int?>(null) }
    var ruleError by remember(entry) { mutableStateOf<AccountError?>(null) }
    var copiedNotice by remember(entry) { mutableStateOf(false) }
    val domainValue = entry.domain?.takeIf { it.isNotBlank() }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(R.string.logs_detail_title), style = MaterialTheme.typography.labelMedium)
        Text(
            domainValue ?: stringResource(R.string.logs_detail_title),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        if (!statusLabel.isNullOrBlank()) {
            DetailField(R.string.logs_detail_status, statusLabel)
        }
        if (entry.reasons.isNotEmpty() || entry.matchedDomain != null) {
            DashboardSectionCard(contentPadding = 12.dp) {
                if (entry.reasons.isNotEmpty()) {
                    DetailField(R.string.logs_detail_reasons, entry.reasons.joinToString("\n") { entry.reasonNames[it] ?: it })
                }
                entry.matchedDomain?.let { DetailField(R.string.logs_detail_matched, it, monospace = true) }
            }
        }
        if (entry.reasons.isNotEmpty()) {
            val explained = remember(entry.reasons) { explainBlockReason(entry.reasons) }
            if (explained != null) {
                val (hintRes, categoryRes) = explained
                DashboardSectionCard(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    contentPadding = 12.dp,
                ) {
                    Text(
                        stringResource(hintRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    if (onOpenConfigCategory != null) {
                        OutlinedButton(
                            onClick = {
                                onClose()
                                onOpenConfigCategory(categoryRes)
                            },
                        ) {
                            Text(stringResource(R.string.logs_reason_open_category, stringResource(categoryRes)))
                        }
                    }
                }
            }
        }
        if (domainValue != null) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("domain", domainValue))
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        copiedNotice = true
                        onShowMessage(copiedMessage)
                    },
                ) {
                    Text(stringResource(R.string.logs_copy_domain))
                }
                if (onFilterByDomain != null) {
                    FilledTonalButton(onClick = { onFilterByDomain(domainValue) }) {
                        Text(stringResource(R.string.logs_filter_by_domain))
                    }
                }
            }
            if (copiedNotice) {
                Text(
                    stringResource(R.string.logs_domain_copied),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        DetailField(R.string.logs_detail_time, formatLogTimestamp(entry.timestamp))
        entry.deviceName?.let { DetailField(R.string.logs_detail_device, it) }
        entry.root?.let { DetailField(R.string.logs_detail_root, it, monospace = true) }
        entry.protocol?.let { DetailField(R.string.logs_detail_protocol, it) }
        entry.clientIp?.let { DetailField(R.string.logs_detail_client_ip, it, monospace = true) }
        entry.encrypted?.let {
            DetailField(R.string.logs_detail_encrypted, stringResource(if (it) R.string.config_enabled else R.string.config_disabled))
        }
        if (canEdit && onAddRule != null && domainValue != null) {
            if (savingRule) LinearProgressIndicator(Modifier.fillMaxWidth())
            val currentNotice = ruleNotice
            if (currentNotice != null) {
                Text(stringResource(currentNotice), color = MaterialTheme.colorScheme.primary)
            }
            val currentError = ruleError
            if (currentError != null) {
                AccountErrorText(currentError)
            }
            val confirmKind = pendingRule
            if (confirmKind == null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            ruleNotice = null
                            ruleError = null
                            pendingRule = DomainListKind.ALLOWLIST
                        },
                        enabled = !savingRule,
                    ) {
                        Text(stringResource(R.string.logs_quick_allow))
                    }
                    OutlinedButton(
                        onClick = {
                            ruleNotice = null
                            ruleError = null
                            pendingRule = DomainListKind.DENYLIST
                        },
                        enabled = !savingRule,
                    ) {
                        Text(stringResource(R.string.logs_quick_deny))
                    }
                }
            }
            var lastConfirmKind by remember(entry) { mutableStateOf<DomainListKind?>(null) }
            if (confirmKind != null) {
                lastConfirmKind = confirmKind
            }
            AnimatedVisibility(
                visible = confirmKind != null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                val activeKind = confirmKind ?: lastConfirmKind ?: DomainListKind.ALLOWLIST
                DashboardSectionCard(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    contentPadding = 12.dp,
                ) {
                    val listName =
                        stringResource(
                            if (activeKind == DomainListKind.ALLOWLIST) R.string.config_allowlist else R.string.config_denylist,
                        )
                    Text(
                        stringResource(R.string.logs_quick_rule_warning, domainValue, listName),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                pendingRule = null
                                savingRule = true
                                ruleNotice = null
                                ruleError = null
                                scope.launch {
                                    try {
                                        when (val result = onAddRule(activeKind, domainValue)) {
                                            is SettingUpdateOutcome.Updated ->
                                                ruleNotice =
                                                    if (result.verified) {
                                                        R.string.config_setting_verified
                                                    } else {
                                                        R.string.config_setting_unverified
                                                    }
                                            SettingUpdateOutcome.Unverified -> ruleNotice = R.string.config_setting_unverified
                                            is SettingUpdateOutcome.Failed -> ruleError = result.error
                                        }
                                    } finally {
                                        savingRule = false
                                    }
                                }
                            },
                            enabled = !savingRule,
                        ) {
                            Text(
                                stringResource(
                                    if (activeKind == DomainListKind.ALLOWLIST) {
                                        R.string.logs_quick_rule_confirm_allow
                                    } else {
                                        R.string.logs_quick_rule_confirm_deny
                                    },
                                ),
                            )
                        }
                        TextButton(onClick = { pendingRule = null }, enabled = !savingRule) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                }
            }
        }
        FilledTonalButton(
            onClick = onClose,
            enabled = !savingRule,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 16.dp),
        ) {
            Text(stringResource(R.string.logs_detail_close))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogHistoryLayout(
    selectedEntry: LogEntry?,
    canCloseDetail: Boolean,
    onCloseDetail: () -> Unit,
    detail: @Composable (LogEntry) -> Unit,
    history: @Composable BoxScope.() -> Unit,
) {
    val configuration = LocalConfiguration.current
    val wide = configuration.screenWidthDp >= 760 && configuration.fontScale < 1.5f
    if (wide) {
        BackHandler(enabled = selectedEntry != null, onBack = onCloseDetail)
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1.15f).fillMaxSize(), content = history)
            Surface(
                modifier = Modifier.weight(1f).fillMaxSize().padding(end = 16.dp, top = 16.dp, bottom = 16.dp),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                if (selectedEntry != null) {
                    detail(selectedEntry)
                } else {
                    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.logs_wide_empty), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    } else {
        Box(Modifier.fillMaxSize(), content = history)
        if (selectedEntry != null) {
            val canClose by rememberUpdatedState(canCloseDetail)
            ModalBottomSheet(
                onDismissRequest = onCloseDetail,
                sheetState =
                    rememberModalBottomSheetState(
                        skipPartiallyExpanded = true,
                        confirmValueChange = { it != SheetValue.Hidden || canClose },
                    ),
            ) { detail(selectedEntry) }
        }
    }
}

private fun explainBlockReason(reasons: List<String>): Pair<Int, Int>? {
    val joined = reasons.joinToString(" ").lowercase()
    return when {
        "denylist" in joined -> R.string.logs_reason_denylist_hint to R.string.config_denylist
        listOf("parental", "category", "service", "safesearch", "youtube").any { it in joined } ->
            R.string.logs_reason_parental_hint to R.string.config_parental
        listOf(
            "threat",
            "crypto",
            "rebind",
            "newly",
            "dga",
            "ddns",
            "parking",
            "tld",
            "hosting",
            "tunnel",
            "csam",
        ).any { it in joined } -> R.string.logs_reason_security_hint to R.string.config_security
        listOf("blocklist", "native", "disguised", "tracker", "ad", "oisd", "hagezi", "privacy").any { it in joined } ->
            R.string.logs_reason_privacy_hint to R.string.config_privacy
        else -> null
    }
}

@Composable
private fun DetailField(
    @StringRes labelRes: Int,
    value: String,
    monospace: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            stringResource(labelRes),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style =
                if (monospace) {
                    MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                } else {
                    MaterialTheme.typography.bodyMedium
                },
            color = MaterialTheme.colorScheme.onSurface,
        )
        HorizontalDivider(
            modifier = Modifier.padding(top = 6.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        )
    }
}

@Composable
private fun DeviceFilterMenu(
    devices: List<AnalyticsEntry>,
    selectedDeviceId: String?,
    enabled: Boolean,
    onSelect: (String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val allLabel = stringResource(R.string.filter_all_devices)
    val selectedName = devices.firstOrNull { it.id == selectedDeviceId }?.label ?: selectedDeviceId
    val buttonLabel =
        if (selectedName != null) {
            stringResource(R.string.filter_device_label, selectedName)
        } else {
            allLabel
        }
    Box {
        OutlinedButton(onClick = { expanded = true }, enabled = enabled) {
            Text(buttonLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(allLabel) },
                onClick = {
                    expanded = false
                    onSelect(null)
                },
            )
            devices.forEach { device ->
                DropdownMenuItem(
                    text = { Text(device.label ?: device.id, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        expanded = false
                        onSelect(device.id)
                    },
                )
            }
        }
    }
}

@Composable
private fun <T> DashboardMenu(
    selection: T,
    options: List<T>,
    label: (T) -> Int,
    enabled: Boolean,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, enabled = enabled) { Text(stringResource(label(selection))) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(label(option))) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@StringRes
private fun AnalyticsDimension.label(): Int =
    when (this) {
        AnalyticsDimension.STATUS -> R.string.analytics_dimension_status
        AnalyticsDimension.DOMAINS -> R.string.analytics_dimension_domains
        AnalyticsDimension.REASONS -> R.string.analytics_dimension_reasons
        AnalyticsDimension.DEVICES -> R.string.analytics_dimension_devices
        AnalyticsDimension.IPS -> R.string.analytics_dimension_ips
        AnalyticsDimension.PROTOCOLS -> R.string.analytics_dimension_protocols
        AnalyticsDimension.IP_VERSIONS -> R.string.analytics_dimension_ip_versions
        AnalyticsDimension.ENCRYPTION -> R.string.analytics_dimension_encryption
        AnalyticsDimension.QUERY_TYPES -> R.string.analytics_dimension_query_types
        AnalyticsDimension.DNSSEC -> R.string.analytics_dimension_dnssec
        AnalyticsDimension.DESTINATIONS -> R.string.analytics_dimension_destinations
    }
