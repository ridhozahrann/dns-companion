// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.AccountRef
import org.dnscompanion.app.accounts.domain.AccountRepository
import org.dnscompanion.app.accounts.domain.AccountWorkspace
import org.dnscompanion.app.accounts.domain.ApiKey
import org.dnscompanion.app.accounts.domain.ConnectedAccount
import org.dnscompanion.app.accounts.domain.ProfileConfiguration
import org.dnscompanion.app.accounts.domain.ProfileDetails
import org.dnscompanion.app.accounts.domain.ProfileList
import org.dnscompanion.app.accounts.domain.ProfileScope
import java.time.Clock
import java.util.UUID

internal data class AccountCredential(
    val accountId: AccountId,
    val key: ApiKey,
)

internal interface ProfilesApi {
    suspend fun listProfiles(credential: AccountCredential): ProfileList

    suspend fun getProfile(
        scope: ProfileScope,
        credential: AccountCredential,
    ): ProfileConfiguration
}

internal interface AccountsStore {
    fun workspace(): AccountWorkspace

    fun add(
        account: AccountRef,
        key: ApiKey,
    ): AccountWorkspace

    fun key(accountId: AccountId): ApiKey

    fun activate(accountId: AccountId): AccountWorkspace

    fun select(scope: ProfileScope): AccountWorkspace

    fun recordValidation(
        accountId: AccountId,
        clock: Clock,
    )
}

internal class AccountsRepository(
    private val store: AccountsStore,
    private val api: ProfilesApi,
    private val io: CoroutineDispatcher,
    private val clock: Clock = Clock.systemUTC(),
    private val newId: () -> AccountId = { AccountId(UUID.randomUUID().toString()) },
) : AccountRepository {
    override suspend fun workspace(): AccountWorkspace = withContext(io) { store.workspace() }

    override suspend fun connect(
        label: String,
        key: ApiKey,
    ): ConnectedAccount {
        if (workspace().accounts.any { it.label.equals(label, ignoreCase = true) }) {
            throw AccountFailure(AccountError.DUPLICATE_LABEL)
        }
        val accountId = newId()
        val profiles = api.listProfiles(AccountCredential(accountId, key))
        val validatedAt = clock.instant()
        val account = AccountRef(accountId, label, validatedAt, validatedAt, selectedProfileId = null)
        val workspace =
            withContext(io) {
                currentCoroutineContext().ensureActive()
                store.add(account, key)
            }
        return ConnectedAccount(workspace, profiles)
    }

    override suspend fun switchAccount(accountId: AccountId): AccountWorkspace = withContext(io) { store.activate(accountId) }

    override suspend fun refresh(accountId: AccountId): ProfileList {
        val credential = withContext(io) { AccountCredential(accountId, store.key(accountId)) }
        return api.listProfiles(credential).also {
            withContext(io) {
                currentCoroutineContext().ensureActive()
                store.recordValidation(accountId, clock)
            }
        }
    }

    override suspend fun selectProfile(scope: ProfileScope): AccountWorkspace = withContext(io) { store.select(scope) }

    override suspend fun readConfiguration(scope: ProfileScope): ProfileDetails {
        val credential =
            withContext(io) {
                checkActiveScope(scope)
                AccountCredential(scope.accountId, store.key(scope.accountId))
            }
        val configuration = api.getProfile(scope, credential)
        val fetchedAt = clock.instant()
        withContext(io) { checkActiveScope(scope) }
        if (configuration.scope != scope) throw AccountFailure(AccountError.API_RESPONSE)
        return ProfileDetails(configuration, fetchedAt)
    }

    private fun checkActiveScope(scope: ProfileScope) {
        val active = store.workspace().activeAccount
        if (active?.id != scope.accountId || active.selectedProfileId != scope.profileId) {
            throw AccountFailure(AccountError.PROFILE_UNAVAILABLE)
        }
    }
}
