// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import org.dnscompanion.app.accounts.ui.AccountsViewModel
import org.dnscompanion.app.ui.AppearancePreferences
import org.dnscompanion.app.ui.DnsCompanionApp
import org.dnscompanion.app.ui.DnsCompanionTheme
import org.dnscompanion.app.ui.ThemeMode

class MainActivity : ComponentActivity() {
    private val accounts: AccountsViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as DnsCompanionApplication
                AccountsViewModel(app.accounts, app.snapshots)
            }
        }
    }
    private val shortcutActionState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shortcutActionState.value = extractShortcutAction(intent)
        enableEdgeToEdge()
        setContent {
            var appearance by remember { mutableStateOf(AppearancePreferences.load(this)) }
            val systemDark = isSystemInDarkTheme()
            val darkTheme =
                when (appearance.themeMode) {
                    ThemeMode.SYSTEM -> systemDark
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }
            DnsCompanionTheme(
                darkTheme = darkTheme,
                dynamicColor = appearance.dynamicColor,
                amoledBlack = appearance.amoledBlack,
            ) {
                DnsCompanionApp(
                    accounts = accounts,
                    appearance = appearance,
                    onAppearanceChange = { updated ->
                        appearance = updated
                        AppearancePreferences.save(this, updated)
                    },
                    shortcutAction = shortcutActionState.value,
                    onShortcutConsumed = { shortcutActionState.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        shortcutActionState.value = extractShortcutAction(intent)
    }

    private fun extractShortcutAction(intent: Intent?): String? =
        intent?.action?.takeIf { it == ACTION_RECENTLY_BLOCKED || it == ACTION_LIVE_LOGS }
}
