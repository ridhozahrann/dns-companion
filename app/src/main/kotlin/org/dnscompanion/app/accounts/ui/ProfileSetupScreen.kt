// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.ProfileSetupInfo

internal sealed interface ProfileSetupState {
    data object Loading : ProfileSetupState

    data class Ready(
        val info: ProfileSetupInfo,
    ) : ProfileSetupState

    data class Failed(
        val error: AccountError,
    ) : ProfileSetupState
}

@Composable
internal fun ProfileSetupScreen(
    profile: ProfileRef,
    accountLabel: String,
    state: ProfileSetupState,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current

    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    var settingsUnavailable by remember { mutableStateOf(false) }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.navigate_back)) }
        Text(
            stringResource(R.string.setup_heading),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(profile.name ?: stringResource(R.string.unnamed_profile), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.profiles_account, accountLabel))
        Text(stringResource(R.string.setup_manual_disclaimer))
        when (state) {
            ProfileSetupState.Loading -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(stringResource(R.string.setup_loading), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            is ProfileSetupState.Failed -> {
                AccountErrorText(state.error)
                TextButton(onClick = onRefresh) { Text(stringResource(R.string.retry)) }
            }
            is ProfileSetupState.Ready -> {
                val info = state.info
                Text(stringResource(R.string.setup_private_dns_label), style = MaterialTheme.typography.titleMedium)
                Text(info.privateDnsHostname, style = MaterialTheme.typography.bodyLarge)
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(info.privateDnsHostname))
                        copied = true
                    },
                ) {
                    Text(stringResource(R.string.setup_copy_hostname))
                }
                if (copied) {
                    Text(
                        stringResource(R.string.setup_copied),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                Text(stringResource(R.string.setup_steps_heading), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.setup_steps_body))
                Button(
                    onClick = {
                        settingsUnavailable =
                            try {
                                context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
                                false
                            } catch (_: ActivityNotFoundException) {
                                try {
                                    context.startActivity(Intent(Settings.ACTION_SETTINGS))
                                    false
                                } catch (_: ActivityNotFoundException) {
                                    true
                                }
                            }
                    },
                ) {
                    Text(stringResource(R.string.setup_open_settings))
                }
                if (settingsUnavailable) {
                    Text(stringResource(R.string.setup_settings_unavailable))
                }
                if (info.ipv4.isNotEmpty()) {
                    Text(stringResource(R.string.setup_ipv4_label), style = MaterialTheme.typography.titleSmall)
                    info.ipv4.forEach { Text(it) }
                }
                if (info.ipv6.isNotEmpty()) {
                    Text(stringResource(R.string.setup_ipv6_label), style = MaterialTheme.typography.titleSmall)
                    info.ipv6.forEach { Text(it) }
                }
                if (info.dnscrypt != null) {
                    Text(stringResource(R.string.setup_dnscrypt_label), style = MaterialTheme.typography.titleSmall)
                    Text(info.dnscrypt)
                }
                TextButton(onClick = onRefresh) { Text(stringResource(R.string.refresh_configuration)) }
            }
        }
    }
}
