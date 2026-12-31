// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.dnscompanion.app.accounts.data.BackupCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class DataProtectionTest {
    private val scope = ProfileScope(AccountId("acct-a"), ProfileId("prof-1"))
    private val otherScope = ProfileScope(AccountId("acct-b"), ProfileId("prof-2"))

    @Test
    fun backupExportRedactsSecretsAndRoundTripsWithFingerprint() {
        val config =
            ProfileConfiguration(
                scope = scope,
                name = "Home",
                availableGroups = setOf(ProfileGroup.SECURITY, ProfileGroup.SETTINGS),
                settings = mapOf(ProfileSetting.THREAT_FEEDS to true, ProfileSetting.CACHE_BOOST to true),
                blocklists = listOf("nextdns-recommended"),
                allowlist = listOf(ProfileRule("safe.example", true)),
                rewrites = listOf(ProfileRewrite("printer.example", "A", "192.0.2.10", id = "remote-id")),
                retentionSeconds = 86400L,
                logLocation = "ch",
            )
        val json = BackupCodec.exportJson(config, Instant.EPOCH, "Home account")
        assertFalse(json.contains("remote-id"))
        assertFalse(json.contains("apiKey", ignoreCase = true))
        assertFalse(json.contains("updateToken", ignoreCase = true))

        val imported = BackupCodec.importJson(json, otherScope)
        assertEquals(otherScope, imported.configuration.scope)
        assertEquals(true, imported.configuration.settings[ProfileSetting.THREAT_FEEDS])
        assertEquals(listOf("nextdns-recommended"), imported.configuration.blocklists)
        assertTrue(imported.strippedSecretKeys.isEmpty())
    }

    @Test
    fun backupImportDetectsTamperingFutureVersionAndSecretKeys() {
        val config = ProfileConfiguration(scope = scope, name = "Home", settings = mapOf(ProfileSetting.THREAT_FEEDS to true))
        val validJson = BackupCodec.exportJson(config, Instant.EPOCH, "Home")

        val tampered = validJson.replace("\"THREAT_FEEDS\":true", "\"THREAT_FEEDS\":false")
        assertEquals(AccountError.TAMPERED_BACKUP, failureOf { BackupCodec.importJson(tampered, scope) })

        val futureVersion = validJson.replace("\"schemaVersion\":1", "\"schemaVersion\":99")
        assertEquals(AccountError.UNSUPPORTED_BACKUP_VERSION, failureOf { BackupCodec.importJson(futureVersion, scope) })

        val withSecret =
            validJson.replace(
                "\"format\":\"dns-companion-backup\",",
                "\"format\":\"dns-companion-backup\",\"apiKey\":\"fake\",",
            )
        val imported = BackupCodec.importJson(withSecret, scope)
        assertEquals(listOf("apiKey"), imported.strippedSecretKeys)
    }

    @Test
    fun compareConfigurationsFindsFieldAndListDifferences() {
        val left =
            ProfileConfiguration(
                scope = scope,
                name = "A",
                settings = mapOf(ProfileSetting.THREAT_FEEDS to true),
                allowlist = listOf(ProfileRule("a.example", true)),
            )
        val right =
            ProfileConfiguration(
                scope = otherScope,
                name = "B",
                settings = mapOf(ProfileSetting.THREAT_FEEDS to false),
                allowlist = listOf(ProfileRule("b.example", true)),
            )
        val comparison = compareConfigurations(left, right)
        assertTrue(comparison.hasDifferences)
        val changedFields = comparison.fieldDiffs.filter { it.changed }
        assertEquals(listOf("THREAT_FEEDS"), changedFields.map { it.key })
        val allowlistDiff = comparison.listDiffs.first { it.key == "allowlist" }
        assertEquals(listOf("b.example (active=true)"), allowlistDiff.added)
        assertEquals(listOf("a.example (active=true)"), allowlistDiff.removed)
    }

    @Test
    fun mutationCoordinatorReportsPartialFailureHonestly() =
        runTest {
            val current =
                ProfileConfiguration(
                    scope = scope,
                    name = "Home",
                    settings = mapOf(ProfileSetting.THREAT_FEEDS to false, ProfileSetting.PARKING to false),
                )
            val target =
                ProfileConfiguration(
                    scope = scope,
                    name = "Home",
                    settings = mapOf(ProfileSetting.THREAT_FEEDS to true, ProfileSetting.PARKING to true),
                )
            val coordinator = MutationCoordinator(PartialFakeRepo(current))
            val outcome = coordinator.restoreSupportedSettings(scope, current, target)
            assertFalse(outcome.allVerified)
            assertEquals(MutationStepStatus.VERIFIED, outcome.steps[0].status)
            assertEquals(MutationStepStatus.FAILED, outcome.steps[1].status)
            assertEquals(AccountError.FORBIDDEN, outcome.steps[1].error)
        }

    private fun failureOf(block: () -> Unit): AccountError =
        try {
            block()
            throw AssertionError("Expected failure")
        } catch (failure: AccountFailure) {
            failure.error
        }

    private class PartialFakeRepo(
        private var config: ProfileConfiguration,
    ) : AccountRepository {
        override suspend fun workspace(): AccountWorkspace = AccountWorkspace()

        override suspend fun connect(
            label: String,
            key: ApiKey,
        ): ConnectedAccount = error("Not exercised")

        override suspend fun switchAccount(accountId: AccountId): AccountWorkspace = error("Not exercised")

        override suspend fun removeAccount(accountId: AccountId): AccountWorkspace = error("Not exercised")

        override suspend fun refresh(accountId: AccountId): ProfileList = error("Not exercised")

        override suspend fun selectProfile(scope: ProfileScope): AccountWorkspace = error("Not exercised")

        override suspend fun readConfiguration(scope: ProfileScope): ProfileDetails = ProfileDetails(config, Instant.EPOCH)

        override suspend fun readConfigurationForCompare(scope: ProfileScope): ProfileDetails = ProfileDetails(config, Instant.EPOCH)

        override suspend fun updateSecuritySetting(
            scope: ProfileScope,
            setting: ProfileSetting,
            enabled: Boolean,
        ): SettingUpdateResult {
            if (setting == ProfileSetting.PARKING) throw AccountFailure(AccountError.FORBIDDEN)
            config = config.copy(settings = config.settings + (setting to enabled))
            return SettingUpdateResult(ProfileDetails(config, Instant.EPOCH), verified = true)
        }

        override suspend fun updatePrivacySetting(
            scope: ProfileScope,
            setting: ProfileSetting,
            enabled: Boolean,
        ): SettingUpdateResult = error("Not exercised")

        override suspend fun loadPrivacyCatalog(
            scope: ProfileScope,
            kind: PrivacyCatalogKind,
        ): List<CatalogEntry> = emptyList()

        override suspend fun addPrivacyCatalogItem(
            scope: ProfileScope,
            kind: PrivacyCatalogKind,
            entryId: String,
        ): SettingUpdateResult = error("Not exercised")

        override suspend fun removePrivacyCatalogItem(
            scope: ProfileScope,
            kind: PrivacyCatalogKind,
            entryId: String,
        ): SettingUpdateResult = error("Not exercised")

        override suspend fun updateParentalSetting(
            scope: ProfileScope,
            setting: ProfileSetting,
            enabled: Boolean,
        ): SettingUpdateResult = error("Not exercised")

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
        ): SettingUpdateResult = error("Not exercised")

        override suspend fun updateParentalRule(
            scope: ProfileScope,
            kind: ParentalCatalogKind,
            entryId: String,
            active: Boolean,
            recreation: Boolean,
        ): SettingUpdateResult = error("Not exercised")

        override suspend fun removeParentalRule(
            scope: ProfileScope,
            kind: ParentalCatalogKind,
            entryId: String,
        ): SettingUpdateResult = error("Not exercised")

        override suspend fun updateRecreationSchedule(
            scope: ProfileScope,
            schedule: RecreationSchedule,
        ): SettingUpdateResult = error("Not exercised")

        override suspend fun addDomainRule(
            scope: ProfileScope,
            kind: DomainListKind,
            domain: String,
            active: Boolean,
        ): SettingUpdateResult = error("Not exercised")

        override suspend fun updateDomainRuleActive(
            scope: ProfileScope,
            kind: DomainListKind,
            domain: String,
            active: Boolean,
        ): SettingUpdateResult = error("Not exercised")

        override suspend fun removeDomainRule(
            scope: ProfileScope,
            kind: DomainListKind,
            domain: String,
        ): SettingUpdateResult = error("Not exercised")

        override suspend fun replaceDomainList(
            scope: ProfileScope,
            kind: DomainListKind,
            entries: List<ProfileRule>,
        ): SettingUpdateResult = error("Not exercised")

        override suspend fun addRewrite(
            scope: ProfileScope,
            name: String,
            content: String,
        ): SettingUpdateResult = error("Not exercised")

        override suspend fun removeRewrite(
            scope: ProfileScope,
            rewriteId: String,
        ): SettingUpdateResult = error("Not exercised")

        override suspend fun replaceRewrite(
            scope: ProfileScope,
            oldRewriteId: String,
            name: String,
            content: String,
        ): RewriteEditOutcome = error("Not exercised")

        override suspend fun updateSettingsBoolean(
            scope: ProfileScope,
            setting: ProfileSetting,
            enabled: Boolean,
        ): SettingUpdateResult = error("Not exercised")

        override suspend fun updateLogRetention(
            scope: ProfileScope,
            retentionSeconds: Long,
        ): SettingUpdateResult = error("Not exercised")

        override suspend fun updateLogLocation(
            scope: ProfileScope,
            location: String,
        ): SettingUpdateResult = error("Not exercised")

        override suspend fun readSetup(scope: ProfileScope): ProfileSetupInfo = error("Not exercised")

        override suspend fun readAnalytics(
            scope: ProfileScope,
            query: AnalyticsQuery,
        ): AnalyticsPage = error("Not exercised")

        override suspend fun readLogs(
            scope: ProfileScope,
            query: LogsQuery,
        ): LogPage = error("Not exercised")

        override fun streamLogs(
            scope: ProfileScope,
            lastEventId: String?,
        ): Flow<LogEntry> = emptyFlow()

        override suspend fun downloadLogsCsv(scope: ProfileScope): String = error("Not exercised")

        override suspend fun clearLogs(scope: ProfileScope) = error("Not exercised")

        override suspend fun listMembers(scope: ProfileScope): List<ProfileMember> = emptyList()

        override suspend fun inviteMember(
            scope: ProfileScope,
            email: String,
            role: SharedRole,
        ): List<ProfileMember> = error("Not exercised")

        override suspend fun updateMemberRole(
            scope: ProfileScope,
            email: String,
            role: SharedRole,
        ): List<ProfileMember> = error("Not exercised")

        override suspend fun revokeMember(
            scope: ProfileScope,
            email: String,
        ): List<ProfileMember> = error("Not exercised")

        override suspend fun prepareProfileEdit(edit: ProfileEdit): ProfileEditReview = error("Not exercised")

        override suspend fun applyProfileEdit(review: ProfileEditReview): ProfileEditResult = error("Not exercised")
    }
}
