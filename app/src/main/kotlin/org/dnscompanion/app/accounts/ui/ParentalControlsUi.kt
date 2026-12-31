// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.ParentalCatalogKind
import org.dnscompanion.app.accounts.domain.ProfileRule
import org.dnscompanion.app.accounts.domain.RecreationSchedule
import org.dnscompanion.app.accounts.domain.RecreationScheduleValidator
import org.dnscompanion.app.accounts.domain.RecreationWindow
import org.dnscompanion.app.ui.DashboardSectionCard
import java.time.DayOfWeek
import java.time.format.TextStyle

internal fun LazyListScope.parentalRulesSection(
    @StringRes title: Int,
    @StringRes addLabel: Int,
    kind: ParentalCatalogKind,
    rules: List<ProfileRule>?,
    catalog: CatalogState,
    editable: Boolean,
    isBusy: Boolean,
    onOpenPicker: (ParentalCatalogKind) -> Unit,
    onUpdateRule: ((ParentalCatalogKind, String, Boolean, Boolean) -> Unit)?,
    onRemoveRule: ((ParentalCatalogKind, String) -> Unit)?,
) {
    item {
        Text(
            stringResource(title),
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.titleSmall,
        )
    }
    val catalogMap = (catalog as? CatalogState.Ready)?.entries?.associateBy { it.id }
    when {
        rules == null ->
            item {
                Text(stringResource(R.string.configuration_unavailable), Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        rules.isEmpty() ->
            item {
                Text(stringResource(R.string.config_no_entries), Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        else ->
            items(rules) { rule ->
                val entry = catalogMap?.get(rule.id)
                val headline = entry?.name ?: rule.id
                val activeLabel = ruleFlagLabel(rule.active)
                val recreationLabel = ruleFlagLabel(rule.recreation)
                val statusText = stringResource(R.string.config_parental_rule, activeLabel, recreationLabel)
                val supporting =
                    when {
                        catalogMap != null && entry == null ->
                            "$statusText · ${stringResource(R.string.config_privacy_unknown_entry)}"
                        entry?.name != null && entry.name != rule.id -> "${rule.id} · $statusText"
                        else -> statusText
                    }
                DashboardSectionCard(contentPadding = 12.dp) {
                    Text(headline, style = MaterialTheme.typography.titleSmall)
                    Text(
                        supporting,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (editable && onUpdateRule != null && onRemoveRule != null) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            TextButton(
                                onClick = {
                                    onUpdateRule(kind, rule.id, !(rule.active ?: false), rule.recreation ?: false)
                                },
                                enabled = !isBusy,
                            ) {
                                Text(stringResource(R.string.config_parental_toggle_block))
                            }
                            TextButton(
                                onClick = {
                                    onUpdateRule(kind, rule.id, rule.active ?: false, !(rule.recreation ?: false))
                                },
                                enabled = !isBusy,
                            ) {
                                Text(stringResource(R.string.config_parental_toggle_recreation))
                            }
                            TextButton(
                                onClick = { onRemoveRule(kind, rule.id) },
                                enabled = !isBusy,
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            ) {
                                Text(stringResource(R.string.config_privacy_remove))
                            }
                        }
                    }
                }
            }
    }
    if (editable) {
        item {
            FilledTonalButton(
                onClick = { onOpenPicker(kind) },
                enabled = !isBusy,
            ) {
                Text(stringResource(addLabel))
            }
        }
    }
}

@Composable
private fun ruleFlagLabel(value: Boolean?): String =
    stringResource(
        when (value) {
            true -> R.string.config_enabled
            false -> R.string.config_disabled
            null -> R.string.configuration_unavailable
        },
    )

@Composable
internal fun ParentalCatalogPickerDialog(
    kind: ParentalCatalogKind,
    state: CatalogState,
    selectedIds: Set<String>,
    busy: Boolean,
    onRetry: () -> Unit,
    onAdd: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val title =
        when (kind) {
            ParentalCatalogKind.SERVICES -> R.string.config_parental_add_service
            ParentalCatalogKind.CATEGORIES -> R.string.config_parental_add_category
        }
    var search by remember(kind) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text(stringResource(title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (state) {
                    CatalogState.Idle, CatalogState.Loading -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(stringResource(R.string.config_catalog_loading))
                    }
                    is CatalogState.Failed -> {
                        Text(stringResource(R.string.config_catalog_unavailable))
                        AccountErrorText(state.error)
                        TextButton(onClick = onRetry, enabled = !busy) {
                            Text(stringResource(R.string.retry))
                        }
                    }
                    is CatalogState.Ready -> {
                        val available = state.entries.filterNot { it.id in selectedIds }
                        if (available.isEmpty()) {
                            Text(stringResource(R.string.config_catalog_all_added))
                        } else {
                            OutlinedTextField(
                                value = search,
                                onValueChange = { search = it },
                                label = { Text(stringResource(R.string.config_catalog_search)) },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_ui_search),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                trailingIcon =
                                    if (search.isNotEmpty()) {
                                        {
                                            TextButton(onClick = { search = "" }) {
                                                Text(stringResource(R.string.clear_search))
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            val needle = search.trim()
                            val filtered =
                                if (needle.isEmpty()) {
                                    available
                                } else {
                                    available.filter { entry ->
                                        entry.id.contains(needle, ignoreCase = true) ||
                                            entry.name?.contains(needle, ignoreCase = true) == true ||
                                            entry.description?.contains(needle, ignoreCase = true) == true
                                    }
                                }
                            if (filtered.isEmpty()) {
                                Text(stringResource(R.string.config_search_no_matches))
                            } else {
                                filtered.forEach { entry ->
                                    ListItem(
                                        headlineContent = { Text(entry.name ?: entry.id) },
                                        supportingContent =
                                            when {
                                                entry.description != null -> {
                                                    { Text(entry.description) }
                                                }
                                                entry.name != null && entry.name != entry.id -> {
                                                    { Text(entry.id) }
                                                }
                                                else -> null
                                            },
                                        trailingContent = {
                                            TextButton(
                                                onClick = { onAdd(entry.id) },
                                                enabled = !busy,
                                            ) {
                                                Text(stringResource(R.string.config_catalog_add))
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
internal fun RecreationScheduleDialog(
    initial: RecreationSchedule?,
    busy: Boolean,
    onConfirm: (RecreationSchedule) -> Unit,
    onDismiss: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    var timezone by remember(initial) { mutableStateOf(initial?.timezone.orEmpty()) }
    var times by remember(initial) { mutableStateOf(initial?.times.orEmpty()) }
    var validationFailed by remember(initial) { mutableStateOf(false) }
    val clearing = times.isEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.config_recreation_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = timezone,
                    onValueChange = {
                        timezone = it
                        validationFailed = false
                    },
                    label = { Text(stringResource(R.string.config_timezone)) },
                    supportingText = { Text(stringResource(R.string.config_recreation_timezone_hint)) },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.config_recreation_interval_hint), style = MaterialTheme.typography.bodySmall)
                DayOfWeek.entries.forEach { day ->
                    val window = times[day]
                    val dayName = day.getDisplayName(TextStyle.FULL, locale)
                    if (window != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(dayName, style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = window.start.orEmpty(),
                                    onValueChange = { value ->
                                        times = times + (day to window.copy(start = value))
                                        validationFailed = false
                                    },
                                    label = { Text(stringResource(R.string.config_recreation_day_start)) },
                                    singleLine = true,
                                    enabled = !busy,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = window.end.orEmpty(),
                                    onValueChange = { value ->
                                        times = times + (day to window.copy(end = value))
                                        validationFailed = false
                                    },
                                    label = { Text(stringResource(R.string.config_recreation_day_end)) },
                                    singleLine = true,
                                    enabled = !busy,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            TextButton(
                                onClick = {
                                    times = times - day
                                    validationFailed = false
                                },
                                enabled = !busy,
                            ) {
                                Text(stringResource(R.string.config_recreation_remove_day))
                            }
                        }
                    } else {
                        TextButton(
                            onClick = {
                                times = times + (day to RecreationWindow("18:00:00", "20:00:00"))
                                validationFailed = false
                            },
                            enabled = !busy,
                        ) {
                            Text(stringResource(R.string.config_recreation_add_day, dayName))
                        }
                    }
                }
                if (times.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            times = emptyMap()
                            validationFailed = false
                        },
                        enabled = !busy,
                    ) {
                        Text(stringResource(R.string.config_recreation_clear_all))
                    }
                }
                Text(
                    stringResource(
                        if (clearing) R.string.config_recreation_clear_warning else R.string.config_recreation_replace_warning,
                    ),
                    color = if (clearing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                if (validationFailed) {
                    Text(
                        stringResource(R.string.config_recreation_invalid),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val candidate = RecreationSchedule(timezone, times)
                    try {
                        val validated = RecreationScheduleValidator.validate(candidate)
                        onConfirm(validated)
                    } catch (_: AccountFailure) {
                        validationFailed = true
                    }
                },
                enabled = !busy,
                colors =
                    if (clearing) {
                        ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    } else {
                        ButtonDefaults.textButtonColors()
                    },
            ) {
                Text(
                    stringResource(
                        if (clearing) R.string.config_recreation_confirm_clear else R.string.config_recreation_confirm_replace,
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
