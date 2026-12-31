// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.AccountRepository
import org.dnscompanion.app.accounts.domain.AccountWorkspace
import org.dnscompanion.app.accounts.domain.ConnectAccount
import org.dnscompanion.app.accounts.domain.GetActiveProfileDetails
import org.dnscompanion.app.accounts.domain.ProfileDetails
import org.dnscompanion.app.accounts.domain.ProfileList
import org.dnscompanion.app.accounts.domain.ProfileScope

data class AccountsUiState(
    val workspace: AccountWorkspace? = null,
    val profiles: ProfileList? = null,
    val loadingProfiles: Boolean = false,
    val busy: Boolean = false,
    val adding: Boolean = false,
    val error: AccountError? = null,
    val formError: AccountError? = null,
) {
    val activeProfiles get() = profiles?.takeIf { it.accountId == workspace?.activeAccountId }
    val selectedProfile
        get() = activeProfiles?.profiles?.firstOrNull { it.scope.profileId == workspace?.activeAccount?.selectedProfileId }
    val selectedScope get() = selectedProfile?.scope
}

internal sealed interface ProfileDetailsState {
    data object Loading : ProfileDetailsState

    data class Ready(
        val details: ProfileDetails,
    ) : ProfileDetailsState

    data class Failed(
        val error: AccountError,
    ) : ProfileDetailsState
}

class AccountsViewModel(
    private val repository: AccountRepository,
) : ViewModel() {
    private val connectAccount = ConnectAccount(repository)
    private val getActiveProfileDetails = GetActiveProfileDetails(repository)
    private val mutableState = MutableStateFlow(AccountsUiState())
    val state = mutableState.asStateFlow()
    private var profileJob: Job? = null

    internal fun profileDetails(scope: ProfileScope) =
        flow {
            try {
                requireSelectedProfile(scope)
                val details = getActiveProfileDetails(scope)
                requireSelectedProfile(scope)
                emit(ProfileDetailsState.Ready(details))
            } catch (failure: AccountFailure) {
                emit(ProfileDetailsState.Failed(failure.error))
            }
        }

    private fun requireSelectedProfile(scope: ProfileScope) {
        if (state.value.selectedScope != scope) throw AccountFailure(AccountError.PROFILE_UNAVAILABLE)
    }

    init {
        loadWorkspace()
    }

    fun loadWorkspace() =
        runLocal {
            val workspace = repository.workspace()
            mutableState.update { it.copy(workspace = workspace) }
            workspace.activeAccountId?.let(::loadProfiles)
        }

    fun startAdding() {
        if (!state.value.busy && state.value.workspace != null) {
            mutableState.update { it.copy(adding = true, formError = null) }
        }
    }

    fun cancelAdding() {
        if (!state.value.busy) mutableState.update { it.copy(adding = false, formError = null) }
    }

    fun addAccount(
        label: String,
        apiKey: String,
    ) {
        if (!state.value.adding || state.value.busy) return
        mutableState.update { it.copy(busy = true, formError = null) }
        viewModelScope.launch {
            try {
                val connected = connectAccount(label, apiKey)
                profileJob?.cancel()
                mutableState.update {
                    it.copy(
                        workspace = connected.workspace,
                        profiles = connected.profiles,
                        loadingProfiles = false,
                        adding = false,
                        error = null,
                    )
                }
            } catch (failure: AccountFailure) {
                mutableState.update { it.copy(formError = failure.error) }
            } finally {
                mutableState.update { it.copy(busy = false) }
            }
        }
    }

    fun switchAccount(accountId: AccountId) {
        val current = state.value
        if (current.busy || current.workspace?.activeAccountId == accountId) return
        profileJob?.cancel()
        mutableState.update { it.copy(profiles = null, loadingProfiles = false) }
        runLocal {
            val workspace = repository.switchAccount(accountId)
            mutableState.update { it.copy(workspace = workspace) }
            loadProfiles(accountId)
        }
    }

    fun refreshProfiles() {
        val current = state.value
        if (current.busy || current.loadingProfiles) return
        current.workspace?.activeAccountId?.let(::loadProfiles)
    }

    fun selectProfile(scope: ProfileScope) {
        if (state.value.activeProfiles
                ?.profiles
                ?.none { it.scope == scope } != false
        ) {
            return
        }
        runLocal {
            val workspace = repository.selectProfile(scope)
            mutableState.update { it.copy(workspace = workspace) }
        }
    }

    private fun loadProfiles(accountId: AccountId) {
        profileJob?.cancel()
        mutableState.update { it.copy(profiles = null, loadingProfiles = true, error = null) }
        profileJob =
            viewModelScope.launch {
                try {
                    val profiles = repository.refresh(accountId)
                    ensureActive()
                    updateAccount(accountId) { it.copy(profiles = profiles, loadingProfiles = false) }
                } catch (failure: AccountFailure) {
                    ensureActive()
                    updateAccount(accountId) { it.copy(error = failure.error, loadingProfiles = false) }
                }
            }
    }

    private fun updateAccount(
        accountId: AccountId,
        update: (AccountsUiState) -> AccountsUiState,
    ) {
        mutableState.update { if (it.workspace?.activeAccountId == accountId) update(it) else it }
    }

    private fun runLocal(action: suspend () -> Unit) {
        if (state.value.busy) return
        mutableState.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                action()
            } catch (failure: AccountFailure) {
                mutableState.update { it.copy(error = failure.error) }
            } finally {
                mutableState.update { it.copy(busy = false) }
            }
        }
    }
}
