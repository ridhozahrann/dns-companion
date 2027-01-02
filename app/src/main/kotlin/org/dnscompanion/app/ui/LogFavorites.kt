// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.AnalyticsEntry
import org.dnscompanion.app.accounts.domain.ProfileScope

internal data class LogFavorite(
    val status: LogStatus,
    val deviceId: String?,
)

internal object LogFavoritePreferences {
    private const val FILE = "dns_companion_log_favorites"

    private fun accountPrefix(account: AccountId) = "${account.value.length}:${account.value}:"

    private fun key(scope: ProfileScope) = accountPrefix(scope.accountId) + scope.profileId.value

    fun load(
        context: Context,
        scope: ProfileScope,
    ): List<LogFavorite> {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val stored = prefs.getString(key(scope), null) ?: return emptyList()
        val rows = runCatching { Json.parseToJsonElement(stored) as? JsonArray }.getOrNull() ?: return emptyList()
        return rows
            .mapNotNull { value ->
                val entry = value as? JsonObject ?: return@mapNotNull null
                val statusName = (entry["status"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                val status = LogStatus.entries.firstOrNull { it.name == statusName } ?: return@mapNotNull null
                val device = (entry["device"] as? JsonPrimitive)?.contentOrNull
                LogFavorite(status, device)
            }.distinct()
    }

    fun save(
        context: Context,
        scope: ProfileScope,
        favorites: List<LogFavorite>,
    ) {
        val edit = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
        val key = key(scope)
        if (favorites.isEmpty()) {
            edit.remove(key)
        } else {
            val rows =
                buildJsonArray {
                    favorites.forEach { favorite ->
                        add(
                            buildJsonObject {
                                put("status", favorite.status.name)
                                favorite.deviceId?.let { put("device", it) }
                            },
                        )
                    }
                }
            edit.putString(key, rows.toString())
        }
        edit.apply()
    }

    fun retainAccounts(
        context: Context,
        accounts: List<AccountId>,
    ) {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val prefixes = accounts.map(::accountPrefix)
        val stale = prefs.all.keys.filter { key -> prefixes.none { key.startsWith(it) } }
        if (stale.isNotEmpty()) {
            val edit = prefs.edit()
            stale.forEach(edit::remove)
            edit.apply()
        }
    }
}

@Composable
internal fun LogFavoriteControls(
    favorites: List<LogFavorite>,
    current: LogFavorite?,
    devices: List<AnalyticsEntry>,
    enabled: Boolean,
    onSave: (LogFavorite) -> Unit,
    onApply: (LogFavorite) -> Unit,
    onRemove: (LogFavorite) -> Unit,
) {
    var showFavorites by remember { mutableStateOf(false) }
    if (favorites.isNotEmpty()) {
        AssistChip(onClick = { showFavorites = true }, enabled = enabled, label = { Text(stringResource(R.string.logs_favorites)) })
    }
    if (current != null) {
        val saved = current in favorites
        AssistChip(
            onClick = { onSave(current) },
            enabled = enabled && !saved,
            label = { Text(stringResource(if (saved) R.string.logs_favorite_saved else R.string.logs_favorite_save)) },
        )
    }
    if (showFavorites) {
        AlertDialog(
            onDismissRequest = { showFavorites = false },
            title = { Text(stringResource(R.string.logs_favorites)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.logs_favorite_scope), style = MaterialTheme.typography.bodySmall)
                    favorites.forEachIndexed { index, favorite ->
                        val device =
                            devices.firstOrNull { it.id == favorite.deviceId }?.label
                                ?: favorite.deviceId
                                ?: stringResource(R.string.filter_all_devices)
                        Text(
                            stringResource(R.string.logs_favorite_name, stringResource(favorite.status.label), device),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                showFavorites = false
                                onApply(favorite)
                            }) { Text(stringResource(R.string.logs_favorite_open)) }
                            TextButton(onClick = {
                                if (favorites.size == 1) showFavorites = false
                                onRemove(favorite)
                            }) { Text(stringResource(R.string.logs_favorite_remove)) }
                        }
                        if (index < favorites.lastIndex) HorizontalDivider()
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFavorites = false }) { Text(stringResource(R.string.logs_detail_close)) }
            },
        )
    }
}
