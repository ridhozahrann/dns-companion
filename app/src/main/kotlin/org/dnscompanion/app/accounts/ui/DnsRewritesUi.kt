// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.ProfileRewrite
import org.dnscompanion.app.accounts.domain.RewriteValidator
import org.dnscompanion.app.ui.DashboardSectionCard

internal fun LazyListScope.rewritesSection(
    rewrites: List<ProfileRewrite>?,
    editable: Boolean,
    isBusy: Boolean,
    onOpenAdd: () -> Unit,
    onOpenEdit: (ProfileRewrite) -> Unit,
    onRemove: ((String) -> Unit)?,
) {
    if (rewrites != null) {
        item {
            DashboardSectionCard(contentPadding = 12.dp) {
                Text(
                    stringResource(R.string.config_rewrite_limit_count, rewrites.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (editable) {
                    FilledTonalButton(onClick = onOpenAdd, enabled = !isBusy) {
                        Text(stringResource(R.string.config_rewrite_add))
                    }
                }
            }
        }
    }
    when {
        rewrites == null ->
            item {
                DashboardSectionCard {
                    Text(stringResource(R.string.configuration_unavailable), style = MaterialTheme.typography.bodyMedium)
                }
            }
        rewrites.isEmpty() ->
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
            items(rewrites) { rewrite ->
                val context = LocalContext.current
                val haptics = LocalHapticFeedback.current
                var copied by remember(rewrite.name) { mutableStateOf(false) }
                val answer =
                    if (rewrite.type != null) {
                        stringResource(R.string.config_rewrite_answer, rewrite.type, rewrite.answer)
                    } else {
                        rewrite.answer
                    }
                DashboardSectionCard(contentPadding = 12.dp) {
                    Text(
                        rewrite.name,
                        style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                    )
                    Text(
                        answer,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val id = rewrite.id
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("hostname", rewrite.name))
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                copied = true
                            },
                        ) {
                            Text(stringResource(if (copied) R.string.config_copied else R.string.config_copy))
                        }
                        if (editable && id != null && onRemove != null) {
                            TextButton(onClick = { onOpenEdit(rewrite) }, enabled = !isBusy) {
                                Text(stringResource(R.string.config_rewrite_edit))
                            }
                            TextButton(
                                onClick = { onRemove(id) },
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
internal fun RewriteDialog(
    existing: List<ProfileRewrite>,
    editing: ProfileRewrite?,
    busy: Boolean,
    onConfirm: (name: String, content: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(editing) { mutableStateOf(editing?.name.orEmpty()) }
    var content by remember(editing) { mutableStateOf(editing?.answer.orEmpty()) }
    var errorRes by remember(editing) { mutableStateOf<Int?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(stringResource(if (editing == null) R.string.config_rewrite_add else R.string.config_rewrite_edit_title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (editing != null) {
                    Text(stringResource(R.string.config_rewrite_non_atomic), style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorRes = null
                    },
                    label = { Text(stringResource(R.string.config_rewrite_name)) },
                    singleLine = true,
                    enabled = !busy,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = {
                        content = it
                        errorRes = null
                    },
                    label = { Text(stringResource(R.string.config_rewrite_content)) },
                    singleLine = true,
                    enabled = !busy,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                val err = errorRes
                if (err != null) {
                    Text(stringResource(err), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    try {
                        val candidate = RewriteValidator.validate(name, content)
                        RewriteValidator.checkConflict(existing, candidate, replacingId = editing?.id)
                        onConfirm(candidate.name, candidate.content)
                    } catch (failure: AccountFailure) {
                        errorRes =
                            if (failure.error == AccountError.DUPLICATE_ENTRY) {
                                R.string.config_rewrite_duplicate
                            } else {
                                R.string.config_rewrite_invalid
                            }
                    }
                },
                enabled = !busy,
            ) {
                Text(
                    stringResource(
                        if (editing == null) R.string.config_rewrite_confirm_add else R.string.config_rewrite_confirm_edit,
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
