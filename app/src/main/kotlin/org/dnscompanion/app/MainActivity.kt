// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import org.dnscompanion.app.accounts.ui.AccountsViewModel
import org.dnscompanion.app.ui.DnsCompanionApp
import org.dnscompanion.app.ui.DnsCompanionTheme

class MainActivity : ComponentActivity() {
    private val accounts: AccountsViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as DnsCompanionApplication
                AccountsViewModel(app.accounts, app.snapshots)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DnsCompanionTheme {
                DnsCompanionApp(accounts)
            }
        }
    }
}
