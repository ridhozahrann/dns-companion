// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.DomainConflictMatch
import org.dnscompanion.app.accounts.domain.DomainListKind
import org.dnscompanion.app.accounts.domain.DomainNormalizer
import org.dnscompanion.app.accounts.domain.ProfileRule
import org.dnscompanion.app.accounts.domain.computeDomainListDiff
import org.dnscompanion.app.accounts.domain.findDomainListConflict
import org.dnscompanion.app.accounts.domain.indexDomainRulesById
import org.dnscompanion.app.ui.DashboardSectionCard
import org.dnscompanion.app.ui.StatusPill
import java.util.Locale

internal enum class DomainFilterMode { ALL, ACTIVE, INACTIVE }

internal fun LazyListScope.domainListSection(
    kind: DomainListKind,
    rules: List<ProfileRule>?,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    editable: Boolean,
    isBusy: Boolean,
    onOpenAdd: (DomainListKind) -> Unit,
    onOpenReplace: (DomainListKind) -> Unit,
    onToggleActive: ((DomainListKind, String, Boolean) -> Unit)?,
    onRemove: ((DomainListKind, String) -> Unit)?,
    filterMode: DomainFilterMode = DomainFilterMode.ALL,
    onFilterModeChange: (DomainFilterMode) -> Unit = {},
    sortAlphabetically: Boolean = false,
    onSortChange: (Boolean) -> Unit = {},
    oppositeRules: List<ProfileRule>? = null,
) {
    item {
        DashboardSectionCard(contentPadding = 12.dp) {
            Text(
                stringResource(R.string.config_domain_precedence),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (rules != null) {
                Text(
                    stringResource(R.string.config_domain_limit_count, rules.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    label = { Text(stringResource(R.string.config_domain_search)) },
                    trailingIcon =
                        if (searchQuery.isNotEmpty()) {
                            {
                                TextButton(onClick = { onSearchChange("") }) {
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
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = filterMode == DomainFilterMode.ALL,
                        onClick = { onFilterModeChange(DomainFilterMode.ALL) },
                        label = { Text(stringResource(R.string.config_filter_all)) },
                    )
                    FilterChip(
                        selected = filterMode == DomainFilterMode.ACTIVE,
                        onClick = { onFilterModeChange(DomainFilterMode.ACTIVE) },
                        label = { Text(stringResource(R.string.config_filter_active)) },
                    )
                    FilterChip(
                        selected = filterMode == DomainFilterMode.INACTIVE,
                        onClick = { onFilterModeChange(DomainFilterMode.INACTIVE) },
                        label = { Text(stringResource(R.string.config_filter_inactive)) },
                    )
                    FilterChip(
                        selected = sortAlphabetically,
                        onClick = { onSortChange(!sortAlphabetically) },
                        label = { Text(stringResource(R.string.config_sort_az)) },
                    )
                }
            }
            if (editable) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilledTonalButton(onClick = { onOpenAdd(kind) }, enabled = !isBusy) {
                        Text(stringResource(R.string.config_domain_add))
                    }
                    OutlinedButton(onClick = { onOpenReplace(kind) }, enabled = !isBusy && rules != null) {
                        Text(stringResource(R.string.config_domain_bulk_replace))
                    }
                }
            }
        }
    }
    val needle = searchQuery.trim().lowercase(Locale.ROOT)
    val filtered =
        rules
            ?.filter { rule ->
                val matchesQuery = needle.isEmpty() || rule.id.lowercase(Locale.ROOT).contains(needle)
                val matchesFilter =
                    when (filterMode) {
                        DomainFilterMode.ALL -> true
                        DomainFilterMode.ACTIVE -> rule.active == true
                        DomainFilterMode.INACTIVE -> rule.active == false
                    }
                matchesQuery && matchesFilter
            }?.let { list ->
                if (sortAlphabetically) list.sortedBy { it.id.lowercase(Locale.ROOT) } else list
            }
    val oppositeIndex = indexDomainRulesById(oppositeRules)
    when {
        filtered == null ->
            item {
                DashboardSectionCard {
                    Text(stringResource(R.string.configuration_unavailable), style = MaterialTheme.typography.bodyMedium)
                }
            }
        filtered.isEmpty() ->
            item {
                DashboardSectionCard {
                    Text(
                        stringResource(R.string.config_no_entries),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        else ->
            items(filtered, key = { it.id }) { rule ->
                val context = LocalContext.current
                val haptics = LocalHapticFeedback.current
                val rootHint = remember(rule.id) { DomainNormalizer.rootDomainHint(rule.id) }
                val conflict =
                    remember(rule.id, oppositeIndex) {
                        findDomainListConflict(rule.id, oppositeIndex)
                    }
                var copied by remember(rule.id) { mutableStateOf(false) }
                LaunchedEffect(copied) {
                    if (copied) {
                        delay(1500)
                        copied = false
                    }
                }
                DashboardSectionCard(
                    modifier = Modifier.animateItem(),
                    contentPadding = 12.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                rule.id,
                                style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    stringResource(
                                        when (rule.active) {
                                            true -> R.string.config_enabled
                                            false -> R.string.config_disabled
                                            null -> R.string.configuration_unavailable
                                        },
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (rootHint != null) {
                                    StatusPill(
                                        text = stringResource(R.string.config_root_domain_badge, rootHint),
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (conflict != null) {
                                    val baseText =
                                        when (kind to conflict.match) {
                                            DomainListKind.ALLOWLIST to DomainConflictMatch.EXACT ->
                                                stringResource(R.string.config_conflict_exact_denylist)
                                            DomainListKind.DENYLIST to DomainConflictMatch.EXACT ->
                                                stringResource(R.string.config_conflict_exact_allowlist)
                                            DomainListKind.ALLOWLIST to DomainConflictMatch.PARENT ->
                                                stringResource(R.string.config_conflict_parent_denylist, conflict.matchedDomain)
                                            else ->
                                                stringResource(R.string.config_conflict_parent_allowlist, conflict.matchedDomain)
                                        }
                                    val conflictText =
                                        if (!conflict.oppositeActive) {
                                            baseText + stringResource(R.string.config_conflict_inactive_suffix)
                                        } else {
                                            baseText
                                        }
                                    StatusPill(
                                        text = conflictText,
                                        iconRes = R.drawable.ic_ui_info,
                                        containerColor =
                                            if (conflict.oppositeActive) {
                                                MaterialTheme.colorScheme.errorContainer
                                            } else {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            },
                                        contentColor =
                                            if (conflict.oppositeActive) {
                                                MaterialTheme.colorScheme.onErrorContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            },
                                    )
                                }
                            }
                        }
                        if (editable && onToggleActive != null) {
                            Switch(
                                checked = rule.active == true,
                                onCheckedChange = { onToggleActive(kind, rule.id, it) },
                                enabled = !isBusy,
                            )
                        }
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("domain", rule.id))
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                copied = true
                            },
                        ) {
                            Text(stringResource(if (copied) R.string.config_copied else R.string.config_copy))
                        }
                        if (editable && onRemove != null) {
                            TextButton(
                                onClick = { onRemove(kind, rule.id) },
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
}

@Composable
internal fun AddDomainDialog(
    kind: DomainListKind,
    busy: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var input by remember(kind) { mutableStateOf("") }
    var invalid by remember(kind) { mutableStateOf(false) }
    val normalizedPreview =
        remember(input) {
            if (input.isBlank()) {
                null
            } else {
                try {
                    DomainNormalizer.normalize(input)
                } catch (_: AccountFailure) {
                    null
                }
            }
        }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                stringResource(
                    if (kind == DomainListKind.ALLOWLIST) R.string.config_allowlist else R.string.config_denylist,
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        invalid = false
                    },
                    label = { Text(stringResource(R.string.config_domain_label)) },
                    supportingText = { Text(stringResource(R.string.config_domain_hint)) },
                    singleLine = true,
                    enabled = !busy,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clip =
                            clipboard
                                ?.primaryClip
                                ?.getItemAt(0)
                                ?.coerceToText(context)
                                ?.toString()
                        if (!clip.isNullOrBlank()) {
                            input = DomainNormalizer.extractHostFromUrlOrDomain(clip)
                            invalid = false
                        }
                    },
                    enabled = !busy,
                ) {
                    Text(stringResource(R.string.config_domain_paste))
                }
                if (normalizedPreview != null) {
                    Text(
                        stringResource(R.string.config_domain_normalized, normalizedPreview),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (invalid) {
                    Text(stringResource(R.string.config_domain_invalid), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val value = normalizedPreview
                    if (value != null) {
                        onConfirm(value)
                    } else {
                        invalid = true
                    }
                },
                enabled = !busy,
            ) {
                Text(stringResource(R.string.config_domain_add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
internal fun ReplaceDomainListDialog(
    kind: DomainListKind,
    current: List<ProfileRule>,
    busy: Boolean,
    onConfirm: (List<ProfileRule>) -> Unit,
    onDismiss: () -> Unit,
) {
    var rawInput by remember(kind) { mutableStateOf("") }
    var replaceMode by remember(kind) { mutableStateOf(false) }
    var invalid by remember(kind) { mutableStateOf(false) }

    val parsedTarget =
        remember(rawInput, replaceMode, current) {
            try {
                val tokens = DomainNormalizer.parseBulkInput(rawInput)
                if (replaceMode) {
                    val currentMap = current.associateBy { it.id }
                    tokens.map { id -> ProfileRule(id = id, active = currentMap[id]?.active ?: true) }
                } else {
                    val existingIds = current.map { it.id }.toSet()
                    current + tokens.filter { it !in existingIds }.map { ProfileRule(id = it, active = true) }
                }
            } catch (_: AccountFailure) {
                null
            }
        }
    val diff = remember(current, parsedTarget) { parsedTarget?.let { computeDomainListDiff(current, it) } }
    val clearing = replaceMode && parsedTarget != null && parsedTarget.isEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text(stringResource(R.string.config_domain_replace_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = !replaceMode, onClick = { replaceMode = false }, enabled = !busy)
                    TextButton(onClick = { replaceMode = false }, enabled = !busy) {
                        Text(stringResource(R.string.config_domain_mode_merge))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = replaceMode, onClick = { replaceMode = true }, enabled = !busy)
                    TextButton(onClick = { replaceMode = true }, enabled = !busy) {
                        Text(stringResource(R.string.config_domain_mode_replace))
                    }
                }
                OutlinedTextField(
                    value = rawInput,
                    onValueChange = {
                        rawInput = it
                        invalid = false
                    },
                    label = { Text(stringResource(R.string.config_domain_replace_input)) },
                    supportingText = { Text(stringResource(R.string.config_domain_hint)) },
                    minLines = 3,
                    maxLines = 6,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (diff != null) {
                    Text(
                        stringResource(
                            R.string.config_domain_diff_summary,
                            diff.added.size,
                            diff.removed.size,
                            diff.updated.size,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (clearing) {
                    Text(
                        stringResource(R.string.config_domain_clear_warning),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (invalid || parsedTarget == null) {
                    Text(stringResource(R.string.config_domain_invalid), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val target = parsedTarget
                    if (target != null) {
                        onConfirm(target)
                    } else {
                        invalid = true
                    }
                },
                enabled = !busy && parsedTarget != null,
                colors =
                    if (clearing) {
                        ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    } else {
                        ButtonDefaults.textButtonColors()
                    },
            ) {
                Text(
                    stringResource(
                        if (clearing) R.string.config_domain_confirm_clear else R.string.config_domain_confirm_replace,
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
