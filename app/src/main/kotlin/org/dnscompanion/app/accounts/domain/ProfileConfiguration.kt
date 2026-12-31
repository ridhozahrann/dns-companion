// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.domain

import java.time.DayOfWeek
import java.time.Instant

enum class ProfileGroup { SECURITY, PRIVACY, PARENTAL, SETTINGS }

enum class ProfileSetting(
    val group: ProfileGroup,
) {
    THREAT_FEEDS(ProfileGroup.SECURITY),
    AI_THREATS(ProfileGroup.SECURITY),
    CRYPTOJACKING(ProfileGroup.SECURITY),
    DNS_REBINDING(ProfileGroup.SECURITY),
    NEWLY_REGISTERED(ProfileGroup.SECURITY),
    NEWLY_ACTIVE(ProfileGroup.SECURITY),
    GENERATED_DOMAINS(ProfileGroup.SECURITY),
    DYNAMIC_DNS(ProfileGroup.SECURITY),
    FREE_HOSTING(ProfileGroup.SECURITY),
    TUNNELING(ProfileGroup.SECURITY),
    DATA_DROP(ProfileGroup.SECURITY),
    RESIDENTIAL_HOSTING(ProfileGroup.SECURITY),
    UNTRUSTED_CERTIFICATES(ProfileGroup.SECURITY),
    DNS_PAYLOAD(ProfileGroup.SECURITY),
    DECENTRALIZED_GATEWAYS(ProfileGroup.SECURITY),
    HIGH_RISK_TLDS(ProfileGroup.SECURITY),
    PARKING(ProfileGroup.SECURITY),
    DISGUISED_TRACKERS(ProfileGroup.PRIVACY),
    ROTATING_ADS(ProfileGroup.PRIVACY),
    AFFILIATE_LINKS(ProfileGroup.PRIVACY),
    SAFE_SEARCH(ProfileGroup.PARENTAL),
    YOUTUBE_RESTRICTED(ProfileGroup.PARENTAL),
    BLOCK_BYPASS(ProfileGroup.PARENTAL),
    LOGGING(ProfileGroup.SETTINGS),
    OMIT_LOG_IP(ProfileGroup.SETTINGS),
    OMIT_LOG_DOMAIN(ProfileGroup.SETTINGS),
    EDNS_SUBNET(ProfileGroup.SETTINGS),
    CACHE_BOOST(ProfileGroup.SETTINGS),
    CNAME_FLATTENING(ProfileGroup.SETTINGS),
    BLOCK_PAGE(ProfileGroup.SETTINGS),
    BYPASS_AGE_VERIFICATION(ProfileGroup.SETTINGS),
    WEB3(ProfileGroup.SETTINGS),
    CSAM(ProfileGroup.SETTINGS),
}

data class ProfileRule(
    val id: String,
    val active: Boolean?,
    val recreation: Boolean? = null,
)

data class ProfileRewrite(
    val name: String,
    val type: String?,
    val answer: String,
    val id: String? = null,
)

data class RecreationWindow(
    val start: String?,
    val end: String?,
)

data class RecreationSchedule(
    val timezone: String?,
    val times: Map<DayOfWeek, RecreationWindow>?,
)

data class ProfileConfiguration(
    val scope: ProfileScope,
    val name: String?,
    val availableGroups: Set<ProfileGroup> = emptySet(),
    val settings: Map<ProfileSetting, Boolean> = emptyMap(),
    val blocklists: List<String>? = null,
    val nativeProtections: List<String>? = null,
    val parentalServices: List<ProfileRule>? = null,
    val parentalCategories: List<ProfileRule>? = null,
    val recreation: RecreationSchedule? = null,
    val retentionSeconds: Long? = null,
    val logLocation: String? = null,
    val allowlist: List<ProfileRule>? = null,
    val denylist: List<ProfileRule>? = null,
    val rewrites: List<ProfileRewrite>? = null,
)

data class ProfileDetails(
    val configuration: ProfileConfiguration,
    val fetchedAt: Instant,
)

data class SettingUpdateResult(
    val details: ProfileDetails?,
    val verified: Boolean,
)

fun ProfileRole.canEditConfiguration(): Boolean = this == ProfileRole.OWNER || this == ProfileRole.EDITOR

class GetActiveProfileDetails(
    private val repository: AccountRepository,
) {
    suspend operator fun invoke(scope: ProfileScope): ProfileDetails = repository.readConfiguration(scope)
}

enum class PrivacyCatalogKind { BLOCKLISTS, NATIVES }

data class CatalogEntry(
    val id: String,
    val name: String? = null,
    val description: String? = null,
)

class UpdateSecuritySetting(
    private val repository: AccountRepository,
) {
    suspend operator fun invoke(
        scope: ProfileScope,
        setting: ProfileSetting,
        enabled: Boolean,
    ): SettingUpdateResult {
        if (setting.group != ProfileGroup.SECURITY) throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        return repository.updateSecuritySetting(scope, setting, enabled)
    }
}

class UpdatePrivacySetting(
    private val repository: AccountRepository,
) {
    suspend operator fun invoke(
        scope: ProfileScope,
        setting: ProfileSetting,
        enabled: Boolean,
    ): SettingUpdateResult {
        if (setting.group != ProfileGroup.PRIVACY) throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        return repository.updatePrivacySetting(scope, setting, enabled)
    }
}

class ManagePrivacyCatalog(
    private val repository: AccountRepository,
) {
    suspend fun load(
        scope: ProfileScope,
        kind: PrivacyCatalogKind,
    ): List<CatalogEntry> = repository.loadPrivacyCatalog(scope, kind)

    suspend fun add(
        scope: ProfileScope,
        kind: PrivacyCatalogKind,
        entryId: String,
    ): SettingUpdateResult = repository.addPrivacyCatalogItem(scope, kind, validateEntryId(entryId))

    suspend fun remove(
        scope: ProfileScope,
        kind: PrivacyCatalogKind,
        entryId: String,
    ): SettingUpdateResult = repository.removePrivacyCatalogItem(scope, kind, validateEntryId(entryId))

    private fun validateEntryId(input: String): String {
        val id = input.trim()
        if (id.isEmpty() || id == "." || id == ".." || id.any { it.isISOControl() }) {
            throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        }
        return id
    }
}
