// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.data

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.ApiKey
import org.dnscompanion.app.accounts.domain.ProfileRole
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class NextDnsProfilesClientTest {
    @get:Rule
    val server = MockWebServer()

    private val first = AccountCredential(AccountId("first-local"), ApiKey("synthetic-key-first"))
    private val second = AccountCredential(AccountId("second-local"), ApiKey("synthetic-key-second"))
    private val client by lazy {
        NextDnsProfilesClient(
            server.url("/profiles"),
            Clock.fixed(Instant.parse("2026-12-31T00:00:00Z"), ZoneOffset.UTC),
        )
    }

    @Test
    fun scopesIdenticalProfileIdsAndCredentialsToEachRequest() =
        runTest {
            enqueue("""{"data":[{"id":"same","name":"Home","role":"owner","fingerprint":"ignored"}]}""")
            enqueue("""{"data":[{"id":"same","name":null,"role":"viewer"},{"id":"next","role":"future"}]}""")

            val profileA = client.listProfiles(first).profiles.single()
            val profilesB = client.listProfiles(second).profiles

            assertEquals(first.accountId, profileA.scope.accountId)
            assertEquals(second.accountId, profilesB.first().scope.accountId)
            assertEquals(profileA.scope.profileId, profilesB.first().scope.profileId)
            assertEquals(ProfileRole.OWNER, profileA.role)
            assertEquals(ProfileRole.VIEWER, profilesB.first().role)
            assertEquals(ProfileRole.UNKNOWN, profilesB.last().role)
            val requests = listOf(server.takeRequest(), server.takeRequest())
            assertEquals(listOf("GET /profiles HTTP/1.1", "GET /profiles HTTP/1.1"), requests.map { it.requestLine })
            assertEquals(listOf(first.key.value, second.key.value), requests.map { it.getHeader("X-Api-Key") })
        }

    @Test
    fun acceptsEmptyDataButRejectsErrorsAndMissingData() =
        runTest {
            enqueue("""{"data":[]}""")
            enqueue("""{"data":[],"errors":[{"code":"authRequired","detail":"synthetic detail"}]}""")
            enqueue("""{"errors":[{"code":"insufficientRole"}]}""", 403)
            enqueue("""{"data":[{"id":""}]}""")
            enqueue("""{"data":[{"id":"same"},{"id":"same"}]}""")
            enqueue("unparseable")
            enqueue("", 503)

            assertEquals(emptyList<Any>(), client.listProfiles(first).profiles)
            assertEquals(AccountError.AUTHENTICATION, failure())
            assertEquals(AccountError.FORBIDDEN, failure())
            repeat(3) { assertEquals(AccountError.API_RESPONSE, failure()) }
            assertEquals(AccountError.SERVICE_UNAVAILABLE, failure())
        }

    @Test
    fun stopsAtRedirectAndHonorsRetryAfterWithoutAnotherRequest() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", server.url("/unexpected")))
            server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "60"))

            assertEquals(AccountError.API_RESPONSE, failure())
            assertEquals(AccountError.RATE_LIMITED, failure())
            assertEquals(AccountError.RATE_LIMITED, failure())
            assertEquals(2, server.requestCount)
            assertEquals(listOf("/profiles", "/profiles"), List(2) { server.takeRequest().path })
        }

    private fun enqueue(
        body: String,
        status: Int = 200,
    ) {
        server.enqueue(MockResponse().setResponseCode(status).setHeader("Content-Type", "application/json").setBody(body))
    }

    private suspend fun failure(): AccountError =
        try {
            client.listProfiles(first)
            throw AssertionError("Expected an account failure")
        } catch (failure: AccountFailure) {
            failure.error
        }
}
