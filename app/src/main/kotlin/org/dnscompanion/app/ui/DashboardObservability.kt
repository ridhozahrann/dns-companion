// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
import org.dnscompanion.app.accounts.domain.AnalyticsPage
import org.dnscompanion.app.accounts.domain.AnalyticsQuery
import org.dnscompanion.app.accounts.domain.LiveLogBuffer
import org.dnscompanion.app.accounts.domain.LogEntry
import org.dnscompanion.app.accounts.domain.LogPage
import org.dnscompanion.app.accounts.domain.LogsQuery
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.canEditConfiguration
import org.dnscompanion.app.accounts.ui.AccountErrorText
import org.dnscompanion.app.accounts.ui.ClearLogsDialog
import java.io.IOException
import java.text.NumberFormat
import java.time.Instant
import java.time.temporal.ChronoUnit

private enum class AnalyticsRange(
    val hours: Long,
    @get:StringRes val label: Int,
) {
    HOUR(1, R.string.analytics_last_hour),
    DAY(24, R.string.analytics_last_day),
    WEEK(168, R.string.analytics_last_week),
    MONTH(720, R.string.analytics_last_month),
}

@Composable
internal fun AnalyticsTab(
    profile: ProfileRef,
    accountLabel: String,
    onSelectProfile: () -> Unit,
    read: suspend (AnalyticsQuery) -> AnalyticsPage,
) {
    val scope = rememberCoroutineScope()
    var range by remember { mutableStateOf(AnalyticsRange.DAY) }
    var dimension by remember { mutableStateOf(AnalyticsDimension.STATUS) }
    var query by remember { mutableStateOf<AnalyticsQuery?>(null) }
    var page by remember { mutableStateOf<AnalyticsPage?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AccountError?>(null) }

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

    fun refresh() {
        val now = Instant.now()
        load(AnalyticsQuery(dimension, now.minus(range.hours, ChronoUnit.HOURS).toString(), now.toString()))
    }

    LaunchedEffect(Unit) { refresh() }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { PageHeading(R.string.analytics_open) }
        item { ActiveProfileCard(profile, accountLabel, onSelectProfile) }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DashboardMenu(dimension, AnalyticsDimension.entries, AnalyticsDimension::label, !loading) {
                    if (dimension != it) {
                        dimension = it
                        refresh()
                    }
                }
                TextButton(onClick = { refresh() }, enabled = !loading) {
                    Text(stringResource(R.string.analytics_refresh))
                }
            }
        }
        if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        error?.let { failure ->
            item {
                AccountErrorText(failure)
                TextButton(onClick = { query?.let(::load) }) { Text(stringResource(R.string.retry)) }
            }
        }
        page?.let { result ->
            if (result.entries.isEmpty()) {
                item { Text(stringResource(R.string.analytics_empty)) }
            }
            items(result.entries) { entry ->
                val count =
                    entry.queries?.let {
                        val locale = LocalConfiguration.current.locales[0]
                        NumberFormat.getIntegerInstance(locale).format(it)
                    } ?: stringResource(R.string.analytics_no_data)
                ListItem(headlineContent = { Text(entry.label ?: entry.id) }, trailingContent = { Text(count) })
                HorizontalDivider()
            }
            result.nextCursor?.takeUnless { it == query?.cursor }?.let { cursor ->
                item {
                    TextButton(onClick = { query?.copy(cursor = cursor)?.let(::load) }) {
                        Text(stringResource(R.string.dashboard_next_page))
                    }
                }
            }
        }
    }
}

private enum class LogStatus(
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
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(LogStatus.ALL) }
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

    fun stopLive() {
        val job = liveJob
        liveJob = null
        job?.cancel()
        liveEntries = emptyList()
    }

    fun newQuery() =
        LogsQuery(
            to = Instant.now().toString(),
            search = search.ifBlank { null },
            status = status.parameter,
        )

    fun load(request: LogsQuery) {
        if (loading || clearing) return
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

    LaunchedEffect(Unit) { load(newQuery()) }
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
    val canFilter = !loading && !clearing && !live
    val entries = if (live) liveEntries else page?.entries.orEmpty()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { PageHeading(R.string.logs_open) }
        item { ActiveProfileCard(profile, accountLabel, onSelectProfile, enabled = !clearing) }
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text(stringResource(R.string.logs_search)) },
                singleLine = true,
                enabled = canFilter,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DashboardMenu(status, LogStatus.entries, LogStatus::label, canFilter) {
                    if (status != it) {
                        status = it
                        load(newQuery())
                    }
                }
                TextButton(onClick = { load(newQuery()) }, enabled = canFilter) {
                    Text(stringResource(R.string.logs_refresh))
                }
                TextButton(onClick = { if (live) stopLive() else startLive() }, enabled = !loading && !clearing) {
                    Text(stringResource(if (live) R.string.logs_live_stop else R.string.logs_live_start))
                }
            }
        }
        if (live) {
            item { Text(stringResource(R.string.logs_live_unfiltered), style = MaterialTheme.typography.bodySmall) }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { exporter.launch("nextdns-logs.csv") }, enabled = !clearing && !exporting) {
                    Text(stringResource(R.string.logs_export_csv))
                }
                if (profile.role.canEditConfiguration()) {
                    TextButton(
                        onClick = { showClear = true },
                        enabled = !loading && !clearing && !exporting,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(stringResource(R.string.logs_clear))
                    }
                }
            }
            Text(stringResource(R.string.logs_export_note), style = MaterialTheme.typography.bodySmall)
        }
        if (loading || clearing || exporting) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        notice?.let { message -> item { Text(stringResource(message)) } }
        error?.let { failure -> item { AccountErrorText(failure) } }
        if (entries.isEmpty() && !loading && !clearing && error == null) {
            item { Text(stringResource(if (live) R.string.logs_waiting_live else R.string.logs_empty)) }
        }
        items(entries) { entry -> LogRow(entry) }
        if (!live && !loading && !clearing) {
            page?.nextCursor?.takeUnless { it == query?.cursor }?.let { cursor ->
                item {
                    TextButton(onClick = { query?.copy(cursor = cursor)?.let(::load) }) {
                        Text(stringResource(R.string.dashboard_next_page))
                    }
                }
            }
        }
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
private fun LogRow(entry: LogEntry) {
    val knownStatus = LogStatus.entries.firstOrNull { it.parameter != null && it.parameter == entry.status }
    val status = if (knownStatus == null) entry.status else stringResource(knownStatus.label)
    ListItem(
        headlineContent = { Text(entry.domain ?: stringResource(R.string.logs_domain_unavailable)) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                listOfNotNull(status, entry.deviceName, entry.clientIp).forEach { Text(it) }
                Text(entry.timestamp, style = MaterialTheme.typography.bodySmall)
            }
        },
    )
    HorizontalDivider()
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
