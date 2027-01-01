// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app

import android.graphics.Bitmap
import android.os.Environment
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.flow
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.AnalyticsDimension
import org.dnscompanion.app.accounts.domain.AnalyticsEntry
import org.dnscompanion.app.accounts.domain.AnalyticsPage
import org.dnscompanion.app.accounts.domain.LogEntry
import org.dnscompanion.app.accounts.domain.LogPage
import org.dnscompanion.app.accounts.domain.ProfileConfiguration
import org.dnscompanion.app.accounts.domain.ProfileDetails
import org.dnscompanion.app.accounts.domain.ProfileGroup
import org.dnscompanion.app.accounts.domain.ProfileId
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.ProfileRole
import org.dnscompanion.app.accounts.domain.ProfileScope
import org.dnscompanion.app.accounts.domain.ProfileSetting
import org.dnscompanion.app.accounts.ui.ProfileDetailsScreen
import org.dnscompanion.app.accounts.ui.ProfileDetailsState
import org.dnscompanion.app.ui.DnsCompanionTheme
import org.dnscompanion.app.ui.LogsTab
import org.dnscompanion.app.ui.QuickOverviewCard
import org.dnscompanion.app.ui.RecentlyBlockedCard
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class ScreenshotGalleryTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun captureCoreScreensForReview() {
        // 1. Welcome hero (light)
        compose.onNodeWithText(compose.activity.getString(R.string.welcome_heading)).assertIsDisplayed()
        saveScreenshot("01_welcome_light.png")

        // 2. Home overview + recently blocked (AMOLED dark)
        val profile =
            ProfileRef(
                ProfileScope(AccountId("gallery-account"), ProfileId("gallery-home")),
                "Home Wi-Fi",
                ProfileRole.OWNER,
            )
        val analyticsEntries =
            listOf(
                AnalyticsEntry("blocked", "Blocked", 1840L),
                AnalyticsEntry("allowed", "Allowed", 4210L),
                AnalyticsEntry("default", "Default", 950L),
            )
        val blockedEntries =
            listOf(
                LogEntry(
                    timestamp = "2026-12-31T10:12:00Z",
                    domain = "telemetry.ads.example",
                    root = "example",
                    status = "blocked",
                    protocol = "DNS-over-TLS",
                    encrypted = true,
                    clientIp = "192.0.2.12",
                    deviceName = "Pixel 9",
                    deviceId = "dev-1",
                    reasons = listOf("blocklist-fixture"),
                    reasonNames = mapOf("blocklist-fixture" to "Example blocklist"),
                    matchedDomain = "tracking.example",
                ),
                LogEntry(
                    timestamp = "2026-12-31T10:10:00Z",
                    domain = "metrics.tracker.example",
                    root = "example",
                    status = "blocked",
                    protocol = "DNS-over-HTTPS",
                    encrypted = true,
                    clientIp = "192.0.2.14",
                    deviceName = "Tablet",
                    deviceId = "dev-2",
                    reasons = listOf("Threat intelligence feeds"),
                ),
            )
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme(darkTheme = true, dynamicColor = false, amoledBlack = true) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        QuickOverviewCard(
                            profile = profile,
                            readAnalytics = { _, _ -> AnalyticsPage(AnalyticsDimension.STATUS, analyticsEntries, null) },
                            onViewAnalytics = {},
                        )
                        RecentlyBlockedCard(
                            profile = profile,
                            readRecentBlocked = { _, _ -> LogPage(blockedEntries, null, null) },
                            onAllowDomain = null,
                            onViewAllBlocked = {},
                        )
                    }
                }
            }
        }
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("telemetry.ads.example").fetchSemanticsNodes().isNotEmpty()
        }
        compose.mainClock.advanceTimeBy(700L)
        saveScreenshot("02_home_amoled.png")

        // 3. Config hub (light)
        val config =
            ProfileConfiguration(
                scope = profile.scope,
                name = "Home Wi-Fi",
                availableGroups = setOf(ProfileGroup.SECURITY, ProfileGroup.PRIVACY, ProfileGroup.PARENTAL, ProfileGroup.SETTINGS),
                settings =
                    mapOf(
                        ProfileSetting.THREAT_FEEDS to true,
                        ProfileSetting.CRYPTOJACKING to true,
                        ProfileSetting.DISGUISED_TRACKERS to true,
                        ProfileSetting.LOGGING to true,
                    ),
                blocklists = listOf("oisd", "hagezi-pro"),
                nativeProtections = listOf("windows"),
            )
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme(darkTheme = false, dynamicColor = false) {
                    ProfileDetailsScreen(
                        profile = profile,
                        accountLabel = "Personal",
                        state = ProfileDetailsState.Ready(ProfileDetails(config, Instant.EPOCH)),
                        onRefresh = {},
                        onSelectProfile = {},
                    )
                }
            }
        }
        compose.onNodeWithText(compose.activity.getString(R.string.config_security)).assertIsDisplayed()
        saveScreenshot("03_config_hub_light.png")

        // 4. Logs detail sheet with block reason hint (dark)
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme(darkTheme = true, dynamicColor = false) {
                    Surface {
                        LogsTab(
                            profile = profile,
                            accountLabel = "Personal",
                            onSelectProfile = {},
                            onWriteInProgress = {},
                            read = { LogPage(blockedEntries, null, null) },
                            stream = { flow {} },
                            downloadCsv = { "" },
                            clear = {},
                            onOpenConfigCategory = {},
                        )
                    }
                }
            }
        }
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("telemetry.ads.example").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("telemetry.ads.example").performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.logs_detail_title)).assertIsDisplayed()
        saveScreenshot("04_logs_detail_dark.png", includeModal = true)
    }

    private fun saveScreenshot(
        filename: String,
        includeModal: Boolean = false,
    ) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val output =
            InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let(::File)
                ?: checkNotNull(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES))
        val dir = File(output, "screenshots")
        check(dir.isDirectory || dir.mkdirs()) { "Could not create screenshot output directory" }
        val file = File(dir, filename)
        compose.waitForIdle()
        val bitmap =
            if (includeModal) {
                checkNotNull(instrumentation.uiAutomation.takeScreenshot()) { "Could not capture the detail sheet" }
            } else {
                compose
                    .onAllNodes(isRoot())
                    .onLast()
                    .captureToImage()
                    .asAndroidBitmap()
            }
        FileOutputStream(file).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
    }
}
