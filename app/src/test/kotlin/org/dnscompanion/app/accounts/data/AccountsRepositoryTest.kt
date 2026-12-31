// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.data

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.AccountRef
import org.dnscompanion.app.accounts.domain.AccountWorkspace
import org.dnscompanion.app.accounts.domain.ApiKey
import org.dnscompanion.app.accounts.domain.ProfileConfiguration
import org.dnscompanion.app.accounts.domain.ProfileId
import org.dnscompanion.app.accounts.domain.ProfileList
import org.dnscompanion.app.accounts.domain.ProfileScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class AccountsRepositoryTest {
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

        override suspend fun listProfiles(credential: AccountCredential): ProfileList {
            requests += credential
            if (credential.key.value == "synthetic-invalid") throw AccountFailure(AccountError.AUTHENTICATION)
            return ProfileList(credential.accountId, emptyList())
        }

        override suspend fun getProfile(
            scope: ProfileScope,
            credential: AccountCredential,
        ): ProfileConfiguration {
            detailRequests += scope to credential
            return ProfileConfiguration(scope, name = null)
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

        override fun recordValidation(
            accountId: AccountId,
            clock: Clock,
        ) = Unit
    }
}
