// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.dnscompanion.app.accounts.data.AccountsFile
import org.dnscompanion.app.accounts.data.AccountsRepository
import org.dnscompanion.app.accounts.data.AndroidAccountKeyCipher
import org.dnscompanion.app.accounts.data.NextDnsProfilesClient
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.AccountRef
import org.dnscompanion.app.accounts.domain.ApiKey
import org.dnscompanion.app.accounts.domain.ProfileId
import org.dnscompanion.app.accounts.domain.ProfileScope
import org.dnscompanion.app.accounts.ui.AccountsViewModel
import org.dnscompanion.app.ui.DnsCompanionApp
import org.dnscompanion.app.ui.DnsCompanionTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files
import java.security.KeyStore
import java.time.Instant
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class DashboardRegressionTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun allTabsAndAboutAreReachableInLandscapeAtDoubleFontScale() {
        val scenario = compose.activityRule.scenario
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        try {
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            }
            scenario.onActivity { activity ->
                val application = activity.application as DnsCompanionApplication
                val factory = viewModelFactory { initializer { AccountsViewModel(application.accounts) } }
                val accounts = ViewModelProvider(activity, factory)["landscape-test", AccountsViewModel::class.java]
                activity.setContent {
                    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                        DnsCompanionTheme(darkTheme = true) { DnsCompanionApp(accounts) }
                    }
                }
            }

            compose.onNodeWithTag("tab-home").assertIsDisplayed().assertIsSelected()
            compose.onNodeWithText(label(R.string.welcome_heading)).performScrollTo().assertIsDisplayed()
            val manageProfiles = label(R.string.dashboard_manage_profiles)
            for (tab in listOf("config", "analytics", "logs", "more")) {
                openTab(tab)
                waitForText(manageProfiles)
                compose.onNodeWithText(manageProfiles).performScrollTo().assertIsDisplayed()
            }
            compose.onNodeWithText(label(R.string.about_action)).performScrollTo().performClick()
            compose.onNodeWithText(label(R.string.about_heading)).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText(label(R.string.navigate_back)).performScrollTo().performClick()
            compose.onNodeWithTag("tab-more").assertIsDisplayed().assertIsSelected()
            openTab("home")
        } finally {
            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
        }
    }

    @Test
    fun configAnalyticsAndLogsFollowAccountAndProfileSelections() {
        val fixtures = DashboardFixtures()
        val directory = Files.createTempDirectory(compose.activity.noBackupFilesDir.toPath(), "dashboard-test").toFile()
        val alias = "dns-companion.test.${UUID.randomUUID()}"
        try {
            val store = AccountsFile(File(directory, "accounts-v1.json"), AndroidAccountKeyCipher(alias))
            fixtures.work.saveTo(store)
            fixtures.home.saveTo(store)
            val http = OkHttpClient.Builder().addInterceptor { fixtures.answer(it.request()) }.build()
            val repository = AccountsRepository(store, NextDnsProfilesClient(http = http), Dispatchers.IO)
            lateinit var accounts: AccountsViewModel
            compose.activityRule.scenario.onActivity { activity ->
                val factory = viewModelFactory { initializer { AccountsViewModel(repository) } }
                accounts = ViewModelProvider(activity, factory)["dashboard-test", AccountsViewModel::class.java]
                activity.setContent { DnsCompanionTheme { DnsCompanionApp(accounts) } }
            }

            val homeProfile = fixtures.home.profiles.single()
            val workPrimary = fixtures.work.profiles.first()
            val workSecondary = fixtures.work.profiles.last()
            waitForSelection(accounts, fixtures.home, homeProfile)
            waitForText(homeProfile.logDomain)
            compose.onNodeWithText(homeProfile.logDomain).performScrollTo().performClick()
            compose.onNodeWithText("Fixture blocklist").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("matched.example").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText(label(R.string.logs_filter_by_domain)).performScrollTo().performClick()
            compose.onNodeWithTag("tab-logs").assertIsSelected()
            assertResult("related.${homeProfile.logDomain}", listOf(workPrimary.logDomain))
            openTab("home")
            assertDashboardShows(homeProfile, fixtures.home, workPrimary, workSecondary)
            openTab("analytics")
            val allDevices = label(R.string.filter_all_devices)
            waitForText(allDevices)
            scrollTo(allDevices)
            compose.onNodeWithText(allDevices).performClick()
            compose.onNodeWithText("Fixture laptop").performClick()
            val activity = label(R.string.device_activity_title)
            scrollTo(activity)
            compose.onNodeWithText(activity).performClick()
            compose.waitUntil(timeoutMillis = 5_000) {
                compose.onAllNodesWithText("popular.example", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("popular.example", substring = true).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText(label(R.string.logs_detail_close)).performClick()
            scrollTo(label(R.string.analytics_blocked_trend))
            val spike = "blocked queries: 90"
            compose.waitUntil(timeoutMillis = 5_000) {
                compose.onAllNodes(hasContentDescription(spike, substring = true)).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription(spike, substring = true).performClick()
            compose.onNodeWithTag("tab-logs").assertIsSelected()
            assertResult("spike.${homeProfile.logDomain}", listOf(workPrimary.logDomain))
            val saveFilter = label(R.string.logs_favorite_save)
            scrollTo(saveFilter)
            compose.onNodeWithText(saveFilter).performClick()
            val reset = label(R.string.logs_reset_filters)
            scrollTo(reset)
            compose.onNodeWithText(reset).performClick()
            assertResult(homeProfile.logDomain, listOf(workPrimary.logDomain))
            val favorites = label(R.string.logs_favorites)
            scrollTo(favorites)
            compose.onNodeWithText(favorites).performClick()
            compose.onNodeWithText(label(R.string.logs_favorite_open)).performClick()
            assertResult("favorite.${homeProfile.logDomain}", listOf(workPrimary.logDomain))

            openAccountsFromLogs()
            compose.onNodeWithText(fixtures.work.label).performClick()
            waitForSelection(accounts, fixtures.work, workPrimary)
            scrollTo(workPrimary.listName)
            compose.onNodeWithText(workPrimary.listName).assertIsSelected()
            closeAccounts()
            assertDashboardShows(workPrimary, fixtures.work, homeProfile, workSecondary)

            openAccountsFromLogs()
            scrollTo(workSecondary.listName)
            compose.onNodeWithText(workSecondary.listName).performClick()
            waitForSelection(accounts, fixtures.work, workSecondary)
            compose.onNodeWithText(workSecondary.listName).assertIsSelected()
            closeAccounts()
            assertDashboardShows(workSecondary, fixtures.work, homeProfile, workPrimary)

            openAccountsFromLogs()
            compose.onNodeWithText(fixtures.home.label).performClick()
            waitForSelection(accounts, fixtures.home, homeProfile)
            scrollTo(homeProfile.listName)
            compose.onNodeWithText(homeProfile.listName).assertIsSelected()
            closeAccounts()
            assertDashboardShows(homeProfile, fixtures.home, workPrimary, workSecondary)
        } finally {
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(alias)
            directory.deleteRecursively()
        }
    }

    private fun assertDashboardShows(
        expected: ProfileFixture,
        account: AccountFixture,
        vararg others: ProfileFixture,
    ) {
        openTab("logs")
        assertResult(expected.logDomain, others.map { it.logDomain })

        openTab("config")
        assertResult(expected.configurationName, others.map { it.configurationName })
        compose.onNodeWithText(label(R.string.profiles_account, account.label)).assertIsDisplayed()

        openTab("analytics")
        assertResult(expected.analyticsLabel, others.map { it.analyticsLabel })

        openTab("logs")
        waitForText(expected.logDomain)
    }

    private fun waitForSelection(
        accounts: AccountsViewModel,
        account: AccountFixture,
        profile: ProfileFixture,
    ) {
        val expected = ProfileScope(account.id, ProfileId(profile.id))
        compose.waitUntil(timeoutMillis = 5_000) { accounts.state.value.selectedScope == expected && !accounts.state.value.busy }
    }

    private fun assertResult(
        expected: String,
        staleValues: List<String>,
    ) {
        compose.waitUntil(timeoutMillis = 5_000) { runCatching { scrollTo(expected) }.isSuccess }
        compose.onNodeWithText(expected).assertIsDisplayed()
        staleValues.forEach { compose.onNodeWithText(it).assertDoesNotExist() }
    }

    private fun openAccountsFromLogs() {
        val manage = label(R.string.dashboard_manage_profiles)
        scrollTo(manage)
        compose.onNodeWithText(manage).performClick()
    }

    private fun closeAccounts() {
        val back = label(R.string.navigate_back)
        scrollTo(back)
        compose.onNodeWithText(back).performClick()
        compose.onNodeWithTag("tab-logs").assertIsSelected()
    }

    private fun openTab(tab: String) {
        compose
            .onNodeWithTag("tab-$tab")
            .assertIsDisplayed()
            .performClick()
            .assertIsSelected()
    }

    private fun waitForText(text: String) {
        compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun scrollTo(text: String) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
    }

    private fun label(
        id: Int,
        vararg arguments: Any,
    ): String = compose.activity.getString(id, *arguments)
}

private data class ProfileFixture(
    val id: String,
    val listName: String,
    val configurationName: String,
    val analyticsLabel: String,
    val logDomain: String,
)

private data class AccountFixture(
    val id: AccountId,
    val label: String,
    val key: ApiKey,
    val profiles: List<ProfileFixture>,
) {
    fun saveTo(store: AccountsFile) {
        store.add(AccountRef(id, label, Instant.EPOCH, Instant.EPOCH, null), key)
        store.select(ProfileScope(id, ProfileId(profiles.first().id)))
    }
}

private class DashboardFixtures {
    val home =
        AccountFixture(
            AccountId("fixture-home"),
            "Home fixture account",
            ApiKey("synthetic-dashboard-home"),
            listOf(ProfileFixture("shared-id", "Home profile", "Home configuration", "Home queries", "home.example")),
        )
    val work =
        AccountFixture(
            AccountId("fixture-work"),
            "Work fixture account",
            ApiKey("synthetic-dashboard-work"),
            listOf(
                ProfileFixture("shared-id", "Work primary", "Primary configuration", "Primary queries", "primary.example"),
                ProfileFixture("second-id", "Work secondary", "Secondary configuration", "Secondary queries", "secondary.example"),
            ),
        )

    // Every request terminates here. Fixture selection uses the credential and URL, independently of the scope tags.
    private val laptopWindow = AtomicReference<Pair<String, String>?>(null)

    fun answer(request: Request): Response {
        val account = listOf(home, work).singleOrNull { it.key.value == request.header("X-Api-Key") }
        val data =
            account
                ?.takeIf { request.method == "GET" && request.url.host == "api.nextdns.io" }
                ?.let { fixtureData(request, it) }
        val body =
            when {
                data == null -> """{"errors":[{"code":"unknownFixture"}]}"""
                request.url.pathSegments.last() == "status;series" -> data
                else -> """{"data":$data}"""
            }
        return Response
            .Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(if (data == null) 400 else 200)
            .message(if (data == null) "Unknown fixture request" else "OK")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
    }

    private fun fixtureData(
        request: Request,
        account: AccountFixture,
    ): String? {
        val path = request.url.pathSegments
        if (path.firstOrNull() != "profiles") return null
        if (path.size == 1) {
            return account.profiles.joinToString(prefix = "[", postfix = "]") {
                """{"id":"${it.id}","name":"${it.listName}","role":"viewer"}"""
            }
        }
        val profile = account.profiles.singleOrNull { it.id == path[1] } ?: return null
        return when (path.drop(2)) {
            emptyList<String>() -> """{"id":"${profile.id}","name":"${profile.configurationName}"}"""
            listOf("analytics", "status") -> """[{"id":"default","name":"${profile.analyticsLabel}","queries":42}]"""
            listOf("analytics", "devices") -> """[{"id":"fixture-laptop","name":"Fixture laptop","queries":90}]"""
            listOf("analytics", "domains") -> {
                if (request.url.queryParameter("device") != "fixture-laptop") return "[]"
                """[{"domain":"popular.example","queries":90}]"""
            }
            listOf("analytics", "status;series") -> {
                val from = request.url.queryParameter("from") ?: return null
                val interval = request.url.queryParameter("interval")?.toLongOrNull() ?: return null
                val laptop = request.url.queryParameter("device") == "fixture-laptop"
                if (laptop) laptopWindow.set(from to Instant.parse(from).plusSeconds(interval).toString())
                val count = if (laptop) 90 else 12
                """{"data":[{"status":"blocked","queries":[$count]}],"meta":{"series":{"times":["$from"],"interval":$interval}}}"""
            }
            listOf("logs") -> {
                val status = request.url.queryParameter("status")
                val search = request.url.queryParameter("search")
                if (search != null && (search != profile.logDomain || status != "blocked")) return "[]"
                val from = request.url.queryParameter("from")
                val domain =
                    when {
                        from != null -> {
                            val window = from to request.url.queryParameter("to")
                            if (window != laptopWindow.get() || request.url.queryParameter("device") != "fixture-laptop" ||
                                request.url.queryParameter("raw") != "true" || status != "blocked"
                            ) {
                                return "[]"
                            }
                            "spike.${profile.logDomain}"
                        }
                        search != null -> "related.${profile.logDomain}"
                        status == "blocked" && request.url.queryParameter("device") == "fixture-laptop" -> "favorite.${profile.logDomain}"
                        else -> profile.logDomain
                    }
                """
                [{
                    "timestamp":"2026-01-01T00:00:00Z",
                    "domain":"$domain",
                    "status":"${status ?: "default"}",
                    "matched":"matched.example",
                    "reasons":[{"id":"fixture","name":"Fixture blocklist"}]
                }]
                """.trimIndent()
            }
            else -> null
        }
    }
}
