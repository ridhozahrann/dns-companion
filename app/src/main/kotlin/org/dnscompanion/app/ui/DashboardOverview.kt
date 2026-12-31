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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.ui.AccountErrorText
import org.dnscompanion.app.accounts.ui.AccountsUiState
import org.dnscompanion.app.accounts.ui.label

@Composable
internal fun HomePage(
    state: AccountsUiState,
    onAddAccount: () -> Unit,
    onSelectProfile: () -> Unit,
    onConfig: () -> Unit,
    onSetup: () -> Unit,
    onRetry: () -> Unit,
) {
    val account = state.workspace?.activeAccount
    val profile = state.selectedProfile
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PageHeading(if (account == null) R.string.welcome_heading else R.string.tab_home)
        state.error?.let { AccountErrorText(it) }
        when {
            profile != null && account != null -> {
                ActiveProfileCard(profile, account.label, onSelectProfile)
                Button(onClick = onConfig) { Text(stringResource(R.string.dashboard_open_config)) }
                OutlinedButton(onClick = onSetup) { Text(stringResource(R.string.setup_open_action)) }
            }
            account != null -> {
                Text(stringResource(R.string.profiles_account, account.label))
                ProfilePrompt(state, onSelectProfile)
            }
            else -> {
                Text(stringResource(R.string.welcome_description))
                if (state.workspace != null) {
                    Button(onClick = onAddAccount, enabled = !state.busy) { Text(stringResource(R.string.add_account)) }
                } else if (state.error != null) {
                    Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
internal fun ProfileRequiredPage(
    state: AccountsUiState,
    @StringRes title: Int,
    onSelectProfile: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageHeading(title)
        state.error?.let { AccountErrorText(it) }
        ProfilePrompt(state, onSelectProfile)
    }
}

@Composable
private fun ProfilePrompt(
    state: AccountsUiState,
    onSelectProfile: () -> Unit,
) {
    when {
        state.loadingProfiles || (state.workspace == null && state.error == null) -> {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.dashboard_loading_profiles))
        }
        else -> {
            Text(
                stringResource(
                    if (state.workspace?.activeAccount == null) R.string.dashboard_account_required else R.string.choose_profile,
                ),
            )
            Button(onClick = onSelectProfile, enabled = !state.busy) {
                Text(stringResource(R.string.dashboard_manage_profiles))
            }
        }
    }
}

@Composable
internal fun ActiveProfileCard(
    profile: ProfileRef,
    accountLabel: String,
    onSelectProfile: () -> Unit,
    enabled: Boolean = true,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(profile.name ?: stringResource(R.string.unnamed_profile), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.dashboard_profile_context, accountLabel, stringResource(profile.role.label())),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = onSelectProfile, enabled = enabled) {
                Text(stringResource(R.string.dashboard_manage_profiles))
            }
        }
    }
}

@Composable
internal fun PageHeading(
    @StringRes label: Int,
) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.semantics { heading() },
    )
}
