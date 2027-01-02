// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.PrivateDnsStatus
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.ProfileSetupInfo
import org.dnscompanion.app.accounts.domain.privateDnsStatus
import org.dnscompanion.app.ui.BackActionButton
import org.dnscompanion.app.ui.DashboardSectionCard
import org.dnscompanion.app.ui.ProfileHeaderCard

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
    val haptics = LocalHapticFeedback.current

    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    var settingsUnavailable by remember { mutableStateOf(false) }
    var advanced by remember(profile.scope) { mutableStateOf(false) }
    val expectedHostname = (state as? ProfileSetupState.Ready)?.info?.privateDnsHostname
    var connection by remember(profile.scope, expectedHostname) { mutableStateOf(PrivateDnsStatus.UNAVAILABLE) }
    LifecycleResumeEffect(expectedHostname) {
        if (expectedHostname != null) connection = readPrivateDnsStatus(context, expectedHostname)
        onPauseOrDispose { }
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BackActionButton(onClick = onBack)
        Text(
            stringResource(R.string.setup_heading),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
        )
        ProfileHeaderCard(profile = profile, accountLabel = accountLabel, showProfileId = true)
        DashboardSectionCard(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            contentPadding = 12.dp,
        ) {
            Text(
                stringResource(R.string.setup_manual_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        when (state) {
            ProfileSetupState.Loading -> {
                DashboardSectionCard {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(stringResource(R.string.setup_loading), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
            }
            is ProfileSetupState.Failed -> {
                DashboardSectionCard {
                    AccountErrorText(state.error)
                    TextButton(onClick = onRefresh) { Text(stringResource(R.string.retry)) }
                }
            }
            is ProfileSetupState.Ready -> {
                val info = state.info
                DashboardSectionCard {
                    Text(stringResource(R.string.setup_private_dns_label), style = MaterialTheme.typography.titleMedium)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = info.privateDnsHostname,
                            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(info.privateDnsHostname))
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            copied = true
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.setup_copy_hostname))
                    }
                    if (copied) {
                        Text(
                            stringResource(R.string.setup_copied),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                }
                DashboardSectionCard {
                    Text(stringResource(R.string.setup_steps_heading), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.setup_steps_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(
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
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.setup_open_settings))
                    }
                    if (settingsUnavailable) {
                        Text(
                            stringResource(R.string.setup_settings_unavailable),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                DashboardSectionCard {
                    Text(stringResource(R.string.setup_status_heading), style = MaterialTheme.typography.titleMedium)
                    val statusLabel =
                        when (connection) {
                            PrivateDnsStatus.MATCHES -> R.string.setup_status_matches
                            PrivateDnsStatus.DIFFERENT -> R.string.setup_status_different
                            PrivateDnsStatus.NO_NAMED_PROVIDER -> R.string.setup_status_no_named_provider
                            PrivateDnsStatus.UNAVAILABLE -> R.string.setup_status_unavailable
                        }
                    Text(stringResource(statusLabel), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    Text(stringResource(R.string.setup_status_scope), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { connection = readPrivateDnsStatus(context, info.privateDnsHostname) }) {
                        Text(stringResource(R.string.setup_check_status))
                    }
                }
                if (info.ipv4.isNotEmpty() || info.ipv6.isNotEmpty() || info.dnscrypt != null) {
                    DashboardSectionCard {
                        TextButton(onClick = { advanced = !advanced }) {
                            Text(stringResource(if (advanced) R.string.setup_advanced_hide else R.string.setup_advanced_show))
                        }
                        if (advanced) {
                            if (info.ipv4.isNotEmpty()) {
                                Text(stringResource(R.string.setup_ipv4_label), style = MaterialTheme.typography.titleSmall)
                                info.ipv4.forEach {
                                    Text(it, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
                                }
                            }
                            if (info.ipv6.isNotEmpty()) {
                                Text(stringResource(R.string.setup_ipv6_label), style = MaterialTheme.typography.titleSmall)
                                info.ipv6.forEach {
                                    Text(it, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
                                }
                            }
                            if (info.dnscrypt != null) {
                                Text(stringResource(R.string.setup_dnscrypt_label), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    info.dnscrypt,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                )
                            }
                        }
                    }
                }
                TextButton(onClick = onRefresh) { Text(stringResource(R.string.refresh_configuration)) }
            }
        }
    }
}

private fun readPrivateDnsStatus(
    context: Context,
    expectedHostname: String,
): PrivateDnsStatus {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return PrivateDnsStatus.UNAVAILABLE
    val properties =
        try {
            manager.activeNetwork?.let(manager::getLinkProperties)
        } catch (_: SecurityException) {
            null
        } ?: return PrivateDnsStatus.UNAVAILABLE
    return privateDnsStatus(expectedHostname, true, properties.isPrivateDnsActive, properties.privateDnsServerName)
}
