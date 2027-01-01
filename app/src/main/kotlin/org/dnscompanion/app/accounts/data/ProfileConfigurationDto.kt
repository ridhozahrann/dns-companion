// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AnalyticsDimension
import org.dnscompanion.app.accounts.domain.AnalyticsEntry
import org.dnscompanion.app.accounts.domain.AnalyticsPage
import org.dnscompanion.app.accounts.domain.AnalyticsQuery
import org.dnscompanion.app.accounts.domain.BlockedQueryBucket
import org.dnscompanion.app.accounts.domain.CatalogEntry
import org.dnscompanion.app.accounts.domain.LogEntry
import org.dnscompanion.app.accounts.domain.LogPage
import org.dnscompanion.app.accounts.domain.ProfileConfiguration
import org.dnscompanion.app.accounts.domain.ProfileGroup
import org.dnscompanion.app.accounts.domain.ProfileMember
import org.dnscompanion.app.accounts.domain.ProfileRewrite
import org.dnscompanion.app.accounts.domain.ProfileRole
import org.dnscompanion.app.accounts.domain.ProfileRule
import org.dnscompanion.app.accounts.domain.ProfileScope
import org.dnscompanion.app.accounts.domain.ProfileSetting
import org.dnscompanion.app.accounts.domain.ProfileSetupInfo
import org.dnscompanion.app.accounts.domain.RecreationSchedule
import org.dnscompanion.app.accounts.domain.RecreationWindow
import java.time.DayOfWeek
import java.time.Instant

internal fun ProfileSetting.securityApiField(): String? =
    when (this) {
        ProfileSetting.THREAT_FEEDS -> "threatIntelligenceFeeds"
        ProfileSetting.AI_THREATS -> "aiThreatDetection"
        ProfileSetting.CRYPTOJACKING -> "cryptojacking"
        ProfileSetting.DNS_REBINDING -> "dnsRebinding"
        ProfileSetting.NEWLY_REGISTERED -> "nrd"
        ProfileSetting.NEWLY_ACTIVE -> "newlyActiveDomains"
        ProfileSetting.GENERATED_DOMAINS -> "algorithmicallyGeneratedDomains"
        ProfileSetting.DYNAMIC_DNS -> "ddns"
        ProfileSetting.FREE_HOSTING -> "freeHostingDomains"
        ProfileSetting.TUNNELING -> "tunnelingEndpoints"
        ProfileSetting.DATA_DROP -> "dataDropServices"
        ProfileSetting.RESIDENTIAL_HOSTING -> "residentialHosting"
        ProfileSetting.UNTRUSTED_CERTIFICATES -> "untrustedCertificates"
        ProfileSetting.DNS_PAYLOAD -> "dnsPayloadDelivery"
        ProfileSetting.DECENTRALIZED_GATEWAYS -> "decentralizedWebGateways"
        ProfileSetting.HIGH_RISK_TLDS -> "highRiskTlds"
        ProfileSetting.PARKING -> "parking"
        else -> null
    }

internal fun ProfileSetting.privacyApiField(): String? =
    when (this) {
        ProfileSetting.DISGUISED_TRACKERS -> "disguisedTrackers"
        ProfileSetting.ROTATING_ADS -> "rotatingAdDomains"
        ProfileSetting.AFFILIATE_LINKS -> "allowAffiliate"
        else -> null
    }

internal fun ProfileSetting.parentalApiField(): String? =
    when (this) {
        ProfileSetting.SAFE_SEARCH -> "safeSearch"
        ProfileSetting.YOUTUBE_RESTRICTED -> "youtubeRestrictedMode"
        ProfileSetting.BLOCK_BYPASS -> "blockBypass"
        else -> null
    }

internal data class SettingsPatchTarget(
    val pathSegments: List<String>,
    val field: String,
)

internal fun ProfileSetting.settingsApiTarget(): SettingsPatchTarget? =
    when (this) {
        ProfileSetting.LOGGING -> SettingsPatchTarget(listOf("settings", "logs"), "enabled")
        ProfileSetting.OMIT_LOG_IP -> SettingsPatchTarget(listOf("settings", "logs", "drop"), "ip")
        ProfileSetting.OMIT_LOG_DOMAIN -> SettingsPatchTarget(listOf("settings", "logs", "drop"), "domain")
        ProfileSetting.EDNS_SUBNET -> SettingsPatchTarget(listOf("settings", "performance"), "ecs")
        ProfileSetting.CACHE_BOOST -> SettingsPatchTarget(listOf("settings", "performance"), "cacheBoost")
        ProfileSetting.CNAME_FLATTENING -> SettingsPatchTarget(listOf("settings", "performance"), "cnameFlattening")
        ProfileSetting.BLOCK_PAGE -> SettingsPatchTarget(listOf("settings", "blockPage"), "enabled")
        ProfileSetting.BYPASS_AGE_VERIFICATION -> SettingsPatchTarget(listOf("settings"), "bav")
        ProfileSetting.WEB3 -> SettingsPatchTarget(listOf("settings"), "web3")
        ProfileSetting.CSAM -> SettingsPatchTarget(listOf("settings"), "csam")
        else -> null
    }

internal fun encodeRecreationPatch(schedule: RecreationSchedule): String =
    buildJsonObject {
        put(
            "recreation",
            buildJsonObject {
                put("timezone", schedule.timezone)
                put(
                    "times",
                    buildJsonObject {
                        schedule.times.orEmpty().forEach { (day, window) ->
                            put(
                                day.name.lowercase(),
                                buildJsonObject {
                                    put("start", window.start)
                                    put("end", window.end)
                                },
                            )
                        }
                    },
                )
            },
        )
    }.toString()

internal fun encodeDomainList(entries: List<ProfileRule>): String =
    buildJsonArray {
        entries.forEach { entry ->
            add(
                buildJsonObject {
                    put("id", entry.id)
                    put("active", entry.active ?: true)
                },
            )
        }
    }.toString()

internal fun readCatalogEntries(data: JsonElement): List<CatalogEntry> {
    val ids = mutableSetOf<String>()
    return apiJson.decodeFromJsonElement<List<CatalogEntryDto>>(data).map { dto ->
        if (dto.id.isBlank() || !ids.add(dto.id)) throw AccountFailure(AccountError.API_RESPONSE)
        CatalogEntry(
            id = dto.id,
            name = dto.name?.takeIf { it.isNotBlank() },
            description = dto.description?.takeIf { it.isNotBlank() },
        )
    }
}

internal fun readSetupInfo(
    data: JsonElement,
    scope: ProfileScope,
): ProfileSetupInfo {
    val dto = apiJson.decodeFromJsonElement<ProfileSetupDto>(data)
    // Explicitly ignore linkedIp.updateToken and any other token fields.
    return ProfileSetupInfo(
        scope = scope,
        privateDnsHostname = "${scope.profileId.value}.dns.nextdns.io",
        ipv4 = dto.ipv4.orEmpty(),
        ipv6 = dto.ipv6.orEmpty(),
        dnscrypt = dto.dnscrypt?.takeIf { it.isNotBlank() },
        linkedIpServers = dto.linkedIp?.servers.orEmpty(),
        linkedIpDdns = dto.linkedIp?.ddns?.takeIf { it.isNotBlank() },
    )
}

internal fun readAnalyticsPage(
    dimension: AnalyticsDimension,
    data: JsonElement,
    meta: JsonElement?,
): AnalyticsPage {
    val array = data as? JsonArray ?: throw AccountFailure(AccountError.API_RESPONSE)
    val entries =
        array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val id =
                obj.stringField("id")
                    ?: obj.stringField("status")
                    ?: obj.stringField("protocol")
                    ?: obj.stringField("domain")
                    ?: obj.stringField("device")
                    ?: obj.stringField("name")
                    ?: return@mapNotNull null
            val queries = (obj["queries"] as? JsonPrimitive)?.longOrNull
            AnalyticsEntry(id = id, label = obj.stringField("name"), queries = queries)
        }
    val cursor = (meta as? JsonObject)?.section("pagination")?.stringField("cursor")
    return AnalyticsPage(dimension = dimension, entries = entries, nextCursor = cursor)
}

internal fun readBlockedSeries(
    query: AnalyticsQuery,
    data: JsonElement,
    meta: JsonElement?,
    interval: Long,
): AnalyticsPage {
    val rows = data as? JsonArray ?: throw AccountFailure(AccountError.API_RESPONSE)
    val series = (meta as? JsonObject)?.section("series") ?: throw AccountFailure(AccountError.API_RESPONSE)
    val times = series["times"] as? JsonArray ?: throw AccountFailure(AccountError.API_RESPONSE)
    val empty = AnalyticsPage(AnalyticsDimension.STATUS, emptyList(), null)
    if (times.isEmpty() && rows.isEmpty()) return empty
    if ((series["interval"] as? JsonPrimitive)?.longOrNull != interval) throw AccountFailure(AccountError.API_RESPONSE)

    val blocked = rows.filterIsInstance<JsonObject>().firstOrNull { it.stringField("status") == "blocked" } ?: return empty
    val counts = blocked["queries"] as? JsonArray ?: throw AccountFailure(AccountError.API_RESPONSE)
    if (counts.size != times.size) throw AccountFailure(AccountError.API_RESPONSE)
    val start = runCatching { Instant.parse(query.from) }.getOrNull() ?: throw AccountFailure(AccountError.API_RESPONSE)
    val end = runCatching { Instant.parse(query.to.orEmpty()) }.getOrNull() ?: throw AccountFailure(AccountError.API_RESPONSE)
    val buckets =
        times.mapIndexed { index, value ->
            val time = (value as? JsonPrimitive)?.contentOrNull ?: throw AccountFailure(AccountError.API_RESPONSE)
            val from = runCatching { Instant.parse(time) }.getOrNull() ?: throw AccountFailure(AccountError.API_RESPONSE)
            val to = runCatching { from.plusSeconds(interval) }.getOrNull() ?: throw AccountFailure(AccountError.API_RESPONSE)
            val count = (counts[index] as? JsonPrimitive)?.longOrNull ?: throw AccountFailure(AccountError.API_RESPONSE)
            if (count < 0 || from < start || to > end) throw AccountFailure(AccountError.API_RESPONSE)
            BlockedQueryBucket(from, to, count)
        }
    if (buckets.zipWithNext().any { (earlier, later) -> earlier.to > later.from }) throw AccountFailure(AccountError.API_RESPONSE)
    return empty.copy(blockedBuckets = buckets)
}

internal fun readLogPage(
    data: JsonElement,
    meta: JsonElement?,
): LogPage {
    val array = data as? JsonArray ?: throw AccountFailure(AccountError.API_RESPONSE)
    val entries = array.map { readLogEntry(it) }
    val metaObj = meta as? JsonObject
    val cursor = metaObj?.section("pagination")?.stringField("cursor")
    val streamId = metaObj?.section("stream")?.stringField("id")
    return LogPage(entries = entries, nextCursor = cursor, streamId = streamId)
}

internal fun readLogEntry(data: JsonElement): LogEntry {
    val obj = data as? JsonObject ?: throw AccountFailure(AccountError.API_RESPONSE)
    val timestamp = obj.stringField("timestamp") ?: ""
    val device = obj.section("device")
    val reasonsArray = obj["reasons"] as? JsonArray
    val reasons =
        reasonsArray
            ?.mapNotNull { (it as? JsonObject)?.stringField("id") ?: (it as? JsonPrimitive)?.contentOrNull }
            .orEmpty()
    return LogEntry(
        timestamp = timestamp,
        domain = obj.stringField("domain"),
        root = obj.stringField("root"),
        status = obj.stringField("status"),
        protocol = obj.stringField("protocol"),
        encrypted = (obj["encrypted"] as? JsonPrimitive)?.booleanOrNull,
        clientIp = obj.stringField("clientIp"),
        deviceName = device?.stringField("name"),
        deviceId = device?.stringField("id"),
        reasons = reasons,
        reasonNames =
            reasonsArray
                .orEmpty()
                .mapNotNull { reason ->
                    val item = reason as? JsonObject ?: return@mapNotNull null
                    val id = item.stringField("id") ?: return@mapNotNull null
                    val name = item.stringField("name") ?: return@mapNotNull null
                    id to name
                }.toMap(),
        matchedDomain = obj.stringField("matched"),
    )
}

internal fun readDownloadUrl(data: JsonElement): String {
    val obj = data as? JsonObject ?: throw AccountFailure(AccountError.API_RESPONSE)
    return obj.stringField("url") ?: throw AccountFailure(AccountError.API_RESPONSE)
}

internal fun readMembers(data: JsonElement): List<ProfileMember> =
    apiJson.decodeFromJsonElement<List<MemberDto>>(data).map { dto ->
        val role =
            when (dto.role) {
                "owner" -> ProfileRole.OWNER
                "editor" -> ProfileRole.EDITOR
                "viewer" -> ProfileRole.VIEWER
                else -> ProfileRole.UNKNOWN
            }
        ProfileMember(email = dto.email, role = role, pending = dto.pending ?: false)
    }

private fun JsonObject.stringField(field: String): String? = (this[field] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

internal fun readConfiguration(
    data: JsonElement,
    scope: ProfileScope,
): ProfileConfiguration {
    val dto = apiJson.decodeFromJsonElement<ProfileConfigurationDto>(data)
    if (dto.id != scope.profileId.value) throw AccountFailure(AccountError.API_RESPONSE)
    val settings = dto.settings
    return ProfileConfiguration(
        scope = scope,
        name = dto.name?.takeIf { it.isNotBlank() },
        availableGroups =
            buildSet {
                if (dto.security != null) add(ProfileGroup.SECURITY)
                if (dto.privacy != null) add(ProfileGroup.PRIVACY)
                if (dto.parentalControl != null) add(ProfileGroup.PARENTAL)
                if (settings != null) add(ProfileGroup.SETTINGS)
            },
        settings =
            buildMap {
                capture(
                    dto.security,
                    ProfileSetting.THREAT_FEEDS to "threatIntelligenceFeeds",
                    ProfileSetting.AI_THREATS to "aiThreatDetection",
                    ProfileSetting.CRYPTOJACKING to "cryptojacking",
                    ProfileSetting.DNS_REBINDING to "dnsRebinding",
                    ProfileSetting.NEWLY_REGISTERED to "nrd",
                    ProfileSetting.NEWLY_ACTIVE to "newlyActiveDomains",
                    ProfileSetting.GENERATED_DOMAINS to "algorithmicallyGeneratedDomains",
                    ProfileSetting.DYNAMIC_DNS to "ddns",
                    ProfileSetting.FREE_HOSTING to "freeHostingDomains",
                    ProfileSetting.TUNNELING to "tunnelingEndpoints",
                    ProfileSetting.DATA_DROP to "dataDropServices",
                    ProfileSetting.RESIDENTIAL_HOSTING to "residentialHosting",
                    ProfileSetting.UNTRUSTED_CERTIFICATES to "untrustedCertificates",
                    ProfileSetting.DNS_PAYLOAD to "dnsPayloadDelivery",
                    ProfileSetting.DECENTRALIZED_GATEWAYS to "decentralizedWebGateways",
                    ProfileSetting.HIGH_RISK_TLDS to "highRiskTlds",
                    ProfileSetting.PARKING to "parking",
                )
                capture(
                    dto.privacy,
                    ProfileSetting.DISGUISED_TRACKERS to "disguisedTrackers",
                    ProfileSetting.ROTATING_ADS to "rotatingAdDomains",
                    ProfileSetting.AFFILIATE_LINKS to "allowAffiliate",
                )
                capture(
                    dto.parentalControl,
                    ProfileSetting.SAFE_SEARCH to "safeSearch",
                    ProfileSetting.YOUTUBE_RESTRICTED to "youtubeRestrictedMode",
                    ProfileSetting.BLOCK_BYPASS to "blockBypass",
                )
                capture(settings?.section("logs"), ProfileSetting.LOGGING to "enabled")
                capture(
                    settings?.section("logs")?.section("drop"),
                    ProfileSetting.OMIT_LOG_IP to "ip",
                    ProfileSetting.OMIT_LOG_DOMAIN to "domain",
                )
                capture(
                    settings?.section("performance"),
                    ProfileSetting.EDNS_SUBNET to "ecs",
                    ProfileSetting.CACHE_BOOST to "cacheBoost",
                    ProfileSetting.CNAME_FLATTENING to "cnameFlattening",
                )
                capture(settings?.section("blockPage"), ProfileSetting.BLOCK_PAGE to "enabled")
                capture(
                    settings,
                    ProfileSetting.BYPASS_AGE_VERIFICATION to "bav",
                    ProfileSetting.WEB3 to "web3",
                    ProfileSetting.CSAM to "csam",
                )
            },
        blocklists = dto.privacy?.get("blocklists")?.let { apiJson.decodeFromJsonElement<List<IdDto>?>(it)?.map(IdDto::id) },
        nativeProtections = dto.privacy?.get("natives")?.let { apiJson.decodeFromJsonElement<List<IdDto>?>(it)?.map(IdDto::id) },
        parentalServices = dto.parentalControl?.rules("services"),
        parentalCategories = dto.parentalControl?.rules("categories"),
        recreation =
            dto.parentalControl
                ?.get("recreation")
                ?.let { apiJson.decodeFromJsonElement<RecreationDto?>(it)?.toSchedule() },
        retentionSeconds = settings?.section("logs")?.get("retention")?.let { apiJson.decodeFromJsonElement<Long?>(it) },
        logLocation = settings?.section("logs")?.get("location")?.let { apiJson.decodeFromJsonElement<String?>(it) },
        allowlist = dto.allowlist?.map { ProfileRule(it.id, it.active) },
        denylist = dto.denylist?.map { ProfileRule(it.id, it.active) },
        rewrites = dto.rewrites?.map { ProfileRewrite(it.name, it.type, it.content, it.id) },
    )
}

private fun MutableMap<ProfileSetting, Boolean>.capture(
    source: JsonObject?,
    vararg fields: Pair<ProfileSetting, String>,
) {
    if (source == null) return
    fields.forEach { (setting, field) ->
        val value = source[field] as? JsonPrimitive
        if (value != null && !value.isString) value.booleanOrNull?.let { put(setting, it) }
    }
}

private fun JsonObject.section(field: String): JsonObject? = this[field] as? JsonObject

private fun JsonObject.rules(field: String): List<ProfileRule>? =
    this[field]?.let {
        apiJson.decodeFromJsonElement<List<RuleDto>?>(it)?.map { rule ->
            ProfileRule(rule.id, rule.active, rule.recreation)
        }
    }

@Serializable
private data class ProfileConfigurationDto(
    val id: String,
    val name: String? = null,
    val security: JsonObject? = null,
    val privacy: JsonObject? = null,
    val parentalControl: JsonObject? = null,
    val settings: JsonObject? = null,
    val allowlist: List<RuleDto>? = null,
    val denylist: List<RuleDto>? = null,
    val rewrites: List<RewriteDto>? = null,
)

@Serializable
private data class IdDto(
    val id: String,
)

@Serializable
private data class CatalogEntryDto(
    val id: String,
    val name: String? = null,
    val description: String? = null,
)

@Serializable
private data class ProfileSetupDto(
    val ipv4: List<String>? = null,
    val ipv6: List<String>? = null,
    val dnscrypt: String? = null,
    val linkedIp: LinkedIpDto? = null,
)

@Serializable
private data class LinkedIpDto(
    val servers: List<String>? = null,
    val ddns: String? = null,
)

@Serializable
private data class MemberDto(
    val email: String,
    val role: String? = null,
    val pending: Boolean? = null,
)

@Serializable
private data class RuleDto(
    val id: String,
    val active: Boolean? = null,
    val recreation: Boolean? = null,
)

@Serializable
private data class RewriteDto(
    val id: String? = null,
    val name: String,
    val type: String? = null,
    val content: String,
)

@Serializable
private data class RecreationDto(
    val timezone: String? = null,
    val times: Map<String, WindowDto>? = null,
) {
    fun toSchedule(): RecreationSchedule =
        RecreationSchedule(
            timezone,
            times?.let { entries ->
                buildMap {
                    DayOfWeek.entries.forEach { day ->
                        entries[day.name.lowercase()]?.let { put(day, RecreationWindow(it.start, it.end)) }
                    }
                }
            },
        )
}

@Serializable
private data class WindowDto(
    val start: String? = null,
    val end: String? = null,
)
