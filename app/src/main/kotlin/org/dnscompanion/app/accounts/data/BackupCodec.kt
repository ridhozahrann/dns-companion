// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.BackupImportResult
import org.dnscompanion.app.accounts.domain.ConfigurationFingerprint
import org.dnscompanion.app.accounts.domain.MAX_BACKUP_BYTES
import org.dnscompanion.app.accounts.domain.ProfileConfiguration
import org.dnscompanion.app.accounts.domain.ProfileGroup
import org.dnscompanion.app.accounts.domain.ProfileRewrite
import org.dnscompanion.app.accounts.domain.ProfileRule
import org.dnscompanion.app.accounts.domain.ProfileScope
import org.dnscompanion.app.accounts.domain.ProfileSetting
import org.dnscompanion.app.accounts.domain.RecreationSchedule
import org.dnscompanion.app.accounts.domain.RecreationWindow
import org.dnscompanion.app.accounts.domain.SNAPSHOT_SCHEMA_VERSION
import java.time.DayOfWeek
import java.time.Instant
import java.time.format.DateTimeParseException

private const val BACKUP_FORMAT = "dns-companion-backup"
private val backupJson =
    Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
private val FORBIDDEN_SECRET_KEYS =
    setOf("apikey", "api_key", "updatetoken", "update_token", "x-api-key", "token", "secret", "password")

internal object BackupCodec {
    fun exportJson(
        configuration: ProfileConfiguration,
        exportedAt: Instant,
        originLabel: String? = null,
    ): String {
        val fingerprint = ConfigurationFingerprint.compute(configuration)
        val payload =
            BackupDocumentDto(
                format = BACKUP_FORMAT,
                schemaVersion = SNAPSHOT_SCHEMA_VERSION,
                exportedAt = exportedAt.toString(),
                originLabel = originLabel?.takeIf { it.isNotBlank() },
                fingerprint = fingerprint,
                configuration = configuration.toDto(),
            )
        return backupJson.encodeToString(payload)
    }

    fun importJson(
        raw: String,
        targetScope: ProfileScope,
    ): BackupImportResult {
        if (raw.encodeToByteArray().size > MAX_BACKUP_BYTES) {
            throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        }
        val root =
            try {
                backupJson.parseToJsonElement(raw) as? JsonObject
                    ?: throw AccountFailure(AccountError.API_RESPONSE)
            } catch (_: SerializationException) {
                throw AccountFailure(AccountError.API_RESPONSE)
            }
        val format = root["format"]?.jsonPrimitive?.content
        if (format != BACKUP_FORMAT) throw AccountFailure(AccountError.API_RESPONSE)
        val schemaVersion =
            root["schemaVersion"]?.jsonPrimitive?.intOrNull
                ?: throw AccountFailure(AccountError.API_RESPONSE)
        if (schemaVersion > SNAPSHOT_SCHEMA_VERSION) {
            throw AccountFailure(AccountError.UNSUPPORTED_BACKUP_VERSION)
        }
        if (schemaVersion != SNAPSHOT_SCHEMA_VERSION) {
            throw AccountFailure(AccountError.API_RESPONSE)
        }
        val strippedSecrets = mutableListOf<String>()
        collectSecretKeys(root, strippedSecrets)

        val dto =
            try {
                backupJson.decodeFromJsonElement<BackupDocumentDto>(root)
            } catch (_: SerializationException) {
                throw AccountFailure(AccountError.API_RESPONSE)
            }
        val exportedAt =
            try {
                Instant.parse(dto.exportedAt)
            } catch (_: DateTimeParseException) {
                throw AccountFailure(AccountError.API_RESPONSE)
            }
        val configuration = dto.configuration.toDomain(targetScope)
        val computed = ConfigurationFingerprint.compute(configuration)
        if (computed != dto.fingerprint) {
            throw AccountFailure(AccountError.TAMPERED_BACKUP)
        }
        return BackupImportResult(
            configuration = configuration,
            exportedAt = exportedAt,
            originLabel = dto.originLabel,
            fingerprint = computed,
            strippedSecretKeys = strippedSecrets.distinct(),
        )
    }

    internal fun encodeConfiguration(configuration: ProfileConfiguration): String =
        backupJson.encodeToString(configuration.toDto())

    internal fun decodeConfiguration(
        raw: String,
        scope: ProfileScope,
    ): ProfileConfiguration = backupJson.decodeFromString<BackupConfigDto>(raw).toDomain(scope)

    private fun collectSecretKeys(
        element: JsonElement,
        found: MutableList<String>,
    ) {
        when (element) {
            is JsonObject ->
                element.forEach { (key, value) ->
                    if (key.lowercase() in FORBIDDEN_SECRET_KEYS) {
                        found += key
                    }
                    collectSecretKeys(value, found)
                }
            is JsonArray -> element.forEach { collectSecretKeys(it, found) }
            else -> Unit
        }
    }

    private fun ProfileConfiguration.toDto(): BackupConfigDto =
        BackupConfigDto(
            name = name,
            availableGroups = availableGroups.map { it.name }.sorted(),
            settings = settings.entries.sortedBy { it.key.name }.associate { it.key.name to it.value },
            blocklists = blocklists,
            nativeProtections = nativeProtections,
            parentalServices = parentalServices?.map { BackupRuleDto(it.id, it.active, it.recreation) },
            parentalCategories = parentalCategories?.map { BackupRuleDto(it.id, it.active, it.recreation) },
            recreation =
                recreation?.let { schedule ->
                    BackupRecreationDto(
                        timezone = schedule.timezone,
                        times = schedule.times?.entries?.associate { (d, w) -> d.name to BackupWindowDto(w.start, w.end) },
                    )
                },
            retentionSeconds = retentionSeconds,
            logLocation = logLocation,
            allowlist = allowlist?.map { BackupRuleDto(it.id, it.active, it.recreation) },
            denylist = denylist?.map { BackupRuleDto(it.id, it.active, it.recreation) },
            rewrites = rewrites?.map { BackupRewriteDto(it.name, it.type, it.answer) },
        )

    private fun BackupConfigDto.toDomain(scope: ProfileScope): ProfileConfiguration =
        ProfileConfiguration(
            scope = scope,
            name = name,
            availableGroups = availableGroups.mapNotNull { g -> ProfileGroup.entries.firstOrNull { it.name == g } }.toSet(),
            settings =
                buildMap {
                    settings.forEach { (key, value) ->
                        ProfileSetting.entries.firstOrNull { it.name == key }?.let { put(it, value) }
                    }
                },
            blocklists = blocklists,
            nativeProtections = nativeProtections,
            parentalServices = parentalServices?.map { ProfileRule(it.id, it.active, it.recreation) },
            parentalCategories = parentalCategories?.map { ProfileRule(it.id, it.active, it.recreation) },
            recreation =
                recreation?.let { schedule ->
                    RecreationSchedule(
                        timezone = schedule.timezone,
                        times =
                            schedule.times?.let { entries ->
                                buildMap {
                                    entries.forEach { (dayName, window) ->
                                        DayOfWeek.entries.firstOrNull { it.name == dayName }?.let { day ->
                                            put(day, RecreationWindow(window.start, window.end))
                                        }
                                    }
                                }
                            },
                    )
                },
            retentionSeconds = retentionSeconds,
            logLocation = logLocation,
            allowlist = allowlist?.map { ProfileRule(it.id, it.active, it.recreation) },
            denylist = denylist?.map { ProfileRule(it.id, it.active, it.recreation) },
            rewrites = rewrites?.map { ProfileRewrite(it.name, it.type, it.answer, id = null) },
        )
}

@Serializable
private data class BackupDocumentDto(
    val format: String,
    val schemaVersion: Int,
    val exportedAt: String,
    val originLabel: String? = null,
    val fingerprint: String,
    val configuration: BackupConfigDto,
)

@Serializable
private data class BackupConfigDto(
    val name: String? = null,
    val availableGroups: List<String> = emptyList(),
    val settings: Map<String, Boolean> = emptyMap(),
    val blocklists: List<String>? = null,
    val nativeProtections: List<String>? = null,
    val parentalServices: List<BackupRuleDto>? = null,
    val parentalCategories: List<BackupRuleDto>? = null,
    val recreation: BackupRecreationDto? = null,
    val retentionSeconds: Long? = null,
    val logLocation: String? = null,
    val allowlist: List<BackupRuleDto>? = null,
    val denylist: List<BackupRuleDto>? = null,
    val rewrites: List<BackupRewriteDto>? = null,
)

@Serializable
private data class BackupRuleDto(
    val id: String,
    val active: Boolean? = null,
    val recreation: Boolean? = null,
)

@Serializable
private data class BackupRewriteDto(
    val name: String,
    val type: String? = null,
    val answer: String,
)

@Serializable
private data class BackupRecreationDto(
    val timezone: String? = null,
    val times: Map<String, BackupWindowDto>? = null,
)

@Serializable
private data class BackupWindowDto(
    val start: String? = null,
    val end: String? = null,
)
