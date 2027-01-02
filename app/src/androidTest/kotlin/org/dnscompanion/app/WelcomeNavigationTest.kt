// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app

import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.AccountRef
import org.dnscompanion.app.accounts.domain.CatalogEntry
import org.dnscompanion.app.accounts.domain.CuratedPresets
import org.dnscompanion.app.accounts.domain.DomainListKind
import org.dnscompanion.app.accounts.domain.LogEntry
import org.dnscompanion.app.accounts.domain.LogPage
import org.dnscompanion.app.accounts.domain.PresetPlanner
import org.dnscompanion.app.accounts.domain.PrivacyCatalogKind
import org.dnscompanion.app.accounts.domain.ProfileAction
import org.dnscompanion.app.accounts.domain.ProfileConfiguration
import org.dnscompanion.app.accounts.domain.ProfileDetails
import org.dnscompanion.app.accounts.domain.ProfileEdit
import org.dnscompanion.app.accounts.domain.ProfileEditReview
import org.dnscompanion.app.accounts.domain.ProfileGroup
import org.dnscompanion.app.accounts.domain.ProfileId
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.ProfileRewrite
import org.dnscompanion.app.accounts.domain.ProfileRole
import org.dnscompanion.app.accounts.domain.ProfileRule
import org.dnscompanion.app.accounts.domain.ProfileScope
import org.dnscompanion.app.accounts.domain.ProfileSetting
import org.dnscompanion.app.accounts.domain.ProfileSetupInfo
import org.dnscompanion.app.accounts.domain.RecreationSchedule
import org.dnscompanion.app.accounts.domain.compareConfigurations
import org.dnscompanion.app.accounts.ui.CatalogState
import org.dnscompanion.app.accounts.ui.ClearLogsDialog
import org.dnscompanion.app.accounts.ui.CompareProfilesDialog
import org.dnscompanion.app.accounts.ui.LogLocationDialog
import org.dnscompanion.app.accounts.ui.PresetsDialog
import org.dnscompanion.app.accounts.ui.ProfileActionDialog
import org.dnscompanion.app.accounts.ui.ProfileDetailsScreen
import org.dnscompanion.app.accounts.ui.ProfileDetailsState
import org.dnscompanion.app.accounts.ui.ProfileDialog
import org.dnscompanion.app.accounts.ui.ProfileSetupScreen
import org.dnscompanion.app.accounts.ui.ProfileSetupState
import org.dnscompanion.app.accounts.ui.RecreationScheduleDialog
import org.dnscompanion.app.accounts.ui.RemoveAccountDialog
import org.dnscompanion.app.accounts.ui.ReplaceDomainListDialog
import org.dnscompanion.app.accounts.ui.RewriteDialog
import org.dnscompanion.app.accounts.ui.SettingUpdateOutcome
import org.dnscompanion.app.accounts.ui.SharingDialog
import org.dnscompanion.app.ui.DnsCompanionTheme
import org.dnscompanion.app.ui.LogsTab
import org.dnscompanion.app.ui.QuickOverviewCard
import org.dnscompanion.app.ui.RecentlyBlockedCard
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class WelcomeNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun leavingRequiresACompletedReviewAndAnExplicitConfirmation() {
        val accountId = AccountId("synthetic-review-account")
        val scope = ProfileScope(accountId, ProfileId("synthetic-shared-profile"))
        val profile = ProfileRef(scope, "Shared fixture", ProfileRole.VIEWER)
        val initial = ProfileDialog(ProfileAction.LEAVE, accountId, "Local fixture", profile)
        val dialog = mutableStateOf(initial)
        var confirmations = 0
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    ProfileActionDialog(
                        dialog = dialog.value,
                        busy = false,
                        onSaveName = {},
                        onConfirmRemoval = { confirmations++ },
                        onClose = {},
                    )
                }
            }
        }
        val confirm = compose.activity.getString(R.string.confirm_leave_profile)
        compose.onNodeWithText(confirm).assertDoesNotExist()
        compose.runOnIdle {
            val review =
                ProfileEditReview(
                    ProfileEdit.Remove(scope, leave = true),
                    "Local fixture",
                    profile,
                    ProfileConfiguration(scope, "Shared fixture"),
                )
            dialog.value = initial.copy(review = review)
        }
        compose.onNodeWithText(compose.activity.getString(R.string.leave_profile_consequence)).assertIsDisplayed()
        compose.onNodeWithText(confirm).performClick()
        compose.runOnIdle { assertEquals(1, confirmations) }
    }

    @Test
    fun removingAccountShowsLocalOnlyConsequenceAndRequiresConfirmation() {
        val account = AccountRef(AccountId("synthetic-local-account"), "Home fixture", Instant.EPOCH, Instant.EPOCH, null)
        var confirmations = 0
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    RemoveAccountDialog(
                        account = account,
                        busy = false,
                        onConfirm = { confirmations++ },
                        onDismiss = {},
                    )
                }
            }
        }
        compose.onNodeWithText(compose.activity.getString(R.string.remove_account_consequence)).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.confirm_remove_account)).performClick()
        compose.runOnIdle { assertEquals(1, confirmations) }
    }

    @Test
    fun opensAboutAndReturnsToWelcome() {
        compose.onNodeWithText(compose.activity.getString(R.string.welcome_heading)).assertIsDisplayed()
        compose.onNodeWithTag("tab-more").performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.about_action)).performScrollTo().performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.about_heading)).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.navigate_back)).performClick()
        compose.onNodeWithTag("tab-more").assertIsSelected()
        compose.onNodeWithTag("tab-home").performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.welcome_heading)).assertIsDisplayed()
    }

    @Test
    fun dashboardTabsShowProfilePromptsAndReturnHomeWithBack() {
        compose.onNodeWithTag("tab-home").assertIsSelected()
        val manageProfiles = compose.activity.getString(R.string.dashboard_manage_profiles)
        for (tab in listOf("config", "analytics", "logs", "more")) {
            compose.onNodeWithTag("tab-$tab").performClick().assertIsSelected()
            compose.onNodeWithText(manageProfiles).assertIsDisplayed()
        }
        compose.onNodeWithTag("tab-logs").performClick().assertIsSelected()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag("tab-home").assertIsSelected()
    }

    @Test
    fun liveLogsStopWhenTheirPageLeavesComposition() {
        val profile =
            ProfileRef(
                ProfileScope(AccountId("fixture-account"), ProfileId("fixture-logs")),
                "Log fixture",
                ProfileRole.VIEWER,
            )
        val visible = mutableStateOf(true)
        val started = CompletableDeferred<Unit>()
        val stopped = CompletableDeferred<Unit>()
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    if (visible.value) {
                        LogsTab(
                            profile = profile,
                            accountLabel = "Fixture account",
                            onSelectProfile = {},
                            onWriteInProgress = {},
                            read = { LogPage(emptyList(), null, null) },
                            stream = {
                                flow {
                                    started.complete(Unit)
                                    try {
                                        awaitCancellation()
                                    } finally {
                                        stopped.complete(Unit)
                                    }
                                }
                            },
                            downloadCsv = { "" },
                            clear = {},
                        )
                    }
                }
            }
        }
        val startLive = compose.activity.getString(R.string.logs_live_start)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(startLive))
        compose.onNodeWithText(startLive).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { started.isCompleted }
        compose.runOnIdle { visible.value = false }
        compose.waitUntil(timeoutMillis = 5_000) { stopped.isCompleted }
    }

    @Test
    fun opensAndCancelsAddAccountForm() {
        val addAccount = compose.activity.getString(R.string.add_account)
        val apiKey = compose.activity.getString(R.string.api_key)
        val cancel = compose.activity.getString(R.string.cancel)
        val welcome = compose.activity.getString(R.string.welcome_heading)
        compose.onNodeWithText(addAccount).performScrollTo().performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText(apiKey).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(apiKey).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(cancel).performScrollTo().performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText(welcome).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(welcome).performScrollTo().assertIsDisplayed()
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

    @Test
    fun ownerCanToggleSecuritySettingInProfileDetails() {
        val scope = ProfileScope(AccountId("synthetic-account"), ProfileId("synthetic-profile"))
        val configuration =
            ProfileConfiguration(
                scope = scope,
                name = "Owner fixture",
                availableGroups = setOf(ProfileGroup.SECURITY),
                settings = mapOf(ProfileSetting.THREAT_FEEDS to true),
            )
        val toggled = mutableListOf<Pair<ProfileSetting, Boolean>>()
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    ProfileDetailsScreen(
                        profile = ProfileRef(scope, "Owner fixture", ProfileRole.OWNER),
                        accountLabel = "Synthetic account",
                        state = ProfileDetailsState.Ready(ProfileDetails(configuration, Instant.EPOCH)),
                        onRefresh = {},
                        onBack = {},
                        onToggleSecurity = { setting, enabled -> toggled += setting to enabled },
                    )
                }
            }
        }

        val security = compose.activity.getString(R.string.config_security)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(security))
        compose.onNodeWithText(security).performClick()
        val setting = compose.activity.getString(R.string.config_threat_feeds)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(setting))
        compose.onNode(isToggleable()).performClick()
        compose.runOnIdle { assertEquals(listOf(ProfileSetting.THREAT_FEEDS to false), toggled) }
    }

    @Test
    fun privacyDisplaysUnknownCatalogIdSafelyAndAllowsOwnerRemoval() {
        val scope = ProfileScope(AccountId("synthetic-account"), ProfileId("synthetic-profile"))
        val configuration =
            ProfileConfiguration(
                scope = scope,
                name = "Owner fixture",
                availableGroups = setOf(ProfileGroup.PRIVACY),
                blocklists = listOf("custom-unknown-id"),
            )
        val removed = mutableListOf<Pair<PrivacyCatalogKind, String>>()
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    ProfileDetailsScreen(
                        profile = ProfileRef(scope, "Owner fixture", ProfileRole.OWNER),
                        accountLabel = "Synthetic account",
                        state = ProfileDetailsState.Ready(ProfileDetails(configuration, Instant.EPOCH)),
                        onRefresh = {},
                        onBack = {},
                        blocklistCatalog = CatalogState.Ready(listOf(CatalogEntry("oisd", "OISD"))),
                        onRemovePrivacyItem = { kind, entryId -> removed += kind to entryId },
                    )
                }
            }
        }

        val privacy = compose.activity.getString(R.string.config_privacy)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(privacy))
        compose.onNodeWithText(privacy).performClick()
        val unknownNotice = compose.activity.getString(R.string.config_privacy_unknown_entry)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("custom-unknown-id"))
        compose.onNodeWithText("custom-unknown-id").assertIsDisplayed()
        compose.onNodeWithText(unknownNotice).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.config_privacy_remove)).performClick()
        compose.runOnIdle { assertEquals(listOf(PrivacyCatalogKind.BLOCKLISTS to "custom-unknown-id"), removed) }
    }

    @Test
    fun recreationScheduleDialogShowsClearWarningAndRequiresConfirmation() {
        val confirmed = mutableListOf<RecreationSchedule>()
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    RecreationScheduleDialog(
                        initial = RecreationSchedule("UTC", emptyMap()),
                        busy = false,
                        onConfirm = { confirmed += it },
                        onDismiss = {},
                    )
                }
            }
        }

        val warning = compose.activity.getString(R.string.config_recreation_clear_warning)
        compose.onNodeWithText(warning).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.config_recreation_confirm_clear)).performClick()
        compose.runOnIdle {
            assertEquals(listOf(RecreationSchedule("UTC", emptyMap())), confirmed)
        }
    }

    @Test
    fun replaceDomainListDialogShowsClearWarningAndRequiresConfirmation() {
        val replaced = mutableListOf<List<ProfileRule>>()
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    ReplaceDomainListDialog(
                        kind = DomainListKind.DENYLIST,
                        current = listOf(ProfileRule("existing.example", true)),
                        busy = false,
                        onConfirm = { replaced += it },
                        onDismiss = {},
                    )
                }
            }
        }

        compose.onNodeWithText(compose.activity.getString(R.string.config_domain_mode_replace)).performClick()
        val warning = compose.activity.getString(R.string.config_domain_clear_warning)
        compose.onNodeWithText(warning).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.config_domain_confirm_clear)).performClick()
        compose.runOnIdle {
            assertEquals(listOf(emptyList<ProfileRule>()), replaced)
        }
    }

    @Test
    fun rewriteEditDialogExplainsNonAtomicReplacement() {
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    RewriteDialog(
                        existing = listOf(ProfileRewrite("printer.example", "A", "192.0.2.10", id = "rw-1")),
                        editing = ProfileRewrite("printer.example", "A", "192.0.2.10", id = "rw-1"),
                        busy = false,
                        onConfirm = { _, _ -> },
                        onDismiss = {},
                    )
                }
            }
        }

        compose.onNodeWithText(compose.activity.getString(R.string.config_rewrite_non_atomic)).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.config_rewrite_confirm_edit)).assertIsDisplayed()
    }

    @Test
    fun logLocationDialogShowsHistoryWarningAndRequiresConfirmation() {
        val selected = mutableListOf<String>()
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    LogLocationDialog(
                        currentLocation = "us",
                        busy = false,
                        onConfirm = { selected += it },
                        onDismiss = {},
                    )
                }
            }
        }

        compose.onNodeWithText(compose.activity.getString(R.string.config_location_warning)).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.config_location_ch)).performScrollTo().performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.config_location_confirm)).performClick()
        compose.runOnIdle { assertEquals(listOf("ch"), selected) }
    }

    @Test
    fun profileSetupScreenDisplaysPrivateDnsHostnameAndManualDisclaimer() {
        val scope = ProfileScope(AccountId("synthetic-account"), ProfileId("abc123"))
        val info =
            ProfileSetupInfo(
                scope = scope,
                privateDnsHostname = "abc123.dns.nextdns.io",
                ipv4 = listOf("45.90.28.0"),
            )
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    ProfileSetupScreen(
                        profile = ProfileRef(scope, "Setup fixture", ProfileRole.OWNER),
                        accountLabel = "Synthetic account",
                        state = ProfileSetupState.Ready(info),
                        onRefresh = {},
                        onBack = {},
                    )
                }
            }
        }

        compose.onNodeWithText("abc123.dns.nextdns.io").assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.setup_manual_disclaimer)).assertIsDisplayed()
        compose.onNodeWithText("45.90.28.0").assertDoesNotExist()
        compose.onNodeWithText(compose.activity.getString(R.string.setup_check_status)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.setup_advanced_show)).performScrollTo().performClick()
        compose.onNodeWithText("45.90.28.0").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun compareProfilesDialogShowsChangedOnlyToggleAndDiffSummary() {
        val left =
            ProfileConfiguration(
                scope = ProfileScope(AccountId("a"), ProfileId("p1")),
                name = "Home",
                settings = mapOf(ProfileSetting.THREAT_FEEDS to true),
            )
        val right =
            ProfileConfiguration(
                scope = ProfileScope(AccountId("a"), ProfileId("p2")),
                name = "Work",
                settings = mapOf(ProfileSetting.THREAT_FEEDS to false),
            )
        val comparison = compareConfigurations(left, right)
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    CompareProfilesDialog(
                        candidates = listOf(ProfileRef(right.scope, "Work", ProfileRole.OWNER)),
                        comparison = comparison,
                        error = null,
                        onSelectCandidate = {},
                        onDismiss = {},
                    )
                }
            }
        }

        compose.onNodeWithText(compose.activity.getString(R.string.compare_changed_only)).assertIsDisplayed()
        compose.onNode(isToggleable()).assertIsDisplayed()
    }

    @Test
    fun presetsDialogShowsCuratedPresetsAndSkippedReasons() {
        val presets = CuratedPresets.all()
        val config = ProfileConfiguration(ProfileScope(AccountId("a"), ProfileId("p1")), "Home")
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    PresetsDialog(
                        presets = presets,
                        canEdit = true,
                        busy = false,
                        outcome = null,
                        onPreview = { PresetPlanner.preview(it, config) },
                        onExportJson = { "{}" },
                        onImportJson = { error("Not exercised") },
                        onApply = { _, _ -> },
                        onDismiss = {},
                    )
                }
            }
        }

        compose.onNodeWithText(presets.first().title).assertIsDisplayed()
        val previewLabel = compose.activity.getString(R.string.snapshots_restore_preview)
        compose.onAllNodesWithText(previewLabel)[0].performClick()
        compose
            .onNodeWithText(compose.activity.getString(R.string.presets_skipped_heading, 1))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun clearLogsDialogShowsIrreversibleWarningAndRequiresConfirmation() {
        var cleared = 0
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    ClearLogsDialog(
                        busy = false,
                        onConfirm = { cleared++ },
                        onDismiss = {},
                    )
                }
            }
        }

        compose.onNodeWithText(compose.activity.getString(R.string.logs_clear_warning)).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.logs_clear_confirm)).performClick()
        compose.runOnIdle { assertEquals(1, cleared) }
    }

    @Test
    fun sharingDialogShowsOwnerOnlyNoticeForNonOwners() {
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    SharingDialog(
                        role = ProfileRole.EDITOR,
                        members = emptyList(),
                        busy = false,
                        error = null,
                        onInvite = { _, _ -> },
                        onUpdateRole = { _, _ -> },
                        onRevoke = {},
                        onDismiss = {},
                    )
                }
            }
        }

        compose.onNodeWithText(compose.activity.getString(R.string.sharing_owner_only)).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.sharing_invite)).assertDoesNotExist()
    }

    @Test
    fun darkThemeWithLargeFontRendersProfileDetailsAndSetup() {
        val scope = ProfileScope(AccountId("synthetic-a11y"), ProfileId("a11y-1"))
        val configuration =
            ProfileConfiguration(
                scope = scope,
                name = "Large Font Fixture",
                availableGroups = setOf(ProfileGroup.SECURITY),
                settings = mapOf(ProfileSetting.THREAT_FEEDS to true),
            )
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 2.0f)) {
                    DnsCompanionTheme(darkTheme = true) {
                        ProfileDetailsScreen(
                            profile = ProfileRef(scope, "Large Font Fixture", ProfileRole.VIEWER),
                            accountLabel = "Synthetic account",
                            state = ProfileDetailsState.Ready(ProfileDetails(configuration, Instant.EPOCH)),
                            onRefresh = {},
                            onBack = {},
                        )
                    }
                }
            }
        }

        compose.onNodeWithText(compose.activity.getString(R.string.open_profile_details)).assertIsDisplayed()
        compose.onNodeWithText("Large Font Fixture").assertIsDisplayed()
        val security = compose.activity.getString(R.string.config_security)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(security))
        compose.onNodeWithText(security).assertIsDisplayed()
    }

    @Test
    fun configCategoryDetailReturnsToHubWithBackButton() {
        val scope = ProfileScope(AccountId("synthetic-hub"), ProfileId("hub-1"))
        val configuration =
            ProfileConfiguration(
                scope = scope,
                name = "Hub Fixture",
                availableGroups = setOf(ProfileGroup.SECURITY),
                settings = mapOf(ProfileSetting.THREAT_FEEDS to true),
            )
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    ProfileDetailsScreen(
                        profile = ProfileRef(scope, "Hub Fixture", ProfileRole.VIEWER),
                        accountLabel = "Synthetic account",
                        state = ProfileDetailsState.Ready(ProfileDetails(configuration, Instant.EPOCH)),
                        onRefresh = {},
                    )
                }
            }
        }
        val security = compose.activity.getString(R.string.config_security)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(security))
        compose.onNodeWithText(security).performClick()
        val backToHub = compose.activity.getString(R.string.config_categories_back)
        compose.onNodeWithText(backToHub).assertIsDisplayed().performClick()
        compose.onNodeWithText("Hub Fixture").assertIsDisplayed()
    }

    @Test
    fun logsEntryOpensDetailSheetAndClosesCleanly() {
        val profile =
            ProfileRef(
                ProfileScope(AccountId("fixture-account"), ProfileId("fixture-detail")),
                "Detail fixture",
                ProfileRole.VIEWER,
            )
        val entry =
            LogEntry(
                timestamp = "2026-12-31T09:15:00Z",
                domain = "detail.example",
                root = "example",
                status = "blocked",
                protocol = "DNS-over-HTTPS",
                encrypted = true,
                clientIp = "192.0.2.5",
                deviceName = "Pixel Test",
                deviceId = "dev-1",
                reasons = listOf("Blocklist fixture"),
            )
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    LogsTab(
                        profile = profile,
                        accountLabel = "Fixture account",
                        onSelectProfile = {},
                        onWriteInProgress = {},
                        read = { LogPage(listOf(entry), null, null) },
                        stream = { flow {} },
                        downloadCsv = { "" },
                        clear = {},
                    )
                }
            }
        }
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("detail.example").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("detail.example").performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.logs_detail_title)).assertIsDisplayed()
        compose.onNodeWithText("Blocklist fixture").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.logs_detail_close)).performScrollTo().performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.logs_detail_title)).assertDoesNotExist()
    }

    @Test
    fun homeOverviewFailureShowsErrorAndRetryInsteadOfNoData() {
        val profile =
            ProfileRef(
                ProfileScope(AccountId("fixture-account"), ProfileId("fixture-overview")),
                "Overview fixture",
                ProfileRole.OWNER,
            )
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    QuickOverviewCard(
                        profile = profile,
                        readAnalytics = { _, _ -> throw AccountFailure(AccountError.NETWORK) },
                        onViewAnalytics = {},
                    )
                }
            }
        }
        val errorText = compose.activity.getString(R.string.home_overview_error)
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText(errorText).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(errorText).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.retry)).assertIsDisplayed()
    }

    @Test
    fun configGlobalSearchOpensAndTogglesMatchingSetting() {
        val scope = ProfileScope(AccountId("synthetic-search"), ProfileId("search-1"))
        val configuration =
            ProfileConfiguration(
                scope = scope,
                name = "Search Fixture",
                availableGroups = setOf(ProfileGroup.SECURITY),
                settings = mapOf(ProfileSetting.CRYPTOJACKING to false, ProfileSetting.THREAT_FEEDS to true),
            )
        val toggled = mutableListOf<Pair<ProfileSetting, Boolean>>()
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    ProfileDetailsScreen(
                        profile = ProfileRef(scope, "Search Fixture", ProfileRole.OWNER),
                        accountLabel = "Synthetic account",
                        state = ProfileDetailsState.Ready(ProfileDetails(configuration, Instant.EPOCH)),
                        onRefresh = {},
                        onToggleSecurity = { setting, enabled -> toggled += setting to enabled },
                    )
                }
            }
        }
        val searchLabel = compose.activity.getString(R.string.config_search_settings)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(searchLabel))
        compose.onNodeWithText(searchLabel).performTextInput("cryptojacking")
        val settingLabel = compose.activity.getString(R.string.config_cryptojacking)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(settingLabel))
        compose.onNodeWithText(settingLabel).performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.config_categories_back)).assertIsDisplayed()
        compose.onNode(isToggleable()).performClick()
        compose.runOnIdle { assertEquals(listOf(ProfileSetting.CRYPTOJACKING to true), toggled) }
    }

    @Test
    fun logsDetailSheetShowsCopyAndFilterDomainActions() {
        val profile =
            ProfileRef(
                ProfileScope(AccountId("fixture-account"), ProfileId("fixture-actions")),
                "Actions fixture",
                ProfileRole.VIEWER,
            )
        val entry =
            LogEntry(
                timestamp = "2026-12-31T09:15:00Z",
                domain = "actions.example",
                root = "example",
                status = "blocked",
                protocol = "DNS-over-HTTPS",
                encrypted = true,
                clientIp = "192.0.2.9",
                deviceName = "Pixel Test",
                deviceId = "dev-2",
            )
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    LogsTab(
                        profile = profile,
                        accountLabel = "Fixture account",
                        onSelectProfile = {},
                        onWriteInProgress = {},
                        read = { LogPage(listOf(entry), null, null) },
                        stream = { flow {} },
                        downloadCsv = { "" },
                        clear = {},
                    )
                }
            }
        }
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("actions.example").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("actions.example").performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.logs_copy_domain)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.logs_filter_by_domain)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun homeRecentlyBlockedShowsDomainAndInlineAllowConfirmation() {
        val profile =
            ProfileRef(
                ProfileScope(AccountId("fixture-account"), ProfileId("fixture-recent")),
                "Recent fixture",
                ProfileRole.OWNER,
            )
        val entry =
            LogEntry(
                timestamp = "2026-12-31T10:00:00Z",
                domain = "blocked-home.example",
                root = "example",
                status = "blocked",
                protocol = "DNS-over-TLS",
                encrypted = true,
                clientIp = null,
                deviceName = "Phone",
                deviceId = "dev-home",
            )
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme {
                    RecentlyBlockedCard(
                        profile = profile,
                        readRecentBlocked = { _, _ -> LogPage(listOf(entry), null, null) },
                        onAllowDomain = {
                            _,
                            _,
                            ->
                            SettingUpdateOutcome.Updated(
                                ProfileDetails(ProfileConfiguration(profile.scope, "Recent fixture"), Instant.EPOCH),
                                true,
                            )
                        },
                        onViewAllBlocked = {},
                    )
                }
            }
        }
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("blocked-home.example").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("blocked-home.example").assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.home_recently_blocked_allow)).performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.logs_quick_rule_confirm_allow)).assertIsDisplayed()
    }

    @Test
    fun appearanceThemeSupportsAmoledBlackWithoutCrashing() {
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                DnsCompanionTheme(darkTheme = true, dynamicColor = false, amoledBlack = true) {
                    QuickOverviewCard(
                        profile = ProfileRef(ProfileScope(AccountId("amoled"), ProfileId("p1")), "AMOLED Fixture", ProfileRole.VIEWER),
                        readAnalytics = { _, _ -> throw AccountFailure(AccountError.NETWORK) },
                        onViewAnalytics = {},
                    )
                }
            }
        }
        compose.onNodeWithText(compose.activity.getString(R.string.home_overview_title)).assertIsDisplayed()
    }
}
