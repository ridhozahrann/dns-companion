// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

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
}
