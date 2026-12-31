// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import kotlinx.coroutines.launch
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.DomainListKind
import org.dnscompanion.app.accounts.domain.ParentalCatalogKind
import org.dnscompanion.app.accounts.domain.PrivacyCatalogKind
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.ProfileSetting
import org.dnscompanion.app.accounts.ui.AccountsViewModel
import org.dnscompanion.app.accounts.ui.CatalogState
import org.dnscompanion.app.accounts.ui.ProfileDetailsScreen
import org.dnscompanion.app.accounts.ui.ProfileDetailsState
import org.dnscompanion.app.accounts.ui.SettingUpdateOutcome

@Composable
internal fun ConfigPage(
    accounts: AccountsViewModel,
    profile: ProfileRef,
    accountLabel: String,
    onSelectProfile: () -> Unit,
    onQuickSwitchProfile: (() -> Unit)? = null,
    initialCategoryRes: Int? = null,
    onInitialCategoryConsumed: () -> Unit = {},
    onShowUndo: ((String, () -> Unit) -> Unit)? = null,
    onWriteInProgress: (Boolean) -> Unit,
) {
    val resources = LocalResources.current
    var refresh by remember(profile.scope) { mutableIntStateOf(0) }
    var details by remember(profile.scope, refresh) {
        mutableStateOf<ProfileDetailsState>(ProfileDetailsState.Loading)
    }
    var pendingSetting by remember(profile.scope) { mutableStateOf<ProfileSetting?>(null) }
    var busyAction by remember(profile.scope) { mutableStateOf(false) }
    var settingNotice by remember(profile.scope, refresh) { mutableStateOf<Int?>(null) }
    var settingError by remember(profile.scope, refresh) { mutableStateOf<AccountError?>(null) }
    var blocklistCatalog by remember(profile.scope) { mutableStateOf<CatalogState>(CatalogState.Idle) }
    var nativeCatalog by remember(profile.scope) { mutableStateOf<CatalogState>(CatalogState.Idle) }
    var servicesCatalog by remember(profile.scope) { mutableStateOf<CatalogState>(CatalogState.Idle) }
    var categoriesCatalog by remember(profile.scope) { mutableStateOf<CatalogState>(CatalogState.Idle) }
    val coroutineScope = rememberCoroutineScope()
    val runMutation: (ProfileSetting?, () -> Unit, suspend () -> SettingUpdateOutcome) -> Unit = { setting, onUpdated, call ->
        if (pendingSetting == null && !busyAction) {
            pendingSetting = setting
            busyAction = setting == null
            settingNotice = null
            settingError = null
            onWriteInProgress(true)
            coroutineScope.launch {
                try {
                    when (val outcome = call()) {
                        is SettingUpdateOutcome.Updated -> {
                            details = ProfileDetailsState.Ready(outcome.details)
                            settingNotice =
                                if (outcome.verified) {
                                    R.string.config_setting_verified
                                } else {
                                    R.string.config_setting_unverified
                                }
                            onUpdated()
                        }
                        SettingUpdateOutcome.Unverified -> {
                            settingNotice = R.string.config_setting_unverified
                        }
                        is SettingUpdateOutcome.Failed -> {
                            settingError = outcome.error
                        }
                    }
                } finally {
                    pendingSetting = null
                    busyAction = false
                    onWriteInProgress(false)
                }
            }
        }
    }
    LaunchedEffect(profile.scope, refresh) {
        accounts.profileDetails(profile.scope).collect { details = it }
    }
    key(profile.scope) {
        ProfileDetailsScreen(
            profile = profile,
            accountLabel = accountLabel,
            state = details,
            onRefresh = { refresh++ },
            onSelectProfile = onSelectProfile,
            onQuickSwitchProfile = onQuickSwitchProfile,
            initialCategoryRes = initialCategoryRes,
            onInitialCategoryConsumed = onInitialCategoryConsumed,
            headingRes = R.string.tab_config,
            pendingSetting = pendingSetting,
            busyAction = busyAction,
            settingNotice = settingNotice,
            settingError = settingError,
            blocklistCatalog = blocklistCatalog,
            nativeCatalog = nativeCatalog,
            servicesCatalog = servicesCatalog,
            categoriesCatalog = categoriesCatalog,
            onToggleSecurity = { setting, enabled ->
                runMutation(setting, {}) { accounts.updateSecurity(profile.scope, setting, enabled) }
            },
            onTogglePrivacy = { setting, enabled ->
                runMutation(setting, {}) { accounts.updatePrivacy(profile.scope, setting, enabled) }
            },
            onToggleParental = { setting, enabled ->
                runMutation(setting, {}) { accounts.updateParental(profile.scope, setting, enabled) }
            },
            onLoadCatalog = { kind ->
                if (kind == PrivacyCatalogKind.BLOCKLISTS) {
                    blocklistCatalog = CatalogState.Loading
                } else {
                    nativeCatalog = CatalogState.Loading
                }
                coroutineScope.launch {
                    val loaded = accounts.loadCatalog(profile.scope, kind)
                    if (kind == PrivacyCatalogKind.BLOCKLISTS) {
                        blocklistCatalog = loaded
                    } else {
                        nativeCatalog = loaded
                    }
                }
            },
            onAddPrivacyItem = { kind, entryId ->
                runMutation(null, {}) { accounts.addPrivacyItem(profile.scope, kind, entryId) }
            },
            onRemovePrivacyItem = { kind, entryId ->
                runMutation(null, {}) { accounts.removePrivacyItem(profile.scope, kind, entryId) }
            },
            onLoadParentalCatalog = { kind ->
                if (kind == ParentalCatalogKind.SERVICES) {
                    servicesCatalog = CatalogState.Loading
                } else {
                    categoriesCatalog = CatalogState.Loading
                }
                coroutineScope.launch {
                    val loaded = accounts.loadParentalCatalog(profile.scope, kind)
                    if (kind == ParentalCatalogKind.SERVICES) {
                        servicesCatalog = loaded
                    } else {
                        categoriesCatalog = loaded
                    }
                }
            },
            onAddParentalRule = { kind, entryId ->
                runMutation(null, {}) {
                    accounts.addParentalRule(profile.scope, kind, entryId, active = true, recreation = false)
                }
            },
            onUpdateParentalRule = { kind, entryId, active, recreation ->
                runMutation(null, {}) {
                    accounts.updateParentalRule(profile.scope, kind, entryId, active, recreation)
                }
            },
            onRemoveParentalRule = { kind, entryId ->
                runMutation(null, {}) { accounts.removeParentalRule(profile.scope, kind, entryId) }
            },
            onUpdateRecreation = { schedule ->
                runMutation(null, {}) { accounts.updateRecreationSchedule(profile.scope, schedule) }
            },
            onAddDomainRule = { kind, domain ->
                runMutation(null, {}) { accounts.addDomainRule(profile.scope, kind, domain) }
            },
            onToggleDomainRule = { kind, domain, active ->
                val onUpdated: () -> Unit =
                    if (!active && onShowUndo != null) {
                        {
                            onShowUndo(
                                resources.getString(R.string.config_domain_disabled_undo, domain),
                            ) {
                                runMutation(null, {}) {
                                    accounts.setDomainRuleActive(profile.scope, kind, domain, true)
                                }
                            }
                        }
                    } else {
                        {}
                    }
                runMutation(null, onUpdated) { accounts.setDomainRuleActive(profile.scope, kind, domain, active) }
            },
            onRemoveDomainRule = { kind, domain ->
                val wasActive =
                    (details as? ProfileDetailsState.Ready)
                        ?.details
                        ?.configuration
                        ?.let { config ->
                            when (kind) {
                                DomainListKind.ALLOWLIST -> config.allowlist
                                DomainListKind.DENYLIST -> config.denylist
                            }
                        }?.firstOrNull { it.id == domain }
                        ?.active ?: true
                val onUpdated: () -> Unit =
                    if (onShowUndo != null) {
                        {
                            onShowUndo(
                                resources.getString(R.string.config_domain_removed_undo, domain),
                            ) {
                                runMutation(null, {}) {
                                    accounts.addDomainRule(profile.scope, kind, domain, active = wasActive)
                                }
                            }
                        }
                    } else {
                        {}
                    }
                runMutation(null, onUpdated) { accounts.removeDomainRule(profile.scope, kind, domain) }
            },
            onReplaceDomainList = { kind, entries ->
                runMutation(null, {}) { accounts.replaceDomainList(profile.scope, kind, entries) }
            },
            onAddRewrite = { existing, name, content ->
                runMutation(null, {}) { accounts.addRewrite(profile.scope, existing, name, content) }
            },
            onReplaceRewrite = { existing, oldId, name, content ->
                runMutation(null, {}) { accounts.replaceRewrite(profile.scope, existing, oldId, name, content) }
            },
            onRemoveRewrite = { rewriteId ->
                runMutation(null, {}) { accounts.removeRewrite(profile.scope, rewriteId) }
            },
            onToggleSettings = { setting, enabled ->
                runMutation(setting, {}) { accounts.updateSettingsToggle(profile.scope, setting, enabled) }
            },
            onUpdateRetention = { seconds ->
                runMutation(null, {}) { accounts.updateLogRetention(profile.scope, seconds) }
            },
            onUpdateLogLocation = { location ->
                runMutation(null, {}) { accounts.updateLogLocation(profile.scope, location) }
            },
        )
    }
}
