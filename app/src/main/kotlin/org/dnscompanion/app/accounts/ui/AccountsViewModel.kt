// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.dnscompanion.app.accounts.data.BackupCodec
import org.dnscompanion.app.accounts.data.PresetCodec
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.AccountRef
import org.dnscompanion.app.accounts.domain.AccountRepository
import org.dnscompanion.app.accounts.domain.AccountWorkspace
import org.dnscompanion.app.accounts.domain.AnalyticsPage
import org.dnscompanion.app.accounts.domain.AnalyticsQuery
import org.dnscompanion.app.accounts.domain.BackupImportResult
import org.dnscompanion.app.accounts.domain.BulkEditCoordinator
import org.dnscompanion.app.accounts.domain.BulkExecutionSummary
import org.dnscompanion.app.accounts.domain.BulkTargetPreflight
import org.dnscompanion.app.accounts.domain.CatalogEntry
import org.dnscompanion.app.accounts.domain.ClearLogs
import org.dnscompanion.app.accounts.domain.ConfigurationComparison
import org.dnscompanion.app.accounts.domain.ConnectAccount
import org.dnscompanion.app.accounts.domain.CuratedPresets
import org.dnscompanion.app.accounts.domain.DomainListKind
import org.dnscompanion.app.accounts.domain.DownloadLogsCsv
import org.dnscompanion.app.accounts.domain.GetActiveProfileDetails
import org.dnscompanion.app.accounts.domain.GetAnalytics
import org.dnscompanion.app.accounts.domain.GetLogs
import org.dnscompanion.app.accounts.domain.GetProfileSetup
import org.dnscompanion.app.accounts.domain.LogEntry
import org.dnscompanion.app.accounts.domain.LogPage
import org.dnscompanion.app.accounts.domain.LogsQuery
import org.dnscompanion.app.accounts.domain.ManageDnsRewrites
import org.dnscompanion.app.accounts.domain.ManageDomainLists
import org.dnscompanion.app.accounts.domain.ManageParentalCatalog
import org.dnscompanion.app.accounts.domain.ManagePrivacyCatalog
import org.dnscompanion.app.accounts.domain.ManageProfiles
import org.dnscompanion.app.accounts.domain.ManageSharing
import org.dnscompanion.app.accounts.domain.MutationCoordinator
import org.dnscompanion.app.accounts.domain.ParentalCatalogKind
import org.dnscompanion.app.accounts.domain.PresetApplier
import org.dnscompanion.app.accounts.domain.PresetImportResult
import org.dnscompanion.app.accounts.domain.PresetManifest
import org.dnscompanion.app.accounts.domain.PresetPlanner
import org.dnscompanion.app.accounts.domain.PresetPreview
import org.dnscompanion.app.accounts.domain.PrivacyCatalogKind
import org.dnscompanion.app.accounts.domain.ProfileAction
import org.dnscompanion.app.accounts.domain.ProfileConfiguration
import org.dnscompanion.app.accounts.domain.ProfileDetails
import org.dnscompanion.app.accounts.domain.ProfileEdit
import org.dnscompanion.app.accounts.domain.ProfileEditReview
import org.dnscompanion.app.accounts.domain.ProfileList
import org.dnscompanion.app.accounts.domain.ProfileMember
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.ProfileRewrite
import org.dnscompanion.app.accounts.domain.ProfileRule
import org.dnscompanion.app.accounts.domain.ProfileScope
import org.dnscompanion.app.accounts.domain.ProfileSetting
import org.dnscompanion.app.accounts.domain.ProfileSnapshot
import org.dnscompanion.app.accounts.domain.RecreationSchedule
import org.dnscompanion.app.accounts.domain.RestorationOutcome
import org.dnscompanion.app.accounts.domain.SettingUpdateResult
import org.dnscompanion.app.accounts.domain.SharedRole
import org.dnscompanion.app.accounts.domain.SnapshotRepository
import org.dnscompanion.app.accounts.domain.StreamLogs
import org.dnscompanion.app.accounts.domain.UpdateParentalSetting
import org.dnscompanion.app.accounts.domain.UpdatePrivacySetting
import org.dnscompanion.app.accounts.domain.UpdateProfileSetting
import org.dnscompanion.app.accounts.domain.UpdateRecreationSchedule
import org.dnscompanion.app.accounts.domain.UpdateSecuritySetting
import org.dnscompanion.app.accounts.domain.canEditConfiguration
import org.dnscompanion.app.accounts.domain.compareConfigurations
import java.time.Instant

data class AccountsUiState(
    val workspace: AccountWorkspace? = null,
    val profiles: ProfileList? = null,
    val loadingProfiles: Boolean = false,
    val busy: Boolean = false,
    val adding: Boolean = false,
    val error: AccountError? = null,
    val formError: AccountError? = null,
    val profileDialog: ProfileDialog? = null,
    val profileNotice: ProfileNotice? = null,
    val removeAccountTarget: AccountRef? = null,
    val accountRemovedNotice: Boolean = false,
    val localDataClearedNotice: Boolean = false,
) {
    val activeProfiles get() = profiles?.takeIf { it.accountId == workspace?.activeAccountId }
    val selectedProfile
        get() = activeProfiles?.profiles?.firstOrNull { it.scope.profileId == workspace?.activeAccount?.selectedProfileId }
    val selectedScope get() = selectedProfile?.scope
}

data class ProfileDialog(
    val action: ProfileAction,
    val accountId: AccountId,
    val accountLabel: String,
    val target: ProfileRef?,
    val review: ProfileEditReview? = null,
    val error: AccountError? = null,
)

data class ProfileNotice(
    val action: ProfileAction,
    val verified: Boolean,
    val localSelectionError: Boolean,
)

internal sealed interface ProfileDetailsState {
    data object Loading : ProfileDetailsState

    data class Ready(
        val details: ProfileDetails,
    ) : ProfileDetailsState

    data class Failed(
        val error: AccountError,
    ) : ProfileDetailsState
}

internal sealed interface SettingUpdateOutcome {
    data class Updated(
        val details: ProfileDetails,
        val verified: Boolean,
    ) : SettingUpdateOutcome

    data object Unverified : SettingUpdateOutcome

    data class Failed(
        val error: AccountError,
    ) : SettingUpdateOutcome
}

internal sealed interface CatalogState {
    data object Idle : CatalogState

    data object Loading : CatalogState

    data class Ready(
        val entries: List<CatalogEntry>,
    ) : CatalogState

    data class Failed(
        val error: AccountError,
    ) : CatalogState
}

class AccountsViewModel(
    private val repository: AccountRepository,
    private val snapshots: SnapshotRepository? = null,
) : ViewModel() {
    private val mutationCoordinator = MutationCoordinator(repository)
    private val presetApplier = PresetApplier(repository, snapshots)
    private val bulkCoordinator = BulkEditCoordinator(repository, snapshots)
    private val getAnalytics = GetAnalytics(repository)
    private val getLogs = GetLogs(repository)
    private val streamLogsUseCase = StreamLogs(repository)
    private val downloadLogsCsvUseCase = DownloadLogsCsv(repository)
    private val clearLogsUseCase = ClearLogs(repository)
    private val manageSharing = ManageSharing(repository)
    private val connectAccount = ConnectAccount(repository)
    private val getActiveProfileDetails = GetActiveProfileDetails(repository)
    private val getProfileSetup = GetProfileSetup(repository)
    private val updateSecuritySetting = UpdateSecuritySetting(repository)
    private val updatePrivacySetting = UpdatePrivacySetting(repository)
    private val managePrivacyCatalog = ManagePrivacyCatalog(repository)
    private val updateParentalSetting = UpdateParentalSetting(repository)
    private val manageParentalCatalog = ManageParentalCatalog(repository)
    private val updateRecreation = UpdateRecreationSchedule(repository)
    private val manageDomainLists = ManageDomainLists(repository)
    private val manageDnsRewrites = ManageDnsRewrites(repository)
    private val updateProfileSetting = UpdateProfileSetting(repository)
    private val manageProfiles = ManageProfiles(repository)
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

    internal fun profileSetup(scope: ProfileScope) =
        flow {
            try {
                requireSelectedProfile(scope)
                val info = getProfileSetup(scope)
                requireSelectedProfile(scope)
                emit(ProfileSetupState.Ready(info))
            } catch (failure: AccountFailure) {
                emit(ProfileSetupState.Failed(failure.error))
            }
        }

    internal suspend fun updateSecurity(
        scope: ProfileScope,
        setting: ProfileSetting,
        enabled: Boolean,
    ): SettingUpdateOutcome = executeSettingUpdate(scope) { updateSecuritySetting(scope, setting, enabled) }

    internal suspend fun updatePrivacy(
        scope: ProfileScope,
        setting: ProfileSetting,
        enabled: Boolean,
    ): SettingUpdateOutcome = executeSettingUpdate(scope) { updatePrivacySetting(scope, setting, enabled) }

    internal suspend fun loadCatalog(
        scope: ProfileScope,
        kind: PrivacyCatalogKind,
    ): CatalogState =
        try {
            requireSelectedProfile(scope)
            val entries = managePrivacyCatalog.load(scope, kind)
            requireSelectedProfile(scope)
            CatalogState.Ready(entries)
        } catch (failure: AccountFailure) {
            CatalogState.Failed(failure.error)
        }

    internal suspend fun addPrivacyItem(
        scope: ProfileScope,
        kind: PrivacyCatalogKind,
        entryId: String,
    ): SettingUpdateOutcome = executeSettingUpdate(scope) { managePrivacyCatalog.add(scope, kind, entryId) }

    internal suspend fun removePrivacyItem(
        scope: ProfileScope,
        kind: PrivacyCatalogKind,
        entryId: String,
    ): SettingUpdateOutcome = executeSettingUpdate(scope) { managePrivacyCatalog.remove(scope, kind, entryId) }

    internal suspend fun updateParental(
        scope: ProfileScope,
        setting: ProfileSetting,
        enabled: Boolean,
    ): SettingUpdateOutcome = executeSettingUpdate(scope) { updateParentalSetting(scope, setting, enabled) }

    internal suspend fun loadParentalCatalog(
        scope: ProfileScope,
        kind: ParentalCatalogKind,
    ): CatalogState =
        try {
            requireSelectedProfile(scope)
            val entries = manageParentalCatalog.load(scope, kind)
            requireSelectedProfile(scope)
            CatalogState.Ready(entries)
        } catch (failure: AccountFailure) {
            CatalogState.Failed(failure.error)
        }

    internal suspend fun addParentalRule(
        scope: ProfileScope,
        kind: ParentalCatalogKind,
        entryId: String,
        active: Boolean,
        recreation: Boolean,
    ): SettingUpdateOutcome = executeSettingUpdate(scope) { manageParentalCatalog.add(scope, kind, entryId, active, recreation) }

    internal suspend fun updateParentalRule(
        scope: ProfileScope,
        kind: ParentalCatalogKind,
        entryId: String,
        active: Boolean,
        recreation: Boolean,
    ): SettingUpdateOutcome = executeSettingUpdate(scope) { manageParentalCatalog.update(scope, kind, entryId, active, recreation) }

    internal suspend fun removeParentalRule(
        scope: ProfileScope,
        kind: ParentalCatalogKind,
        entryId: String,
    ): SettingUpdateOutcome = executeSettingUpdate(scope) { manageParentalCatalog.remove(scope, kind, entryId) }

    internal suspend fun updateRecreationSchedule(
        scope: ProfileScope,
        schedule: RecreationSchedule,
    ): SettingUpdateOutcome = executeSettingUpdate(scope) { updateRecreation(scope, schedule) }

    internal suspend fun addDomainRule(
        scope: ProfileScope,
        kind: DomainListKind,
        domain: String,
        active: Boolean = true,
    ): SettingUpdateOutcome = executeSettingUpdate(scope) { manageDomainLists.add(scope, kind, domain, active) }

    internal suspend fun setDomainRuleActive(
        scope: ProfileScope,
        kind: DomainListKind,
        domainId: String,
        active: Boolean,
    ): SettingUpdateOutcome = executeSettingUpdate(scope) { manageDomainLists.setActive(scope, kind, domainId, active) }

    internal suspend fun removeDomainRule(
        scope: ProfileScope,
        kind: DomainListKind,
        domainId: String,
    ): SettingUpdateOutcome = executeSettingUpdate(scope) { manageDomainLists.remove(scope, kind, domainId) }

    internal suspend fun replaceDomainList(
        scope: ProfileScope,
        kind: DomainListKind,
        entries: List<ProfileRule>,
    ): SettingUpdateOutcome = executeSettingUpdate(scope) { manageDomainLists.replaceAll(scope, kind, entries) }

    internal suspend fun addRewrite(
        scope: ProfileScope,
        existing: List<ProfileRewrite>,
        name: String,
        content: String,
    ): SettingUpdateOutcome = executeSettingUpdate(scope) { manageDnsRewrites.add(scope, existing, name, content) }

    internal suspend fun removeRewrite(
        scope: ProfileScope,
        rewriteId: String,
    ): SettingUpdateOutcome = executeSettingUpdate(scope) { manageDnsRewrites.remove(scope, rewriteId) }

    internal suspend fun replaceRewrite(
        scope: ProfileScope,
        existing: List<ProfileRewrite>,
        oldRewriteId: String,
        name: String,
        content: String,
    ): SettingUpdateOutcome =
        try {
            requireSelectedProfile(scope)
            val selected = state.value.selectedProfile ?: throw AccountFailure(AccountError.PROFILE_UNAVAILABLE)
            if (!selected.role.canEditConfiguration()) {
                SettingUpdateOutcome.Failed(AccountError.FORBIDDEN)
            } else {
                val outcome = manageDnsRewrites.replace(scope, existing, oldRewriteId, name, content)
                requireSelectedProfile(scope)
                val details = outcome.details
                when {
                    outcome.added && !outcome.removedOld && details != null ->
                        SettingUpdateOutcome.Updated(details, verified = false)
                    details != null -> SettingUpdateOutcome.Updated(details, outcome.verified)
                    else -> SettingUpdateOutcome.Unverified
                }
            }
        } catch (failure: AccountFailure) {
            if (failure.error == AccountError.FORBIDDEN || failure.error == AccountError.PROFILE_UNAVAILABLE) {
                refreshProfiles()
            }
            SettingUpdateOutcome.Failed(failure.error)
        }

    internal suspend fun updateSettingsToggle(
        scope: ProfileScope,
        setting: ProfileSetting,
        enabled: Boolean,
    ): SettingUpdateOutcome = executeSettingUpdate(scope) { updateProfileSetting.toggle(scope, setting, enabled) }

    internal suspend fun updateLogRetention(
        scope: ProfileScope,
        seconds: Long,
    ): SettingUpdateOutcome = executeSettingUpdate(scope) { updateProfileSetting.updateRetention(scope, seconds) }

    internal suspend fun updateLogLocation(
        scope: ProfileScope,
        location: String,
    ): SettingUpdateOutcome = executeSettingUpdate(scope) { updateProfileSetting.updateLogLocation(scope, location) }

    internal suspend fun listSnapshots(scope: ProfileScope): List<ProfileSnapshot> = snapshots?.listSnapshots(scope).orEmpty()

    internal suspend fun captureSnapshot(
        scope: ProfileScope,
        originLabel: String?,
        configuration: ProfileConfiguration,
    ): ProfileSnapshot? = snapshots?.saveSnapshot(scope, originLabel, configuration)

    internal suspend fun deleteSnapshot(
        scope: ProfileScope,
        snapshotId: String,
    ) {
        snapshots?.deleteSnapshot(scope, snapshotId)
    }

    internal fun exportBackupJson(
        configuration: ProfileConfiguration,
        originLabel: String?,
    ): String = BackupCodec.exportJson(configuration, Instant.now(), originLabel)

    internal fun importBackupJson(
        raw: String,
        targetScope: ProfileScope,
    ): BackupImportResult = BackupCodec.importJson(raw, targetScope)

    internal suspend fun restoreConfiguration(
        scope: ProfileScope,
        current: ProfileConfiguration,
        target: ProfileConfiguration,
    ): RestorationOutcome {
        requireSelectedProfile(scope)
        val selected = state.value.selectedProfile ?: throw AccountFailure(AccountError.PROFILE_UNAVAILABLE)
        if (!selected.role.canEditConfiguration()) throw AccountFailure(AccountError.FORBIDDEN)
        return mutationCoordinator.restoreSupportedSettings(scope, current, target)
    }

    internal suspend fun compareWithProfile(
        leftScope: ProfileScope,
        rightScope: ProfileScope,
    ): ConfigurationComparison {
        val left = repository.readConfiguration(leftScope).configuration
        val right = repository.readConfigurationForCompare(rightScope).configuration
        return compareConfigurations(left, right)
    }

    internal fun curatedPresets(): List<PresetManifest> = CuratedPresets.all()

    internal fun previewPreset(
        manifest: PresetManifest,
        current: ProfileConfiguration,
        availableBlocklists: Set<String>? = null,
        availableNatives: Set<String>? = null,
    ): PresetPreview = PresetPlanner.preview(manifest, current, availableBlocklists, availableNatives)

    internal suspend fun applyPreset(
        scope: ProfileScope,
        originLabel: String?,
        current: ProfileConfiguration,
        preview: PresetPreview,
        selectedIndices: Set<Int>,
    ): RestorationOutcome {
        requireSelectedProfile(scope)
        val selected = state.value.selectedProfile ?: throw AccountFailure(AccountError.PROFILE_UNAVAILABLE)
        if (!selected.role.canEditConfiguration()) throw AccountFailure(AccountError.FORBIDDEN)
        return presetApplier.apply(scope, originLabel, current, preview, selectedIndices)
    }

    internal fun exportPresetJson(manifest: PresetManifest): String = PresetCodec.exportJson(manifest)

    internal fun importPresetJson(raw: String): PresetImportResult = PresetCodec.importJson(raw)

    internal suspend fun preflightBulkPreset(
        accountId: AccountId,
        targets: List<ProfileRef>,
        manifest: PresetManifest,
    ): List<BulkTargetPreflight> = bulkCoordinator.preflight(accountId, targets, manifest)

    internal suspend fun executeBulkPreset(
        accountId: AccountId,
        targets: List<ProfileRef>,
        manifest: PresetManifest,
    ): BulkExecutionSummary = bulkCoordinator.execute(accountId, targets, manifest)

    internal suspend fun readAnalytics(
        scope: ProfileScope,
        query: AnalyticsQuery,
    ): AnalyticsPage {
        requireSelectedProfile(scope)
        val page = getAnalytics(scope, query)
        requireSelectedProfile(scope)
        return page
    }

    internal suspend fun readLogs(
        scope: ProfileScope,
        query: LogsQuery,
    ): LogPage {
        requireSelectedProfile(scope)
        val page = getLogs(scope, query)
        requireSelectedProfile(scope)
        return page
    }

    internal fun streamLogs(
        scope: ProfileScope,
        lastEventId: String? = null,
    ): Flow<LogEntry> = streamLogsUseCase(scope, lastEventId)

    internal suspend fun downloadLogsCsv(scope: ProfileScope): String {
        requireSelectedProfile(scope)
        val csv = downloadLogsCsvUseCase(scope)
        requireSelectedProfile(scope)
        return csv
    }

    internal suspend fun clearLogs(scope: ProfileScope) {
        requireSelectedProfile(scope)
        val selected = state.value.selectedProfile ?: throw AccountFailure(AccountError.PROFILE_UNAVAILABLE)
        try {
            clearLogsUseCase(scope, selected.role)
        } catch (failure: AccountFailure) {
            if (failure.error == AccountError.FORBIDDEN) refreshProfiles()
            throw failure
        }
    }

    internal suspend fun listMembers(scope: ProfileScope): List<ProfileMember> {
        requireSelectedProfile(scope)
        val members = manageSharing.list(scope)
        requireSelectedProfile(scope)
        return members
    }

    internal suspend fun inviteMember(
        scope: ProfileScope,
        currentCount: Int,
        email: String,
        role: SharedRole,
    ): List<ProfileMember> {
        requireSelectedProfile(scope)
        val selected = state.value.selectedProfile ?: throw AccountFailure(AccountError.PROFILE_UNAVAILABLE)
        return try {
            manageSharing.invite(scope, selected.role, currentCount, email, role)
        } catch (failure: AccountFailure) {
            if (failure.error == AccountError.FORBIDDEN) refreshProfiles()
            throw failure
        }
    }

    internal suspend fun updateMemberRole(
        scope: ProfileScope,
        email: String,
        role: SharedRole,
    ): List<ProfileMember> {
        requireSelectedProfile(scope)
        val selected = state.value.selectedProfile ?: throw AccountFailure(AccountError.PROFILE_UNAVAILABLE)
        return try {
            manageSharing.updateRole(scope, selected.role, email, role)
        } catch (failure: AccountFailure) {
            if (failure.error == AccountError.FORBIDDEN) refreshProfiles()
            throw failure
        }
    }

    internal suspend fun revokeMember(
        scope: ProfileScope,
        email: String,
    ): List<ProfileMember> {
        requireSelectedProfile(scope)
        val selected = state.value.selectedProfile ?: throw AccountFailure(AccountError.PROFILE_UNAVAILABLE)
        return try {
            manageSharing.revoke(scope, selected.role, email)
        } catch (failure: AccountFailure) {
            if (failure.error == AccountError.FORBIDDEN) refreshProfiles()
            throw failure
        }
    }

    private suspend fun executeSettingUpdate(
        scope: ProfileScope,
        action: suspend () -> SettingUpdateResult,
    ): SettingUpdateOutcome =
        try {
            requireSelectedProfile(scope)
            val selected = state.value.selectedProfile ?: throw AccountFailure(AccountError.PROFILE_UNAVAILABLE)
            if (!selected.role.canEditConfiguration()) {
                SettingUpdateOutcome.Failed(AccountError.FORBIDDEN)
            } else {
                val result = action()
                requireSelectedProfile(scope)
                if (result.details != null) {
                    SettingUpdateOutcome.Updated(result.details, result.verified)
                } else {
                    SettingUpdateOutcome.Unverified
                }
            }
        } catch (failure: AccountFailure) {
            if (failure.error == AccountError.FORBIDDEN || failure.error == AccountError.PROFILE_UNAVAILABLE) {
                refreshProfiles()
            }
            SettingUpdateOutcome.Failed(failure.error)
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
            mutableState.update { it.copy(adding = true, formError = null, accountRemovedNotice = false) }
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
                        profileNotice = null,
                        accountRemovedNotice = false,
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
        mutableState.update { it.copy(profiles = null, loadingProfiles = false, profileNotice = null, accountRemovedNotice = false) }
        runLocal {
            val workspace = repository.switchAccount(accountId)
            mutableState.update { it.copy(workspace = workspace) }
            loadProfiles(accountId)
        }
    }

    fun requestRemoveAccount(accountId: AccountId) {
        val current = state.value
        if (current.busy || current.profileDialog != null || current.removeAccountTarget != null) return
        val target = current.workspace?.accounts?.firstOrNull { it.id == accountId } ?: return
        mutableState.update {
            it.copy(
                removeAccountTarget = target,
                profileNotice = null,
                accountRemovedNotice = false,
                error = null,
            )
        }
    }

    fun cancelRemoveAccount() {
        if (!state.value.busy) mutableState.update { it.copy(removeAccountTarget = null) }
    }

    fun confirmRemoveAccount() {
        val target = state.value.removeAccountTarget ?: return
        if (state.value.busy) return
        profileJob?.cancel()
        runLocal {
            val updated = repository.removeAccount(target.id)
            snapshots?.deleteAccountSnapshots(target.id)
            mutableState.update {
                it.copy(
                    workspace = updated,
                    profiles = null,
                    loadingProfiles = false,
                    removeAccountTarget = null,
                    profileDialog = null,
                    profileNotice = null,
                    accountRemovedNotice = true,
                    localDataClearedNotice = false,
                )
            }
            updated.activeAccountId?.let(::loadProfiles)
        }
    }

    fun clearAllLocalData(onCleared: () -> Unit = {}) {
        if (state.value.busy) return
        profileJob?.cancel()
        runLocal {
            val cleared = repository.clearAllLocalData()
            snapshots?.clearAll()
            mutableState.update {
                it.copy(
                    workspace = cleared,
                    profiles = null,
                    loadingProfiles = false,
                    adding = false,
                    error = null,
                    formError = null,
                    removeAccountTarget = null,
                    profileDialog = null,
                    profileNotice = null,
                    accountRemovedNotice = false,
                    localDataClearedNotice = true,
                )
            }
            onCleared()
        }
    }

    fun refreshProfiles() {
        val current = state.value
        if (current.busy || current.loadingProfiles) return
        mutableState.update { it.copy(profileNotice = null, accountRemovedNotice = false) }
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
            mutableState.update { it.copy(workspace = workspace, profileNotice = null, accountRemovedNotice = false) }
        }
    }

    fun openProfileAction(action: ProfileAction) {
        val current = state.value
        if (current.busy || current.loadingProfiles || current.profileDialog != null) return
        val account = current.workspace?.activeAccount ?: return
        val profile = current.selectedProfile
        if (action != ProfileAction.CREATE && (profile == null || !action.permits(profile.role))) return
        val dialog = ProfileDialog(action, account.id, account.label, profile.takeUnless { action == ProfileAction.CREATE })
        mutableState.update { it.copy(profileDialog = dialog, profileNotice = null, accountRemovedNotice = false) }
        if (action == ProfileAction.DELETE || action == ProfileAction.LEAVE) {
            val scope = dialog.target?.scope ?: return
            runProfileEdit(dialog) {
                val review = manageProfiles.prepare(ProfileEdit.Remove(scope, leave = action == ProfileAction.LEAVE))
                mutableState.update { it.copy(profileDialog = dialog.copy(review = review)) }
            }
        }
    }

    fun saveProfileName(input: String) {
        val dialog = state.value.profileDialog ?: return
        if (dialog.action != ProfileAction.CREATE && dialog.action != ProfileAction.RENAME) return
        runProfileEdit(dialog) {
            val name = manageProfiles.name(input)
            val edit =
                when (dialog.action) {
                    ProfileAction.CREATE -> ProfileEdit.Create(dialog.accountId, name)
                    ProfileAction.RENAME -> ProfileEdit.Rename(requireNotNull(dialog.target).scope, name)
                    ProfileAction.DELETE, ProfileAction.LEAVE -> return@runProfileEdit
                }
            applyProfileEdit(manageProfiles.prepare(edit))
        }
    }

    fun confirmProfileRemoval() {
        val dialog = state.value.profileDialog ?: return
        val review = dialog.review ?: return
        if (review.edit !is ProfileEdit.Remove) return
        runProfileEdit(dialog) { applyProfileEdit(review) }
    }

    fun closeProfileAction() {
        val current = state.value
        if (current.busy) return
        val error = current.profileDialog?.error
        mutableState.update { it.copy(profileDialog = null) }
        if (error == AccountError.PROFILE_CHANGED || error == AccountError.FORBIDDEN || error == AccountError.PROFILE_UNAVAILABLE) {
            refreshProfiles()
        }
    }

    private fun runProfileEdit(
        dialog: ProfileDialog,
        action: suspend () -> Unit,
    ) {
        if (state.value.busy || state.value.profileDialog != dialog) return
        runLocal(onFailure = { error ->
            mutableState.update { it.copy(profileDialog = dialog.copy(review = null, error = error)) }
        }, action = action)
    }

    private suspend fun applyProfileEdit(review: ProfileEditReview) {
        val result = manageProfiles.apply(review)
        updateAccount(review.edit.accountId) { current ->
            val workspace = current.workspace
            val updatedWorkspace =
                if (result.selectionCleared && workspace != null) {
                    workspace.copy(
                        accounts =
                            workspace.accounts.map { account ->
                                val scope = review.edit.scope
                                if (account.id == scope?.accountId && account.selectedProfileId == scope.profileId) {
                                    account.copy(selectedProfileId = null)
                                } else {
                                    account
                                }
                            },
                    )
                } else {
                    workspace
                }
            current.copy(
                workspace = updatedWorkspace,
                profileDialog = null,
                profiles = result.profiles,
                profileNotice = ProfileNotice(review.edit.action, result.verified, result.localSelectionError),
            )
        }
    }

    private fun loadProfiles(accountId: AccountId) {
        profileJob?.cancel()
        mutableState.update { it.copy(profiles = null, loadingProfiles = true, error = null) }
        profileJob =
            viewModelScope.launch {
                try {
                    val profiles = repository.refresh(accountId)
                    val workspace = repository.workspace()
                    ensureActive()
                    updateAccount(accountId) { current ->
                        current.copy(
                            workspace = workspace.takeIf { it.activeAccountId == accountId } ?: current.workspace,
                            profiles = profiles,
                            loadingProfiles = false,
                        )
                    }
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

    private fun runLocal(
        onFailure: (AccountError) -> Unit = { error -> mutableState.update { it.copy(error = error) } },
        action: suspend () -> Unit,
    ) {
        if (state.value.busy) return
        mutableState.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                action()
            } catch (failure: AccountFailure) {
                onFailure(failure.error)
            } finally {
                mutableState.update { it.copy(busy = false) }
            }
        }
    }
}
