// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.AccountRef
import org.dnscompanion.app.accounts.domain.AccountRepository
import org.dnscompanion.app.accounts.domain.AccountWorkspace
import org.dnscompanion.app.accounts.domain.AnalyticsPage
import org.dnscompanion.app.accounts.domain.AnalyticsQuery
import org.dnscompanion.app.accounts.domain.ApiKey
import org.dnscompanion.app.accounts.domain.CatalogEntry
import org.dnscompanion.app.accounts.domain.ConnectedAccount
import org.dnscompanion.app.accounts.domain.DomainListKind
import org.dnscompanion.app.accounts.domain.LogEntry
import org.dnscompanion.app.accounts.domain.LogPage
import org.dnscompanion.app.accounts.domain.LogsQuery
import org.dnscompanion.app.accounts.domain.ParentalCatalogKind
import org.dnscompanion.app.accounts.domain.PrivacyCatalogKind
import org.dnscompanion.app.accounts.domain.ProfileConfiguration
import org.dnscompanion.app.accounts.domain.ProfileDetails
import org.dnscompanion.app.accounts.domain.ProfileEdit
import org.dnscompanion.app.accounts.domain.ProfileEditResult
import org.dnscompanion.app.accounts.domain.ProfileEditReview
import org.dnscompanion.app.accounts.domain.ProfileId
import org.dnscompanion.app.accounts.domain.ProfileList
import org.dnscompanion.app.accounts.domain.ProfileMember
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.ProfileRewrite
import org.dnscompanion.app.accounts.domain.ProfileRole
import org.dnscompanion.app.accounts.domain.ProfileRule
import org.dnscompanion.app.accounts.domain.ProfileScope
import org.dnscompanion.app.accounts.domain.ProfileSetting
import org.dnscompanion.app.accounts.domain.ProfileSetupInfo
import org.dnscompanion.app.accounts.domain.RecreationSchedule
import org.dnscompanion.app.accounts.domain.RewriteEditOutcome
import org.dnscompanion.app.accounts.domain.SettingUpdateResult
import org.dnscompanion.app.accounts.domain.SharedRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class AccountsViewModelTest {
    private val a = AccountId("account-a")
    private val b = AccountId("account-b")
    private val sharedId = ProfileId("same")

    @Test
    fun lateResponseCannotReplaceNewAccountAndSelectionRequiresCurrentScope() =
        runAccountsTest {
            val selectedA = ProfileScope(a, sharedId)
            val selectedB = ProfileScope(b, sharedId)
            val repository = FakeRepository(AccountWorkspace(listOf(account(a, sharedId), account(b)), a))
            val delayedA = CompletableDeferred<ProfileList>()
            repository.readProfiles = { id ->
                if (id == a) withContext(NonCancellable) { delayedA.await() } else profiles(b)
            }
            val viewModel = AccountsViewModel(repository)
            runCurrent()
            assertTrue(viewModel.state.value.loadingProfiles)

            viewModel.switchAccount(b)
            runCurrent()
            assertEquals(
                b,
                viewModel.state.value.activeProfiles
                    ?.accountId,
            )
            assertNull(viewModel.state.value.selectedScope)
            viewModel.selectProfile(selectedA)
            viewModel.selectProfile(selectedB)
            runCurrent()

            delayedA.complete(profiles(a))
            advanceUntilIdle()
            assertEquals(listOf(selectedB), repository.selections)
            assertEquals(selectedB, viewModel.state.value.selectedScope)
            assertEquals(
                b,
                viewModel.state.value.activeProfiles
                    ?.accountId,
            )
        }

    @Test
    fun validatesBeforeConnectingAndShowsSuccessfulEmptyProfileList() =
        runAccountsTest {
            val repository = FakeRepository()
            val viewModel = AccountsViewModel(repository)
            runCurrent()

            viewModel.startAdding()
            viewModel.addAccount("Home", "bad\nkey")
            runCurrent()
            assertEquals(AccountError.INVALID_KEY_INPUT, viewModel.state.value.formError)
            assertEquals(0, repository.connectionCount)

            viewModel.addAccount("Home", "synthetic-rejected")
            runCurrent()
            assertEquals(AccountError.AUTHENTICATION, viewModel.state.value.formError)
            assertEquals(
                emptyList<AccountRef>(),
                viewModel.state.value.workspace
                    ?.accounts,
            )

            viewModel.addAccount(" Home ", " synthetic-accepted ")
            advanceUntilIdle()
            assertFalse(viewModel.state.value.adding)
            assertEquals(
                "Home",
                viewModel.state.value.workspace
                    ?.activeAccount
                    ?.label,
            )
            assertEquals(
                emptyList<ProfileRef>(),
                viewModel.state.value.activeProfiles
                    ?.profiles,
            )
            assertNull(viewModel.state.value.selectedScope)
        }

    @Test
    fun restoredSelectionOnlyAppearsIfProfileIsStillAccessible() =
        runAccountsTest {
            val repository = FakeRepository(AccountWorkspace(listOf(account(a, sharedId)), a))
            repository.readProfiles = { profiles(a) }
            val viewModel = AccountsViewModel(repository)
            advanceUntilIdle()
            assertEquals(ProfileScope(a, sharedId), viewModel.state.value.selectedScope)

            repository.readProfiles = { ProfileList(a, emptyList()) }
            viewModel.refreshProfiles()
            advanceUntilIdle()
            assertNull(viewModel.state.value.selectedScope)
        }

    @Test
    fun lateConfigurationForIdenticalProfileIdIsRejectedAfterAccountSwitch() =
        runAccountsTest {
            val repository = FakeRepository(AccountWorkspace(listOf(account(a, sharedId), account(b, sharedId)), a))
            repository.readProfiles = { profiles(it) }
            val delay = CompletableDeferred<ProfileDetails>()
            val scopeA = ProfileScope(a, sharedId)
            val scopeB = ProfileScope(b, sharedId)
            repository.readDetails = { scope ->
                if (scope == scopeA) delay.await() else ProfileDetails(ProfileConfiguration(scope, "Work"), Instant.EPOCH)
            }
            val viewModel = AccountsViewModel(repository)
            advanceUntilIdle()
            val late = async { viewModel.profileDetails(scopeA).first() }
            runCurrent()
            viewModel.switchAccount(b)
            advanceUntilIdle()

            delay.complete(ProfileDetails(ProfileConfiguration(scopeA, "Home"), Instant.EPOCH))
            assertEquals(ProfileDetailsState.Failed(AccountError.PROFILE_UNAVAILABLE), late.await())
            val work = viewModel.profileDetails(scopeB).first() as ProfileDetailsState.Ready
            assertEquals(scopeB, work.details.configuration.scope)
            assertEquals("Work", work.details.configuration.name)
        }

    @Test
    fun removingActiveAccountCancelsInFlightFetchAndLoadsNextAccount() =
        runAccountsTest {
            val repository = FakeRepository(AccountWorkspace(listOf(account(a, sharedId), account(b)), a))
            val delayedA = CompletableDeferred<ProfileList>()
            repository.readProfiles = { id ->
                if (id == a) withContext(NonCancellable) { delayedA.await() } else profiles(b)
            }
            val viewModel = AccountsViewModel(repository)
            runCurrent()
            assertTrue(viewModel.state.value.loadingProfiles)

            viewModel.requestRemoveAccount(a)
            assertEquals(
                a,
                viewModel.state.value.removeAccountTarget
                    ?.id,
            )
            viewModel.confirmRemoveAccount()
            runCurrent()

            delayedA.complete(profiles(a))
            advanceUntilIdle()
            assertEquals(
                b,
                viewModel.state.value.workspace
                    ?.activeAccountId,
            )
            assertEquals(
                b,
                viewModel.state.value.activeProfiles
                    ?.accountId,
            )
            assertTrue(viewModel.state.value.accountRemovedNotice)
            assertNull(viewModel.state.value.removeAccountTarget)

            viewModel.requestRemoveAccount(b)
            viewModel.confirmRemoveAccount()
            advanceUntilIdle()
            assertTrue(
                viewModel.state.value.workspace
                    ?.accounts
                    .orEmpty()
                    .isEmpty(),
            )
            assertNull(
                viewModel.state.value.workspace
                    ?.activeAccountId,
            )
            assertNull(viewModel.state.value.profiles)
            assertTrue(viewModel.state.value.accountRemovedNotice)
        }

    @Test
    fun viewerCannotToggleSecurityAndStaleEditorRefreshesOnForbidden() =
        runAccountsTest {
            val scopeA = ProfileScope(a, sharedId)
            val repository = FakeRepository(AccountWorkspace(listOf(account(a, sharedId)), a))
            repository.readProfiles = { id ->
                ProfileList(id, listOf(ProfileRef(scopeA, "Shared", ProfileRole.VIEWER)))
            }
            val viewModel = AccountsViewModel(repository)
            advanceUntilIdle()

            val viewerResult = viewModel.updateSecurity(scopeA, ProfileSetting.THREAT_FEEDS, true)
            assertEquals(SettingUpdateOutcome.Failed(AccountError.FORBIDDEN), viewerResult)
            assertEquals(0, repository.securityWrites)

            repository.readProfiles = { id ->
                ProfileList(id, listOf(ProfileRef(scopeA, "Shared", ProfileRole.EDITOR)))
            }
            viewModel.refreshProfiles()
            advanceUntilIdle()
            val refreshesBefore = repository.refreshCount
            repository.updateSecurity = { _, _, _ -> throw AccountFailure(AccountError.FORBIDDEN) }

            val editorResult = viewModel.updateSecurity(scopeA, ProfileSetting.THREAT_FEEDS, true)
            advanceUntilIdle()
            assertEquals(SettingUpdateOutcome.Failed(AccountError.FORBIDDEN), editorResult)
            assertEquals(1, repository.securityWrites)
            assertEquals(refreshesBefore + 1, repository.refreshCount)
        }

    @Test
    fun viewerCannotModifyPrivacyAndCatalogFailureIsExposedCleanly() =
        runAccountsTest {
            val scopeA = ProfileScope(a, sharedId)
            val repository = FakeRepository(AccountWorkspace(listOf(account(a, sharedId)), a))
            repository.readProfiles = { id ->
                ProfileList(id, listOf(ProfileRef(scopeA, "Shared", ProfileRole.VIEWER)))
            }
            repository.loadCatalog = { _, _ -> throw AccountFailure(AccountError.NETWORK) }
            val viewModel = AccountsViewModel(repository)
            advanceUntilIdle()

            assertEquals(
                SettingUpdateOutcome.Failed(AccountError.FORBIDDEN),
                viewModel.updatePrivacy(scopeA, ProfileSetting.DISGUISED_TRACKERS, true),
            )
            assertEquals(
                SettingUpdateOutcome.Failed(AccountError.FORBIDDEN),
                viewModel.addPrivacyItem(scopeA, PrivacyCatalogKind.BLOCKLISTS, "oisd"),
            )
            assertEquals(0, repository.privacyWrites)
            assertEquals(
                CatalogState.Failed(AccountError.NETWORK),
                viewModel.loadCatalog(scopeA, PrivacyCatalogKind.BLOCKLISTS),
            )
        }

    @Test
    fun viewerCannotModifyParentalRulesOrSchedule() =
        runAccountsTest {
            val scopeA = ProfileScope(a, sharedId)
            val repository = FakeRepository(AccountWorkspace(listOf(account(a, sharedId)), a))
            repository.readProfiles = { id ->
                ProfileList(id, listOf(ProfileRef(scopeA, "Shared", ProfileRole.VIEWER)))
            }
            val viewModel = AccountsViewModel(repository)
            advanceUntilIdle()

            assertEquals(
                SettingUpdateOutcome.Failed(AccountError.FORBIDDEN),
                viewModel.updateParental(scopeA, ProfileSetting.SAFE_SEARCH, true),
            )
            assertEquals(
                SettingUpdateOutcome.Failed(AccountError.FORBIDDEN),
                viewModel.addParentalRule(scopeA, ParentalCatalogKind.SERVICES, "tiktok", active = true, recreation = false),
            )
            assertEquals(
                SettingUpdateOutcome.Failed(AccountError.FORBIDDEN),
                viewModel.updateRecreationSchedule(scopeA, RecreationSchedule("UTC", emptyMap())),
            )
            assertEquals(
                SettingUpdateOutcome.Failed(AccountError.FORBIDDEN),
                viewModel.addDomainRule(scopeA, DomainListKind.DENYLIST, "bad.example"),
            )
            assertEquals(0, repository.parentalWrites)
            assertEquals(0, repository.domainWrites)
        }

    private fun runAccountsTest(test: suspend TestScope.() -> Unit) =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            try {
                test()
            } finally {
                Dispatchers.resetMain()
            }
        }

    private fun account(
        id: AccountId,
        selected: ProfileId? = null,
    ) = AccountRef(id, id.value, Instant.EPOCH, Instant.EPOCH, selected)

    private fun profiles(id: AccountId): ProfileList =
        ProfileList(id, listOf(ProfileRef(ProfileScope(id, sharedId), id.value, ProfileRole.OWNER)))

    private class FakeRepository(
        var snapshot: AccountWorkspace = AccountWorkspace(),
    ) : AccountRepository {
        var readProfiles: suspend (AccountId) -> ProfileList = { ProfileList(it, emptyList()) }
        var readDetails: suspend (ProfileScope) -> ProfileDetails = { error("Not exercised") }
        var updateSecurity: suspend (ProfileScope, ProfileSetting, Boolean) -> SettingUpdateResult = { _, _, _ ->
            error("Not exercised")
        }
        var loadCatalog: suspend (ProfileScope, PrivacyCatalogKind) -> List<CatalogEntry> = { _, _ -> emptyList() }
        val selections = mutableListOf<ProfileScope>()
        var connectionCount = 0
        var refreshCount = 0
        var securityWrites = 0
        var privacyWrites = 0
        var parentalWrites = 0
        var domainWrites = 0

        override suspend fun workspace(): AccountWorkspace = snapshot

        override suspend fun connect(
            label: String,
            key: ApiKey,
        ): ConnectedAccount {
            connectionCount++
            if (key.value != "synthetic-accepted") throw AccountFailure(AccountError.AUTHENTICATION)
            val id = AccountId("new-account")
            snapshot = AccountWorkspace(listOf(AccountRef(id, label, Instant.EPOCH, Instant.EPOCH, null)), id)
            return ConnectedAccount(snapshot, ProfileList(id, emptyList()))
        }

        override suspend fun switchAccount(accountId: AccountId): AccountWorkspace {
            snapshot = snapshot.copy(activeAccountId = accountId)
            return snapshot
        }

        override suspend fun removeAccount(accountId: AccountId): AccountWorkspace {
            val remaining = snapshot.accounts.filterNot { it.id == accountId }
            val nextActive = if (snapshot.activeAccountId == accountId) remaining.firstOrNull()?.id else snapshot.activeAccountId
            snapshot = AccountWorkspace(remaining, nextActive)
            return snapshot
        }

        override suspend fun refresh(accountId: AccountId): ProfileList {
            refreshCount++
            return readProfiles(accountId)
        }

        override suspend fun readConfiguration(scope: ProfileScope): ProfileDetails = readDetails(scope)

        override suspend fun readConfigurationForCompare(scope: ProfileScope): ProfileDetails = readDetails(scope)

        override suspend fun updateSecuritySetting(
            scope: ProfileScope,
            setting: ProfileSetting,
            enabled: Boolean,
        ): SettingUpdateResult {
            securityWrites++
            return updateSecurity(scope, setting, enabled)
        }

        override suspend fun updatePrivacySetting(
            scope: ProfileScope,
            setting: ProfileSetting,
            enabled: Boolean,
        ): SettingUpdateResult {
            privacyWrites++
            error("Not exercised")
        }

        override suspend fun loadPrivacyCatalog(
            scope: ProfileScope,
            kind: PrivacyCatalogKind,
        ): List<CatalogEntry> = loadCatalog(scope, kind)

        override suspend fun addPrivacyCatalogItem(
            scope: ProfileScope,
            kind: PrivacyCatalogKind,
            entryId: String,
        ): SettingUpdateResult {
            privacyWrites++
            error("Not exercised")
        }

        override suspend fun removePrivacyCatalogItem(
            scope: ProfileScope,
            kind: PrivacyCatalogKind,
            entryId: String,
        ): SettingUpdateResult {
            privacyWrites++
            error("Not exercised")
        }

        override suspend fun updateParentalSetting(
            scope: ProfileScope,
            setting: ProfileSetting,
            enabled: Boolean,
        ): SettingUpdateResult {
            parentalWrites++
            error("Not exercised")
        }

        override suspend fun loadParentalCatalog(
            scope: ProfileScope,
            kind: ParentalCatalogKind,
        ): List<CatalogEntry> = emptyList()

        override suspend fun addParentalRule(
            scope: ProfileScope,
            kind: ParentalCatalogKind,
            entryId: String,
            active: Boolean,
            recreation: Boolean,
        ): SettingUpdateResult {
            parentalWrites++
            error("Not exercised")
        }

        override suspend fun updateParentalRule(
            scope: ProfileScope,
            kind: ParentalCatalogKind,
            entryId: String,
            active: Boolean,
            recreation: Boolean,
        ): SettingUpdateResult {
            parentalWrites++
            error("Not exercised")
        }

        override suspend fun removeParentalRule(
            scope: ProfileScope,
            kind: ParentalCatalogKind,
            entryId: String,
        ): SettingUpdateResult {
            parentalWrites++
            error("Not exercised")
        }

        override suspend fun updateRecreationSchedule(
            scope: ProfileScope,
            schedule: RecreationSchedule,
        ): SettingUpdateResult {
            parentalWrites++
            error("Not exercised")
        }

        override suspend fun addDomainRule(
            scope: ProfileScope,
            kind: DomainListKind,
            domain: String,
            active: Boolean,
        ): SettingUpdateResult {
            domainWrites++
            error("Not exercised")
        }

        override suspend fun updateDomainRuleActive(
            scope: ProfileScope,
            kind: DomainListKind,
            domain: String,
            active: Boolean,
        ): SettingUpdateResult {
            domainWrites++
            error("Not exercised")
        }

        override suspend fun removeDomainRule(
            scope: ProfileScope,
            kind: DomainListKind,
            domain: String,
        ): SettingUpdateResult {
            domainWrites++
            error("Not exercised")
        }

        override suspend fun replaceDomainList(
            scope: ProfileScope,
            kind: DomainListKind,
            entries: List<ProfileRule>,
        ): SettingUpdateResult {
            domainWrites++
            error("Not exercised")
        }

        override suspend fun addRewrite(
            scope: ProfileScope,
            name: String,
            content: String,
        ): SettingUpdateResult {
            error("Not exercised")
        }

        override suspend fun removeRewrite(
            scope: ProfileScope,
            rewriteId: String,
        ): SettingUpdateResult {
            error("Not exercised")
        }

        override suspend fun replaceRewrite(
            scope: ProfileScope,
            oldRewriteId: String,
            name: String,
            content: String,
        ): RewriteEditOutcome {
            error("Not exercised")
        }

        override suspend fun updateSettingsBoolean(
            scope: ProfileScope,
            setting: ProfileSetting,
            enabled: Boolean,
        ): SettingUpdateResult {
            error("Not exercised")
        }

        override suspend fun updateLogRetention(
            scope: ProfileScope,
            retentionSeconds: Long,
        ): SettingUpdateResult {
            error("Not exercised")
        }

        override suspend fun updateLogLocation(
            scope: ProfileScope,
            location: String,
        ): SettingUpdateResult {
            error("Not exercised")
        }

        override suspend fun readSetup(scope: ProfileScope): ProfileSetupInfo {
            error("Not exercised")
        }

        override suspend fun readAnalytics(
            scope: ProfileScope,
            query: AnalyticsQuery,
        ): AnalyticsPage = AnalyticsPage(query.dimension, emptyList(), null)

        override suspend fun readLogs(
            scope: ProfileScope,
            query: LogsQuery,
        ): LogPage = LogPage(emptyList(), null, null)

        override fun streamLogs(
            scope: ProfileScope,
            lastEventId: String?,
        ): Flow<LogEntry> = emptyFlow()

        override suspend fun downloadLogsCsv(scope: ProfileScope): String = ""

        override suspend fun clearLogs(scope: ProfileScope) = Unit

        override suspend fun listMembers(scope: ProfileScope): List<ProfileMember> = emptyList()

        override suspend fun inviteMember(
            scope: ProfileScope,
            email: String,
            role: SharedRole,
        ): List<ProfileMember> = emptyList()

        override suspend fun updateMemberRole(
            scope: ProfileScope,
            email: String,
            role: SharedRole,
        ): List<ProfileMember> = emptyList()

        override suspend fun revokeMember(
            scope: ProfileScope,
            email: String,
        ): List<ProfileMember> = emptyList()

        override suspend fun prepareProfileEdit(edit: ProfileEdit): ProfileEditReview = error("Not exercised")

        override suspend fun applyProfileEdit(review: ProfileEditReview): ProfileEditResult = error("Not exercised")

        override suspend fun selectProfile(scope: ProfileScope): AccountWorkspace {
            selections += scope
            snapshot =
                snapshot.copy(
                    accounts =
                        snapshot.accounts.map {
                            if (it.id == scope.accountId) it.copy(selectedProfileId = scope.profileId) else it
                        },
                )
            return snapshot
        }
    }
}
