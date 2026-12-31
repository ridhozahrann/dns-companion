// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.domain

import kotlinx.coroutines.flow.Flow
import java.time.Instant

@JvmInline
value class AccountId(
    val value: String,
)

@JvmInline
value class ProfileId(
    val value: String,
)

data class ProfileScope(
    val accountId: AccountId,
    val profileId: ProfileId,
)

data class AccountRef(
    val id: AccountId,
    val label: String,
    val createdAt: Instant,
    val lastValidatedAt: Instant,
    val selectedProfileId: ProfileId?,
)

data class AccountWorkspace(
    val accounts: List<AccountRef> = emptyList(),
    val activeAccountId: AccountId? = null,
) {
    val activeAccount: AccountRef?
        get() = accounts.firstOrNull { it.id == activeAccountId }
}

enum class ProfileRole { OWNER, EDITOR, VIEWER, UNKNOWN }

data class ProfileRef(
    val scope: ProfileScope,
    val name: String?,
    val role: ProfileRole,
)

data class ProfileList(
    val accountId: AccountId,
    val profiles: List<ProfileRef>,
)

data class ConnectedAccount(
    val workspace: AccountWorkspace,
    val profiles: ProfileList,
)

class ApiKey(
    val value: String,
) {
    override fun toString(): String = "[redacted]"
}

enum class AccountError {
    LABEL_REQUIRED,
    LABEL_TOO_LONG,
    DUPLICATE_LABEL,
    INVALID_KEY_INPUT,
    AUTHENTICATION,
    FORBIDDEN,
    PROFILE_UNAVAILABLE,
    PROFILE_CHANGED,
    PROFILE_NAME_INVALID,
    DUPLICATE_PROFILE_NAME,
    DUPLICATE_ENTRY,
    PROFILE_WRITE_REJECTED,
    RATE_LIMITED,
    NETWORK,
    SERVICE_UNAVAILABLE,
    API_RESPONSE,
    KEY_UNAVAILABLE,
    LOCAL_STORAGE,
    UNSUPPORTED_BACKUP_VERSION,
    TAMPERED_BACKUP,
}

class AccountFailure(
    val error: AccountError,
) : Exception(error.name)

interface AccountRepository {
    suspend fun workspace(): AccountWorkspace

    suspend fun connect(
        label: String,
        key: ApiKey,
    ): ConnectedAccount

    suspend fun switchAccount(accountId: AccountId): AccountWorkspace

    suspend fun removeAccount(accountId: AccountId): AccountWorkspace

    suspend fun refresh(accountId: AccountId): ProfileList

    suspend fun selectProfile(scope: ProfileScope): AccountWorkspace

    suspend fun readConfiguration(scope: ProfileScope): ProfileDetails

    suspend fun readConfigurationForCompare(scope: ProfileScope): ProfileDetails

    suspend fun updateSecuritySetting(
        scope: ProfileScope,
        setting: ProfileSetting,
        enabled: Boolean,
    ): SettingUpdateResult

    suspend fun updatePrivacySetting(
        scope: ProfileScope,
        setting: ProfileSetting,
        enabled: Boolean,
    ): SettingUpdateResult

    suspend fun loadPrivacyCatalog(
        scope: ProfileScope,
        kind: PrivacyCatalogKind,
    ): List<CatalogEntry>

    suspend fun addPrivacyCatalogItem(
        scope: ProfileScope,
        kind: PrivacyCatalogKind,
        entryId: String,
    ): SettingUpdateResult

    suspend fun removePrivacyCatalogItem(
        scope: ProfileScope,
        kind: PrivacyCatalogKind,
        entryId: String,
    ): SettingUpdateResult

    suspend fun updateParentalSetting(
        scope: ProfileScope,
        setting: ProfileSetting,
        enabled: Boolean,
    ): SettingUpdateResult

    suspend fun loadParentalCatalog(
        scope: ProfileScope,
        kind: ParentalCatalogKind,
    ): List<CatalogEntry>

    suspend fun addParentalRule(
        scope: ProfileScope,
        kind: ParentalCatalogKind,
        entryId: String,
        active: Boolean,
        recreation: Boolean,
    ): SettingUpdateResult

    suspend fun updateParentalRule(
        scope: ProfileScope,
        kind: ParentalCatalogKind,
        entryId: String,
        active: Boolean,
        recreation: Boolean,
    ): SettingUpdateResult

    suspend fun removeParentalRule(
        scope: ProfileScope,
        kind: ParentalCatalogKind,
        entryId: String,
    ): SettingUpdateResult

    suspend fun updateRecreationSchedule(
        scope: ProfileScope,
        schedule: RecreationSchedule,
    ): SettingUpdateResult

    suspend fun addDomainRule(
        scope: ProfileScope,
        kind: DomainListKind,
        domain: String,
        active: Boolean,
    ): SettingUpdateResult

    suspend fun updateDomainRuleActive(
        scope: ProfileScope,
        kind: DomainListKind,
        domain: String,
        active: Boolean,
    ): SettingUpdateResult

    suspend fun removeDomainRule(
        scope: ProfileScope,
        kind: DomainListKind,
        domain: String,
    ): SettingUpdateResult

    suspend fun replaceDomainList(
        scope: ProfileScope,
        kind: DomainListKind,
        entries: List<ProfileRule>,
    ): SettingUpdateResult

    suspend fun addRewrite(
        scope: ProfileScope,
        name: String,
        content: String,
    ): SettingUpdateResult

    suspend fun removeRewrite(
        scope: ProfileScope,
        rewriteId: String,
    ): SettingUpdateResult

    suspend fun replaceRewrite(
        scope: ProfileScope,
        oldRewriteId: String,
        name: String,
        content: String,
    ): RewriteEditOutcome

    suspend fun updateSettingsBoolean(
        scope: ProfileScope,
        setting: ProfileSetting,
        enabled: Boolean,
    ): SettingUpdateResult

    suspend fun updateLogRetention(
        scope: ProfileScope,
        retentionSeconds: Long,
    ): SettingUpdateResult

    suspend fun updateLogLocation(
        scope: ProfileScope,
        location: String,
    ): SettingUpdateResult

    suspend fun readSetup(scope: ProfileScope): ProfileSetupInfo

    suspend fun readAnalytics(
        scope: ProfileScope,
        query: AnalyticsQuery,
    ): AnalyticsPage

    suspend fun readLogs(
        scope: ProfileScope,
        query: LogsQuery,
    ): LogPage

    fun streamLogs(
        scope: ProfileScope,
        lastEventId: String? = null,
    ): Flow<LogEntry>

    suspend fun downloadLogsCsv(scope: ProfileScope): String

    suspend fun clearLogs(scope: ProfileScope)

    suspend fun listMembers(scope: ProfileScope): List<ProfileMember>

    suspend fun inviteMember(
        scope: ProfileScope,
        email: String,
        role: SharedRole,
    ): List<ProfileMember>

    suspend fun updateMemberRole(
        scope: ProfileScope,
        email: String,
        role: SharedRole,
    ): List<ProfileMember>

    suspend fun revokeMember(
        scope: ProfileScope,
        email: String,
    ): List<ProfileMember>

    suspend fun prepareProfileEdit(edit: ProfileEdit): ProfileEditReview

    suspend fun applyProfileEdit(review: ProfileEditReview): ProfileEditResult

    suspend fun clearAllLocalData(): AccountWorkspace = AccountWorkspace(emptyList(), null)
}

class ConnectAccount(
    private val repository: AccountRepository,
) {
    suspend operator fun invoke(
        label: String,
        input: String,
    ): ConnectedAccount {
        val localLabel = label.trim()
        val key = input.trim()
        when {
            localLabel.isBlank() -> throw AccountFailure(AccountError.LABEL_REQUIRED)
            localLabel.length > 60 -> throw AccountFailure(AccountError.LABEL_TOO_LONG)
            key.isEmpty() || key.length > 4096 || key.any { it !in '!'..'~' } ->
                throw AccountFailure(AccountError.INVALID_KEY_INPUT)
        }
        return repository.connect(localLabel, ApiKey(key))
    }
}
