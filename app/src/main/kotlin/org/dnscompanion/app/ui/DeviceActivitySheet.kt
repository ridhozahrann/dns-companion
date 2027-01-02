// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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
import org.dnscompanion.app.accounts.ui.AccountErrorText
import java.text.NumberFormat
import java.time.Instant
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DeviceActivitySheet(
    deviceId: String,
    deviceLabel: String,
    readAnalytics: suspend (AnalyticsQuery) -> AnalyticsPage,
    readLogs: suspend (LogsQuery) -> LogPage,
    onOpenHistory: (LogsQuery) -> Unit,
    onDismiss: () -> Unit,
) {
    var refresh by remember { mutableIntStateOf(0) }
    val window =
        remember(deviceId, refresh) {
            val end = Instant.now()
            LogsQuery(
                from = end.minus(1, ChronoUnit.DAYS).toString(),
                to = end.toString(),
                device = deviceId,
                status = "blocked",
            )
        }
    var domains by remember(window) { mutableStateOf<List<AnalyticsEntry>?>(null) }
    var recent by remember(window) { mutableStateOf<List<LogEntry>?>(null) }
    var domainsError by remember(window) { mutableStateOf<AccountError?>(null) }
    var logsError by remember(window) { mutableStateOf<AccountError?>(null) }
    LaunchedEffect(window) {
        try {
            domains =
                readAnalytics(
                    AnalyticsQuery(AnalyticsDimension.DOMAINS, requireNotNull(window.from), window.to, deviceId, limit = 5),
                ).entries
        } catch (failure: AccountFailure) {
            domainsError = failure.error
        }
    }
    LaunchedEffect(window) {
        try {
            recent = readLogs(window.copy(limit = 10)).entries.take(5)
        } catch (failure: AccountFailure) {
            logsError = failure.error
        }
    }
    val locale = LocalConfiguration.current.locales[0]
    val countFormat = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DashboardSectionCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                    PageHeading(R.string.device_activity_title)
                    Text(
                        stringResource(R.string.device_activity_window, deviceLabel),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                DashboardSectionCard {
                    Text(stringResource(R.string.device_activity_top_domains), style = MaterialTheme.typography.titleMedium)
                    DeviceActivityContent(domains, domainsError, R.string.analytics_empty) { domain ->
                        val count = domain.queries?.let(countFormat::format) ?: stringResource(R.string.analytics_no_data)
                        Text(stringResource(R.string.device_activity_domain_count, domain.label ?: domain.id, count))
                    }
                }
                DashboardSectionCard {
                    Text(stringResource(R.string.home_recently_blocked_title), style = MaterialTheme.typography.titleMedium)
                    DeviceActivityContent(recent, logsError, R.string.home_recently_blocked_empty) { entry ->
                        Text(entry.domain ?: stringResource(R.string.logs_domain_unavailable))
                    }
                }
                if (domainsError != null || logsError != null) {
                    TextButton(onClick = { refresh++ }) { Text(stringResource(R.string.retry)) }
                }
            }
            Button(onClick = { onOpenHistory(window) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.analytics_view_blocked_logs))
            }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.logs_detail_close)) }
        }
    }
}

@Composable
private fun <T> DeviceActivityContent(
    items: List<T>?,
    error: AccountError?,
    emptyLabel: Int,
    content: @Composable (T) -> Unit,
) {
    when {
        error != null -> AccountErrorText(error)
        items == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
        items.isEmpty() -> Text(stringResource(emptyLabel))
        else -> items.forEach { content(it) }
    }
}
