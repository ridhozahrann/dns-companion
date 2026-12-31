// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.data

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.ApiKey
import org.dnscompanion.app.accounts.domain.CatalogEntry
import org.dnscompanion.app.accounts.domain.DomainListKind
import org.dnscompanion.app.accounts.domain.ParentalCatalogKind
import org.dnscompanion.app.accounts.domain.PrivacyCatalogKind
import org.dnscompanion.app.accounts.domain.ProfileId
import org.dnscompanion.app.accounts.domain.ProfileRole
import org.dnscompanion.app.accounts.domain.ProfileRule
import org.dnscompanion.app.accounts.domain.ProfileScope
import org.dnscompanion.app.accounts.domain.ProfileSetting
import org.dnscompanion.app.accounts.domain.RecreationSchedule
import org.dnscompanion.app.accounts.domain.RecreationWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.DayOfWeek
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
    fun writesOnlyDocumentedNameAndScopedPathsAndHandlesHttp200Errors() =
        runTest {
            val scope = ProfileScope(second.accountId, ProfileId("office/a"))
            enqueue("""{"data":{"id":"new-profile","name":"New","role":"owner"}}""")
            enqueue("", 204)
            enqueue("", 204)
            enqueue("""{"errors":[{"code":"duplicate"}]}""")
            assertEquals(ProfileId("new-profile"), client.createProfile(second, "New"))
            client.renameProfile(scope, second, null)
            client.removeProfile(scope, second)
            val error =
                try {
                    client.createProfile(second, "New")
                    throw AssertionError("Expected duplicate name to be rejected")
                } catch (failure: AccountFailure) {
                    failure.error
                }
            assertEquals(AccountError.DUPLICATE_PROFILE_NAME, error)
            val requests = List(4) { server.takeRequest() }
            assertEquals(listOf("POST", "PATCH", "DELETE", "POST"), requests.map { it.method })
            assertEquals(listOf("/profiles", "/profiles/office%2Fa", "/profiles/office%2Fa", "/profiles"), requests.map { it.path })
            assertEquals(List(4) { second.key.value }, requests.map { it.getHeader("X-Api-Key") })
            assertEquals("""{"name":"New"}""", requests[0].body.readUtf8())
            assertEquals("""{"name":null}""", requests[1].body.readUtf8())
            assertEquals(0L, requests[2].bodySize)
        }

    @Test
    fun retryAfterZeroCannotReplayADestructiveRequest() =
        runTest {
            val scope = ProfileScope(first.accountId, ProfileId("safe-fixture"))
            server.enqueue(MockResponse().setResponseCode(503).setHeader("Retry-After", "0"))
            enqueue("", 204)
            val error =
                try {
                    client.removeProfile(scope, first)
                    throw AssertionError("Expected the first response only")
                } catch (failure: AccountFailure) {
                    failure.error
                }
            assertEquals(AccountError.SERVICE_UNAVAILABLE, error)
            assertEquals(1, server.requestCount)
        }

    @Test
    fun patchesSingleSecurityBooleanAndRejectsHttp200Errors() =
        runTest {
            val scope = ProfileScope(second.accountId, ProfileId("office/a"))
            enqueue("", 204)
            enqueue("""{"errors":[{"code":"insufficientRole"}]}""")
            client.updateSecuritySetting(scope, second, ProfileSetting.THREAT_FEEDS, true)
            val error =
                try {
                    client.updateSecuritySetting(scope, second, ProfileSetting.THREAT_FEEDS, false)
                    throw AssertionError("Expected insufficient role to be rejected")
                } catch (failure: AccountFailure) {
                    failure.error
                }
            assertEquals(AccountError.FORBIDDEN, error)
            val requests = List(2) { server.takeRequest() }
            assertEquals(listOf("PATCH", "PATCH"), requests.map { it.method })
            assertEquals(listOf("/profiles/office%2Fa/security", "/profiles/office%2Fa/security"), requests.map { it.path })
            assertEquals(List(2) { second.key.value }, requests.map { it.getHeader("X-Api-Key") })
            assertEquals("""{"threatIntelligenceFeeds":true}""", requests[0].body.readUtf8())
            assertEquals("""{"threatIntelligenceFeeds":false}""", requests[1].body.readUtf8())
        }

    @Test
    fun handlesPrivacySwitchCatalogDiscoveryAddAndRemove() =
        runTest {
            val scope = ProfileScope(second.accountId, ProfileId("office/a"))
            enqueue("", 204)
            enqueue("""{"data":[{"id":"oisd","name":"OISD","description":"General list"}]}""")
            enqueue("", 204)
            enqueue("", 204)
            enqueue("""{"errors":[{"code":"duplicate"}]}""")

            client.updatePrivacySetting(scope, second, ProfileSetting.DISGUISED_TRACKERS, true)
            val catalog = client.listPrivacyCatalog(second, PrivacyCatalogKind.BLOCKLISTS)
            assertEquals(listOf(CatalogEntry("oisd", "OISD", "General list")), catalog)
            client.addPrivacyCatalogItem(scope, second, PrivacyCatalogKind.BLOCKLISTS, "oisd")
            client.removePrivacyCatalogItem(scope, second, PrivacyCatalogKind.BLOCKLISTS, "oisd")
            val duplicate =
                try {
                    client.addPrivacyCatalogItem(scope, second, PrivacyCatalogKind.BLOCKLISTS, "oisd")
                    throw AssertionError("Expected duplicate entry error")
                } catch (failure: AccountFailure) {
                    failure.error
                }
            assertEquals(AccountError.DUPLICATE_ENTRY, duplicate)

            val requests = List(5) { server.takeRequest() }
            assertEquals(listOf("PATCH", "GET", "POST", "DELETE", "POST"), requests.map { it.method })
            assertEquals(
                listOf(
                    "/profiles/office%2Fa/privacy",
                    "/privacy/blocklists",
                    "/profiles/office%2Fa/privacy/blocklists",
                    "/profiles/office%2Fa/privacy/blocklists/oisd",
                    "/profiles/office%2Fa/privacy/blocklists",
                ),
                requests.map { it.path },
            )
            assertEquals("""{"disguisedTrackers":true}""", requests[0].body.readUtf8())
            assertEquals("""{"id":"oisd"}""", requests[2].body.readUtf8())
            assertEquals(0L, requests[3].bodySize)
        }

    @Test
    fun handlesParentalControlsCatalogRulesAndRecreationSchedule() =
        runTest {
            val scope = ProfileScope(second.accountId, ProfileId("office/a"))
            enqueue("", 204)
            enqueue("""{"data":[{"id":"tiktok","name":"TikTok"}]}""")
            enqueue("", 204)
            enqueue("", 204)
            enqueue("", 204)
            enqueue("", 204)

            client.updateParentalSetting(scope, second, ProfileSetting.SAFE_SEARCH, true)
            val catalog = client.listParentalCatalog(second, ParentalCatalogKind.SERVICES)
            assertEquals(listOf(CatalogEntry("tiktok", "TikTok")), catalog)
            client.addParentalRule(scope, second, ParentalCatalogKind.SERVICES, "tiktok", active = true, recreation = false)
            client.updateParentalRule(scope, second, ParentalCatalogKind.SERVICES, "tiktok", active = false, recreation = true)
            client.removeParentalRule(scope, second, ParentalCatalogKind.SERVICES, "tiktok")
            client.updateRecreationSchedule(
                scope,
                second,
                RecreationSchedule("UTC", mapOf(DayOfWeek.MONDAY to RecreationWindow("18:00:00", "20:00:00"))),
            )

            val requests = List(6) { server.takeRequest() }
            assertEquals(listOf("PATCH", "GET", "POST", "PATCH", "DELETE", "PATCH"), requests.map { it.method })
            assertEquals(
                listOf(
                    "/profiles/office%2Fa/parentalControl",
                    "/parentalControl/services",
                    "/profiles/office%2Fa/parentalControl/services",
                    "/profiles/office%2Fa/parentalControl/services/tiktok",
                    "/profiles/office%2Fa/parentalControl/services/tiktok",
                    "/profiles/office%2Fa/parentalControl",
                ),
                requests.map { it.path },
            )
            assertEquals("""{"safeSearch":true}""", requests[0].body.readUtf8())
            assertEquals("""{"id":"tiktok","active":true,"recreation":false}""", requests[2].body.readUtf8())
            assertEquals("""{"active":false,"recreation":true}""", requests[3].body.readUtf8())
            assertEquals(
                """{"recreation":{"timezone":"UTC","times":{"monday":{"start":"18:00:00","end":"20:00:00"}}}}""",
                requests[5].body.readUtf8(),
            )
        }

    @Test
    fun handlesDomainListCrudAndFullArrayReplacement() =
        runTest {
            val scope = ProfileScope(second.accountId, ProfileId("office/a"))
            enqueue("", 204)
            enqueue("", 204)
            enqueue("", 204)
            enqueue("", 204)

            client.addDomainRule(scope, second, DomainListKind.DENYLIST, "example.com", active = true)
            client.updateDomainRuleActive(scope, second, DomainListKind.DENYLIST, "example.com", active = false)
            client.removeDomainRule(scope, second, DomainListKind.DENYLIST, "example.com")
            client.replaceDomainList(
                scope,
                second,
                DomainListKind.ALLOWLIST,
                listOf(ProfileRule("safe.example", true)),
            )

            val requests = List(4) { server.takeRequest() }
            assertEquals(listOf("POST", "PATCH", "DELETE", "PUT"), requests.map { it.method })
            assertEquals(
                listOf(
                    "/profiles/office%2Fa/denylist",
                    "/profiles/office%2Fa/denylist/example.com",
                    "/profiles/office%2Fa/denylist/example.com",
                    "/profiles/office%2Fa/allowlist",
                ),
                requests.map { it.path },
            )
            assertEquals("""{"id":"example.com","active":true}""", requests[0].body.readUtf8())
            assertEquals("""{"active":false}""", requests[1].body.readUtf8())
            assertEquals("""[{"id":"safe.example","active":true}]""", requests[3].body.readUtf8())
        }

    @Test
    fun handlesDnsRewriteAddAndDelete() =
        runTest {
            val scope = ProfileScope(second.accountId, ProfileId("office/a"))
            enqueue("""{"data":{"id":"rw-123"}}""")
            enqueue("", 204)

            assertEquals("rw-123", client.addRewrite(scope, second, "printer.example", "192.0.2.10"))
            client.removeRewrite(scope, second, "rw-123")

            val requests = List(2) { server.takeRequest() }
            assertEquals(listOf("POST", "DELETE"), requests.map { it.method })
            assertEquals(
                listOf("/profiles/office%2Fa/rewrites", "/profiles/office%2Fa/rewrites/rw-123"),
                requests.map { it.path },
            )
            assertEquals("""{"name":"printer.example","content":"192.0.2.10"}""", requests[0].body.readUtf8())
            assertEquals(0L, requests[1].bodySize)
        }

    @Test
    fun routesSettingsBooleansRetentionAndLogLocationToDocumentedPaths() =
        runTest {
            val scope = ProfileScope(second.accountId, ProfileId("office/a"))
            repeat(5) { enqueue("", 204) }

            client.updateSettingsBoolean(scope, second, ProfileSetting.LOGGING, true)
            client.updateSettingsBoolean(scope, second, ProfileSetting.OMIT_LOG_IP, true)
            client.updateSettingsBoolean(scope, second, ProfileSetting.CACHE_BOOST, true)
            client.updateSettingsBoolean(scope, second, ProfileSetting.CSAM, true)
            client.updateLogLocation(scope, second, "ch")

            val requests = List(5) { server.takeRequest() }
            assertEquals(List(5) { "PATCH" }, requests.map { it.method })
            assertEquals(
                listOf(
                    "/profiles/office%2Fa/settings/logs",
                    "/profiles/office%2Fa/settings/logs/drop",
                    "/profiles/office%2Fa/settings/performance",
                    "/profiles/office%2Fa/settings",
                    "/profiles/office%2Fa/settings/logs",
                ),
                requests.map { it.path },
            )
            assertEquals("""{"enabled":true}""", requests[0].body.readUtf8())
            assertEquals("""{"ip":true}""", requests[1].body.readUtf8())
            assertEquals("""{"cacheBoost":true}""", requests[2].body.readUtf8())
            assertEquals("""{"csam":true}""", requests[3].body.readUtf8())
            assertEquals("""{"location":"ch"}""", requests[4].body.readUtf8())
        }

    @Test
    fun readsSetupResolversAndDropsLinkedIpUpdateToken() =
        runTest {
            val scope = ProfileScope(second.accountId, ProfileId("abc123"))
            val secretToken = "synthetic-update-token-must-be-dropped"
            enqueue(
                """{"data":{"ipv4":["45.90.28.0"],"ipv6":["2a07:a8c0::"],"dnscrypt":"sdns://fixture",""" +
                    """"linkedIp":{"servers":["45.90.28.0"],"ddns":"home.example","updateToken":"$secretToken"}}}""",
            )
            val info = client.getProfileSetup(scope, second)
            assertEquals("abc123.dns.nextdns.io", info.privateDnsHostname)
            assertEquals(listOf("45.90.28.0"), info.ipv4)
            assertEquals(listOf("2a07:a8c0::"), info.ipv6)
            assertEquals("sdns://fixture", info.dnscrypt)
            assertEquals("home.example", info.linkedIpDdns)
            assertFalse(info.toString().contains(secretToken))
            assertEquals("/profiles/abc123/setup", server.takeRequest().path)
        }

    @Test
    fun readsEncodedProfileWithTheMatchingKeyAndOnlyMapsSupportedData() =
        runTest {
            val scope = ProfileScope(second.accountId, ProfileId("office/a?b"))
            enqueue(
                """
                {
                  "data": {
                    "id": "office/a?b",
                    "name": "Work",
                    "setup": {"linkedIp": {"updateToken": "synthetic-setup-token"}},
                    "security": {"dnsRebinding": false, "aiThreatDetection": true, "newlyActiveDomains": "true"},
                    "privacy": {"blocklists": [], "natives": [{"id": "synthetic-device", "unknown": true}]},
                    "parentalControl": {
                      "services": [{"id": "synthetic-service", "active": false, "recreation": true}],
                      "recreation": {"timezone": "Europe/Paris", "times": {"saturday": {"start": "09:00:00", "end": "00:00:00"}}}
                    },
                    "settings": {"logs": {"drop": {"ip": true}, "retention": 604800, "location": "eu"}},
                    "allowlist": [],
                    "denylist": [{"id": "example.test", "active": false}],
                    "rewrites": [{"id": "rw-fixture", "name": "printer.example.test", "type": "A", "content": "192.0.2.10"}]
                  }
                }
                """.trimIndent(),
            )

            val profile = client.getProfile(scope, second)
            assertEquals(scope, profile.scope)
            assertEquals(false, profile.settings[ProfileSetting.DNS_REBINDING])
            assertEquals(true, profile.settings[ProfileSetting.AI_THREATS])
            assertNull(profile.settings[ProfileSetting.NEWLY_ACTIVE])
            assertEquals(emptyList<String>(), profile.blocklists)
            assertEquals(listOf("synthetic-device"), profile.nativeProtections)
            assertNull(profile.parentalCategories)
            assertEquals(true, profile.parentalServices?.single()?.recreation)
            assertEquals(
                "00:00:00",
                profile.recreation
                    ?.times
                    ?.get(DayOfWeek.SATURDAY)
                    ?.end,
            )
            assertEquals(604800L, profile.retentionSeconds)
            assertEquals(false, profile.denylist?.single()?.active)
            assertEquals("192.0.2.10", profile.rewrites?.single()?.answer)
            assertFalse(profile.toString().contains("synthetic-setup-token"))
            val request = server.takeRequest()
            assertEquals("GET", request.method)
            assertEquals("/profiles/office%2Fa%3Fb", request.path)
            assertEquals(second.key.value, request.getHeader("X-Api-Key"))
        }

    @Test
    fun rejectsCredentialMismatchWrongReturnedProfileAndErrorEnvelopes() =
        runTest {
            val scope = ProfileScope(first.accountId, ProfileId("requested"))
            assertEquals(AccountError.PROFILE_UNAVAILABLE, detailFailure(scope, second))
            assertEquals(AccountError.PROFILE_UNAVAILABLE, detailFailure(scope.copy(profileId = ProfileId("..")), first))
            assertEquals(0, server.requestCount)
            enqueue("""{"data":{"id":"other"}}""")
            enqueue("""{"data":{"id":"requested"},"errors":[{"code":"authRequired"}]}""")
            enqueue("", 404)
            assertEquals(AccountError.API_RESPONSE, detailFailure(scope, first))
            assertEquals(AccountError.AUTHENTICATION, detailFailure(scope, first))
            assertEquals(AccountError.PROFILE_UNAVAILABLE, detailFailure(scope, first))
        }

    private suspend fun detailFailure(
        scope: ProfileScope,
        credential: AccountCredential,
    ): AccountError =
        try {
            client.getProfile(scope, credential)
            throw AssertionError("Expected a failed configuration read")
        } catch (failure: AccountFailure) {
            failure.error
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
