// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.data

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.ProfileId
import org.dnscompanion.app.accounts.domain.ProfileList
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.ProfileRole
import org.dnscompanion.app.accounts.domain.ProfileScope
import java.io.IOException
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
private val apiJson = Json { ignoreUnknownKeys = true }

internal class NextDnsProfilesClient(
    private val url: HttpUrl = "https://api.nextdns.io/profiles".toHttpUrl(),
    private val clock: Clock = Clock.systemUTC(),
) : ProfilesApi {
    private val http =
        OkHttpClient
            .Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    private val retryAt = AtomicReference(Instant.EPOCH)

    override suspend fun listProfiles(credential: AccountCredential): ProfileList =
        suspendCancellableCoroutine { continuation ->
            if (clock.instant().isBefore(retryAt.get())) {
                continuation.resumeWithException(AccountFailure(AccountError.RATE_LIMITED))
                return@suspendCancellableCoroutine
            }
            val request =
                Request
                    .Builder()
                    .url(url)
                    .header("X-Api-Key", credential.key.value)
                    .tag(AccountId::class.java, credential.accountId)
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
                                continuation.resume(readResponse(response, credential.accountId))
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

    private fun readResponse(
        response: Response,
        accountId: AccountId,
    ): ProfileList {
        if (response.code == 429) limitRequests(response.header("Retry-After"))
        val body = response.peekBody(MAX_RESPONSE_BYTES + 1)
        val envelope =
            if (body.contentLength() <= MAX_RESPONSE_BYTES) {
                try {
                    apiJson.decodeFromString<ProfilesEnvelope>(body.string())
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
            response.code >= 500 || "timeout" in codes -> throw AccountFailure(AccountError.SERVICE_UNAVAILABLE)
            !response.isSuccessful || codes.isNotEmpty() -> throw AccountFailure(AccountError.API_RESPONSE)
        }
        val data = envelope?.data ?: throw AccountFailure(AccountError.API_RESPONSE)
        val ids = mutableSetOf<String>()
        val profiles =
            data.map { dto ->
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
private data class ProfilesEnvelope(
    val data: List<ProfileDto>? = null,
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
