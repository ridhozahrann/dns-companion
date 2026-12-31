// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.dnscompanion.app.accounts.domain.ALLOWED_LOG_LOCATIONS
import org.dnscompanion.app.accounts.domain.ALLOWED_RETENTION_SECONDS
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
import org.dnscompanion.app.accounts.domain.MAX_DOMAIN_LIST_BODY_BYTES
import org.dnscompanion.app.accounts.domain.MAX_DOMAIN_LIST_ENTRIES
import org.dnscompanion.app.accounts.domain.ParentalCatalogKind
import org.dnscompanion.app.accounts.domain.PrivacyCatalogKind
import org.dnscompanion.app.accounts.domain.ProfileConfiguration
import org.dnscompanion.app.accounts.domain.ProfileDetails
import org.dnscompanion.app.accounts.domain.ProfileEdit
import org.dnscompanion.app.accounts.domain.ProfileEditResult
import org.dnscompanion.app.accounts.domain.ProfileEditReview
import org.dnscompanion.app.accounts.domain.ProfileGroup
import org.dnscompanion.app.accounts.domain.ProfileId
import org.dnscompanion.app.accounts.domain.ProfileList
import org.dnscompanion.app.accounts.domain.ProfileMember
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.ProfileRole
import org.dnscompanion.app.accounts.domain.ProfileRule
import org.dnscompanion.app.accounts.domain.ProfileScope
import org.dnscompanion.app.accounts.domain.ProfileSetting
import org.dnscompanion.app.accounts.domain.ProfileSetupInfo
import org.dnscompanion.app.accounts.domain.RecreationSchedule
import org.dnscompanion.app.accounts.domain.RecreationScheduleValidator
import org.dnscompanion.app.accounts.domain.RewriteEditOutcome
import org.dnscompanion.app.accounts.domain.SettingUpdateResult
import org.dnscompanion.app.accounts.domain.SharedRole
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

    suspend fun updateSecuritySetting(
        scope: ProfileScope,
        credential: AccountCredential,
        setting: ProfileSetting,
        enabled: Boolean,
    )

    suspend fun updatePrivacySetting(
        scope: ProfileScope,
        credential: AccountCredential,
        setting: ProfileSetting,
        enabled: Boolean,
    )

    suspend fun listPrivacyCatalog(
        credential: AccountCredential,
        kind: PrivacyCatalogKind,
    ): List<CatalogEntry>

    suspend fun addPrivacyCatalogItem(
        scope: ProfileScope,
        credential: AccountCredential,
        kind: PrivacyCatalogKind,
        entryId: String,
    )

    suspend fun removePrivacyCatalogItem(
        scope: ProfileScope,
        credential: AccountCredential,
        kind: PrivacyCatalogKind,
        entryId: String,
    )

    suspend fun updateParentalSetting(
        scope: ProfileScope,
        credential: AccountCredential,
        setting: ProfileSetting,
        enabled: Boolean,
    )

    suspend fun listParentalCatalog(
        credential: AccountCredential,
        kind: ParentalCatalogKind,
    ): List<CatalogEntry>

    suspend fun addParentalRule(
        scope: ProfileScope,
        credential: AccountCredential,
        kind: ParentalCatalogKind,
        entryId: String,
        active: Boolean,
        recreation: Boolean,
    )

    suspend fun updateParentalRule(
        scope: ProfileScope,
        credential: AccountCredential,
        kind: ParentalCatalogKind,
        entryId: String,
        active: Boolean,
        recreation: Boolean,
    )

    suspend fun removeParentalRule(
        scope: ProfileScope,
        credential: AccountCredential,
        kind: ParentalCatalogKind,
        entryId: String,
    )

    suspend fun updateRecreationSchedule(
        scope: ProfileScope,
        credential: AccountCredential,
        schedule: RecreationSchedule,
    )

    suspend fun addDomainRule(
        scope: ProfileScope,
        credential: AccountCredential,
        kind: DomainListKind,
        domain: String,
        active: Boolean,
    )

    suspend fun updateDomainRuleActive(
        scope: ProfileScope,
        credential: AccountCredential,
        kind: DomainListKind,
        domain: String,
        active: Boolean,
    )

    suspend fun removeDomainRule(
        scope: ProfileScope,
        credential: AccountCredential,
        kind: DomainListKind,
        domain: String,
    )

    suspend fun replaceDomainList(
        scope: ProfileScope,
        credential: AccountCredential,
        kind: DomainListKind,
        entries: List<ProfileRule>,
    )

    suspend fun addRewrite(
        scope: ProfileScope,
        credential: AccountCredential,
        name: String,
        content: String,
    ): String?

    suspend fun removeRewrite(
        scope: ProfileScope,
        credential: AccountCredential,
        rewriteId: String,
    )

    suspend fun updateSettingsBoolean(
        scope: ProfileScope,
        credential: AccountCredential,
        setting: ProfileSetting,
        enabled: Boolean,
    )

    suspend fun updateLogRetention(
        scope: ProfileScope,
        credential: AccountCredential,
        retentionSeconds: Long,
    )

    suspend fun updateLogLocation(
        scope: ProfileScope,
        credential: AccountCredential,
        location: String,
    )

    suspend fun getProfileSetup(
        scope: ProfileScope,
        credential: AccountCredential,
    ): ProfileSetupInfo

    suspend fun getAnalytics(
        scope: ProfileScope,
        credential: AccountCredential,
        query: AnalyticsQuery,
    ): AnalyticsPage

    suspend fun getLogs(
        scope: ProfileScope,
        credential: AccountCredential,
        query: LogsQuery,
    ): LogPage

    fun streamLogs(
        scope: ProfileScope,
        credential: AccountCredential,
        lastEventId: String?,
    ): Flow<LogEntry>

    suspend fun downloadLogsCsv(
        scope: ProfileScope,
        credential: AccountCredential,
    ): String

    suspend fun clearLogs(
        scope: ProfileScope,
        credential: AccountCredential,
    )

    suspend fun listMembers(
        scope: ProfileScope,
        credential: AccountCredential,
    ): List<ProfileMember>

    suspend fun inviteMember(
        scope: ProfileScope,
        credential: AccountCredential,
        email: String,
        role: SharedRole,
    )

    suspend fun updateMemberRole(
        scope: ProfileScope,
        credential: AccountCredential,
        email: String,
        role: SharedRole,
    )

    suspend fun revokeMember(
        scope: ProfileScope,
        credential: AccountCredential,
        email: String,
    )

    suspend fun createProfile(
        credential: AccountCredential,
        name: String?,
    ): ProfileId

    suspend fun renameProfile(
        scope: ProfileScope,
        credential: AccountCredential,
        name: String?,
    )

    suspend fun removeProfile(
        scope: ProfileScope,
        credential: AccountCredential,
    )
}

internal interface AccountsStore {
    fun workspace(): AccountWorkspace

    fun add(
        account: AccountRef,
        key: ApiKey,
    ): AccountWorkspace

    fun key(accountId: AccountId): ApiKey

    fun activate(accountId: AccountId): AccountWorkspace

    fun remove(accountId: AccountId): AccountWorkspace

    fun clearAll(): AccountWorkspace = AccountWorkspace(emptyList(), null)

    fun select(scope: ProfileScope): AccountWorkspace

    fun clearSelection(scope: ProfileScope): Boolean

    fun recordValidation(
        accountId: AccountId,
        clock: Clock,
        accessibleProfiles: Set<ProfileId>,
    )
}

internal class AccountsRepository(
    private val store: AccountsStore,
    private val api: ProfilesApi,
    private val io: CoroutineDispatcher,
    private val clock: Clock = Clock.systemUTC(),
    private val newId: () -> AccountId = { AccountId(UUID.randomUUID().toString()) },
) : AccountRepository {
    private val edits = Mutex()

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

    override suspend fun removeAccount(accountId: AccountId): AccountWorkspace =
        edits.withLock {
            withContext(io) { store.remove(accountId) }
        }

    override suspend fun clearAllLocalData(): AccountWorkspace =
        edits.withLock {
            withContext(io) { store.clearAll() }
        }

    override suspend fun refresh(accountId: AccountId): ProfileList {
        val credential = withContext(io) { AccountCredential(accountId, store.key(accountId)) }
        return api.listProfiles(credential).also { profiles ->
            withContext(io) {
                currentCoroutineContext().ensureActive()
                store.recordValidation(accountId, clock, profiles.profiles.map { it.scope.profileId }.toSet())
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

    override suspend fun readConfigurationForCompare(scope: ProfileScope): ProfileDetails {
        val credential =
            withContext(io) {
                if (store.workspace().activeAccountId != scope.accountId) {
                    throw AccountFailure(AccountError.PROFILE_UNAVAILABLE)
                }
                AccountCredential(scope.accountId, store.key(scope.accountId))
            }
        val configuration = api.getProfile(scope, credential)
        val fetchedAt = clock.instant()
        withContext(io) {
            if (store.workspace().activeAccountId != scope.accountId) {
                throw AccountFailure(AccountError.PROFILE_UNAVAILABLE)
            }
        }
        if (configuration.scope != scope) throw AccountFailure(AccountError.API_RESPONSE)
        return ProfileDetails(configuration, fetchedAt)
    }

    override suspend fun updateSecuritySetting(
        scope: ProfileScope,
        setting: ProfileSetting,
        enabled: Boolean,
    ): SettingUpdateResult {
        if (setting.group != ProfileGroup.SECURITY) throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        return executeAndVerify(
            scope = scope,
            write = { credential -> api.updateSecuritySetting(scope, credential, setting, enabled) },
            verify = { configuration -> configuration.settings[setting] == enabled },
        )
    }

    override suspend fun updatePrivacySetting(
        scope: ProfileScope,
        setting: ProfileSetting,
        enabled: Boolean,
    ): SettingUpdateResult {
        if (setting.group != ProfileGroup.PRIVACY) throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        return executeAndVerify(
            scope = scope,
            write = { credential -> api.updatePrivacySetting(scope, credential, setting, enabled) },
            verify = { configuration -> configuration.settings[setting] == enabled },
        )
    }

    override suspend fun loadPrivacyCatalog(
        scope: ProfileScope,
        kind: PrivacyCatalogKind,
    ): List<CatalogEntry> {
        val credential =
            withContext(io) {
                checkActiveScope(scope)
                AccountCredential(scope.accountId, store.key(scope.accountId))
            }
        val entries = api.listPrivacyCatalog(credential, kind)
        withContext(io) { checkActiveScope(scope) }
        return entries
    }

    override suspend fun addPrivacyCatalogItem(
        scope: ProfileScope,
        kind: PrivacyCatalogKind,
        entryId: String,
    ): SettingUpdateResult =
        executeAndVerify(
            scope = scope,
            write = { credential -> api.addPrivacyCatalogItem(scope, credential, kind, entryId) },
            verify = { configuration -> catalogSelection(configuration, kind)?.contains(entryId) == true },
        )

    override suspend fun removePrivacyCatalogItem(
        scope: ProfileScope,
        kind: PrivacyCatalogKind,
        entryId: String,
    ): SettingUpdateResult =
        executeAndVerify(
            scope = scope,
            write = { credential -> api.removePrivacyCatalogItem(scope, credential, kind, entryId) },
            verify = { configuration ->
                val observed = catalogSelection(configuration, kind)
                observed != null && entryId !in observed
            },
        )

    override suspend fun updateParentalSetting(
        scope: ProfileScope,
        setting: ProfileSetting,
        enabled: Boolean,
    ): SettingUpdateResult {
        if (setting.group != ProfileGroup.PARENTAL) throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        return executeAndVerify(
            scope = scope,
            write = { credential -> api.updateParentalSetting(scope, credential, setting, enabled) },
            verify = { configuration -> configuration.settings[setting] == enabled },
        )
    }

    override suspend fun loadParentalCatalog(
        scope: ProfileScope,
        kind: ParentalCatalogKind,
    ): List<CatalogEntry> {
        val credential =
            withContext(io) {
                checkActiveScope(scope)
                AccountCredential(scope.accountId, store.key(scope.accountId))
            }
        val entries = api.listParentalCatalog(credential, kind)
        withContext(io) { checkActiveScope(scope) }
        return entries
    }

    override suspend fun addParentalRule(
        scope: ProfileScope,
        kind: ParentalCatalogKind,
        entryId: String,
        active: Boolean,
        recreation: Boolean,
    ): SettingUpdateResult =
        executeAndVerify(
            scope = scope,
            write = { credential -> api.addParentalRule(scope, credential, kind, entryId, active, recreation) },
            verify = { configuration ->
                parentalRules(configuration, kind)?.contains(ProfileRule(entryId, active, recreation)) == true
            },
        )

    override suspend fun updateParentalRule(
        scope: ProfileScope,
        kind: ParentalCatalogKind,
        entryId: String,
        active: Boolean,
        recreation: Boolean,
    ): SettingUpdateResult =
        executeAndVerify(
            scope = scope,
            write = { credential -> api.updateParentalRule(scope, credential, kind, entryId, active, recreation) },
            verify = { configuration ->
                parentalRules(configuration, kind)?.contains(ProfileRule(entryId, active, recreation)) == true
            },
        )

    override suspend fun removeParentalRule(
        scope: ProfileScope,
        kind: ParentalCatalogKind,
        entryId: String,
    ): SettingUpdateResult =
        executeAndVerify(
            scope = scope,
            write = { credential -> api.removeParentalRule(scope, credential, kind, entryId) },
            verify = { configuration ->
                val observed = parentalRules(configuration, kind)
                observed != null && observed.none { it.id == entryId }
            },
        )

    override suspend fun updateRecreationSchedule(
        scope: ProfileScope,
        schedule: RecreationSchedule,
    ): SettingUpdateResult {
        val validated = RecreationScheduleValidator.validate(schedule)
        return executeAndVerify(
            scope = scope,
            write = { credential -> api.updateRecreationSchedule(scope, credential, validated) },
            verify = { configuration ->
                val observed = configuration.recreation
                if (validated.times.orEmpty().isEmpty()) {
                    observed?.times.orEmpty().isEmpty()
                } else {
                    observed != null &&
                        observed.timezone == validated.timezone &&
                        observed.times.orEmpty() == validated.times.orEmpty()
                }
            },
        )
    }

    private fun parentalRules(
        configuration: ProfileConfiguration,
        kind: ParentalCatalogKind,
    ): List<ProfileRule>? =
        when (kind) {
            ParentalCatalogKind.SERVICES -> configuration.parentalServices
            ParentalCatalogKind.CATEGORIES -> configuration.parentalCategories
        }

    override suspend fun addDomainRule(
        scope: ProfileScope,
        kind: DomainListKind,
        domain: String,
        active: Boolean,
    ): SettingUpdateResult =
        executeAndVerify(
            scope = scope,
            write = { credential -> api.addDomainRule(scope, credential, kind, domain, active) },
            verify = { configuration ->
                domainRules(configuration, kind)?.any { it.id == domain && it.active == active } == true
            },
        )

    override suspend fun updateDomainRuleActive(
        scope: ProfileScope,
        kind: DomainListKind,
        domain: String,
        active: Boolean,
    ): SettingUpdateResult =
        executeAndVerify(
            scope = scope,
            write = { credential -> api.updateDomainRuleActive(scope, credential, kind, domain, active) },
            verify = { configuration ->
                domainRules(configuration, kind)?.any { it.id == domain && it.active == active } == true
            },
        )

    override suspend fun removeDomainRule(
        scope: ProfileScope,
        kind: DomainListKind,
        domain: String,
    ): SettingUpdateResult =
        executeAndVerify(
            scope = scope,
            write = { credential -> api.removeDomainRule(scope, credential, kind, domain) },
            verify = { configuration ->
                val observed = domainRules(configuration, kind)
                observed != null && observed.none { it.id == domain }
            },
        )

    override suspend fun replaceDomainList(
        scope: ProfileScope,
        kind: DomainListKind,
        entries: List<ProfileRule>,
    ): SettingUpdateResult {
        if (entries.size > MAX_DOMAIN_LIST_ENTRIES ||
            encodeDomainList(entries).encodeToByteArray().size > MAX_DOMAIN_LIST_BODY_BYTES
        ) {
            throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        }
        val expected = entries.associate { it.id to (it.active ?: true) }
        return executeAndVerify(
            scope = scope,
            write = { credential -> api.replaceDomainList(scope, credential, kind, entries) },
            verify = { configuration ->
                val observed = domainRules(configuration, kind)
                observed != null && observed.associate { it.id to (it.active ?: true) } == expected
            },
        )
    }

    private fun domainRules(
        configuration: ProfileConfiguration,
        kind: DomainListKind,
    ): List<ProfileRule>? =
        when (kind) {
            DomainListKind.ALLOWLIST -> configuration.allowlist
            DomainListKind.DENYLIST -> configuration.denylist
        }

    override suspend fun addRewrite(
        scope: ProfileScope,
        name: String,
        content: String,
    ): SettingUpdateResult =
        executeAndVerify(
            scope = scope,
            write = { credential -> api.addRewrite(scope, credential, name, content) },
            verify = { configuration ->
                configuration.rewrites?.any { it.name == name && it.answer.equals(content, ignoreCase = true) } == true
            },
        )

    override suspend fun removeRewrite(
        scope: ProfileScope,
        rewriteId: String,
    ): SettingUpdateResult =
        executeAndVerify(
            scope = scope,
            write = { credential -> api.removeRewrite(scope, credential, rewriteId) },
            verify = { configuration ->
                val observed = configuration.rewrites
                observed != null && observed.none { it.id == rewriteId }
            },
        )

    override suspend fun replaceRewrite(
        scope: ProfileScope,
        oldRewriteId: String,
        name: String,
        content: String,
    ): RewriteEditOutcome {
        val addResult = addRewrite(scope, name, content)
        return try {
            val removeResult = removeRewrite(scope, oldRewriteId)
            RewriteEditOutcome(
                added = true,
                removedOld = true,
                details = removeResult.details ?: addResult.details,
                verified = addResult.verified && removeResult.verified,
            )
        } catch (_: AccountFailure) {
            RewriteEditOutcome(
                added = true,
                removedOld = false,
                details = addResult.details,
                verified = false,
            )
        }
    }

    override suspend fun updateSettingsBoolean(
        scope: ProfileScope,
        setting: ProfileSetting,
        enabled: Boolean,
    ): SettingUpdateResult {
        if (setting.group != ProfileGroup.SETTINGS) throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        return executeAndVerify(
            scope = scope,
            write = { credential -> api.updateSettingsBoolean(scope, credential, setting, enabled) },
            verify = { configuration -> configuration.settings[setting] == enabled },
        )
    }

    override suspend fun updateLogRetention(
        scope: ProfileScope,
        retentionSeconds: Long,
    ): SettingUpdateResult {
        if (retentionSeconds !in ALLOWED_RETENTION_SECONDS) throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        return executeAndVerify(
            scope = scope,
            write = { credential -> api.updateLogRetention(scope, credential, retentionSeconds) },
            verify = { configuration -> configuration.retentionSeconds == retentionSeconds },
        )
    }

    override suspend fun updateLogLocation(
        scope: ProfileScope,
        location: String,
    ): SettingUpdateResult {
        val normalized = location.trim().lowercase()
        if (normalized !in ALLOWED_LOG_LOCATIONS) throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        return executeAndVerify(
            scope = scope,
            write = { credential -> api.updateLogLocation(scope, credential, normalized) },
            verify = { configuration -> configuration.logLocation == normalized },
        )
    }

    override suspend fun readSetup(scope: ProfileScope): ProfileSetupInfo {
        val credential =
            withContext(io) {
                checkActiveScope(scope)
                AccountCredential(scope.accountId, store.key(scope.accountId))
            }
        val info = api.getProfileSetup(scope, credential)
        val fetchedAt = clock.instant()
        withContext(io) { checkActiveScope(scope) }
        return info.copy(fetchedAt = fetchedAt)
    }

    override suspend fun readAnalytics(
        scope: ProfileScope,
        query: AnalyticsQuery,
    ): AnalyticsPage {
        val credential =
            withContext(io) {
                checkActiveScope(scope)
                AccountCredential(scope.accountId, store.key(scope.accountId))
            }
        val page = api.getAnalytics(scope, credential, query)
        withContext(io) { checkActiveScope(scope) }
        return page
    }

    override suspend fun readLogs(
        scope: ProfileScope,
        query: LogsQuery,
    ): LogPage {
        val credential =
            withContext(io) {
                checkActiveScope(scope)
                AccountCredential(scope.accountId, store.key(scope.accountId))
            }
        val page = api.getLogs(scope, credential, query)
        withContext(io) { checkActiveScope(scope) }
        return page
    }

    override fun streamLogs(
        scope: ProfileScope,
        lastEventId: String?,
    ): Flow<LogEntry> =
        flow {
            checkActiveScope(scope)
            val credential = AccountCredential(scope.accountId, store.key(scope.accountId))
            emitAll(api.streamLogs(scope, credential, lastEventId))
        }.flowOn(io)

    override suspend fun downloadLogsCsv(scope: ProfileScope): String {
        val credential =
            withContext(io) {
                checkActiveScope(scope)
                AccountCredential(scope.accountId, store.key(scope.accountId))
            }
        val csv = api.downloadLogsCsv(scope, credential)
        withContext(io) { checkActiveScope(scope) }
        return csv
    }

    override suspend fun clearLogs(scope: ProfileScope) =
        edits.withLock {
            val credential =
                withContext(io) {
                    checkActiveScope(scope)
                    AccountCredential(scope.accountId, store.key(scope.accountId))
                }
            api.clearLogs(scope, credential)
        }

    override suspend fun listMembers(scope: ProfileScope): List<ProfileMember> {
        val credential =
            withContext(io) {
                checkActiveScope(scope)
                AccountCredential(scope.accountId, store.key(scope.accountId))
            }
        val members = api.listMembers(scope, credential)
        withContext(io) { checkActiveScope(scope) }
        return members
    }

    override suspend fun inviteMember(
        scope: ProfileScope,
        email: String,
        role: SharedRole,
    ): List<ProfileMember> =
        edits.withLock {
            val credential =
                withContext(io) {
                    checkActiveScope(scope)
                    AccountCredential(scope.accountId, store.key(scope.accountId))
                }
            api.inviteMember(scope, credential, email, role)
            api.listMembers(scope, credential)
        }

    override suspend fun updateMemberRole(
        scope: ProfileScope,
        email: String,
        role: SharedRole,
    ): List<ProfileMember> =
        edits.withLock {
            val credential =
                withContext(io) {
                    checkActiveScope(scope)
                    AccountCredential(scope.accountId, store.key(scope.accountId))
                }
            api.updateMemberRole(scope, credential, email, role)
            api.listMembers(scope, credential)
        }

    override suspend fun revokeMember(
        scope: ProfileScope,
        email: String,
    ): List<ProfileMember> =
        edits.withLock {
            val credential =
                withContext(io) {
                    checkActiveScope(scope)
                    AccountCredential(scope.accountId, store.key(scope.accountId))
                }
            api.revokeMember(scope, credential, email)
            api.listMembers(scope, credential)
        }

    private fun catalogSelection(
        configuration: ProfileConfiguration,
        kind: PrivacyCatalogKind,
    ): List<String>? =
        when (kind) {
            PrivacyCatalogKind.BLOCKLISTS -> configuration.blocklists
            PrivacyCatalogKind.NATIVES -> configuration.nativeProtections
        }

    private suspend fun executeAndVerify(
        scope: ProfileScope,
        write: suspend (AccountCredential) -> Unit,
        verify: (ProfileConfiguration) -> Boolean,
    ): SettingUpdateResult =
        edits.withLock {
            val credential =
                withContext(io) {
                    checkActiveScope(scope)
                    AccountCredential(scope.accountId, store.key(scope.accountId))
                }
            try {
                write(credential)
            } catch (failure: AccountFailure) {
                when (failure.error) {
                    AccountError.AUTHENTICATION,
                    AccountError.FORBIDDEN,
                    AccountError.PROFILE_UNAVAILABLE,
                    AccountError.RATE_LIMITED,
                    AccountError.PROFILE_WRITE_REJECTED,
                    AccountError.DUPLICATE_ENTRY,
                    -> throw failure
                    else -> Unit // The request may have reached NextDNS. Read back once and never replay it.
                }
            }
            val configuration =
                try {
                    api.getProfile(scope, credential)
                } catch (_: AccountFailure) {
                    return@withLock SettingUpdateResult(details = null, verified = false)
                }
            val fetchedAt = clock.instant()
            withContext(io) { checkActiveScope(scope) }
            if (configuration.scope != scope) throw AccountFailure(AccountError.API_RESPONSE)
            SettingUpdateResult(
                details = ProfileDetails(configuration, fetchedAt),
                verified = verify(configuration),
            )
        }

    private fun checkActiveScope(scope: ProfileScope) {
        val active = store.workspace().activeAccount
        if (active?.id != scope.accountId || active.selectedProfileId != scope.profileId) {
            throw AccountFailure(AccountError.PROFILE_UNAVAILABLE)
        }
    }

    override suspend fun prepareProfileEdit(edit: ProfileEdit): ProfileEditReview {
        val (account, credential) =
            withContext(io) {
                val account = checkEditScope(edit)
                account to AccountCredential(account.id, store.key(account.id))
            }
        val target = checkEditAgainstList(edit, api.listProfiles(credential))
        val snapshot = if (edit is ProfileEdit.Remove) api.getProfile(edit.scope, credential) else null
        return ProfileEditReview(edit, account.label, target, snapshot)
    }

    override suspend fun applyProfileEdit(review: ProfileEditReview): ProfileEditResult =
        edits.withLock {
            val edit = review.edit
            val credential =
                withContext(io) {
                    checkEditScope(edit)
                    AccountCredential(edit.accountId, store.key(edit.accountId))
                }
            if (edit is ProfileEdit.Remove) {
                val snapshot = review.snapshot ?: throw AccountFailure(AccountError.PROFILE_CHANGED)
                if (api.getProfile(edit.scope, credential) != snapshot) throw AccountFailure(AccountError.PROFILE_CHANGED)
            }
            // NextDNS chooses delete versus leave from the role at request time.
            // Fetch the role after the snapshot check, as close to the write as possible.
            val before = api.listProfiles(credential)
            val target = checkEditAgainstList(edit, before)
            if (target != review.target) throw AccountFailure(AccountError.PROFILE_CHANGED)
            if (edit is ProfileEdit.Rename && target?.name == edit.name) {
                return@withLock ProfileEditResult(verified = true, profiles = before)
            }
            withContext(io) { checkEditScope(edit) }

            val createdId =
                try {
                    when (edit) {
                        is ProfileEdit.Create -> api.createProfile(credential, edit.name)
                        is ProfileEdit.Rename -> {
                            api.renameProfile(edit.scope, credential, edit.name)
                            null
                        }
                        is ProfileEdit.Remove -> {
                            api.removeProfile(edit.scope, credential)
                            null
                        }
                    }
                } catch (failure: AccountFailure) {
                    when (failure.error) {
                        AccountError.AUTHENTICATION, AccountError.FORBIDDEN, AccountError.DUPLICATE_PROFILE_NAME,
                        AccountError.RATE_LIMITED, AccountError.PROFILE_WRITE_REJECTED,
                        -> throw failure
                        else -> null // The request may have reached NextDNS. Read back once and never replay it.
                    }
                }
            val after =
                try {
                    api.listProfiles(credential)
                } catch (_: AccountFailure) {
                    return@withLock ProfileEditResult(verified = false, profiles = null)
                }
            if (after.accountId != edit.accountId) throw AccountFailure(AccountError.API_RESPONSE)
            val observed = after.profiles.firstOrNull { it.scope == edit.scope }
            val verified =
                when (edit) {
                    is ProfileEdit.Create ->
                        createdId != null &&
                            after.profiles.any {
                                it.scope == ProfileScope(edit.accountId, createdId) && it.role == ProfileRole.OWNER && it.name == edit.name
                            }
                    is ProfileEdit.Rename -> observed != null && observed.name == edit.name
                    is ProfileEdit.Remove -> observed == null
                }
            if (edit is ProfileEdit.Remove && verified) {
                try {
                    val cleared = withContext(io) { store.clearSelection(edit.scope) }
                    return@withLock ProfileEditResult(verified = true, profiles = after, selectionCleared = cleared)
                } catch (_: AccountFailure) {
                    return@withLock ProfileEditResult(verified = true, profiles = after, localSelectionError = true)
                }
            }
            ProfileEditResult(verified, after)
        }

    private fun checkEditScope(edit: ProfileEdit): AccountRef {
        val active = store.workspace().activeAccount
        if (active?.id != edit.accountId || (edit.scope != null && active.selectedProfileId != edit.scope?.profileId)) {
            throw AccountFailure(AccountError.PROFILE_CHANGED)
        }
        return active
    }

    private fun checkEditAgainstList(
        edit: ProfileEdit,
        profiles: ProfileList,
    ): ProfileRef? {
        if (profiles.accountId != edit.accountId) throw AccountFailure(AccountError.API_RESPONSE)
        val target =
            edit.scope?.let { scope ->
                profiles.profiles.firstOrNull { it.scope == scope } ?: throw AccountFailure(AccountError.PROFILE_UNAVAILABLE)
            }
        if (target != null && !edit.action.permits(target.role)) throw AccountFailure(AccountError.FORBIDDEN)
        val requestedName =
            when (edit) {
                is ProfileEdit.Create -> edit.name
                is ProfileEdit.Rename -> edit.name
                is ProfileEdit.Remove -> null
            }
        if (requestedName != null &&
            profiles.profiles.any {
                it.scope.accountId == edit.accountId && it.scope != edit.scope &&
                    it.role == ProfileRole.OWNER && it.name == requestedName
            }
        ) {
            throw AccountFailure(AccountError.DUPLICATE_PROFILE_NAME)
        }
        return target
    }
}
