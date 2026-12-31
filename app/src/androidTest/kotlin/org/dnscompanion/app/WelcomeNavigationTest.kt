// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.dnscompanion.app.accounts.domain.AccountId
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class WelcomeNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun opensAboutAndReturnsToWelcome() {
        compose.onNodeWithText(compose.activity.getString(R.string.welcome_heading)).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.about_action)).performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.about_heading)).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.navigate_back)).performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.welcome_heading)).assertIsDisplayed()
    }

    @Test
    fun opensAndCancelsAddAccountForm() {
        compose.onNodeWithText(compose.activity.getString(R.string.add_account)).performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.api_key)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.cancel)).performScrollTo().performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.welcome_heading)).assertIsDisplayed()
    }

    @Test
    fun viewerCanExpandConfigurationAndReadASetting() {
        val scope = ProfileScope(AccountId("synthetic-account"), ProfileId("synthetic-profile"))
        val configuration =
            ProfileConfiguration(
                scope = scope,
                name = "Fresh profile name",
                availableGroups = setOf(ProfileGroup.SECURITY),
                settings = mapOf(ProfileSetting.THREAT_FEEDS to true),
            )
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    ProfileDetailsScreen(
                        profile = ProfileRef(scope, "Previous profile name", ProfileRole.VIEWER),
                        accountLabel = "Synthetic account",
                        state = ProfileDetailsState.Ready(ProfileDetails(configuration, Instant.EPOCH)),
                        onRefresh = {},
                        onBack = {},
                    )
                }
            }
        }

        compose.onNodeWithText("Fresh profile name").assertIsDisplayed()
        val security = compose.activity.getString(R.string.config_security)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(security))
        compose.onNodeWithText(security).performClick()
        val setting = compose.activity.getString(R.string.config_threat_feeds)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(setting))
        compose.onNodeWithText(setting).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.config_enabled)).assertIsDisplayed()
        compose.onAllNodes(isToggleable()).assertCountEquals(0)
    }
}
