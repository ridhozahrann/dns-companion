// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.AccountRef
import org.dnscompanion.app.accounts.domain.AccountWorkspace
import org.dnscompanion.app.accounts.domain.AnalyticsPage
import org.dnscompanion.app.accounts.domain.AnalyticsQuery
import org.dnscompanion.app.accounts.domain.ApiKey
import org.dnscompanion.app.accounts.domain.CatalogEntry
import org.dnscompanion.app.accounts.domain.DomainListKind
import org.dnscompanion.app.accounts.domain.LogEntry
import org.dnscompanion.app.accounts.domain.LogPage
import org.dnscompanion.app.accounts.domain.LogsQuery
import org.dnscompanion.app.accounts.domain.ParentalCatalogKind
import org.dnscompanion.app.accounts.domain.PrivacyCatalogKind
import org.dnscompanion.app.accounts.domain.ProfileConfiguration
import org.dnscompanion.app.accounts.domain.ProfileEdit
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
import org.dnscompanion.app.accounts.domain.RecreationWindow
import org.dnscompanion.app.accounts.domain.SharedRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneOffset

class AccountsRepositoryTest {
    @Test
    fun ownerCanCreateAndRenameButDuplicateAndSharedRenameNeverWrite() =
        runTest {
            val store = MemoryStore()
            val api = RecordingApi()
            val repository = AccountsRepository(store, api, StandardTestDispatcher(testScheduler))
            val id = repository.connect("Home", ApiKey("synthetic-owner")).profiles.accountId
            val create = ProfileEdit.Create(id, "New profile")
            assertTrue(repository.applyProfileEdit(repository.prepareProfileEdit(create)).verified)
            val created = api.profiles.single()
            assertEquals(listOf("create"), api.writes)
            val duplicate = rejected { repository.prepareProfileEdit(create) }
            assertEquals(AccountError.DUPLICATE_PROFILE_NAME, duplicate)
            repository.selectProfile(created.scope)
            val rename = ProfileEdit.Rename(created.scope, "Renamed")
            assertTrue(repository.applyProfileEdit(repository.prepareProfileEdit(rename)).verified)
            assertEquals("Renamed", api.profiles.single().name)
            val renamed = api.profiles.single()
            api.profiles = listOf(renamed.copy(role = ProfileRole.EDITOR))
            assertEquals(AccountError.FORBIDDEN, rejected { repository.prepareProfileEdit(rename) })
            api.profiles = listOf(renamed)
            val delete = ProfileEdit.Remove(created.scope, leave = false)
            assertTrue(repository.applyProfileEdit(repository.prepareProfileEdit(delete)).verified)
            assertEquals(listOf("create", "rename", "remove"), api.writes)
            assertNull(repository.workspace().activeAccount?.selectedProfileId)
        }

    @Test
    fun destructiveWriteRequiresStableSnapshotAndRoleThenVerifiesWithoutReplaying() =
        runTest {
            val store = MemoryStore()
            val api = RecordingApi()
            val repository = AccountsRepository(store, api, StandardTestDispatcher(testScheduler))
            val id = repository.connect("Home", ApiKey("synthetic-owner")).profiles.accountId
            val scope = ProfileScope(id, ProfileId("shared-fixture"))
            val profile = ProfileRef(scope, "Shared", ProfileRole.OWNER)
            api.profiles = listOf(profile)
            repository.selectProfile(scope)
            val delete = ProfileEdit.Remove(scope, leave = false)
            val review = repository.prepareProfileEdit(delete)
            assertEquals(scope, review.snapshot?.scope)
            assertTrue(api.writes.isEmpty())
            assertEquals(AccountError.FORBIDDEN, rejected { repository.prepareProfileEdit(ProfileEdit.Remove(scope, leave = true)) })

            api.configurationName = "Changed after review"
            assertEquals(AccountError.PROFILE_CHANGED, rejected { repository.applyProfileEdit(review) })
            api.configurationName = null
            api.profiles = listOf(profile.copy(role = ProfileRole.EDITOR))
            assertEquals(AccountError.FORBIDDEN, rejected { repository.applyProfileEdit(review) })
            assertTrue(api.writes.isEmpty())

            val leaveReview = repository.prepareProfileEdit(ProfileEdit.Remove(scope, leave = true))
            api.profiles = listOf(profile)
            assertEquals(AccountError.FORBIDDEN, rejected { repository.applyProfileEdit(leaveReview) })
            api.profiles = listOf(profile.copy(role = ProfileRole.EDITOR))
            api.disconnectAfterWrite = true
            val result = repository.applyProfileEdit(leaveReview)
            assertTrue(result.verified)
            assertEquals(listOf("remove"), api.writes)
            assertEquals(emptyList<ProfileRef>(), result.profiles?.profiles)
            assertNull(repository.workspace().activeAccount?.selectedProfileId)
        }

    @Test
    fun unknownCreateRequiresReturnedIdentityAndNeverReplays() =
        runTest {
            val store = MemoryStore()
            val api = RecordingApi()
            val repository = AccountsRepository(store, api, StandardTestDispatcher(testScheduler))
            val id = repository.connect("Home", ApiKey("synthetic-owner")).profiles.accountId
            val create = ProfileEdit.Create(id, "Candidate")
            api.disconnectAfterWrite = true
            val result = repository.applyProfileEdit(repository.prepareProfileEdit(create))
            assertFalse(result.verified)
            assertEquals(
                "Candidate",
                result.profiles
                    ?.profiles
                    ?.single()
                    ?.name,
            )
            assertEquals(listOf("create"), api.writes)
            assertEquals(AccountError.DUPLICATE_PROFILE_NAME, rejected { repository.prepareProfileEdit(create) })
        }

    @Test
    fun localAccountRemovalDeletesStoredCredentialWithoutRemoteWrites() =
        runTest {
            val store = MemoryStore()
            val api = RecordingApi()
            val repository = AccountsRepository(store, api, StandardTestDispatcher(testScheduler))
            val first = repository.connect("Home", ApiKey("synthetic-first")).profiles.accountId
            val second = repository.connect("Work", ApiKey("synthetic-second")).profiles.accountId

            val afterRemovingActive = repository.removeAccount(second)
            assertEquals(listOf(first), afterRemovingActive.accounts.map { it.id })
            assertEquals(first, afterRemovingActive.activeAccountId)
            assertFalse(store.savedKeys.containsKey(second))
            assertTrue(api.writes.isEmpty())

            val afterRemovingFinal = repository.removeAccount(first)
            assertTrue(afterRemovingFinal.accounts.isEmpty())
            assertNull(afterRemovingFinal.activeAccountId)
            assertTrue(store.savedKeys.isEmpty())
            assertTrue(api.writes.isEmpty())
        }

    @Test
    fun securityToggleVerifiesRemoteStateAndReconcilesTimeoutWithoutReplay() =
        runTest {
            val store = MemoryStore()
            val api = RecordingApi()
            val repository = AccountsRepository(store, api, StandardTestDispatcher(testScheduler))
            val id = repository.connect("Home", ApiKey("synthetic-owner")).profiles.accountId
            val scope = ProfileScope(id, ProfileId("sec-profile"))
            api.profiles = listOf(ProfileRef(scope, "Home", ProfileRole.OWNER))
            repository.selectProfile(scope)

            val updated = repository.updateSecuritySetting(scope, ProfileSetting.THREAT_FEEDS, true)
            assertTrue(updated.verified)
            val updatedConfig = checkNotNull(updated.details).configuration
            assertEquals(true, updatedConfig.settings[ProfileSetting.THREAT_FEEDS])
            assertEquals(listOf("security"), api.writes)

            api.disconnectAfterWrite = true
            val reconciled = repository.updateSecuritySetting(scope, ProfileSetting.THREAT_FEEDS, false)
            assertTrue(reconciled.verified)
            val reconciledConfig = checkNotNull(reconciled.details).configuration
            assertEquals(false, reconciledConfig.settings[ProfileSetting.THREAT_FEEDS])
            assertEquals(listOf("security", "security"), api.writes)

            val rejectedGroup = rejected { repository.updateSecuritySetting(scope, ProfileSetting.LOGGING, true) }
            assertEquals(AccountError.PROFILE_WRITE_REJECTED, rejectedGroup)
            assertEquals(listOf("security", "security"), api.writes)
        }

    @Test
    fun privacyCatalogAddAndRemovePreserveOtherSelectionsAndVerify() =
        runTest {
            val store = MemoryStore()
            val api = RecordingApi()
            api.blocklists.add("nextdns-recommended")
            val repository = AccountsRepository(store, api, StandardTestDispatcher(testScheduler))
            val id = repository.connect("Home", ApiKey("synthetic-owner")).profiles.accountId
            val scope = ProfileScope(id, ProfileId("privacy-profile"))
            api.profiles = listOf(ProfileRef(scope, "Home", ProfileRole.OWNER))
            repository.selectProfile(scope)

            val toggled = repository.updatePrivacySetting(scope, ProfileSetting.DISGUISED_TRACKERS, true)
            assertTrue(toggled.verified)
            val toggledConfig = checkNotNull(toggled.details).configuration
            assertEquals(true, toggledConfig.settings[ProfileSetting.DISGUISED_TRACKERS])

            api.disconnectAfterWrite = true
            val added = repository.addPrivacyCatalogItem(scope, PrivacyCatalogKind.BLOCKLISTS, "oisd")
            assertTrue(added.verified)
            val addedConfig = checkNotNull(added.details).configuration
            assertEquals(listOf("nextdns-recommended", "oisd"), addedConfig.blocklists)
            assertEquals(listOf("privacy", "catalog-add"), api.writes)

            api.disconnectAfterWrite = false
            val removed = repository.removePrivacyCatalogItem(scope, PrivacyCatalogKind.BLOCKLISTS, "oisd")
            assertTrue(removed.verified)
            val removedConfig = checkNotNull(removed.details).configuration
            assertEquals(listOf("nextdns-recommended"), removedConfig.blocklists)
            assertEquals(listOf("privacy", "catalog-add", "catalog-remove"), api.writes)
        }

    @Test
    fun parentalRuleUpdatesAndRecreationReplacementAndClearingVerify() =
        runTest {
            val store = MemoryStore()
            val api = RecordingApi()
            val repository = AccountsRepository(store, api, StandardTestDispatcher(testScheduler))
            val id = repository.connect("Home", ApiKey("synthetic-owner")).profiles.accountId
            val scope = ProfileScope(id, ProfileId("parental-profile"))
            api.profiles = listOf(ProfileRef(scope, "Home", ProfileRole.OWNER))
            repository.selectProfile(scope)

            assertTrue(
                repository.addParentalRule(scope, ParentalCatalogKind.SERVICES, "tiktok", active = true, recreation = false).verified,
            )
            assertTrue(
                repository.updateParentalRule(scope, ParentalCatalogKind.SERVICES, "tiktok", active = false, recreation = true).verified,
            )
            val schedule = RecreationSchedule("UTC", mapOf(DayOfWeek.MONDAY to RecreationWindow("18:00:00", "20:00:00")))
            assertTrue(repository.updateRecreationSchedule(scope, schedule).verified)
            assertEquals(schedule, api.recreation)

            assertTrue(repository.updateRecreationSchedule(scope, RecreationSchedule("UTC", emptyMap())).verified)
            val clearedTimes = api.recreation?.times.orEmpty()
            assertTrue(clearedTimes.isEmpty())
            assertTrue(repository.removeParentalRule(scope, ParentalCatalogKind.SERVICES, "tiktok").verified)
            assertTrue(api.parentalServices.isEmpty())
        }

    @Test
    fun domainListAddToggleRemoveAndReplaceVerify() =
        runTest {
            val store = MemoryStore()
            val api = RecordingApi()
            val repository = AccountsRepository(store, api, StandardTestDispatcher(testScheduler))
            val id = repository.connect("Home", ApiKey("synthetic-owner")).profiles.accountId
            val scope = ProfileScope(id, ProfileId("domain-profile"))
            api.profiles = listOf(ProfileRef(scope, "Home", ProfileRole.OWNER))
            repository.selectProfile(scope)

            assertTrue(repository.addDomainRule(scope, DomainListKind.DENYLIST, "bad.example", true).verified)
            assertTrue(repository.updateDomainRuleActive(scope, DomainListKind.DENYLIST, "bad.example", false).verified)
            assertTrue(repository.removeDomainRule(scope, DomainListKind.DENYLIST, "bad.example").verified)
            val replacement = listOf(ProfileRule("safe.example", true))
            assertTrue(repository.replaceDomainList(scope, DomainListKind.ALLOWLIST, replacement).verified)
            assertEquals(replacement, api.allowlist)
        }

    @Test
    fun rewriteReplaceReportsPartialFailureWhenDeleteFailsAfterAdd() =
        runTest {
            val store = MemoryStore()
            val api = RecordingApi()
            api.rewrites += ProfileRewrite("printer.example", "A", "192.0.2.10", id = "rw-old")
            val repository = AccountsRepository(store, api, StandardTestDispatcher(testScheduler))
            val id = repository.connect("Home", ApiKey("synthetic-owner")).profiles.accountId
            val scope = ProfileScope(id, ProfileId("rewrite-profile"))
            api.profiles = listOf(ProfileRef(scope, "Home", ProfileRole.OWNER))
            repository.selectProfile(scope)

            api.failNextRewriteDelete = true
            val partial = repository.replaceRewrite(scope, "rw-old", "printer.example", "192.0.2.20")
            assertTrue(partial.added)
            assertFalse(partial.removedOld)
            assertFalse(partial.verified)
            assertEquals(2, api.rewrites.size)
        }

    @Test
    fun settingsRetentionAndLocationVerifyAndRejectInvalidValues() =
        runTest {
            val store = MemoryStore()
            val api = RecordingApi()
            val repository = AccountsRepository(store, api, StandardTestDispatcher(testScheduler))
            val id = repository.connect("Home", ApiKey("synthetic-owner")).profiles.accountId
            val scope = ProfileScope(id, ProfileId("settings-profile"))
            api.profiles = listOf(ProfileRef(scope, "Home", ProfileRole.OWNER))
            repository.selectProfile(scope)

            assertTrue(repository.updateSettingsBoolean(scope, ProfileSetting.CACHE_BOOST, true).verified)
            assertTrue(repository.updateLogRetention(scope, 86400L).verified)
            assertTrue(repository.updateLogLocation(scope, "ch").verified)
            assertEquals(AccountError.PROFILE_WRITE_REJECTED, rejected { repository.updateLogRetention(scope, 123L) })
            assertEquals(AccountError.PROFILE_WRITE_REJECTED, rejected { repository.updateLogLocation(scope, "jp") })
        }

    private suspend fun rejected(action: suspend () -> Unit): AccountError =
        try {
            action()
            throw AssertionError("Expected a rejected profile action")
        } catch (failure: AccountFailure) {
            failure.error
        }

    @Test
    fun persistsOnlyValidatedCredentialsAndUsesTheRequestedAccountsKeyOnRefresh() =
        runTest {
            val store = MemoryStore()
            val api = RecordingApi()
            val ids = ArrayDeque(listOf(AccountId("rejected"), AccountId("first"), AccountId("second")))
            val clock = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC)
            val repository = AccountsRepository(store, api, StandardTestDispatcher(testScheduler), clock, ids::removeFirst)
            val firstKey = ApiKey("synthetic-key-a")
            val secondKey = ApiKey("synthetic-key-b")

            val error =
                try {
                    repository.connect("Rejected", ApiKey("synthetic-invalid"))
                    throw AssertionError("Expected invalid credentials")
                } catch (failure: AccountFailure) {
                    failure.error
                }
            assertEquals(AccountError.AUTHENTICATION, error)
            assertTrue(store.savedKeys.isEmpty())
            assertTrue(repository.workspace().accounts.isEmpty())

            val first = repository.connect("Home", firstKey).profiles.accountId
            val second = repository.connect("Work", secondKey).profiles.accountId
            assertEquals(second, repository.workspace().activeAccountId)
            repository.refresh(first)
            repository.refresh(second)

            assertSame(firstKey, api.requests[3].key)
            assertSame(secondKey, api.requests[4].key)
            assertEquals(listOf(first, second), api.requests.takeLast(2).map { it.accountId })
        }

    @Test
    fun detailReadUsesOnlyTheActiveAccountAndProfile() =
        runTest {
            val store = MemoryStore()
            val api = RecordingApi()
            val ids = ArrayDeque(listOf(AccountId("first"), AccountId("second")))
            val repository =
                AccountsRepository(
                    store,
                    api,
                    StandardTestDispatcher(testScheduler),
                    Clock.fixed(Instant.EPOCH, ZoneOffset.UTC),
                    ids::removeFirst,
                )
            val keyA = ApiKey("synthetic-key-a")
            val keyB = ApiKey("synthetic-key-b")
            val a = ProfileScope(repository.connect("Home", keyA).profiles.accountId, ProfileId("same"))
            repository.selectProfile(a)
            val b = ProfileScope(repository.connect("Work", keyB).profiles.accountId, ProfileId("same"))
            repository.selectProfile(b)

            val unavailable =
                try {
                    repository.readConfiguration(a)
                    throw AssertionError("Expected the inactive account to be rejected")
                } catch (failure: AccountFailure) {
                    failure.error
                }
            assertEquals(AccountError.PROFILE_UNAVAILABLE, unavailable)
            assertTrue(api.detailRequests.isEmpty())
            assertEquals(b, repository.readConfiguration(b).configuration.scope)
            assertEquals(listOf(b to AccountCredential(b.accountId, keyB)), api.detailRequests)
            assertEquals(Instant.EPOCH, repository.readConfiguration(b).fetchedAt)
        }

    private class RecordingApi : ProfilesApi {
        val requests = mutableListOf<AccountCredential>()
        val detailRequests = mutableListOf<Pair<ProfileScope, AccountCredential>>()
        var profiles = emptyList<ProfileRef>()
        var configurationName: String? = null
        val securitySettings = mutableMapOf<ProfileSetting, Boolean>()
        val blocklists = mutableListOf<String>()
        val natives = mutableListOf<String>()
        val parentalServices = mutableListOf<ProfileRule>()
        val parentalCategories = mutableListOf<ProfileRule>()
        val allowlist = mutableListOf<ProfileRule>()
        val denylist = mutableListOf<ProfileRule>()
        val rewrites = mutableListOf<ProfileRewrite>()
        var failNextRewriteDelete = false
        var recreation: RecreationSchedule? = null
        var retentionSeconds: Long? = null
        var logLocation: String? = null
        var catalogEntries = emptyList<CatalogEntry>()
        var disconnectAfterWrite = false
        val writes = mutableListOf<String>()

        override suspend fun listProfiles(credential: AccountCredential): ProfileList {
            requests += credential
            if (credential.key.value == "synthetic-invalid") throw AccountFailure(AccountError.AUTHENTICATION)
            return ProfileList(credential.accountId, profiles.filter { it.scope.accountId == credential.accountId })
        }

        override suspend fun getProfile(
            scope: ProfileScope,
            credential: AccountCredential,
        ): ProfileConfiguration {
            detailRequests += scope to credential
            return ProfileConfiguration(
                scope = scope,
                name = configurationName,
                settings = securitySettings.toMap(),
                blocklists = blocklists.toList(),
                nativeProtections = natives.toList(),
                parentalServices = parentalServices.toList(),
                parentalCategories = parentalCategories.toList(),
                recreation = recreation,
                retentionSeconds = retentionSeconds,
                logLocation = logLocation,
                allowlist = allowlist.toList(),
                denylist = denylist.toList(),
                rewrites = rewrites.toList(),
            )
        }

        override suspend fun updateSecuritySetting(
            scope: ProfileScope,
            credential: AccountCredential,
            setting: ProfileSetting,
            enabled: Boolean,
        ) {
            check(scope.accountId == credential.accountId)
            securitySettings[setting] = enabled
            written("security")
        }

        override suspend fun updatePrivacySetting(
            scope: ProfileScope,
            credential: AccountCredential,
            setting: ProfileSetting,
            enabled: Boolean,
        ) {
            check(scope.accountId == credential.accountId)
            securitySettings[setting] = enabled
            written("privacy")
        }

        override suspend fun listPrivacyCatalog(
            credential: AccountCredential,
            kind: PrivacyCatalogKind,
        ): List<CatalogEntry> = catalogEntries

        override suspend fun addPrivacyCatalogItem(
            scope: ProfileScope,
            credential: AccountCredential,
            kind: PrivacyCatalogKind,
            entryId: String,
        ) {
            check(scope.accountId == credential.accountId)
            val target = if (kind == PrivacyCatalogKind.BLOCKLISTS) blocklists else natives
            if (entryId !in target) target += entryId
            written("catalog-add")
        }

        override suspend fun removePrivacyCatalogItem(
            scope: ProfileScope,
            credential: AccountCredential,
            kind: PrivacyCatalogKind,
            entryId: String,
        ) {
            check(scope.accountId == credential.accountId)
            val target = if (kind == PrivacyCatalogKind.BLOCKLISTS) blocklists else natives
            target.remove(entryId)
            written("catalog-remove")
        }

        override suspend fun updateParentalSetting(
            scope: ProfileScope,
            credential: AccountCredential,
            setting: ProfileSetting,
            enabled: Boolean,
        ) {
            check(scope.accountId == credential.accountId)
            securitySettings[setting] = enabled
            written("parental")
        }

        override suspend fun listParentalCatalog(
            credential: AccountCredential,
            kind: ParentalCatalogKind,
        ): List<CatalogEntry> = catalogEntries

        override suspend fun addParentalRule(
            scope: ProfileScope,
            credential: AccountCredential,
            kind: ParentalCatalogKind,
            entryId: String,
            active: Boolean,
            recreation: Boolean,
        ) {
            check(scope.accountId == credential.accountId)
            val target = if (kind == ParentalCatalogKind.SERVICES) parentalServices else parentalCategories
            target += ProfileRule(entryId, active, recreation)
            written("parental-add")
        }

        override suspend fun updateParentalRule(
            scope: ProfileScope,
            credential: AccountCredential,
            kind: ParentalCatalogKind,
            entryId: String,
            active: Boolean,
            recreation: Boolean,
        ) {
            check(scope.accountId == credential.accountId)
            val target = if (kind == ParentalCatalogKind.SERVICES) parentalServices else parentalCategories
            val index = target.indexOfFirst { it.id == entryId }
            if (index >= 0) target[index] = ProfileRule(entryId, active, recreation)
            written("parental-update")
        }

        override suspend fun removeParentalRule(
            scope: ProfileScope,
            credential: AccountCredential,
            kind: ParentalCatalogKind,
            entryId: String,
        ) {
            check(scope.accountId == credential.accountId)
            val target = if (kind == ParentalCatalogKind.SERVICES) parentalServices else parentalCategories
            target.removeAll { it.id == entryId }
            written("parental-remove")
        }

        override suspend fun updateRecreationSchedule(
            scope: ProfileScope,
            credential: AccountCredential,
            schedule: RecreationSchedule,
        ) {
            check(scope.accountId == credential.accountId)
            recreation = schedule
            written("recreation")
        }

        override suspend fun addDomainRule(
            scope: ProfileScope,
            credential: AccountCredential,
            kind: DomainListKind,
            domain: String,
            active: Boolean,
        ) {
            check(scope.accountId == credential.accountId)
            val target = if (kind == DomainListKind.ALLOWLIST) allowlist else denylist
            target += ProfileRule(domain, active)
            written("domain-add")
        }

        override suspend fun updateDomainRuleActive(
            scope: ProfileScope,
            credential: AccountCredential,
            kind: DomainListKind,
            domain: String,
            active: Boolean,
        ) {
            check(scope.accountId == credential.accountId)
            val target = if (kind == DomainListKind.ALLOWLIST) allowlist else denylist
            val index = target.indexOfFirst { it.id == domain }
            if (index >= 0) target[index] = target[index].copy(active = active)
            written("domain-toggle")
        }

        override suspend fun removeDomainRule(
            scope: ProfileScope,
            credential: AccountCredential,
            kind: DomainListKind,
            domain: String,
        ) {
            check(scope.accountId == credential.accountId)
            val target = if (kind == DomainListKind.ALLOWLIST) allowlist else denylist
            target.removeAll { it.id == domain }
            written("domain-remove")
        }

        override suspend fun replaceDomainList(
            scope: ProfileScope,
            credential: AccountCredential,
            kind: DomainListKind,
            entries: List<ProfileRule>,
        ) {
            check(scope.accountId == credential.accountId)
            val target = if (kind == DomainListKind.ALLOWLIST) allowlist else denylist
            target.clear()
            target.addAll(entries)
            written("domain-replace")
        }

        override suspend fun addRewrite(
            scope: ProfileScope,
            credential: AccountCredential,
            name: String,
            content: String,
        ): String {
            check(scope.accountId == credential.accountId)
            val id = "rw-${rewrites.size + 1}"
            rewrites += ProfileRewrite(name, "A", content, id = id)
            written("rewrite-add")
            return id
        }

        override suspend fun removeRewrite(
            scope: ProfileScope,
            credential: AccountCredential,
            rewriteId: String,
        ) {
            check(scope.accountId == credential.accountId)
            if (failNextRewriteDelete) {
                failNextRewriteDelete = false
                throw AccountFailure(AccountError.FORBIDDEN)
            }
            rewrites.removeAll { it.id == rewriteId }
            written("rewrite-remove")
        }

        override suspend fun updateSettingsBoolean(
            scope: ProfileScope,
            credential: AccountCredential,
            setting: ProfileSetting,
            enabled: Boolean,
        ) {
            check(scope.accountId == credential.accountId)
            securitySettings[setting] = enabled
            written("settings-bool")
        }

        override suspend fun updateLogRetention(
            scope: ProfileScope,
            credential: AccountCredential,
            retentionSeconds: Long,
        ) {
            check(scope.accountId == credential.accountId)
            this.retentionSeconds = retentionSeconds
            written("settings-retention")
        }

        override suspend fun updateLogLocation(
            scope: ProfileScope,
            credential: AccountCredential,
            location: String,
        ) {
            check(scope.accountId == credential.accountId)
            this.logLocation = location
            written("settings-location")
        }

        override suspend fun getProfileSetup(
            scope: ProfileScope,
            credential: AccountCredential,
        ): ProfileSetupInfo =
            ProfileSetupInfo(
                scope = scope,
                privateDnsHostname = "${scope.profileId.value}.dns.nextdns.io",
            )

        override suspend fun getAnalytics(
            scope: ProfileScope,
            credential: AccountCredential,
            query: AnalyticsQuery,
        ): AnalyticsPage = AnalyticsPage(query.dimension, emptyList(), null)

        override suspend fun getLogs(
            scope: ProfileScope,
            credential: AccountCredential,
            query: LogsQuery,
        ): LogPage = LogPage(emptyList(), null, null)

        override fun streamLogs(
            scope: ProfileScope,
            credential: AccountCredential,
            lastEventId: String?,
        ): Flow<LogEntry> = emptyFlow()

        override suspend fun downloadLogsCsv(
            scope: ProfileScope,
            credential: AccountCredential,
        ): String = ""

        override suspend fun clearLogs(
            scope: ProfileScope,
            credential: AccountCredential,
        ) = Unit

        override suspend fun listMembers(
            scope: ProfileScope,
            credential: AccountCredential,
        ): List<ProfileMember> = emptyList()

        override suspend fun inviteMember(
            scope: ProfileScope,
            credential: AccountCredential,
            email: String,
            role: SharedRole,
        ) = Unit

        override suspend fun updateMemberRole(
            scope: ProfileScope,
            credential: AccountCredential,
            email: String,
            role: SharedRole,
        ) = Unit

        override suspend fun revokeMember(
            scope: ProfileScope,
            credential: AccountCredential,
            email: String,
        ) = Unit

        override suspend fun createProfile(
            credential: AccountCredential,
            name: String?,
        ): ProfileId {
            val id = ProfileId("created-fixture")
            profiles += ProfileRef(ProfileScope(credential.accountId, id), name, ProfileRole.OWNER)
            written("create")
            return id
        }

        override suspend fun renameProfile(
            scope: ProfileScope,
            credential: AccountCredential,
            name: String?,
        ) {
            check(scope.accountId == credential.accountId)
            profiles = profiles.map { if (it.scope == scope) it.copy(name = name) else it }
            written("rename")
        }

        override suspend fun removeProfile(
            scope: ProfileScope,
            credential: AccountCredential,
        ) {
            check(scope.accountId == credential.accountId)
            profiles = profiles.filterNot { it.scope == scope }
            written("remove")
        }

        private fun written(action: String) {
            writes += action
            if (disconnectAfterWrite) throw AccountFailure(AccountError.NETWORK)
        }
    }

    private class MemoryStore : AccountsStore {
        val savedKeys = mutableMapOf<AccountId, ApiKey>()
        var snapshot = AccountWorkspace()

        override fun workspace(): AccountWorkspace = snapshot

        override fun add(
            account: AccountRef,
            key: ApiKey,
        ): AccountWorkspace {
            savedKeys[account.id] = key
            snapshot = AccountWorkspace(snapshot.accounts + account, account.id)
            return snapshot
        }

        override fun key(accountId: AccountId): ApiKey = savedKeys.getValue(accountId)

        override fun activate(accountId: AccountId): AccountWorkspace = error("Not exercised")

        override fun remove(accountId: AccountId): AccountWorkspace {
            if (snapshot.accounts.none { it.id == accountId }) throw AccountFailure(AccountError.LOCAL_STORAGE)
            savedKeys.remove(accountId)
            val remaining = snapshot.accounts.filterNot { it.id == accountId }
            val nextActive = if (snapshot.activeAccountId == accountId) remaining.firstOrNull()?.id else snapshot.activeAccountId
            snapshot = AccountWorkspace(remaining, nextActive)
            return snapshot
        }

        override fun clearAll(): AccountWorkspace {
            savedKeys.clear()
            snapshot = AccountWorkspace()
            return snapshot
        }

        override fun select(scope: ProfileScope): AccountWorkspace {
            check(snapshot.activeAccountId == scope.accountId)
            snapshot =
                snapshot.copy(
                    accounts =
                        snapshot.accounts.map { account ->
                            if (account.id == scope.accountId) account.copy(selectedProfileId = scope.profileId) else account
                        },
                )
            return snapshot
        }

        override fun clearSelection(scope: ProfileScope): Boolean {
            val current = snapshot.accounts.first { it.id == scope.accountId }
            if (current.selectedProfileId != scope.profileId) return false
            snapshot =
                snapshot.copy(
                    accounts =
                        snapshot.accounts.map {
                            if (it.id == scope.accountId) it.copy(selectedProfileId = null) else it
                        },
                )
            return true
        }

        override fun recordValidation(
            accountId: AccountId,
            clock: Clock,
            accessibleProfiles: Set<ProfileId>,
        ) = Unit
    }

    @Test
    fun clearAllLocalDataRemovesAllAccountsAndKeys() =
        runTest {
            val store = MemoryStore()
            val repository = AccountsRepository(store, RecordingApi(), StandardTestDispatcher(testScheduler))
            store.add(AccountRef(AccountId("a1"), "Home", Instant.EPOCH, Instant.EPOCH, ProfileId("p1")), ApiKey("fake-1"))
            store.add(AccountRef(AccountId("a2"), "Work", Instant.EPOCH, Instant.EPOCH, ProfileId("p2")), ApiKey("fake-2"))
            val cleared = repository.clearAllLocalData()
            assertTrue(cleared.accounts.isEmpty())
            assertNull(cleared.activeAccountId)
            assertTrue(store.savedKeys.isEmpty())
        }
}
