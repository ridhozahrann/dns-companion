// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import org.dnscompanion.app.accounts.domain.ALLOWED_LOG_LOCATIONS
import org.dnscompanion.app.accounts.domain.ALLOWED_RETENTION_SECONDS

@Composable
internal fun LogRetentionDialog(
    currentSeconds: Long?,
    busy: Boolean,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember(currentSeconds) { mutableStateOf(currentSeconds ?: ALLOWED_RETENTION_SECONDS.first()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.config_retention)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ALLOWED_RETENTION_SECONDS.forEach { seconds ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selected == seconds,
                            onClick = { selected = seconds },
                            enabled = !busy,
                        )
                        TextButton(onClick = { selected = seconds }, enabled = !busy) {
                            Text(stringResource(retentionLabel(seconds)))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected) }, enabled = !busy) {
                Text(stringResource(R.string.confirm_rename_profile))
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
internal fun LogLocationDialog(
    currentLocation: String?,
    busy: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember(currentLocation) { mutableStateOf(currentLocation ?: ALLOWED_LOG_LOCATIONS.first()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.config_location)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.config_location_warning), color = MaterialTheme.colorScheme.error)
                ALLOWED_LOG_LOCATIONS.forEach { region ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selected == region,
                            onClick = { selected = region },
                            enabled = !busy,
                        )
                        TextButton(onClick = { selected = region }, enabled = !busy) {
                            Text(stringResource(locationLabel(region)))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(selected) },
                enabled = !busy,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(R.string.config_location_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@StringRes
private fun retentionLabel(seconds: Long): Int =
    when (seconds) {
        3600L -> R.string.config_retention_1h
        21600L -> R.string.config_retention_6h
        86400L -> R.string.config_retention_1d
        604800L -> R.string.config_retention_7d
        2592000L -> R.string.config_retention_30d
        7776000L -> R.string.config_retention_90d
        15552000L -> R.string.config_retention_180d
        31536000L -> R.string.config_retention_1y
        else -> R.string.config_retention_2y
    }

@StringRes
private fun locationLabel(location: String): Int =
    when (location) {
        "us" -> R.string.config_location_us
        "eu" -> R.string.config_location_eu
        else -> R.string.config_location_ch
    }
