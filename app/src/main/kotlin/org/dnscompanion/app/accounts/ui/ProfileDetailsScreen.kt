// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.DomainListKind
import org.dnscompanion.app.accounts.domain.ParentalCatalogKind
import org.dnscompanion.app.accounts.domain.PrivacyCatalogKind
import org.dnscompanion.app.accounts.domain.ProfileConfiguration
import org.dnscompanion.app.accounts.domain.ProfileGroup
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.ProfileRewrite
import org.dnscompanion.app.accounts.domain.ProfileRole
import org.dnscompanion.app.accounts.domain.ProfileRule
import org.dnscompanion.app.accounts.domain.ProfileSetting
import org.dnscompanion.app.accounts.domain.RecreationSchedule
import org.dnscompanion.app.accounts.domain.canEditConfiguration
import org.dnscompanion.app.ui.BackActionButton
import org.dnscompanion.app.ui.CategoryRowItem
import org.dnscompanion.app.ui.DashboardSectionCard
import org.dnscompanion.app.ui.ProfileHeaderCard
import java.text.DateFormat
import java.time.format.TextStyle
import java.util.Date

@Composable
internal fun ProfileDetailsScreen(
    profile: ProfileRef,
    accountLabel: String,
    state: ProfileDetailsState,
    onRefresh: () -> Unit,
    onBack: (() -> Unit)? = null,
    onSelectProfile: (() -> Unit)? = null,
    @StringRes headingRes: Int = R.string.open_profile_details,
    pendingSetting: ProfileSetting? = null,
    busyAction: Boolean = false,
    @StringRes settingNotice: Int? = null,
    settingError: AccountError? = null,
    blocklistCatalog: CatalogState = CatalogState.Idle,
    nativeCatalog: CatalogState = CatalogState.Idle,
    servicesCatalog: CatalogState = CatalogState.Idle,
    categoriesCatalog: CatalogState = CatalogState.Idle,
    onToggleSecurity: ((ProfileSetting, Boolean) -> Unit)? = null,
    onTogglePrivacy: ((ProfileSetting, Boolean) -> Unit)? = null,
    onToggleParental: ((ProfileSetting, Boolean) -> Unit)? = null,
    onLoadCatalog: ((PrivacyCatalogKind) -> Unit)? = null,
    onAddPrivacyItem: ((PrivacyCatalogKind, String) -> Unit)? = null,
    onRemovePrivacyItem: ((PrivacyCatalogKind, String) -> Unit)? = null,
    onLoadParentalCatalog: ((ParentalCatalogKind) -> Unit)? = null,
    onAddParentalRule: ((ParentalCatalogKind, String) -> Unit)? = null,
    onUpdateParentalRule: ((ParentalCatalogKind, String, Boolean, Boolean) -> Unit)? = null,
    onRemoveParentalRule: ((ParentalCatalogKind, String) -> Unit)? = null,
    onUpdateRecreation: ((RecreationSchedule) -> Unit)? = null,
    onAddDomainRule: ((DomainListKind, String) -> Unit)? = null,
    onToggleDomainRule: ((DomainListKind, String, Boolean) -> Unit)? = null,
    onRemoveDomainRule: ((DomainListKind, String) -> Unit)? = null,
    onReplaceDomainList: ((DomainListKind, List<ProfileRule>) -> Unit)? = null,
    onAddRewrite: ((List<ProfileRewrite>, String, String) -> Unit)? = null,
    onReplaceRewrite: ((List<ProfileRewrite>, String, String, String) -> Unit)? = null,
    onRemoveRewrite: ((String) -> Unit)? = null,
    onToggleSettings: ((ProfileSetting, Boolean) -> Unit)? = null,
    onUpdateRetention: ((Long) -> Unit)? = null,
    onUpdateLogLocation: ((String) -> Unit)? = null,
) {
    var activeCategory by remember(profile.scope) { mutableStateOf<Int?>(null) }
    var pickerKind by remember { mutableStateOf<PrivacyCatalogKind?>(null) }
    var parentalPickerKind by remember { mutableStateOf<ParentalCatalogKind?>(null) }
    var editingRecreation by remember { mutableStateOf(false) }
    var allowlistSearch by remember(profile.scope) { mutableStateOf("") }
    var denylistSearch by remember(profile.scope) { mutableStateOf("") }
    var addDomainKind by remember { mutableStateOf<DomainListKind?>(null) }
    var replaceDomainKind by remember { mutableStateOf<DomainListKind?>(null) }
    var showAddRewrite by remember { mutableStateOf(false) }
    var editingRewrite by remember { mutableStateOf<ProfileRewrite?>(null) }
    var showRetentionDialog by remember { mutableStateOf(false) }
    var showLocationDialog by remember { mutableStateOf(false) }
    val isBusy = pendingSetting != null || busyAction
    val ready = state as? ProfileDetailsState.Ready
    val configuration = ready?.details?.configuration
    val displayProfile =
        if (configuration != null && configuration.name != profile.name) {
            profile.copy(name = configuration.name)
        } else {
            profile
        }
    val selectedCategory = if (configuration != null) activeCategory else null

    BackHandler(enabled = selectedCategory != null) { activeCategory = null }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (selectedCategory == null) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onBack != null) {
                        BackActionButton(onClick = onBack)
                    }
                    Text(
                        stringResource(headingRes),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    ProfileHeaderCard(
                        profile = displayProfile,
                        accountLabel = accountLabel,
                        onSelectProfile = onSelectProfile,
                        enabled = !isBusy,
                        showProfileId = true,
                    )
                }
            }
            if (!profile.role.canEditConfiguration()) {
                item {
                    DashboardSectionCard(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        contentPadding = 12.dp,
                    ) {
                        Text(
                            stringResource(R.string.config_read_only_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
            if (isBusy || settingNotice != null || settingError != null) {
                item {
                    ConfigurationFeedbackBanner(isBusy, settingNotice, settingError)
                }
            }
            item {
                when (state) {
                    ProfileDetailsState.Loading -> {
                        DashboardSectionCard {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text(
                                stringResource(R.string.loading_profile_details),
                                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                    }
                    is ProfileDetailsState.Failed -> {
                        DashboardSectionCard {
                            AccountErrorText(state.error)
                            TextButton(onClick = onRefresh) { Text(stringResource(R.string.retry)) }
                        }
                    }
                    is ProfileDetailsState.Ready -> {
                        val locale = LocalConfiguration.current.locales[0]
                        val fetched =
                            DateFormat
                                .getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
                                .format(Date.from(state.details.fetchedAt))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.profile_details_fetched, fetched),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onRefresh, enabled = !isBusy) {
                                Text(stringResource(R.string.refresh_configuration))
                            }
                        }
                    }
                }
            }
            if (configuration != null) {
                item {
                    ConfigurationCategoryHub(
                        config = configuration,
                        onOpenCategory = { activeCategory = it },
                    )
                }
            }
        } else if (configuration != null) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BackActionButton(
                        onClick = { activeCategory = null },
                        labelRes = R.string.config_categories_back,
                    )
                    Text(
                        stringResource(selectedCategory),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
            }
            if (!profile.role.canEditConfiguration()) {
                item {
                    DashboardSectionCard(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        contentPadding = 12.dp,
                    ) {
                        Text(
                            stringResource(R.string.config_read_only_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
            if (isBusy || settingNotice != null || settingError != null) {
                item {
                    ConfigurationFeedbackBanner(isBusy, settingNotice, settingError)
                }
            }
            configurationCategoryDetail(
                categoryRes = selectedCategory,
                config = configuration,
                profileRole = profile.role,
                isBusy = isBusy,
                blocklistCatalog = blocklistCatalog,
                nativeCatalog = nativeCatalog,
                servicesCatalog = servicesCatalog,
                categoriesCatalog = categoriesCatalog,
                onToggleSecurity = onToggleSecurity,
                onTogglePrivacy = onTogglePrivacy,
                onToggleParental = onToggleParental,
                onToggleSettings = onToggleSettings,
                onOpenPicker = { kind ->
                    pickerKind = kind
                    val catalog = if (kind == PrivacyCatalogKind.BLOCKLISTS) blocklistCatalog else nativeCatalog
                    if (catalog is CatalogState.Idle || catalog is CatalogState.Failed) {
                        onLoadCatalog?.invoke(kind)
                    }
                },
                onRemovePrivacyItem = onRemovePrivacyItem,
                onOpenParentalPicker = { kind ->
                    parentalPickerKind = kind
                    val catalog = if (kind == ParentalCatalogKind.SERVICES) servicesCatalog else categoriesCatalog
                    if (catalog is CatalogState.Idle || catalog is CatalogState.Failed) {
                        onLoadParentalCatalog?.invoke(kind)
                    }
                },
                onUpdateParentalRule = onUpdateParentalRule,
                onRemoveParentalRule = onRemoveParentalRule,
                onEditRecreation =
                    if (onUpdateRecreation != null) {
                        { editingRecreation = true }
                    } else {
                        null
                    },
                allowlistSearch = allowlistSearch,
                denylistSearch = denylistSearch,
                onAllowlistSearchChange = { allowlistSearch = it },
                onDenylistSearchChange = { denylistSearch = it },
                onOpenAddDomain = { addDomainKind = it },
                onOpenReplaceDomain = { replaceDomainKind = it },
                onToggleDomainRule = onToggleDomainRule,
                onRemoveDomainRule = onRemoveDomainRule,
                canEditDomains = onAddDomainRule != null && onReplaceDomainList != null,
                onOpenAddRewrite = { showAddRewrite = true },
                onOpenEditRewrite = { editingRewrite = it },
                onRemoveRewrite = onRemoveRewrite,
                canEditRewrites = onAddRewrite != null && onReplaceRewrite != null && onRemoveRewrite != null,
                onOpenRetention =
                    if (onUpdateRetention != null) {
                        { showRetentionDialog = true }
                    } else {
                        null
                    },
                onOpenLocation =
                    if (onUpdateLogLocation != null) {
                        { showLocationDialog = true }
                    } else {
                        null
                    },
            )
        }
    }
    if (showRetentionDialog && configuration != null && onUpdateRetention != null) {
        LogRetentionDialog(
            currentSeconds = configuration.retentionSeconds,
            busy = isBusy,
            onConfirm = { seconds ->
                showRetentionDialog = false
                onUpdateRetention(seconds)
            },
            onDismiss = { showRetentionDialog = false },
        )
    }
    if (showLocationDialog && configuration != null && onUpdateLogLocation != null) {
        LogLocationDialog(
            currentLocation = configuration.logLocation,
            busy = isBusy,
            onConfirm = { location ->
                showLocationDialog = false
                onUpdateLogLocation(location)
            },
            onDismiss = { showLocationDialog = false },
        )
    }
    if ((showAddRewrite || editingRewrite != null) && configuration != null) {
        val currentRewrites = configuration.rewrites.orEmpty()
        val currentEditing = editingRewrite
        RewriteDialog(
            existing = currentRewrites,
            editing = currentEditing,
            busy = isBusy,
            onConfirm = { rewriteName, rewriteContent ->
                showAddRewrite = false
                editingRewrite = null
                val oldId = currentEditing?.id
                if (oldId != null && onReplaceRewrite != null) {
                    onReplaceRewrite(currentRewrites, oldId, rewriteName, rewriteContent)
                } else {
                    onAddRewrite?.invoke(currentRewrites, rewriteName, rewriteContent)
                }
            },
            onDismiss = {
                showAddRewrite = false
                editingRewrite = null
            },
        )
    }
    val activeAddDomain = addDomainKind
    if (activeAddDomain != null && configuration != null && onAddDomainRule != null) {
        AddDomainDialog(
            kind = activeAddDomain,
            busy = isBusy,
            onConfirm = { domain ->
                addDomainKind = null
                onAddDomainRule(activeAddDomain, domain)
            },
            onDismiss = { addDomainKind = null },
        )
    }
    val activeReplaceDomain = replaceDomainKind
    if (activeReplaceDomain != null && configuration != null && onReplaceDomainList != null) {
        val currentRules =
            when (activeReplaceDomain) {
                DomainListKind.ALLOWLIST -> configuration.allowlist.orEmpty()
                DomainListKind.DENYLIST -> configuration.denylist.orEmpty()
            }
        ReplaceDomainListDialog(
            kind = activeReplaceDomain,
            current = currentRules,
            busy = isBusy,
            onConfirm = { entries ->
                replaceDomainKind = null
                onReplaceDomainList(activeReplaceDomain, entries)
            },
            onDismiss = { replaceDomainKind = null },
        )
    }
    val activePicker = pickerKind
    if (activePicker != null && configuration != null && onAddPrivacyItem != null) {
        val selectedIds =
            when (activePicker) {
                PrivacyCatalogKind.BLOCKLISTS -> configuration.blocklists.orEmpty()
                PrivacyCatalogKind.NATIVES -> configuration.nativeProtections.orEmpty()
            }.toSet()
        val catalog = if (activePicker == PrivacyCatalogKind.BLOCKLISTS) blocklistCatalog else nativeCatalog
        PrivacyCatalogPickerDialog(
            kind = activePicker,
            state = catalog,
            selectedIds = selectedIds,
            busy = isBusy,
            onRetry = { onLoadCatalog?.invoke(activePicker) },
            onAdd = { entryId ->
                pickerKind = null
                onAddPrivacyItem(activePicker, entryId)
            },
            onDismiss = { pickerKind = null },
        )
    }
    val activeParentalPicker = parentalPickerKind
    if (activeParentalPicker != null && configuration != null && onAddParentalRule != null) {
        val selectedIds =
            when (activeParentalPicker) {
                ParentalCatalogKind.SERVICES -> configuration.parentalServices.orEmpty()
                ParentalCatalogKind.CATEGORIES -> configuration.parentalCategories.orEmpty()
            }.map { it.id }.toSet()
        val catalog = if (activeParentalPicker == ParentalCatalogKind.SERVICES) servicesCatalog else categoriesCatalog
        ParentalCatalogPickerDialog(
            kind = activeParentalPicker,
            state = catalog,
            selectedIds = selectedIds,
            busy = isBusy,
            onRetry = { onLoadParentalCatalog?.invoke(activeParentalPicker) },
            onAdd = { entryId ->
                parentalPickerKind = null
                onAddParentalRule(activeParentalPicker, entryId)
            },
            onDismiss = { parentalPickerKind = null },
        )
    }
    if (editingRecreation && configuration != null && onUpdateRecreation != null) {
        RecreationScheduleDialog(
            initial = configuration.recreation,
            busy = isBusy,
            onConfirm = { schedule ->
                editingRecreation = false
                onUpdateRecreation(schedule)
            },
            onDismiss = { editingRecreation = false },
        )
    }
}

@Composable
private fun ConfigurationFeedbackBanner(
    isBusy: Boolean,
    @StringRes settingNotice: Int?,
    settingError: AccountError?,
) {
    DashboardSectionCard(contentPadding = 12.dp) {
        if (isBusy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(
                stringResource(R.string.config_setting_saving),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (settingNotice != null) {
            Text(
                stringResource(settingNotice),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (settingError != null) {
            AccountErrorText(settingError)
        }
    }
}

private data class CategoryItemSpec(
    @StringRes val titleRes: Int,
    @DrawableRes val iconRes: Int,
    val subtitle: String,
    val group: ProfileGroup? = null,
)

@Composable
private fun ConfigurationCategoryHub(
    config: ProfileConfiguration,
    onOpenCategory: (Int) -> Unit,
) {
    val unavailable = stringResource(R.string.config_summary_unavailable)
    val categories =
        listOf(
            CategoryItemSpec(
                titleRes = R.string.config_security,
                iconRes = R.drawable.ic_ui_shield,
                subtitle = toggleSummary(config, ProfileGroup.SECURITY, unavailable),
                group = ProfileGroup.SECURITY,
            ),
            CategoryItemSpec(
                titleRes = R.string.config_privacy,
                iconRes = R.drawable.ic_ui_privacy,
                subtitle =
                    if (ProfileGroup.PRIVACY in config.availableGroups) {
                        stringResource(
                            R.string.config_summary_privacy,
                            config.blocklists?.size ?: 0,
                            config.nativeProtections?.size ?: 0,
                        )
                    } else {
                        unavailable
                    },
                group = ProfileGroup.PRIVACY,
            ),
            CategoryItemSpec(
                titleRes = R.string.config_parental,
                iconRes = R.drawable.ic_ui_parental,
                subtitle =
                    if (ProfileGroup.PARENTAL in config.availableGroups) {
                        stringResource(
                            R.string.config_summary_parental,
                            config.parentalServices?.size ?: 0,
                            config.parentalCategories?.size ?: 0,
                        )
                    } else {
                        unavailable
                    },
                group = ProfileGroup.PARENTAL,
            ),
            CategoryItemSpec(
                titleRes = R.string.config_allowlist,
                iconRes = R.drawable.ic_ui_allowlist,
                subtitle = stringResource(R.string.config_summary_rules, config.allowlist?.size ?: 0),
            ),
            CategoryItemSpec(
                titleRes = R.string.config_denylist,
                iconRes = R.drawable.ic_ui_denylist,
                subtitle = stringResource(R.string.config_summary_rules, config.denylist?.size ?: 0),
            ),
            CategoryItemSpec(
                titleRes = R.string.config_rewrites,
                iconRes = R.drawable.ic_ui_rewrite,
                subtitle = stringResource(R.string.config_summary_rewrites, config.rewrites?.size ?: 0),
            ),
            CategoryItemSpec(
                titleRes = R.string.config_settings,
                iconRes = R.drawable.ic_ui_settings,
                subtitle = settingsSummary(config, unavailable),
                group = ProfileGroup.SETTINGS,
            ),
        )
    DashboardSectionCard(contentPadding = 0.dp) {
        categories.forEachIndexed { index, spec ->
            val iconColors =
                when (spec.titleRes) {
                    R.string.config_security ->
                        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                    R.string.config_privacy ->
                        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                    R.string.config_parental ->
                        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                    R.string.config_allowlist ->
                        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                    R.string.config_denylist ->
                        MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                    R.string.config_rewrites ->
                        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                    else ->
                        MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurface
                }
            CategoryRowItem(
                iconRes = spec.iconRes,
                title = stringResource(spec.titleRes),
                subtitle = spec.subtitle,
                iconContainerColor = iconColors.first,
                iconContentColor = iconColors.second,
                onClick = { onOpenCategory(spec.titleRes) },
            )
            if (index < categories.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 70.dp, end = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                )
            }
        }
    }
}

@Composable
private fun toggleSummary(
    config: ProfileConfiguration,
    group: ProfileGroup,
    unavailable: String,
): String {
    if (group !in config.availableGroups) return unavailable
    val keys = ProfileSetting.entries.filter { it.group == group }
    val enabledCount = keys.count { config.settings[it] == true }
    return stringResource(R.string.config_summary_toggles, enabledCount, keys.size)
}

@Composable
private fun settingsSummary(
    config: ProfileConfiguration,
    unavailable: String,
): String {
    if (ProfileGroup.SETTINGS !in config.availableGroups) return unavailable
    val keys = ProfileSetting.entries.filter { it.group == ProfileGroup.SETTINGS }
    val enabledCount = keys.count { config.settings[it] == true }
    return stringResource(R.string.config_summary_settings, enabledCount, keys.size)
}

private fun LazyListScope.configurationCategoryDetail(
    @StringRes categoryRes: Int,
    config: ProfileConfiguration,
    profileRole: ProfileRole,
    isBusy: Boolean,
    blocklistCatalog: CatalogState,
    nativeCatalog: CatalogState,
    servicesCatalog: CatalogState,
    categoriesCatalog: CatalogState,
    onToggleSecurity: ((ProfileSetting, Boolean) -> Unit)?,
    onTogglePrivacy: ((ProfileSetting, Boolean) -> Unit)?,
    onToggleParental: ((ProfileSetting, Boolean) -> Unit)?,
    onToggleSettings: ((ProfileSetting, Boolean) -> Unit)?,
    onOpenPicker: (PrivacyCatalogKind) -> Unit,
    onRemovePrivacyItem: ((PrivacyCatalogKind, String) -> Unit)?,
    onOpenParentalPicker: (ParentalCatalogKind) -> Unit,
    onUpdateParentalRule: ((ParentalCatalogKind, String, Boolean, Boolean) -> Unit)?,
    onRemoveParentalRule: ((ParentalCatalogKind, String) -> Unit)?,
    onEditRecreation: (() -> Unit)?,
    allowlistSearch: String,
    denylistSearch: String,
    onAllowlistSearchChange: (String) -> Unit,
    onDenylistSearchChange: (String) -> Unit,
    onOpenAddDomain: (DomainListKind) -> Unit,
    onOpenReplaceDomain: (DomainListKind) -> Unit,
    onToggleDomainRule: ((DomainListKind, String, Boolean) -> Unit)?,
    onRemoveDomainRule: ((DomainListKind, String) -> Unit)?,
    canEditDomains: Boolean,
    onOpenAddRewrite: () -> Unit,
    onOpenEditRewrite: (ProfileRewrite) -> Unit,
    onRemoveRewrite: ((String) -> Unit)?,
    canEditRewrites: Boolean,
    onOpenRetention: (() -> Unit)?,
    onOpenLocation: (() -> Unit)?,
) {
    val editableDomains = profileRole.canEditConfiguration() && canEditDomains
    val group = ProfileGroup.entries.firstOrNull { it.label() == categoryRes }
    if (group != null) {
        if (group !in config.availableGroups) {
            emptyRow(R.string.configuration_unavailable)
        } else {
            if (group == ProfileGroup.SECURITY) {
                item {
                    DashboardSectionCard(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentPadding = 12.dp,
                    ) {
                        Text(
                            stringResource(R.string.config_security_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            items(ProfileSetting.entries.filter { it.group == group }) { setting ->
                val current = config.settings[setting]
                val toggle =
                    when (group) {
                        ProfileGroup.SECURITY -> onToggleSecurity
                        ProfileGroup.PRIVACY -> onTogglePrivacy
                        ProfileGroup.PARENTAL -> onToggleParental
                        ProfileGroup.SETTINGS -> onToggleSettings
                    }
                if (profileRole.canEditConfiguration() && current != null && toggle != null) {
                    SettingSwitchRow(
                        label = stringResource(setting.label()),
                        checked = current,
                        enabled = !isBusy,
                        onCheckedChange = { toggle(setting, it) },
                    )
                } else {
                    ValueRow(stringResource(setting.label()), flagLabel(current))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            }
            when (group) {
                ProfileGroup.SECURITY -> Unit
                ProfileGroup.PRIVACY -> {
                    val canEdit = profileRole.canEditConfiguration()
                    privacyCatalogSection(
                        title = R.string.config_blocklists,
                        addLabel = R.string.config_privacy_add_blocklist,
                        kind = PrivacyCatalogKind.BLOCKLISTS,
                        selectedIds = config.blocklists,
                        catalog = blocklistCatalog,
                        editable = canEdit && onRemovePrivacyItem != null,
                        isBusy = isBusy,
                        onOpenPicker = onOpenPicker,
                        onRemove = onRemovePrivacyItem,
                    )
                    privacyCatalogSection(
                        title = R.string.config_native,
                        addLabel = R.string.config_privacy_add_native,
                        kind = PrivacyCatalogKind.NATIVES,
                        selectedIds = config.nativeProtections,
                        catalog = nativeCatalog,
                        editable = canEdit && onRemovePrivacyItem != null,
                        isBusy = isBusy,
                        onOpenPicker = onOpenPicker,
                        onRemove = onRemovePrivacyItem,
                    )
                }
                ProfileGroup.PARENTAL -> {
                    val canEdit = profileRole.canEditConfiguration()
                    parentalRulesSection(
                        title = R.string.config_services,
                        addLabel = R.string.config_parental_add_service,
                        kind = ParentalCatalogKind.SERVICES,
                        rules = config.parentalServices,
                        catalog = servicesCatalog,
                        editable = canEdit && onUpdateParentalRule != null && onRemoveParentalRule != null,
                        isBusy = isBusy,
                        onOpenPicker = onOpenParentalPicker,
                        onUpdateRule = onUpdateParentalRule,
                        onRemoveRule = onRemoveParentalRule,
                    )
                    parentalRulesSection(
                        title = R.string.config_categories,
                        addLabel = R.string.config_parental_add_category,
                        kind = ParentalCatalogKind.CATEGORIES,
                        rules = config.parentalCategories,
                        catalog = categoriesCatalog,
                        editable = canEdit && onUpdateParentalRule != null && onRemoveParentalRule != null,
                        isBusy = isBusy,
                        onOpenPicker = onOpenParentalPicker,
                        onUpdateRule = onUpdateParentalRule,
                        onRemoveRule = onRemoveParentalRule,
                    )
                    recreation(config)
                    if (canEdit && onEditRecreation != null) {
                        item {
                            TextButton(
                                onClick = onEditRecreation,
                                enabled = !isBusy,
                                modifier = Modifier.padding(horizontal = 8.dp),
                            ) {
                                Text(stringResource(R.string.config_recreation_edit))
                            }
                        }
                    }
                }
                ProfileGroup.SETTINGS -> {
                    val canEdit = profileRole.canEditConfiguration()
                    item {
                        DashboardSectionCard(contentPadding = 4.dp) {
                            val retention = config.retentionSeconds
                            val retentionText =
                                if (retention != null) {
                                    pluralStringResource(
                                        R.plurals.config_seconds,
                                        retention.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                                        retention,
                                    )
                                } else {
                                    stringResource(R.string.configuration_unavailable)
                                }
                            ValueRow(stringResource(R.string.config_retention), retentionText)
                            if (canEdit && onOpenRetention != null) {
                                TextButton(
                                    onClick = onOpenRetention,
                                    enabled = !isBusy,
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                ) {
                                    Text(stringResource(R.string.config_retention_edit))
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            ValueRow(
                                stringResource(R.string.config_location),
                                config.logLocation ?: stringResource(R.string.configuration_unavailable),
                            )
                            if (canEdit && onOpenLocation != null) {
                                TextButton(
                                    onClick = onOpenLocation,
                                    enabled = !isBusy,
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                ) {
                                    Text(stringResource(R.string.config_location_edit))
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        when (categoryRes) {
            R.string.config_allowlist ->
                domainListSection(
                    kind = DomainListKind.ALLOWLIST,
                    rules = config.allowlist,
                    searchQuery = allowlistSearch,
                    onSearchChange = onAllowlistSearchChange,
                    editable = editableDomains,
                    isBusy = isBusy,
                    onOpenAdd = onOpenAddDomain,
                    onOpenReplace = onOpenReplaceDomain,
                    onToggleActive = onToggleDomainRule,
                    onRemove = onRemoveDomainRule,
                )
            R.string.config_denylist ->
                domainListSection(
                    kind = DomainListKind.DENYLIST,
                    rules = config.denylist,
                    searchQuery = denylistSearch,
                    onSearchChange = onDenylistSearchChange,
                    editable = editableDomains,
                    isBusy = isBusy,
                    onOpenAdd = onOpenAddDomain,
                    onOpenReplace = onOpenReplaceDomain,
                    onToggleActive = onToggleDomainRule,
                    onRemove = onRemoveDomainRule,
                )
            R.string.config_rewrites ->
                rewritesSection(
                    rewrites = config.rewrites,
                    editable = profileRole.canEditConfiguration() && canEditRewrites,
                    isBusy = isBusy,
                    onOpenAdd = onOpenAddRewrite,
                    onOpenEdit = onOpenEditRewrite,
                    onRemove = onRemoveRewrite,
                )
        }
    }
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
private fun SettingSwitchRow(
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

private fun LazyListScope.privacyCatalogSection(
    @StringRes title: Int,
    @StringRes addLabel: Int,
    kind: PrivacyCatalogKind,
    selectedIds: List<String>?,
    catalog: CatalogState,
    editable: Boolean,
    isBusy: Boolean,
    onOpenPicker: (PrivacyCatalogKind) -> Unit,
    onRemove: ((PrivacyCatalogKind, String) -> Unit)?,
) {
    subsection(title)
    val catalogMap = (catalog as? CatalogState.Ready)?.entries?.associateBy { it.id }
    when {
        selectedIds == null -> emptyRow(R.string.configuration_unavailable)
        selectedIds.isEmpty() -> emptyRow(R.string.config_no_entries)
        else ->
            items(selectedIds) { id ->
                val entry = catalogMap?.get(id)
                val headline = entry?.name ?: id
                val supporting =
                    when {
                        entry?.name != null && entry.name != id -> id
                        catalogMap != null && entry == null -> stringResource(R.string.config_privacy_unknown_entry)
                        else -> null
                    }
                ListItem(
                    headlineContent = { Text(headline) },
                    supportingContent =
                        if (supporting != null) {
                            { Text(supporting) }
                        } else {
                            null
                        },
                    trailingContent =
                        if (editable && onRemove != null) {
                            {
                                TextButton(
                                    onClick = { onRemove(kind, id) },
                                    enabled = !isBusy,
                                ) {
                                    Text(stringResource(R.string.config_privacy_remove))
                                }
                            }
                        } else {
                            null
                        },
                )
            }
    }
    if (editable) {
        item {
            TextButton(
                onClick = { onOpenPicker(kind) },
                enabled = !isBusy,
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                Text(stringResource(addLabel))
            }
        }
    }
}

@Composable
private fun PrivacyCatalogPickerDialog(
    kind: PrivacyCatalogKind,
    state: CatalogState,
    selectedIds: Set<String>,
    busy: Boolean,
    onRetry: () -> Unit,
    onAdd: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val title =
        when (kind) {
            PrivacyCatalogKind.BLOCKLISTS -> R.string.config_privacy_add_blocklist
            PrivacyCatalogKind.NATIVES -> R.string.config_privacy_add_native
        }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (state) {
                    CatalogState.Idle, CatalogState.Loading -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(stringResource(R.string.config_catalog_loading))
                    }
                    is CatalogState.Failed -> {
                        Text(stringResource(R.string.config_catalog_unavailable))
                        AccountErrorText(state.error)
                        TextButton(onClick = onRetry, enabled = !busy) {
                            Text(stringResource(R.string.retry))
                        }
                    }
                    is CatalogState.Ready -> {
                        val available = state.entries.filterNot { it.id in selectedIds }
                        if (available.isEmpty()) {
                            Text(stringResource(R.string.config_catalog_all_added))
                        } else {
                            available.forEach { entry ->
                                ListItem(
                                    headlineContent = { Text(entry.name ?: entry.id) },
                                    supportingContent =
                                        when {
                                            entry.description != null -> {
                                                { Text(entry.description) }
                                            }
                                            entry.name != null && entry.name != entry.id -> {
                                                { Text(entry.id) }
                                            }
                                            else -> null
                                        },
                                    trailingContent = {
                                        TextButton(
                                            onClick = { onAdd(entry.id) },
                                            enabled = !busy,
                                        ) {
                                            Text(stringResource(R.string.config_catalog_add))
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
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
