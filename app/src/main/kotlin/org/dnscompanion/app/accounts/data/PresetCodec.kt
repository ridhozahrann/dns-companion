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
import org.dnscompanion.app.accounts.domain.MAX_BACKUP_BYTES
import org.dnscompanion.app.accounts.domain.PRESET_SCHEMA_VERSION
import org.dnscompanion.app.accounts.domain.PresetImportResult
import org.dnscompanion.app.accounts.domain.PresetManifest
import org.dnscompanion.app.accounts.domain.PresetOperation
import org.dnscompanion.app.accounts.domain.PresetSource

private val presetJson =
    Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
private val FORBIDDEN_PRESET_SECRET_KEYS =
    setOf("apikey", "api_key", "updatetoken", "update_token", "x-api-key", "token", "secret", "password")

internal object PresetCodec {
    fun exportJson(manifest: PresetManifest): String {
        val dto =
            PresetManifestDto(
                schemaVersion = PRESET_SCHEMA_VERSION,
                id = manifest.id,
                revision = manifest.revision,
                title = manifest.title,
                variant = manifest.variant,
                source =
                    PresetSourceDto(
                        kind = manifest.source.kind,
                        url = manifest.source.url,
                        commit = manifest.source.commit,
                        license = manifest.source.license,
                        author = manifest.source.author,
                        licenseUrl = manifest.source.licenseUrl,
                        modifications = manifest.source.modifications,
                    ),
                operations = manifest.operations.map { it.toDto() },
            )
        return presetJson.encodeToString(dto)
    }

    fun importJson(raw: String): PresetImportResult {
        if (raw.encodeToByteArray().size > MAX_BACKUP_BYTES) {
            throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        }
        val root =
            try {
                presetJson.parseToJsonElement(raw) as? JsonObject
                    ?: throw AccountFailure(AccountError.API_RESPONSE)
            } catch (_: SerializationException) {
                throw AccountFailure(AccountError.API_RESPONSE)
            }
        val schemaVersion =
            root["schemaVersion"]?.jsonPrimitive?.intOrNull
                ?: throw AccountFailure(AccountError.API_RESPONSE)
        if (schemaVersion > PRESET_SCHEMA_VERSION) {
            throw AccountFailure(AccountError.UNSUPPORTED_BACKUP_VERSION)
        }
        if (schemaVersion != PRESET_SCHEMA_VERSION) {
            throw AccountFailure(AccountError.API_RESPONSE)
        }
        val stripped = mutableListOf<String>()
        collectSecretKeys(root, stripped)
        val dto =
            try {
                presetJson.decodeFromJsonElement<PresetManifestDto>(root)
            } catch (_: SerializationException) {
                throw AccountFailure(AccountError.API_RESPONSE)
            }
        val operations = dto.operations.mapNotNull { it.toDomain() }
        val manifest =
            PresetManifest(
                schemaVersion = dto.schemaVersion,
                id = dto.id,
                revision = dto.revision,
                title = dto.title,
                variant = dto.variant,
                source =
                    PresetSource(
                        kind = dto.source.kind,
                        url = dto.source.url,
                        commit = dto.source.commit,
                        license = dto.source.license,
                        author = dto.source.author,
                        licenseUrl = dto.source.licenseUrl,
                        modifications = dto.source.modifications,
                    ),
                operations = operations,
            )
        return PresetImportResult(manifest = manifest, strippedSecretKeys = stripped.distinct())
    }

    private fun collectSecretKeys(
        element: JsonElement,
        found: MutableList<String>,
    ) {
        when (element) {
            is JsonObject ->
                element.forEach { (key, value) ->
                    if (key.lowercase() in FORBIDDEN_PRESET_SECRET_KEYS) {
                        found += key
                    }
                    collectSecretKeys(value, found)
                }
            is JsonArray -> element.forEach { collectSecretKeys(it, found) }
            else -> Unit
        }
    }

    private fun PresetOperation.toDto(): PresetOperationDto =
        when (this) {
            is PresetOperation.SetBoolean -> PresetOperationDto(kind = "set", path = path, value = value)
            is PresetOperation.AddCatalog -> PresetOperationDto(kind = "addCatalog", collection = collection, id = id)
            is PresetOperation.RemoveCatalog -> PresetOperationDto(kind = "removeCatalog", collection = collection, id = id)
            is PresetOperation.AddDomain -> PresetOperationDto(kind = "addDomain", collection = collection, id = id)
            is PresetOperation.RemoveDomain -> PresetOperationDto(kind = "removeDomain", collection = collection, id = id)
            is PresetOperation.SetRetention -> PresetOperationDto(kind = "setRetention", seconds = seconds)
            is PresetOperation.SetLogLocation -> PresetOperationDto(kind = "setLogLocation", location = location)
        }

    private fun PresetOperationDto.toDomain(): PresetOperation? =
        when (kind) {
            "set" -> {
                val p = path
                val v = value
                if (p != null && v != null) PresetOperation.SetBoolean(p, v) else null
            }
            "addCatalog" -> {
                val c = collection
                val i = id
                if (c != null && i != null) PresetOperation.AddCatalog(c, i) else null
            }
            "removeCatalog" -> {
                val c = collection
                val i = id
                if (c != null && i != null) PresetOperation.RemoveCatalog(c, i) else null
            }
            "addDomain" -> {
                val c = collection
                val i = id
                if (c != null && i != null) PresetOperation.AddDomain(c, i) else null
            }
            "removeDomain" -> {
                val c = collection
                val i = id
                if (c != null && i != null) PresetOperation.RemoveDomain(c, i) else null
            }
            "setRetention" -> seconds?.let { PresetOperation.SetRetention(it) }
            "setLogLocation" -> location?.let { PresetOperation.SetLogLocation(it) }
            else -> null
        }
}

@Serializable
private data class PresetManifestDto(
    val schemaVersion: Int,
    val id: String,
    val revision: String,
    val title: String,
    val variant: String = "default",
    val source: PresetSourceDto = PresetSourceDto(kind = "custom"),
    val operations: List<PresetOperationDto> = emptyList(),
)

@Serializable
private data class PresetSourceDto(
    val kind: String,
    val url: String? = null,
    val commit: String? = null,
    val license: String? = null,
    val author: String? = null,
    val licenseUrl: String? = null,
    val modifications: String? = null,
)

@Serializable
private data class PresetOperationDto(
    val kind: String,
    val path: String? = null,
    val value: Boolean? = null,
    val collection: String? = null,
    val id: String? = null,
    val seconds: Long? = null,
    val location: String? = null,
)
