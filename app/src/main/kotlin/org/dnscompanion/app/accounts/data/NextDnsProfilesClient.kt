// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.data

import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.AnalyticsDimension
import org.dnscompanion.app.accounts.domain.AnalyticsPage
import org.dnscompanion.app.accounts.domain.AnalyticsQuery
import org.dnscompanion.app.accounts.domain.CatalogEntry
import org.dnscompanion.app.accounts.domain.DomainListKind
import org.dnscompanion.app.accounts.domain.LogEntry
import org.dnscompanion.app.accounts.domain.LogPage
import org.dnscompanion.app.accounts.domain.LogsQuery
import org.dnscompanion.app.accounts.domain.MAX_DOMAIN_LIST_BODY_BYTES
import org.dnscompanion.app.accounts.domain.ParentalCatalogKind
import org.dnscompanion.app.accounts.domain.PrivacyCatalogKind
import org.dnscompanion.app.accounts.domain.ProfileConfiguration
import org.dnscompanion.app.accounts.domain.ProfileId
import org.dnscompanion.app.accounts.domain.ProfileList
import org.dnscompanion.app.accounts.domain.ProfileMember
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.ProfileRole
import org.dnscompanion.app.accounts.domain.ProfileRule
import org.dnscompanion.app.accounts.domain.ProfileScope
import org.dnscompanion.app.accounts.domain.ProfileSetting
import org.dnscompanion.app.accounts.domain.ProfileSetupInfo
import org.dnscompanion.app.accounts.domain.RecreationSchedule
import org.dnscompanion.app.accounts.domain.SharedRole
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Clock
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val MAX_RESPONSE_BYTES = 2L * 1024 * 1024
private const val MAX_LOGS_CSV_BYTES = 10L * 1024 * 1024
internal val apiJson = Json { ignoreUnknownKeys = true }

internal class NextDnsProfilesClient(
    private val url: HttpUrl = "https://api.nextdns.io/profiles".toHttpUrl(),
    private val clock: Clock = Clock.systemUTC(),
    private val http: OkHttpClient =
        OkHttpClient
            .Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .callTimeout(20, TimeUnit.SECONDS)
            .build(),
) : ProfilesApi {
    private val downloadHttp =
        OkHttpClient
            .Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    private val streamHttp =
        OkHttpClient
            .Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .readTimeout(0, TimeUnit.SECONDS)
            .build()
    private val retryAt = AtomicReference(Instant.EPOCH)

    override suspend fun listProfiles(credential: AccountCredential): ProfileList =
        exchange(url, credential) { data -> readProfiles(requireData(data), credential.accountId) }

    override suspend fun getProfile(
        scope: ProfileScope,
        credential: AccountCredential,
    ): ProfileConfiguration =
        exchange(profileUrl(scope, credential), credential, scope) { data ->
            readConfiguration(requireData(data), scope)
        }

    override suspend fun updateSecuritySetting(
        scope: ProfileScope,
        credential: AccountCredential,
        setting: ProfileSetting,
        enabled: Boolean,
    ) {
        val field = setting.securityApiField() ?: throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        val endpoint = profileUrl(scope, credential).newBuilder().addPathSegment("security").build()
        val payload = buildJsonObject { put(field, enabled) }.toString()
        val body = SingleAttemptBody(payload.toRequestBody("application/json".toMediaType()))
        exchange(endpoint, credential, scope, "PATCH", body, acceptNoContent = true) { Unit }
    }

    override suspend fun updatePrivacySetting(
        scope: ProfileScope,
        credential: AccountCredential,
        setting: ProfileSetting,
        enabled: Boolean,
    ) {
        val field = setting.privacyApiField() ?: throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        val endpoint = profileUrl(scope, credential).newBuilder().addPathSegment("privacy").build()
        val payload = buildJsonObject { put(field, enabled) }.toString()
        val body = SingleAttemptBody(payload.toRequestBody("application/json".toMediaType()))
        exchange(endpoint, credential, scope, "PATCH", body, acceptNoContent = true) { Unit }
    }

    override suspend fun listPrivacyCatalog(
        credential: AccountCredential,
        kind: PrivacyCatalogKind,
    ): List<CatalogEntry> {
        val endpoint = url.newBuilder().encodedPath("/privacy/${kind.pathSegment()}").build()
        return exchange(endpoint, credential) { data -> readCatalogEntries(requireData(data)) }
    }

    override suspend fun addPrivacyCatalogItem(
        scope: ProfileScope,
        credential: AccountCredential,
        kind: PrivacyCatalogKind,
        entryId: String,
    ) {
        val endpoint =
            profileUrl(scope, credential)
                .newBuilder()
                .addPathSegment("privacy")
                .addPathSegment(kind.pathSegment())
                .build()
        val payload = buildJsonObject { put("id", entryId) }.toString()
        val body = SingleAttemptBody(payload.toRequestBody("application/json".toMediaType()))
        exchange(
            endpoint,
            credential,
            scope,
            "POST",
            body,
            acceptNoContent = true,
            duplicateError = AccountError.DUPLICATE_ENTRY,
        ) { Unit }
    }

    override suspend fun removePrivacyCatalogItem(
        scope: ProfileScope,
        credential: AccountCredential,
        kind: PrivacyCatalogKind,
        entryId: String,
    ) {
        val endpoint =
            profileUrl(scope, credential)
                .newBuilder()
                .addPathSegment("privacy")
                .addPathSegment(kind.pathSegment())
                .addPathSegment(entryId)
                .build()
        exchange(
            endpoint,
            credential,
            scope,
            "DELETE",
            SingleAttemptBody(ByteArray(0).toRequestBody()),
            acceptNoContent = true,
        ) { Unit }
    }

    private fun PrivacyCatalogKind.pathSegment(): String =
        when (this) {
            PrivacyCatalogKind.BLOCKLISTS -> "blocklists"
            PrivacyCatalogKind.NATIVES -> "natives"
        }

    override suspend fun updateParentalSetting(
        scope: ProfileScope,
        credential: AccountCredential,
        setting: ProfileSetting,
        enabled: Boolean,
    ) {
        val field = setting.parentalApiField() ?: throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        val endpoint = profileUrl(scope, credential).newBuilder().addPathSegment("parentalControl").build()
        val payload = buildJsonObject { put(field, enabled) }.toString()
        val body = SingleAttemptBody(payload.toRequestBody("application/json".toMediaType()))
        exchange(endpoint, credential, scope, "PATCH", body, acceptNoContent = true) { Unit }
    }

    override suspend fun listParentalCatalog(
        credential: AccountCredential,
        kind: ParentalCatalogKind,
    ): List<CatalogEntry> {
        val endpoint = url.newBuilder().encodedPath("/parentalControl/${kind.pathSegment()}").build()
        return exchange(endpoint, credential) { data -> readCatalogEntries(requireData(data)) }
    }

    override suspend fun addParentalRule(
        scope: ProfileScope,
        credential: AccountCredential,
        kind: ParentalCatalogKind,
        entryId: String,
        active: Boolean,
        recreation: Boolean,
    ) {
        val endpoint =
            profileUrl(scope, credential)
                .newBuilder()
                .addPathSegment("parentalControl")
                .addPathSegment(kind.pathSegment())
                .build()
        val payload =
            buildJsonObject {
                put("id", entryId)
                put("active", active)
                put("recreation", recreation)
            }.toString()
        val body = SingleAttemptBody(payload.toRequestBody("application/json".toMediaType()))
        exchange(
            endpoint,
            credential,
            scope,
            "POST",
            body,
            acceptNoContent = true,
            duplicateError = AccountError.DUPLICATE_ENTRY,
        ) { Unit }
    }

    override suspend fun updateParentalRule(
        scope: ProfileScope,
        credential: AccountCredential,
        kind: ParentalCatalogKind,
        entryId: String,
        active: Boolean,
        recreation: Boolean,
    ) {
        val endpoint =
            profileUrl(scope, credential)
                .newBuilder()
                .addPathSegment("parentalControl")
                .addPathSegment(kind.pathSegment())
                .addPathSegment(entryId)
                .build()
        val payload =
            buildJsonObject {
                put("active", active)
                put("recreation", recreation)
            }.toString()
        val body = SingleAttemptBody(payload.toRequestBody("application/json".toMediaType()))
        exchange(endpoint, credential, scope, "PATCH", body, acceptNoContent = true) { Unit }
    }

    override suspend fun removeParentalRule(
        scope: ProfileScope,
        credential: AccountCredential,
        kind: ParentalCatalogKind,
        entryId: String,
    ) {
        val endpoint =
            profileUrl(scope, credential)
                .newBuilder()
                .addPathSegment("parentalControl")
                .addPathSegment(kind.pathSegment())
                .addPathSegment(entryId)
                .build()
        exchange(
            endpoint,
            credential,
            scope,
            "DELETE",
            SingleAttemptBody(ByteArray(0).toRequestBody()),
            acceptNoContent = true,
        ) { Unit }
    }

    override suspend fun updateRecreationSchedule(
        scope: ProfileScope,
        credential: AccountCredential,
        schedule: RecreationSchedule,
    ) {
        val endpoint = profileUrl(scope, credential).newBuilder().addPathSegment("parentalControl").build()
        val body = SingleAttemptBody(encodeRecreationPatch(schedule).toRequestBody("application/json".toMediaType()))
        exchange(endpoint, credential, scope, "PATCH", body, acceptNoContent = true) { Unit }
    }

    private fun ParentalCatalogKind.pathSegment(): String =
        when (this) {
            ParentalCatalogKind.SERVICES -> "services"
            ParentalCatalogKind.CATEGORIES -> "categories"
        }

    override suspend fun addDomainRule(
        scope: ProfileScope,
        credential: AccountCredential,
        kind: DomainListKind,
        domain: String,
        active: Boolean,
    ) {
        val endpoint = profileUrl(scope, credential).newBuilder().addPathSegment(kind.pathSegment()).build()
        val payload =
            buildJsonObject {
                put("id", domain)
                put("active", active)
            }.toString()
        val body = SingleAttemptBody(payload.toRequestBody("application/json".toMediaType()))
        exchange(
            endpoint,
            credential,
            scope,
            "POST",
            body,
            acceptNoContent = true,
            duplicateError = AccountError.DUPLICATE_ENTRY,
        ) { Unit }
    }

    override suspend fun updateDomainRuleActive(
        scope: ProfileScope,
        credential: AccountCredential,
        kind: DomainListKind,
        domain: String,
        active: Boolean,
    ) {
        val endpoint =
            profileUrl(scope, credential)
                .newBuilder()
                .addPathSegment(kind.pathSegment())
                .addPathSegment(domain)
                .build()
        val payload = buildJsonObject { put("active", active) }.toString()
        val body = SingleAttemptBody(payload.toRequestBody("application/json".toMediaType()))
        exchange(endpoint, credential, scope, "PATCH", body, acceptNoContent = true) { Unit }
    }

    override suspend fun removeDomainRule(
        scope: ProfileScope,
        credential: AccountCredential,
        kind: DomainListKind,
        domain: String,
    ) {
        val endpoint =
            profileUrl(scope, credential)
                .newBuilder()
                .addPathSegment(kind.pathSegment())
                .addPathSegment(domain)
                .build()
        exchange(
            endpoint,
            credential,
            scope,
            "DELETE",
            SingleAttemptBody(ByteArray(0).toRequestBody()),
            acceptNoContent = true,
        ) { Unit }
    }

    override suspend fun replaceDomainList(
        scope: ProfileScope,
        credential: AccountCredential,
        kind: DomainListKind,
        entries: List<ProfileRule>,
    ) {
        val payload = encodeDomainList(entries)
        if (payload.encodeToByteArray().size > MAX_DOMAIN_LIST_BODY_BYTES) {
            throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        }
        val endpoint = profileUrl(scope, credential).newBuilder().addPathSegment(kind.pathSegment()).build()
        val body = SingleAttemptBody(payload.toRequestBody("application/json".toMediaType()))
        exchange(endpoint, credential, scope, "PUT", body, acceptNoContent = true) { Unit }
    }

    private fun DomainListKind.pathSegment(): String =
        when (this) {
            DomainListKind.ALLOWLIST -> "allowlist"
            DomainListKind.DENYLIST -> "denylist"
        }

    override suspend fun addRewrite(
        scope: ProfileScope,
        credential: AccountCredential,
        name: String,
        content: String,
    ): String? {
        val endpoint = profileUrl(scope, credential).newBuilder().addPathSegment("rewrites").build()
        val payload =
            buildJsonObject {
                put("name", name)
                put("content", content)
            }.toString()
        val body = SingleAttemptBody(payload.toRequestBody("application/json".toMediaType()))
        return exchange(
            endpoint,
            credential,
            scope,
            "POST",
            body,
            duplicateError = AccountError.DUPLICATE_ENTRY,
        ) { data ->
            data?.let { apiJson.decodeFromJsonElement<RewriteIdDto>(it).id }
        }
    }

    override suspend fun removeRewrite(
        scope: ProfileScope,
        credential: AccountCredential,
        rewriteId: String,
    ) {
        val endpoint =
            profileUrl(scope, credential)
                .newBuilder()
                .addPathSegment("rewrites")
                .addPathSegment(rewriteId)
                .build()
        exchange(
            endpoint,
            credential,
            scope,
            "DELETE",
            SingleAttemptBody(ByteArray(0).toRequestBody()),
            acceptNoContent = true,
        ) { Unit }
    }

    override suspend fun updateSettingsBoolean(
        scope: ProfileScope,
        credential: AccountCredential,
        setting: ProfileSetting,
        enabled: Boolean,
    ) {
        val target = setting.settingsApiTarget() ?: throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        val builder = profileUrl(scope, credential).newBuilder()
        target.pathSegments.forEach { builder.addPathSegment(it) }
        val payload = buildJsonObject { put(target.field, enabled) }.toString()
        val body = SingleAttemptBody(payload.toRequestBody("application/json".toMediaType()))
        exchange(builder.build(), credential, scope, "PATCH", body, acceptNoContent = true) { Unit }
    }

    override suspend fun updateLogRetention(
        scope: ProfileScope,
        credential: AccountCredential,
        retentionSeconds: Long,
    ) {
        val endpoint =
            profileUrl(scope, credential)
                .newBuilder()
                .addPathSegment("settings")
                .addPathSegment("logs")
                .build()
        val payload = buildJsonObject { put("retention", retentionSeconds) }.toString()
        val body = SingleAttemptBody(payload.toRequestBody("application/json".toMediaType()))
        exchange(endpoint, credential, scope, "PATCH", body, acceptNoContent = true) { Unit }
    }

    override suspend fun updateLogLocation(
        scope: ProfileScope,
        credential: AccountCredential,
        location: String,
    ) {
        val endpoint =
            profileUrl(scope, credential)
                .newBuilder()
                .addPathSegment("settings")
                .addPathSegment("logs")
                .build()
        val payload = buildJsonObject { put("location", location) }.toString()
        val body = SingleAttemptBody(payload.toRequestBody("application/json".toMediaType()))
        exchange(endpoint, credential, scope, "PATCH", body, acceptNoContent = true) { Unit }
    }

    override suspend fun getProfileSetup(
        scope: ProfileScope,
        credential: AccountCredential,
    ): ProfileSetupInfo {
        val endpoint = profileUrl(scope, credential).newBuilder().addPathSegment("setup").build()
        return exchange(endpoint, credential, scope) { data -> readSetupInfo(requireData(data), scope) }
    }

    override suspend fun getAnalytics(
        scope: ProfileScope,
        credential: AccountCredential,
        query: AnalyticsQuery,
    ): AnalyticsPage {
        val interval = query.blockedIntervalSeconds
        if (interval != null && (interval <= 0 || query.dimension != AnalyticsDimension.STATUS)) {
            throw AccountFailure(AccountError.API_RESPONSE)
        }
        val builder =
            profileUrl(scope, credential)
                .newBuilder()
                .addPathSegment("analytics")
                .addPathSegment(if (interval == null) query.dimension.path else "status;series")
                .addQueryParameter("from", query.from)
        interval?.let { builder.addQueryParameter("interval", it.toString()) }
        query.to?.takeIf { it.isNotBlank() }?.let { builder.addQueryParameter("to", it) }
        query.device?.takeIf { it.isNotBlank() }?.let { builder.addQueryParameter("device", it) }
        query.limit?.let { builder.addQueryParameter("limit", it.toString()) }
        query.cursor?.takeIf { it.isNotBlank() }?.let { builder.addQueryParameter("cursor", it) }
        return exchangeEnvelope(builder.build(), credential, scope) { envelope ->
            val data = requireData(envelope.data)
            if (interval == null) {
                readAnalyticsPage(query.dimension, data, envelope.meta)
            } else {
                readBlockedSeries(query, data, envelope.meta, interval)
            }
        }
    }

    override suspend fun getLogs(
        scope: ProfileScope,
        credential: AccountCredential,
        query: LogsQuery,
    ): LogPage {
        val builder =
            profileUrl(scope, credential)
                .newBuilder()
                .addPathSegment("logs")
                .addQueryParameter("limit", query.limit.coerceIn(10, 1000).toString())
        query.from?.takeIf { it.isNotBlank() }?.let { builder.addQueryParameter("from", it) }
        query.to?.takeIf { it.isNotBlank() }?.let { builder.addQueryParameter("to", it) }
        query.sort?.takeIf { it.isNotBlank() }?.let { builder.addQueryParameter("sort", it) }
        query.cursor?.takeIf { it.isNotBlank() }?.let { builder.addQueryParameter("cursor", it) }
        query.device?.takeIf { it.isNotBlank() }?.let { builder.addQueryParameter("device", it) }
        query.status?.takeIf { it.isNotBlank() }?.let { builder.addQueryParameter("status", it) }
        query.search?.takeIf { it.isNotBlank() }?.let { builder.addQueryParameter("search", it) }
        if (query.raw) builder.addQueryParameter("raw", "true")
        return exchangeEnvelope(builder.build(), credential, scope) { envelope ->
            readLogPage(requireData(envelope.data), envelope.meta)
        }
    }

    override fun streamLogs(
        scope: ProfileScope,
        credential: AccountCredential,
        lastEventId: String?,
    ): Flow<LogEntry> =
        callbackFlow {
            val endpoint =
                profileUrl(scope, credential)
                    .newBuilder()
                    .addPathSegment("logs")
                    .addPathSegment("stream")
                    .build()
            val reqBuilder =
                Request
                    .Builder()
                    .url(endpoint)
                    .header("X-Api-Key", credential.key.value)
                    .header("Accept", "text/event-stream")
            lastEventId?.takeIf { it.isNotBlank() }?.let { reqBuilder.header("Last-Event-ID", it) }
            val call = streamHttp.newCall(reqBuilder.build())
            call.enqueue(
                object : Callback {
                    override fun onFailure(
                        call: Call,
                        e: IOException,
                    ) {
                        close(AccountFailure(AccountError.NETWORK))
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response,
                    ) {
                        response.use {
                            if (!response.isSuccessful) {
                                close(AccountFailure(AccountError.API_RESPONSE))
                                return
                            }
                            val source = response.body?.source()
                            if (source == null) {
                                close(AccountFailure(AccountError.API_RESPONSE))
                                return
                            }
                            try {
                                while (!source.exhausted()) {
                                    val line = source.readUtf8Line() ?: break
                                    if (line.startsWith("data:")) {
                                        val payload = line.removePrefix("data:").trim()
                                        if (payload.isNotEmpty()) {
                                            try {
                                                trySend(readLogEntry(apiJson.parseToJsonElement(payload)))
                                            } catch (_: SerializationException) {
                                                // Skip malformed single SSE event line safely.
                                            }
                                        }
                                    }
                                }
                                close()
                            } catch (e: IOException) {
                                close(AccountFailure(AccountError.NETWORK))
                            }
                        }
                    }
                },
            )
            awaitClose { call.cancel() }
        }

    override suspend fun downloadLogsCsv(
        scope: ProfileScope,
        credential: AccountCredential,
    ): String {
        val endpoint =
            profileUrl(scope, credential)
                .newBuilder()
                .addPathSegment("logs")
                .addPathSegment("download")
                .addQueryParameter("redirect", "0")
                .build()
        val downloadUrl = exchange(endpoint, credential, scope) { data -> readDownloadUrl(requireData(data)) }
        val parsed = downloadUrl.toHttpUrlOrNull() ?: throw AccountFailure(AccountError.API_RESPONSE)
        val allowLoopbackHttp =
            !url.isHttps && (url.host == "localhost" || url.host == "127.0.0.1") && !parsed.isHttps
        if (!parsed.isHttps && !allowLoopbackHttp) {
            throw AccountFailure(AccountError.API_RESPONSE)
        }
        return suspendCancellableCoroutine { continuation ->
            // Separate unauthenticated client: never forward X-Api-Key to the download URL.
            val request = Request.Builder().url(parsed).build()
            val call = downloadHttp.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(
                        call: Call,
                        e: IOException,
                    ) {
                        continuation.resumeWithException(AccountFailure(AccountError.NETWORK))
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response,
                    ) {
                        response.use {
                            if (!continuation.isActive) return
                            if (!response.isSuccessful) {
                                continuation.resumeWithException(AccountFailure(AccountError.API_RESPONSE))
                                return
                            }
                            try {
                                val source = response.body?.source()
                                if (source == null) {
                                    continuation.resumeWithException(AccountFailure(AccountError.API_RESPONSE))
                                    return
                                }
                                if (source.request(MAX_LOGS_CSV_BYTES + 1)) {
                                    continuation.resumeWithException(AccountFailure(AccountError.API_RESPONSE))
                                    return
                                }
                                val body = source.buffer.readUtf8()
                                continuation.resume(body)
                            } catch (_: IOException) {
                                continuation.resumeWithException(AccountFailure(AccountError.NETWORK))
                            }
                        }
                    }
                },
            )
        }
    }

    override suspend fun clearLogs(
        scope: ProfileScope,
        credential: AccountCredential,
    ) {
        val endpoint =
            profileUrl(scope, credential)
                .newBuilder()
                .addPathSegment("logs")
                .build()
        exchange(
            endpoint,
            credential,
            scope,
            "DELETE",
            SingleAttemptBody(ByteArray(0).toRequestBody()),
            acceptNoContent = true,
        ) { Unit }
    }

    override suspend fun listMembers(
        scope: ProfileScope,
        credential: AccountCredential,
    ): List<ProfileMember> {
        val endpoint = profileUrl(scope, credential).newBuilder().addPathSegment("access").build()
        return exchange(endpoint, credential, scope) { data -> readMembers(requireData(data)) }
    }

    override suspend fun inviteMember(
        scope: ProfileScope,
        credential: AccountCredential,
        email: String,
        role: SharedRole,
    ) {
        val endpoint = profileUrl(scope, credential).newBuilder().addPathSegment("access").build()
        val payload =
            buildJsonObject {
                put("email", email)
                put("role", role.apiValue)
            }.toString()
        val body = SingleAttemptBody(payload.toRequestBody("application/json".toMediaType()))
        exchange(
            endpoint,
            credential,
            scope,
            "POST",
            body,
            acceptNoContent = true,
            duplicateError = AccountError.DUPLICATE_ENTRY,
        ) { Unit }
    }

    override suspend fun updateMemberRole(
        scope: ProfileScope,
        credential: AccountCredential,
        email: String,
        role: SharedRole,
    ) {
        val encodedEmail = URLEncoder.encode(email, StandardCharsets.UTF_8.name()).replace("+", "%20")
        val endpoint =
            profileUrl(scope, credential)
                .newBuilder()
                .addPathSegment("access")
                .addEncodedPathSegment(encodedEmail)
                .build()
        val payload = buildJsonObject { put("role", role.apiValue) }.toString()
        val body = SingleAttemptBody(payload.toRequestBody("application/json".toMediaType()))
        exchange(endpoint, credential, scope, "PATCH", body, acceptNoContent = true) { Unit }
    }

    override suspend fun revokeMember(
        scope: ProfileScope,
        credential: AccountCredential,
        email: String,
    ) {
        val encodedEmail = URLEncoder.encode(email, StandardCharsets.UTF_8.name()).replace("+", "%20")
        val endpoint =
            profileUrl(scope, credential)
                .newBuilder()
                .addPathSegment("access")
                .addEncodedPathSegment(encodedEmail)
                .build()
        exchange(
            endpoint,
            credential,
            scope,
            "DELETE",
            SingleAttemptBody(ByteArray(0).toRequestBody()),
            acceptNoContent = true,
        ) { Unit }
    }

    override suspend fun createProfile(
        credential: AccountCredential,
        name: String?,
    ): ProfileId =
        exchange(
            url,
            credential,
            method = "POST",
            body = nameBody(name),
        ) { data ->
            val id = apiJson.decodeFromJsonElement<ProfileDto>(requireData(data)).id
            if (id.isBlank()) throw AccountFailure(AccountError.API_RESPONSE)
            ProfileId(id)
        }

    override suspend fun renameProfile(
        scope: ProfileScope,
        credential: AccountCredential,
        name: String?,
    ) = exchange(profileUrl(scope, credential), credential, scope, "PATCH", nameBody(name), acceptNoContent = true) { Unit }

    override suspend fun removeProfile(
        scope: ProfileScope,
        credential: AccountCredential,
    ) = exchange(
        profileUrl(scope, credential),
        credential,
        scope,
        "DELETE",
        SingleAttemptBody(ByteArray(0).toRequestBody()),
        acceptNoContent = true,
    ) { Unit }

    private fun profileUrl(
        scope: ProfileScope,
        credential: AccountCredential,
    ): HttpUrl {
        val id = scope.profileId.value
        if (scope.accountId != credential.accountId || id.isBlank() || id == "." || id == "..") {
            throw AccountFailure(AccountError.PROFILE_UNAVAILABLE)
        }
        return url.newBuilder().addPathSegment(id).build()
    }

    private fun nameBody(name: String?): RequestBody =
        SingleAttemptBody(
            apiJson.encodeToString(ProfileNameDto(name)).toRequestBody("application/json".toMediaType()),
        )

    private fun requireData(data: JsonElement?): JsonElement = data ?: throw AccountFailure(AccountError.API_RESPONSE)

    private suspend fun <T> exchange(
        endpoint: HttpUrl,
        credential: AccountCredential,
        scope: ProfileScope? = null,
        method: String = "GET",
        body: RequestBody? = null,
        acceptNoContent: Boolean = false,
        duplicateError: AccountError = AccountError.DUPLICATE_PROFILE_NAME,
        decode: (JsonElement?) -> T,
    ): T =
        suspendCancellableCoroutine { continuation ->
            if (clock.instant().isBefore(retryAt.get())) {
                continuation.resumeWithException(AccountFailure(AccountError.RATE_LIMITED))
                return@suspendCancellableCoroutine
            }
            val request =
                Request
                    .Builder()
                    .url(endpoint)
                    .header("X-Api-Key", credential.key.value)
                    .tag(AccountId::class.java, credential.accountId)
                    .tag(ProfileScope::class.java, scope)
                    .method(method, body)
                    .build()
            val call = http.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(
                        call: Call,
                        e: IOException,
                    ) {
                        continuation.resumeWithException(AccountFailure(AccountError.NETWORK))
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response,
                    ) {
                        response.use {
                            if (!continuation.isActive) return
                            try {
                                val data =
                                    readResponse(
                                        response,
                                        profileRequest = scope != null,
                                        acceptNoContent,
                                        writeRequest = method != "GET",
                                        duplicateError = duplicateError,
                                    )
                                continuation.resume(decode(data))
                            } catch (_: SerializationException) {
                                continuation.resumeWithException(AccountFailure(AccountError.API_RESPONSE))
                            } catch (failure: AccountFailure) {
                                continuation.resumeWithException(failure)
                            } catch (_: IOException) {
                                continuation.resumeWithException(AccountFailure(AccountError.NETWORK))
                            }
                        }
                    }
                },
            )
        }

    private suspend fun <T> exchangeEnvelope(
        endpoint: HttpUrl,
        credential: AccountCredential,
        scope: ProfileScope? = null,
        decode: (ReadEnvelope) -> T,
    ): T =
        suspendCancellableCoroutine { continuation ->
            if (clock.instant().isBefore(retryAt.get())) {
                continuation.resumeWithException(AccountFailure(AccountError.RATE_LIMITED))
                return@suspendCancellableCoroutine
            }
            val request =
                Request
                    .Builder()
                    .url(endpoint)
                    .header("X-Api-Key", credential.key.value)
                    .tag(AccountId::class.java, credential.accountId)
                    .tag(ProfileScope::class.java, scope)
                    .get()
                    .build()
            val call = http.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(
                        call: Call,
                        e: IOException,
                    ) {
                        continuation.resumeWithException(AccountFailure(AccountError.NETWORK))
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response,
                    ) {
                        response.use {
                            if (!continuation.isActive) return
                            try {
                                val envelope = readEnvelope(response, profileRequest = scope != null)
                                continuation.resume(decode(envelope))
                            } catch (_: SerializationException) {
                                continuation.resumeWithException(AccountFailure(AccountError.API_RESPONSE))
                            } catch (failure: AccountFailure) {
                                continuation.resumeWithException(failure)
                            } catch (_: IOException) {
                                continuation.resumeWithException(AccountFailure(AccountError.NETWORK))
                            }
                        }
                    }
                },
            )
        }

    private fun readEnvelope(
        response: Response,
        profileRequest: Boolean,
    ): ReadEnvelope {
        if (response.code == 429) limitRequests(response.header("Retry-After"))
        val body = response.peekBody(MAX_RESPONSE_BYTES + 1)
        val envelope =
            if (body.contentLength() <= MAX_RESPONSE_BYTES) {
                try {
                    apiJson.decodeFromString<ReadEnvelope>(body.string())
                } catch (_: SerializationException) {
                    null
                }
            } else {
                null
            }
        val codes = envelope?.errors.orEmpty().map { it.code }
        when {
            response.code == 429 || "rateLimit" in codes -> {
                if (response.code != 429) limitRequests(response.header("Retry-After"))
                throw AccountFailure(AccountError.RATE_LIMITED)
            }
            response.code == 401 || "authRequired" in codes -> throw AccountFailure(AccountError.AUTHENTICATION)
            response.code == 403 || "insufficientRole" in codes -> throw AccountFailure(AccountError.FORBIDDEN)
            profileRequest && response.code == 404 -> throw AccountFailure(AccountError.PROFILE_UNAVAILABLE)
            response.code >= 500 || "timeout" in codes -> throw AccountFailure(AccountError.SERVICE_UNAVAILABLE)
            !response.isSuccessful || codes.isNotEmpty() -> throw AccountFailure(AccountError.API_RESPONSE)
        }
        return envelope ?: throw AccountFailure(AccountError.API_RESPONSE)
    }

    private fun readResponse(
        response: Response,
        profileRequest: Boolean,
        acceptNoContent: Boolean,
        writeRequest: Boolean,
        duplicateError: AccountError,
    ): JsonElement? {
        if (response.code == 429) limitRequests(response.header("Retry-After"))
        val body = response.peekBody(MAX_RESPONSE_BYTES + 1)
        val envelope =
            if (body.contentLength() <= MAX_RESPONSE_BYTES) {
                try {
                    apiJson.decodeFromString<ReadEnvelope>(body.string())
                } catch (_: SerializationException) {
                    null
                }
            } else {
                null
            }
        val codes = envelope?.errors.orEmpty().map { it.code }
        when {
            response.code == 429 || "rateLimit" in codes -> {
                if (response.code != 429) limitRequests(response.header("Retry-After"))
                throw AccountFailure(AccountError.RATE_LIMITED)
            }
            response.code == 401 || "authRequired" in codes -> throw AccountFailure(AccountError.AUTHENTICATION)
            response.code == 403 || "insufficientRole" in codes -> throw AccountFailure(AccountError.FORBIDDEN)
            profileRequest && response.code == 404 -> throw AccountFailure(AccountError.PROFILE_UNAVAILABLE)
            response.code >= 500 || "timeout" in codes -> throw AccountFailure(AccountError.SERVICE_UNAVAILABLE)
            "duplicate" in codes -> throw AccountFailure(duplicateError)
            writeRequest && (response.code == 400 || response.code == 413) ->
                throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
            acceptNoContent && response.code == 204 && codes.isEmpty() -> return null
            !response.isSuccessful || codes.isNotEmpty() -> throw AccountFailure(AccountError.API_RESPONSE)
        }
        // PATCH and DELETE are documented to return 204. Any other success needs reconciliation.
        if (acceptNoContent) throw AccountFailure(AccountError.API_RESPONSE)
        return requireData(envelope?.data)
    }

    private fun readProfiles(
        data: JsonElement,
        accountId: AccountId,
    ): ProfileList {
        val ids = mutableSetOf<String>()
        val profiles =
            apiJson.decodeFromJsonElement<List<ProfileDto>>(data).map { dto ->
                if (dto.id.isBlank() || !ids.add(dto.id)) throw AccountFailure(AccountError.API_RESPONSE)
                val role =
                    when (dto.role) {
                        "owner" -> ProfileRole.OWNER
                        "editor" -> ProfileRole.EDITOR
                        "viewer" -> ProfileRole.VIEWER
                        else -> ProfileRole.UNKNOWN
                    }
                ProfileRef(ProfileScope(accountId, ProfileId(dto.id)), dto.name?.takeIf { it.isNotBlank() }, role)
            }
        return ProfileList(accountId, profiles)
    }

    private fun limitRequests(header: String?) {
        val now = clock.instant()
        val seconds = header?.trim()?.toLongOrNull()
        val until =
            when {
                seconds != null && seconds >= 0 -> now.plusSeconds(seconds.coerceAtMost(Int.MAX_VALUE.toLong()))
                header != null ->
                    try {
                        ZonedDateTime.parse(header, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()
                    } catch (_: DateTimeParseException) {
                        now.plusSeconds(15)
                    }
                else -> now.plusSeconds(15)
            }
        retryAt.updateAndGet { maxOf(it, until) }
    }
}

@Serializable
private data class ReadEnvelope(
    val data: JsonElement? = null,
    val meta: JsonElement? = null,
    val errors: List<ApiErrorDto> = emptyList(),
)

@Serializable
private data class ProfileDto(
    val id: String,
    val name: String? = null,
    val role: String? = null,
)

@Serializable
private data class ApiErrorDto(
    val code: String,
)

@Serializable
private data class ProfileNameDto(
    val name: String?,
)

@Serializable
private data class RewriteIdDto(
    val id: String? = null,
)

// Also forbids HTTP follow-ups such as Retry-After: 0 on a 503 response.
private class SingleAttemptBody(
    private val delegate: RequestBody,
) : RequestBody() {
    override fun contentType() = delegate.contentType()

    override fun contentLength() = delegate.contentLength()

    override fun writeTo(sink: BufferedSink) = delegate.writeTo(sink)

    override fun isOneShot() = true
}
