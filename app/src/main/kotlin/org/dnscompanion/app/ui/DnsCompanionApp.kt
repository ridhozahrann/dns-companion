// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.ui.AccountsScreen
import org.dnscompanion.app.accounts.ui.AccountsViewModel

private const val WELCOME = "welcome"
private const val ABOUT = "about"

@Composable
fun DnsCompanionApp(accounts: AccountsViewModel) {
    val navController = rememberNavController()

    Scaffold { insets ->
        NavHost(
            navController = navController,
            startDestination = WELCOME,
            modifier = Modifier.padding(insets),
        ) {
            composable(WELCOME) {
                AccountsScreen(
                    state = accounts.state.collectAsStateWithLifecycle().value,
                    actions = accounts,
                    onAbout = { navController.navigate(ABOUT) { launchSingleTop = true } },
                )
            }
            composable(ABOUT) {
                InformationScreen(R.string.about_heading) {
                    Text(stringResource(R.string.about_description))
                    Text(stringResource(R.string.about_privacy))
                    TextButton(onClick = { navController.popBackStack() }) {
                        Text(stringResource(R.string.navigate_back))
                    }
                }
            }
        }
    }
}

@Composable
private fun InformationScreen(
    @StringRes headingRes: Int,
    content: @Composable () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(headingRes),
            modifier = Modifier.fillMaxWidth().semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
        )
        content()
    }
}
