// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.DomainListKind
import org.dnscompanion.app.accounts.domain.DomainNormalizer
import org.dnscompanion.app.accounts.domain.ProfileRule
import org.dnscompanion.app.accounts.domain.computeDomainListDiff
import java.util.Locale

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
) {
    item {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(stringResource(R.string.config_domain_precedence), style = MaterialTheme.typography.bodySmall)
            if (rules != null) {
                Text(
                    stringResource(R.string.config_domain_limit_count, rules.size),
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    label = { Text(stringResource(R.string.config_domain_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (editable) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onOpenAdd(kind) }, enabled = !isBusy) {
                        Text(stringResource(R.string.config_domain_add))
                    }
                    TextButton(onClick = { onOpenReplace(kind) }, enabled = !isBusy && rules != null) {
                        Text(stringResource(R.string.config_domain_bulk_replace))
                    }
                }
            }
        }
    }
    val needle = searchQuery.trim().lowercase(Locale.ROOT)
    val filtered =
        rules?.filter { rule ->
            needle.isEmpty() || rule.id.lowercase(Locale.ROOT).contains(needle)
        }
    when {
        filtered == null ->
            item {
                Text(stringResource(R.string.configuration_unavailable), Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        filtered.isEmpty() ->
            item {
                Text(stringResource(R.string.config_no_entries), Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        else ->
            items(filtered) { rule ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text(rule.id, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(
                            when (rule.active) {
                                true -> R.string.config_enabled
                                false -> R.string.config_disabled
                                null -> R.string.configuration_unavailable
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (editable && onToggleActive != null && onRemove != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = { onToggleActive(kind, rule.id, !(rule.active ?: false)) },
                                enabled = !isBusy,
                            ) {
                                Text(stringResource(R.string.config_domain_toggle))
                            }
                            TextButton(
                                onClick = { onRemove(kind, rule.id) },
                                enabled = !isBusy,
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
                    modifier = Modifier.fillMaxWidth(),
                )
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
