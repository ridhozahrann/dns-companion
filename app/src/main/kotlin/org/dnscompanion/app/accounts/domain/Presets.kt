// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.domain

const val PRESET_SCHEMA_VERSION = 1

data class PresetSource(
    val kind: String,
    val url: String? = null,
    val commit: String? = null,
    val license: String? = null,
    val author: String? = null,
    val licenseUrl: String? = null,
    val modifications: String? = null,
)

enum class PresetRisk { NORMAL, HIGH }

sealed interface PresetOperation {
    data class SetBoolean(
        val path: String,
        val value: Boolean,
    ) : PresetOperation

    data class AddCatalog(
        val collection: String,
        val id: String,
    ) : PresetOperation

    data class RemoveCatalog(
        val collection: String,
        val id: String,
    ) : PresetOperation

    data class AddDomain(
        val collection: String,
        val id: String,
    ) : PresetOperation

    data class RemoveDomain(
        val collection: String,
        val id: String,
    ) : PresetOperation

    data class SetRetention(
        val seconds: Long,
    ) : PresetOperation

    data class SetLogLocation(
        val location: String,
    ) : PresetOperation
}

data class PresetManifest(
    val schemaVersion: Int = PRESET_SCHEMA_VERSION,
    val id: String,
    val revision: String,
    val title: String,
    val variant: String,
    val source: PresetSource,
    val operations: List<PresetOperation>,
)

data class PlannedPresetOperation(
    val index: Int,
    val operation: PresetOperation,
    val summary: String,
    val risk: PresetRisk,
    val previousBoolean: Boolean? = null,
)

data class SkippedPresetOperation(
    val index: Int,
    val description: String,
    val reason: String,
    val alreadyMatches: Boolean = false,
)

data class PresetPreview(
    val manifest: PresetManifest,
    val planned: List<PlannedPresetOperation>,
    val skipped: List<SkippedPresetOperation>,
    val highRiskReasons: List<String>,
)

data class PresetImportResult(
    val manifest: PresetManifest,
    val strippedSecretKeys: List<String>,
)

object PresetPlanner {
    private val settingPaths: Map<String, ProfileSetting> =
        mapOf(
            "security.threatIntelligenceFeeds" to ProfileSetting.THREAT_FEEDS,
            "security.aiThreatDetection" to ProfileSetting.AI_THREATS,
            "security.cryptojacking" to ProfileSetting.CRYPTOJACKING,
            "security.dnsRebinding" to ProfileSetting.DNS_REBINDING,
            "security.nrd" to ProfileSetting.NEWLY_REGISTERED,
            "security.newlyActiveDomains" to ProfileSetting.NEWLY_ACTIVE,
            "security.algorithmicallyGeneratedDomains" to ProfileSetting.GENERATED_DOMAINS,
            "security.ddns" to ProfileSetting.DYNAMIC_DNS,
            "security.freeHostingDomains" to ProfileSetting.FREE_HOSTING,
            "security.tunnelingEndpoints" to ProfileSetting.TUNNELING,
            "security.dataDropServices" to ProfileSetting.DATA_DROP,
            "security.residentialHosting" to ProfileSetting.RESIDENTIAL_HOSTING,
            "security.untrustedCertificates" to ProfileSetting.UNTRUSTED_CERTIFICATES,
            "security.dnsPayloadDelivery" to ProfileSetting.DNS_PAYLOAD,
            "security.decentralizedWebGateways" to ProfileSetting.DECENTRALIZED_GATEWAYS,
            "security.highRiskTlds" to ProfileSetting.HIGH_RISK_TLDS,
            "security.parking" to ProfileSetting.PARKING,
            "privacy.disguisedTrackers" to ProfileSetting.DISGUISED_TRACKERS,
            "privacy.rotatingAdDomains" to ProfileSetting.ROTATING_ADS,
            "privacy.allowAffiliate" to ProfileSetting.AFFILIATE_LINKS,
            "parentalControl.safeSearch" to ProfileSetting.SAFE_SEARCH,
            "parentalControl.youtubeRestrictedMode" to ProfileSetting.YOUTUBE_RESTRICTED,
            "parentalControl.blockBypass" to ProfileSetting.BLOCK_BYPASS,
            "settings.logs.enabled" to ProfileSetting.LOGGING,
            "settings.logs.drop.ip" to ProfileSetting.OMIT_LOG_IP,
            "settings.logs.drop.domain" to ProfileSetting.OMIT_LOG_DOMAIN,
            "settings.performance.ecs" to ProfileSetting.EDNS_SUBNET,
            "settings.performance.cacheBoost" to ProfileSetting.CACHE_BOOST,
            "settings.performance.cnameFlattening" to ProfileSetting.CNAME_FLATTENING,
            "settings.blockPage.enabled" to ProfileSetting.BLOCK_PAGE,
            "settings.bav" to ProfileSetting.BYPASS_AGE_VERIFICATION,
            "settings.web3" to ProfileSetting.WEB3,
            "settings.csam" to ProfileSetting.CSAM,
        )

    fun resolveSetting(path: String): ProfileSetting? = settingPaths[path]

    fun preview(
        manifest: PresetManifest,
        current: ProfileConfiguration,
        availableBlocklists: Set<String>? = null,
        availableNatives: Set<String>? = null,
    ): PresetPreview {
        val planned = mutableListOf<PlannedPresetOperation>()
        val skipped = mutableListOf<SkippedPresetOperation>()
        val highRisk = mutableListOf<String>()

        manifest.operations.forEachIndexed { index, op ->
            when (op) {
                is PresetOperation.SetBoolean -> {
                    val setting = resolveSetting(op.path)
                    when {
                        setting == null ->
                            skipped +=
                                SkippedPresetOperation(
                                    index,
                                    "${op.path} = ${op.value}",
                                    "Unsupported or retired NextDNS field",
                                )
                        current.settings[setting] == op.value ->
                            skipped +=
                                SkippedPresetOperation(
                                    index,
                                    "${op.path} = ${op.value}",
                                    "Already matches current configuration",
                                    alreadyMatches = true,
                                )
                        else ->
                            planned +=
                                PlannedPresetOperation(
                                    index,
                                    op,
                                    "Set ${op.path} to ${op.value}",
                                    PresetRisk.NORMAL,
                                    previousBoolean = current.settings[setting],
                                )
                    }
                }
                is PresetOperation.AddCatalog -> {
                    val kind = catalogKind(op.collection)
                    val available =
                        when (kind) {
                            PrivacyCatalogKind.BLOCKLISTS -> availableBlocklists
                            PrivacyCatalogKind.NATIVES -> availableNatives
                            null -> null
                        }
                    val existing =
                        when (kind) {
                            PrivacyCatalogKind.BLOCKLISTS -> current.blocklists.orEmpty()
                            PrivacyCatalogKind.NATIVES -> current.nativeProtections.orEmpty()
                            null -> emptyList()
                        }
                    when {
                        kind == null ->
                            skipped +=
                                SkippedPresetOperation(
                                    index,
                                    "Add ${op.id} to ${op.collection}",
                                    "Unsupported catalog collection",
                                )
                        available != null && op.id !in available ->
                            skipped +=
                                SkippedPresetOperation(
                                    index,
                                    "Add ${op.id} to ${op.collection}",
                                    "Catalog ID not found in current NextDNS catalog",
                                )
                        op.id in existing ->
                            skipped +=
                                SkippedPresetOperation(
                                    index,
                                    "Add ${op.id} to ${op.collection}",
                                    "Already matches current configuration",
                                    alreadyMatches = true,
                                )
                        else ->
                            planned +=
                                PlannedPresetOperation(
                                    index,
                                    op,
                                    "Add ${op.id} to ${op.collection}",
                                    PresetRisk.NORMAL,
                                )
                    }
                }
                is PresetOperation.RemoveCatalog -> {
                    val kind = catalogKind(op.collection)
                    val existing =
                        when (kind) {
                            PrivacyCatalogKind.BLOCKLISTS -> current.blocklists.orEmpty()
                            PrivacyCatalogKind.NATIVES -> current.nativeProtections.orEmpty()
                            null -> emptyList()
                        }
                    when {
                        kind == null ->
                            skipped +=
                                SkippedPresetOperation(
                                    index,
                                    "Remove ${op.id} from ${op.collection}",
                                    "Unsupported catalog collection",
                                )
                        op.id !in existing ->
                            skipped +=
                                SkippedPresetOperation(
                                    index,
                                    "Remove ${op.id} from ${op.collection}",
                                    "Already matches current configuration",
                                    alreadyMatches = true,
                                )
                        else ->
                            planned +=
                                PlannedPresetOperation(
                                    index,
                                    op,
                                    "Remove ${op.id} from ${op.collection}",
                                    PresetRisk.NORMAL,
                                )
                    }
                }
                is PresetOperation.AddDomain -> {
                    val kind = domainKind(op.collection)
                    val normalized = normalizeOrNull(op.id)
                    val existing =
                        when (kind) {
                            DomainListKind.ALLOWLIST -> current.allowlist.orEmpty().map { it.id }
                            DomainListKind.DENYLIST -> current.denylist.orEmpty().map { it.id }
                            null -> emptyList()
                        }
                    when {
                        kind == null ->
                            skipped +=
                                SkippedPresetOperation(
                                    index,
                                    "Add ${op.id} to ${op.collection}",
                                    "Unsupported domain collection",
                                )
                        normalized == null ->
                            skipped +=
                                SkippedPresetOperation(
                                    index,
                                    "Add ${op.id} to ${op.collection}",
                                    "Invalid domain format",
                                )
                        normalized in existing ->
                            skipped +=
                                SkippedPresetOperation(
                                    index,
                                    "Add $normalized to ${op.collection}",
                                    "Already matches current configuration",
                                    alreadyMatches = true,
                                )
                        else ->
                            planned +=
                                PlannedPresetOperation(
                                    index,
                                    op.copy(id = normalized),
                                    "Add $normalized to ${op.collection}",
                                    PresetRisk.NORMAL,
                                )
                    }
                }
                is PresetOperation.RemoveDomain -> {
                    val kind = domainKind(op.collection)
                    val normalized = normalizeOrNull(op.id)
                    val existing =
                        when (kind) {
                            DomainListKind.ALLOWLIST -> current.allowlist.orEmpty().map { it.id }
                            DomainListKind.DENYLIST -> current.denylist.orEmpty().map { it.id }
                            null -> emptyList()
                        }
                    when {
                        kind == null ->
                            skipped +=
                                SkippedPresetOperation(
                                    index,
                                    "Remove ${op.id} from ${op.collection}",
                                    "Unsupported domain collection",
                                )
                        normalized == null ->
                            skipped +=
                                SkippedPresetOperation(
                                    index,
                                    "Remove ${op.id} from ${op.collection}",
                                    "Invalid domain format",
                                )
                        normalized !in existing ->
                            skipped +=
                                SkippedPresetOperation(
                                    index,
                                    "Remove $normalized from ${op.collection}",
                                    "Already matches current configuration",
                                    alreadyMatches = true,
                                )
                        else ->
                            planned +=
                                PlannedPresetOperation(
                                    index,
                                    op.copy(id = normalized),
                                    "Remove $normalized from ${op.collection}",
                                    PresetRisk.NORMAL,
                                )
                    }
                }
                is PresetOperation.SetRetention -> {
                    when {
                        op.seconds !in ALLOWED_RETENTION_SECONDS ->
                            skipped +=
                                SkippedPresetOperation(
                                    index,
                                    "Set retention ${op.seconds}s",
                                    "Unsupported retention duration",
                                )
                        current.retentionSeconds == op.seconds ->
                            skipped +=
                                SkippedPresetOperation(
                                    index,
                                    "Set retention ${op.seconds}s",
                                    "Already matches current configuration",
                                    alreadyMatches = true,
                                )
                        else ->
                            planned +=
                                PlannedPresetOperation(
                                    index,
                                    op,
                                    "Set log retention to ${op.seconds}s",
                                    PresetRisk.NORMAL,
                                )
                    }
                }
                is PresetOperation.SetLogLocation -> {
                    val loc = op.location.trim().lowercase()
                    when {
                        loc !in ALLOWED_LOG_LOCATIONS ->
                            skipped +=
                                SkippedPresetOperation(
                                    index,
                                    "Set log location $loc",
                                    "Unsupported log location",
                                )
                        current.logLocation == loc ->
                            skipped +=
                                SkippedPresetOperation(
                                    index,
                                    "Set log location $loc",
                                    "Already matches current configuration",
                                    alreadyMatches = true,
                                )
                        else -> {
                            planned +=
                                PlannedPresetOperation(
                                    index,
                                    op.copy(location = loc),
                                    "Change log storage region to $loc",
                                    PresetRisk.HIGH,
                                )
                            highRisk += "Changing log storage region makes logs in the previous region unavailable."
                        }
                    }
                }
            }
        }
        return PresetPreview(manifest, planned, skipped, highRisk.distinct())
    }

    internal fun catalogKind(collection: String): PrivacyCatalogKind? =
        when (collection) {
            "privacy.blocklists" -> PrivacyCatalogKind.BLOCKLISTS
            "privacy.natives" -> PrivacyCatalogKind.NATIVES
            else -> null
        }

    internal fun domainKind(collection: String): DomainListKind? =
        when (collection) {
            "allowlist" -> DomainListKind.ALLOWLIST
            "denylist" -> DomainListKind.DENYLIST
            else -> null
        }

    private fun normalizeOrNull(value: String): String? =
        try {
            DomainNormalizer.normalize(value)
        } catch (_: AccountFailure) {
            null
        }
}

object CuratedPresets {
    private const val REVISION = "2026.12.2"
    private const val MODIFICATIONS = "Adapted to a small set of NextDNS API settings; the full guide and its assets are omitted."

    private val yokoffingSource =
        reference(
            "yokoffing/NextDNS-Config",
            "2088ee90f3cea934bc81b842acb662f716fd099a",
            "yokoffing",
            "GPL-3.0",
        )
    private val khanhSource =
        reference(
            "khanh0209q/NextDNS-Config-Set-And-Forget",
            "239e7019fc1b5b75314b50b8bfc95d024dca2815",
            "khanh0209q",
            "CC-BY-4.0",
        )

    private fun reference(
        repository: String,
        commit: String,
        author: String,
        license: String,
    ): PresetSource {
        val revisionUrl = "https://github.com/$repository/blob/$commit"
        return PresetSource(
            kind = "curated-reference",
            url = "$revisionUrl/README.md",
            commit = commit,
            license = license,
            author = author,
            licenseUrl = "$revisionUrl/LICENSE",
            modifications = MODIFICATIONS,
        )
    }

    fun all(): List<PresetManifest> = listOf(yokoffingBalanced(), khanhHome(), khanhOffice())

    private fun yokoffingBalanced(): PresetManifest =
        PresetManifest(
            id = "yokoffing-balanced-reference",
            revision = REVISION,
            title = "Balanced Privacy & Security (Yokoffing-inspired reference)",
            variant = "balanced",
            source = yokoffingSource,
            operations =
                listOf(
                    PresetOperation.SetBoolean("security.threatIntelligenceFeeds", true),
                    PresetOperation.SetBoolean("security.cryptojacking", true),
                    PresetOperation.SetBoolean("security.dnsRebinding", true),
                    PresetOperation.SetBoolean("security.nrd", true),
                    PresetOperation.SetBoolean("security.parking", true),
                    PresetOperation.SetBoolean("privacy.disguisedTrackers", true),
                    PresetOperation.SetBoolean("privacy.allowAffiliate", true),
                    PresetOperation.SetBoolean("settings.performance.ecs", true),
                    PresetOperation.SetBoolean("settings.performance.cacheBoost", true),
                    PresetOperation.SetBoolean("settings.performance.cnameFlattening", true),
                    PresetOperation.SetBoolean("security.googleSafeBrowsing", true),
                ),
        )

    private fun khanhHome(): PresetManifest =
        PresetManifest(
            id = "khanh-home-reference",
            revision = REVISION,
            title = "Home Protection (Khanh-inspired reference)",
            variant = "home",
            source = khanhSource,
            operations =
                listOf(
                    PresetOperation.SetBoolean("security.threatIntelligenceFeeds", true),
                    PresetOperation.SetBoolean("security.aiThreatDetection", true),
                    PresetOperation.SetBoolean("security.cryptojacking", true),
                    PresetOperation.SetBoolean("security.nrd", true),
                    PresetOperation.SetBoolean("privacy.disguisedTrackers", true),
                    PresetOperation.SetBoolean("settings.performance.cacheBoost", true),
                    PresetOperation.SetBoolean("settings.csam", true),
                ),
        )

    private fun khanhOffice(): PresetManifest =
        PresetManifest(
            id = "khanh-office-reference",
            revision = REVISION,
            title = "Office Compatibility (Khanh-inspired reference)",
            variant = "office",
            source = khanhSource,
            operations =
                listOf(
                    PresetOperation.SetBoolean("security.threatIntelligenceFeeds", true),
                    PresetOperation.SetBoolean("security.cryptojacking", true),
                    PresetOperation.SetBoolean("security.dnsRebinding", true),
                    PresetOperation.SetBoolean("privacy.allowAffiliate", true),
                    PresetOperation.SetBoolean("settings.performance.ecs", true),
                    PresetOperation.SetBoolean("settings.performance.cacheBoost", true),
                    PresetOperation.SetBoolean("settings.logs.drop.ip", true),
                ),
        )
}

class PresetApplier(
    private val accounts: AccountRepository,
    private val snapshots: SnapshotRepository? = null,
) {
    suspend fun apply(
        scope: ProfileScope,
        originLabel: String?,
        current: ProfileConfiguration,
        preview: PresetPreview,
        selectedIndices: Set<Int>,
    ): RestorationOutcome {
        val chosen = preview.planned.filter { it.index in selectedIndices }
        if (chosen.isNotEmpty()) {
            snapshots?.saveSnapshot(scope, originLabel, current)
        }
        val steps =
            chosen.map { planned ->
                executeOperation(scope, planned)
            }
        val finalDetails =
            try {
                accounts.readConfigurationForCompare(scope)
            } catch (_: AccountFailure) {
                null
            }
        return RestorationOutcome(steps = steps, finalDetails = finalDetails)
    }

    private suspend fun executeOperation(
        scope: ProfileScope,
        planned: PlannedPresetOperation,
    ): MutationStepOutcome =
        try {
            val result =
                when (val op = planned.operation) {
                    is PresetOperation.SetBoolean -> {
                        val setting =
                            PresetPlanner.resolveSetting(op.path)
                                ?: throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
                        when (setting.group) {
                            ProfileGroup.SECURITY -> accounts.updateSecuritySetting(scope, setting, op.value)
                            ProfileGroup.PRIVACY -> accounts.updatePrivacySetting(scope, setting, op.value)
                            ProfileGroup.PARENTAL -> accounts.updateParentalSetting(scope, setting, op.value)
                            ProfileGroup.SETTINGS -> accounts.updateSettingsBoolean(scope, setting, op.value)
                        }
                    }
                    is PresetOperation.AddCatalog -> {
                        val kind =
                            PresetPlanner.catalogKind(op.collection)
                                ?: throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
                        accounts.addPrivacyCatalogItem(scope, kind, op.id)
                    }
                    is PresetOperation.RemoveCatalog -> {
                        val kind =
                            PresetPlanner.catalogKind(op.collection)
                                ?: throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
                        accounts.removePrivacyCatalogItem(scope, kind, op.id)
                    }
                    is PresetOperation.AddDomain -> {
                        val kind =
                            PresetPlanner.domainKind(op.collection)
                                ?: throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
                        accounts.addDomainRule(scope, kind, op.id, active = true)
                    }
                    is PresetOperation.RemoveDomain -> {
                        val kind =
                            PresetPlanner.domainKind(op.collection)
                                ?: throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
                        accounts.removeDomainRule(scope, kind, op.id)
                    }
                    is PresetOperation.SetRetention -> accounts.updateLogRetention(scope, op.seconds)
                    is PresetOperation.SetLogLocation -> accounts.updateLogLocation(scope, op.location)
                }
            MutationStepOutcome(
                label = planned.summary,
                status = if (result.verified) MutationStepStatus.VERIFIED else MutationStepStatus.UNVERIFIED,
            )
        } catch (failure: AccountFailure) {
            MutationStepOutcome(
                label = planned.summary,
                status = MutationStepStatus.FAILED,
                error = failure.error,
            )
        }
}
