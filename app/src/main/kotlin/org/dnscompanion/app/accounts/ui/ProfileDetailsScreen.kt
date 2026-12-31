// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.ProfileConfiguration
import org.dnscompanion.app.accounts.domain.ProfileGroup
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.ProfileRole
import org.dnscompanion.app.accounts.domain.ProfileRule
import org.dnscompanion.app.accounts.domain.ProfileSetting
import org.dnscompanion.app.accounts.domain.canEditConfiguration
import java.text.DateFormat
import java.time.format.TextStyle
import java.util.Date

@Composable
internal fun ProfileDetailsScreen(
    profile: ProfileRef,
    accountLabel: String,
    state: ProfileDetailsState,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    pendingSetting: ProfileSetting? = null,
    @StringRes settingNotice: Int? = null,
    settingError: AccountError? = null,
    onToggleSecurity: ((ProfileSetting, Boolean) -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(emptySet<Int>()) }
    val ready = state as? ProfileDetailsState.Ready
    val configuration = ready?.details?.configuration
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
    ) {
        item {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onBack) { Text(stringResource(R.string.navigate_back)) }
                Text(
                    stringResource(R.string.open_profile_details),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    (if (configuration == null) profile.name else configuration.name)
                        ?: stringResource(R.string.unnamed_profile),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(stringResource(R.string.profiles_account, accountLabel))
                Text(stringResource(R.string.profile_details, stringResource(profile.role.label()), profile.scope.profileId.value))
                if (!profile.role.canEditConfiguration()) {
                    Text(stringResource(R.string.config_read_only_notice))
                }
                if (pendingSetting != null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(
                        stringResource(R.string.config_setting_saving),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                if (settingNotice != null) {
                    Text(
                        stringResource(settingNotice),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                if (settingError != null) {
                    AccountErrorText(settingError)
                }
                when (state) {
                    ProfileDetailsState.Loading -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(
                            stringResource(R.string.loading_profile_details),
                            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    is ProfileDetailsState.Failed -> {
                        AccountErrorText(state.error)
                        TextButton(onClick = onRefresh) { Text(stringResource(R.string.retry)) }
                    }
                    is ProfileDetailsState.Ready -> {
                        val locale = LocalConfiguration.current.locales[0]
                        val fetched =
                            DateFormat
                                .getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
                                .format(Date.from(state.details.fetchedAt))
                        Text(stringResource(R.string.profile_details_fetched, fetched))
                        TextButton(onClick = onRefresh) { Text(stringResource(R.string.refresh_configuration)) }
                    }
                }
            }
        }
        if (configuration != null) {
            configurationSections(
                config = configuration,
                profileRole = profile.role,
                expanded = expanded,
                pendingSetting = pendingSetting,
                onToggleSecurity = onToggleSecurity,
            ) { section ->
                expanded = if (section in expanded) expanded - section else expanded + section
            }
        }
    }
}

private fun LazyListScope.configurationSections(
    config: ProfileConfiguration,
    profileRole: ProfileRole,
    expanded: Set<Int>,
    pendingSetting: ProfileSetting?,
    onToggleSecurity: ((ProfileSetting, Boolean) -> Unit)?,
    onToggle: (Int) -> Unit,
) {
    ProfileGroup.entries.forEach { group ->
        val title = group.label()
        section(title, title in expanded, onToggle) {
            if (group !in config.availableGroups) {
                emptyRow(R.string.configuration_unavailable)
            } else {
                if (group == ProfileGroup.SECURITY) {
                    item {
                        Text(
                            stringResource(R.string.config_security_note),
                            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
                items(ProfileSetting.entries.filter { it.group == group }) { setting ->
                    val current = config.settings[setting]
                    if (group == ProfileGroup.SECURITY &&
                        profileRole.canEditConfiguration() &&
                        current != null &&
                        onToggleSecurity != null
                    ) {
                        SecuritySwitchRow(
                            label = stringResource(setting.label()),
                            checked = current,
                            enabled = pendingSetting == null,
                            onCheckedChange = { onToggleSecurity(setting, it) },
                        )
                    } else {
                        ValueRow(stringResource(setting.label()), flagLabel(current))
                    }
                }
                when (group) {
                    ProfileGroup.SECURITY -> Unit
                    ProfileGroup.PRIVACY -> {
                        values(R.string.config_blocklists, config.blocklists)
                        values(R.string.config_native, config.nativeProtections)
                    }
                    ProfileGroup.PARENTAL -> {
                        rules(R.string.config_services, config.parentalServices, showRecreation = true)
                        rules(R.string.config_categories, config.parentalCategories, showRecreation = true)
                        recreation(config)
                    }
                    ProfileGroup.SETTINGS -> {
                        item {
                            ValueRow(
                                stringResource(R.string.config_retention),
                                config.retentionSeconds?.let { stringResource(R.string.config_seconds, it) }
                                    ?: stringResource(R.string.configuration_unavailable),
                            )
                            ValueRow(
                                stringResource(R.string.config_location),
                                config.logLocation ?: stringResource(R.string.configuration_unavailable),
                            )
                        }
                    }
                }
            }
        }
    }
    section(R.string.config_allowlist, R.string.config_allowlist in expanded, onToggle) {
        rules(null, config.allowlist)
    }
    section(R.string.config_denylist, R.string.config_denylist in expanded, onToggle) {
        rules(null, config.denylist)
    }
    section(R.string.config_rewrites, R.string.config_rewrites in expanded, onToggle) {
        val rewrites = config.rewrites
        when {
            rewrites == null -> emptyRow(R.string.configuration_unavailable)
            rewrites.isEmpty() -> emptyRow(R.string.config_no_entries)
            else ->
                items(rewrites) { rewrite ->
                    val answer = rewrite.type?.let { stringResource(R.string.config_rewrite_answer, it, rewrite.answer) }
                    ValueRow(rewrite.name, answer ?: rewrite.answer)
                }
        }
    }
}

private fun LazyListScope.section(
    @StringRes title: Int,
    expanded: Boolean,
    onToggle: (Int) -> Unit,
    content: LazyListScope.() -> Unit,
) {
    item(key = title) {
        HorizontalDivider()
        val status = stringResource(if (expanded) R.string.config_expanded else R.string.config_collapsed)
        ListItem(
            headlineContent = { Text(stringResource(title), Modifier.semantics { heading() }) },
            trailingContent = {
                Text(
                    stringResource(if (expanded) R.string.config_collapse_indicator else R.string.config_expand_indicator),
                    Modifier.clearAndSetSemantics {},
                )
            },
            modifier =
                Modifier
                    .clickable(role = Role.Button) { onToggle(title) }
                    .semantics { stateDescription = status },
        )
    }
    if (expanded) content()
}

private fun LazyListScope.recreation(config: ProfileConfiguration) {
    subsection(R.string.config_recreation)
    val schedule = config.recreation
    if (schedule != null) {
        item {
            ValueRow(stringResource(R.string.config_timezone), schedule.timezone ?: stringResource(R.string.configuration_unavailable))
        }
    }
    values(null, schedule?.times?.entries?.toList()) { (day, time) ->
        val locale = LocalConfiguration.current.locales[0]
        val missing = stringResource(R.string.configuration_unavailable)
        ValueRow(
            day.getDisplayName(TextStyle.FULL, locale),
            stringResource(R.string.config_time_range, time.start ?: missing, time.end ?: missing),
        )
    }
}

private fun LazyListScope.rules(
    @StringRes title: Int?,
    rules: List<ProfileRule>?,
    showRecreation: Boolean = false,
) {
    values(title, rules) { rule ->
        val active = flagLabel(rule.active)
        val status =
            if (showRecreation) {
                stringResource(R.string.config_parental_rule, active, flagLabel(rule.recreation))
            } else {
                active
            }
        ValueRow(rule.id, status)
    }
}

private fun LazyListScope.values(
    @StringRes title: Int,
    values: List<String>?,
) = values(title, values) { ValueRow(it) }

private fun <T> LazyListScope.values(
    @StringRes title: Int?,
    values: List<T>?,
    row: @Composable (T) -> Unit,
) {
    title?.let { subsection(it) }
    when {
        values == null -> emptyRow(R.string.configuration_unavailable)
        values.isEmpty() -> emptyRow(R.string.config_no_entries)
        else -> items(values) { row(it) }
    }
}

private fun LazyListScope.subsection(
    @StringRes title: Int,
) {
    item {
        Text(
            stringResource(title),
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
        )
    }
}

private fun LazyListScope.emptyRow(
    @StringRes label: Int,
) {
    item {
        Text(stringResource(label), Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
    }
}

@Composable
private fun ValueRow(
    label: String,
    value: String? = null,
) {
    ListItem(
        headlineContent = { Text(label) },
        supportingContent = value?.let { { Text(it) } },
    )
}

@Composable
private fun SecuritySwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    ListItem(
        headlineContent = { Text(label) },
        supportingContent = { Text(flagLabel(checked)) },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
            )
        },
    )
}

@Composable
private fun flagLabel(value: Boolean?): String =
    stringResource(
        when (value) {
            true -> R.string.config_enabled
            false -> R.string.config_disabled
            null -> R.string.configuration_unavailable
        },
    )

@StringRes
private fun ProfileGroup.label(): Int =
    when (this) {
        ProfileGroup.SECURITY -> R.string.config_security
        ProfileGroup.PRIVACY -> R.string.config_privacy
        ProfileGroup.PARENTAL -> R.string.config_parental
        ProfileGroup.SETTINGS -> R.string.config_settings
    }

@StringRes
private fun ProfileSetting.label(): Int =
    when (this) {
        ProfileSetting.THREAT_FEEDS -> R.string.config_threat_feeds
        ProfileSetting.AI_THREATS -> R.string.config_ai_threats
        ProfileSetting.CRYPTOJACKING -> R.string.config_cryptojacking
        ProfileSetting.DNS_REBINDING -> R.string.config_dns_rebinding
        ProfileSetting.NEWLY_REGISTERED -> R.string.config_newly_registered
        ProfileSetting.NEWLY_ACTIVE -> R.string.config_newly_active
        ProfileSetting.GENERATED_DOMAINS -> R.string.config_generated_domains
        ProfileSetting.DYNAMIC_DNS -> R.string.config_dynamic_dns
        ProfileSetting.FREE_HOSTING -> R.string.config_free_hosting
        ProfileSetting.TUNNELING -> R.string.config_tunneling
        ProfileSetting.DATA_DROP -> R.string.config_data_drop
        ProfileSetting.RESIDENTIAL_HOSTING -> R.string.config_residential_hosting
        ProfileSetting.UNTRUSTED_CERTIFICATES -> R.string.config_untrusted_certificates
        ProfileSetting.DNS_PAYLOAD -> R.string.config_dns_payload
        ProfileSetting.DECENTRALIZED_GATEWAYS -> R.string.config_decentralized_gateways
        ProfileSetting.HIGH_RISK_TLDS -> R.string.config_high_risk_tlds
        ProfileSetting.PARKING -> R.string.config_parking
        ProfileSetting.DISGUISED_TRACKERS -> R.string.config_disguised_trackers
        ProfileSetting.ROTATING_ADS -> R.string.config_rotating_ads
        ProfileSetting.AFFILIATE_LINKS -> R.string.config_affiliate_links
        ProfileSetting.SAFE_SEARCH -> R.string.config_safe_search
        ProfileSetting.YOUTUBE_RESTRICTED -> R.string.config_youtube_restricted
        ProfileSetting.BLOCK_BYPASS -> R.string.config_block_bypass
        ProfileSetting.LOGGING -> R.string.config_logging
        ProfileSetting.OMIT_LOG_IP -> R.string.config_omit_log_ip
        ProfileSetting.OMIT_LOG_DOMAIN -> R.string.config_omit_log_domain
        ProfileSetting.EDNS_SUBNET -> R.string.config_edns_subnet
        ProfileSetting.CACHE_BOOST -> R.string.config_cache_boost
        ProfileSetting.CNAME_FLATTENING -> R.string.config_cname_flattening
        ProfileSetting.BLOCK_PAGE -> R.string.config_block_page
        ProfileSetting.BYPASS_AGE_VERIFICATION -> R.string.config_bypass_age
        ProfileSetting.WEB3 -> R.string.config_web3
        ProfileSetting.CSAM -> R.string.config_csam
    }
