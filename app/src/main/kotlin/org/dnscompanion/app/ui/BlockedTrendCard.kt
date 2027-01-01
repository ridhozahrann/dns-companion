// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.BlockedQueryBucket
import org.dnscompanion.app.accounts.ui.AccountErrorText
import java.text.NumberFormat
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun BlockedTrendCard(
    buckets: List<BlockedQueryBucket>?,
    error: AccountError?,
    daily: Boolean,
    onRetry: () -> Unit,
    onOpen: (BlockedQueryBucket) -> Unit,
) {
    DashboardSectionCard {
        PageHeading(R.string.analytics_blocked_trend)
        when {
            error != null -> {
                AccountErrorText(error)
                TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
            }
            buckets == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            buckets.none { it.count > 0 } -> Text(stringResource(R.string.analytics_blocked_trend_empty))
            else -> {
                Text(stringResource(R.string.analytics_blocked_trend_hint), style = MaterialTheme.typography.bodySmall)
                val locale = LocalConfiguration.current.locales[0]
                val zone = ZoneId.systemDefault()
                val countFormat = remember(locale) { NumberFormat.getIntegerInstance(locale) }
                val timeFormat =
                    remember(locale, zone, daily) {
                        val formatter =
                            if (daily) {
                                DateTimeFormatter.ofPattern(
                                    "MMM d",
                                )
                            } else {
                                DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
                            }
                        formatter.withLocale(locale).withZone(zone)
                    }
                val fullTime =
                    remember(locale, zone) {
                        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale).withZone(zone)
                    }
                val peak = buckets.maxOf { it.count }
                val openLabel = stringResource(R.string.analytics_view_blocked_logs)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    buckets.forEach { bucket ->
                        val count = countFormat.format(bucket.count)
                        val description =
                            stringResource(
                                R.string.analytics_blocked_bucket,
                                fullTime.format(bucket.from),
                                fullTime.format(bucket.to),
                                count,
                            )
                        Column(
                            Modifier
                                .widthIn(min = 56.dp)
                                .clickable(enabled = bucket.count > 0, role = Role.Button, onClickLabel = openLabel) { onOpen(bucket) }
                                .semantics { contentDescription = description }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.height(88.dp), contentAlignment = Alignment.BottomCenter) {
                                val height = (88f * bucket.count.toDouble() / peak).toFloat().coerceAtLeast(2f)
                                val color =
                                    if (bucket.count ==
                                        0L
                                    ) {
                                        MaterialTheme.colorScheme.outlineVariant
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    }
                                Box(Modifier.widthIn(min = 24.dp).height(height.dp).background(color, RoundedCornerShape(5.dp)))
                            }
                            Text(count, style = MaterialTheme.typography.labelMedium)
                            Text(timeFormat.format(bucket.from), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}
