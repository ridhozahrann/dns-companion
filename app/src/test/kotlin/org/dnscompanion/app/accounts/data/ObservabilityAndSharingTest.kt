// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.data

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.AnalyticsDimension
import org.dnscompanion.app.accounts.domain.AnalyticsQuery
import org.dnscompanion.app.accounts.domain.ApiKey
import org.dnscompanion.app.accounts.domain.LiveLogBuffer
import org.dnscompanion.app.accounts.domain.LogEntry
import org.dnscompanion.app.accounts.domain.LogsQuery
import org.dnscompanion.app.accounts.domain.MAX_LIVE_LOG_BUFFER
import org.dnscompanion.app.accounts.domain.MemberValidator
import org.dnscompanion.app.accounts.domain.ProfileId
import org.dnscompanion.app.accounts.domain.ProfileRole
import org.dnscompanion.app.accounts.domain.ProfileScope
import org.dnscompanion.app.accounts.domain.SharedRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class ObservabilityAndSharingTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val downloadServer = MockWebServer()

    private val credential = AccountCredential(AccountId("acct-1"), ApiKey("synthetic-key-obs"))
    private val scope = ProfileScope(credential.accountId, ProfileId("prof-1"))
    private val client by lazy {
        NextDnsProfilesClient(
            server.url("/profiles"),
            Clock.fixed(Instant.parse("2026-12-31T00:00:00Z"), ZoneOffset.UTC),
        )
    }

    @Test
    fun analyticsPreservesNullVersusZeroAndCursor() =
        runTest {
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """{"data":[{"status":"allowed","queries":0},{"status":"blocked"}],""" +
                            """"meta":{"pagination":{"cursor":"next-1"}}}""",
                    ),
            )
            val page = client.getAnalytics(scope, credential, AnalyticsQuery(AnalyticsDimension.STATUS, "-24h"))
            assertEquals(0L, page.entries[0].queries)
            assertNull(page.entries[1].queries)
            assertEquals("next-1", page.nextCursor)
            val request = server.takeRequest()
            assertEquals("/profiles/prof-1/analytics/status?from=-24h", request.path)
        }

    @Test
    fun logsRespectOmittedFieldsAndBufferPreservesDistinctEntries() =
        runTest {
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """{"data":[{"timestamp":"2026-12-31T00:00:00Z","status":"blocked"}],""" +
                            """"meta":{"pagination":{"cursor":null},"stream":{"id":"stream-abc"}}}""",
                    ),
            )
            val page = client.getLogs(scope, credential, LogsQuery(limit = 50))
            assertEquals(1, page.entries.size)
            assertNull(page.entries[0].domain)
            assertNull(page.entries[0].clientIp)
            assertEquals("stream-abc", page.streamId)
            assertNull(page.nextCursor)

            var buffer = emptyList<LogEntry>()
            val e1 = LogEntry("2026-12-31T00:00:00.001Z", "a.example", null, "allowed", null, null, null, null, null)
            val e2 = LogEntry("2026-12-31T00:00:00.001Z", "b.example", null, "blocked", null, null, null, null, null)
            buffer = LiveLogBuffer.append(buffer, e1, MAX_LIVE_LOG_BUFFER)
            buffer = LiveLogBuffer.append(buffer, e2, MAX_LIVE_LOG_BUFFER)
            assertEquals(2, buffer.size)

            var capped = emptyList<LogEntry>()
            repeat(5) { idx ->
                capped =
                    LiveLogBuffer.append(
                        capped,
                        LogEntry("t$idx", "d$idx.example", null, "allowed", null, null, null, null, null),
                        maxSize = 3,
                    )
            }
            assertEquals(3, capped.size)
            assertEquals("d4.example", capped.last().domain)
        }

    @Test
    fun csvDownloadUsesUnauthenticatedClientWithoutForwardingApiKey() =
        runTest {
            val csvUrl = downloadServer.url("/export.csv").toString()
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":{"url":"$csvUrl"}}"""))
            downloadServer.enqueue(MockResponse().setResponseCode(200).setBody("timestamp,domain\n2026-12-31,example.com\n"))

            val csv = client.downloadLogsCsv(scope, credential)
            assertTrue(csv.contains("example.com"))
            assertEquals(credential.key.value, server.takeRequest().getHeader("X-Api-Key"))
            assertNull(downloadServer.takeRequest().getHeader("X-Api-Key"))
        }

    @Test
    fun readBoundedUtf8AcceptsSmallStreamsAndRejectsOversizedStreams() {
        val ok =
            org.dnscompanion.app.accounts.ui
                .readBoundedUtf8("hello".byteInputStream(), 5)
        assertEquals("hello", ok)
        val failure =
            try {
                org.dnscompanion.app.accounts.ui
                    .readBoundedUtf8("hello!".byteInputStream(), 5)
                null
            } catch (e: AccountFailure) {
                e.error
            }
        assertEquals(AccountError.API_RESPONSE, failure)
    }

    @Test
    fun sharingEncodesMemberEmailAndMapsRoles() =
        runTest {
            val email = "user+tag@example.com"
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody("""{"data":[{"email":"$email","role":"viewer","pending":true}]}"""),
            )
            server.enqueue(MockResponse().setResponseCode(204))
            server.enqueue(MockResponse().setResponseCode(204))
            server.enqueue(MockResponse().setResponseCode(204))

            val members = client.listMembers(scope, credential)
            assertEquals(email, members.single().email)
            assertEquals(ProfileRole.VIEWER, members.single().role)
            assertTrue(members.single().pending)

            client.inviteMember(scope, credential, email, SharedRole.VIEWER)
            client.updateMemberRole(scope, credential, email, SharedRole.EDITOR)
            client.revokeMember(scope, credential, email)

            val requests = List(4) { server.takeRequest() }
            assertEquals(listOf("GET", "POST", "PATCH", "DELETE"), requests.map { it.method })
            assertEquals("/profiles/prof-1/access/user%2Btag%40example.com", requests[2].path)
            assertEquals("/profiles/prof-1/access/user%2Btag%40example.com", requests[3].path)
            assertEquals("""{"email":"user+tag@example.com","role":"viewer"}""", requests[1].body.readUtf8())
            assertEquals("""{"role":"editor"}""", requests[2].body.readUtf8())

            val badEmailError =
                try {
                    MemberValidator.validateEmail("not-an-email")
                    throw AssertionError("Expected rejection")
                } catch (failure: AccountFailure) {
                    failure.error
                }
            assertEquals(AccountError.PROFILE_WRITE_REJECTED, badEmailError)
        }
}
