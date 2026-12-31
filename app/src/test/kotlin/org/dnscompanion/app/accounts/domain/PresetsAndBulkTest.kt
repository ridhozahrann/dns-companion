// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.dnscompanion.app.accounts.data.PresetCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PresetsAndBulkTest {
    private val accountId = AccountId("acct-a")
    private val p1 = ProfileScope(accountId, ProfileId("p1"))
    private val p2 = ProfileScope(accountId, ProfileId("p2"))
    private val pViewer = ProfileScope(accountId, ProfileId("p3"))

    @Test
    fun presetCodecRoundTripsRejectsFutureVersionAndScrubsSecrets() {
        val manifest = CuratedPresets.all().first()
        val json = PresetCodec.exportJson(manifest)
        val imported = PresetCodec.importJson(json)
        assertEquals(manifest, imported.manifest)
        assertTrue(imported.strippedSecretKeys.isEmpty())

        val future = json.replace("\"schemaVersion\":1", "\"schemaVersion\":99")
        val futureError =
            try {
                PresetCodec.importJson(future)
                throw AssertionError("Expected unsupported version")
            } catch (failure: AccountFailure) {
                failure.error
            }
        assertEquals(AccountError.UNSUPPORTED_BACKUP_VERSION, futureError)

        val withSecret = json.replace("\"schemaVersion\":1,", "\"schemaVersion\":1,\"apiKey\":\"fake\",")
        val scrubbed = PresetCodec.importJson(withSecret)
        assertEquals(listOf("apiKey"), scrubbed.strippedSecretKeys)
    }

    @Test
    fun curatedPresetExportsKeepPinnedAttributionAndAcceptEarlierV1Files() {
        val presets = CuratedPresets.all()
        assertEquals(setOf("GPL-3.0", "CC-BY-4.0"), presets.map { it.source.license }.toSet())
        presets.forEach { preset ->
            val source = preset.source
            val commit = requireNotNull(source.commit)
            assertTrue(Regex("[0-9a-f]{40}").matches(commit))
            assertTrue(requireNotNull(source.url).endsWith("/$commit/README.md"))
            assertTrue(requireNotNull(source.licenseUrl).endsWith("/$commit/LICENSE"))
            assertTrue(!source.author.isNullOrBlank() && !source.modifications.isNullOrBlank())
            assertEquals(source, PresetCodec.importJson(PresetCodec.exportJson(preset)).manifest.source)
        }
        val legacy = """{"schemaVersion":1,"id":"legacy","revision":"1","title":"Legacy","source":{"kind":"custom"}}"""
        assertEquals(PresetSource(kind = "custom"), PresetCodec.importJson(legacy).manifest.source)
    }

    @Test
    fun presetPlannerSkipsRetiredFieldsAndUnavailableCatalogIds() {
        val manifest =
            PresetManifest(
                id = "test",
                revision = "1",
                title = "Test",
                variant = "default",
                source = PresetSource(kind = "custom"),
                operations =
                    listOf(
                        PresetOperation.SetBoolean("security.threatIntelligenceFeeds", true),
                        PresetOperation.SetBoolean("security.googleSafeBrowsing", true),
                        PresetOperation.AddCatalog("privacy.blocklists", "missing-id"),
                        PresetOperation.SetLogLocation("ch"),
                    ),
            )
        val current = ProfileConfiguration(p1, "Home")
        val preview = PresetPlanner.preview(manifest, current, availableBlocklists = setOf("oisd"))
        assertEquals(2, preview.planned.size)
        assertEquals(2, preview.skipped.size)
        assertTrue(preview.skipped.any { it.description.contains("googleSafeBrowsing") })
        assertTrue(preview.skipped.any { it.description.contains("missing-id") })
        assertFalse(preview.highRiskReasons.isEmpty())
    }

    @Test
    fun bulkCoordinatorReportsVerifiedFailedAndSkippedTargetsSeparately() =
        runTest {
            val manifest =
                PresetManifest(
                    id = "bulk-test",
                    revision = "1",
                    title = "Bulk test",
                    variant = "default",
                    source = PresetSource(kind = "custom"),
                    operations = listOf(PresetOperation.SetBoolean("security.threatIntelligenceFeeds", true)),
                )
            val targets =
                listOf(
                    ProfileRef(p1, "Home", ProfileRole.OWNER),
                    ProfileRef(p2, "Work", ProfileRole.EDITOR),
                    ProfileRef(pViewer, "Guest", ProfileRole.VIEWER),
                )
            val coordinator = BulkEditCoordinator(BulkFakeRepo(p2))
            val summary = coordinator.execute(accountId, targets, manifest)
            assertEquals(BulkTargetStatus.VERIFIED, summary.outcomes[0].status)
            assertEquals(BulkTargetStatus.FAILED, summary.outcomes[1].status)
            assertEquals(BulkTargetStatus.SKIPPED, summary.outcomes[2].status)
        }

    private class BulkFakeRepo(
        private val failingScope: ProfileScope,
    ) : AccountRepository {
        private val configs = mutableMapOf<ProfileScope, ProfileConfiguration>()

        private fun configFor(scope: ProfileScope): ProfileConfiguration =
            configs.getOrPut(scope) { ProfileConfiguration(scope, scope.profileId.value) }

        override suspend fun workspace(): AccountWorkspace = AccountWorkspace()

        override suspend fun connect(
            label: String,
            key: ApiKey,
        ): ConnectedAccount = error("Not exercised")

        override suspend fun switchAccount(accountId: AccountId): AccountWorkspace = error("Not exercised")

        override suspend fun removeAccount(accountId: AccountId): AccountWorkspace = error("Not exercised")

        override suspend fun refresh(accountId: AccountId): ProfileList = error("Not exercised")

        override suspend fun selectProfile(scope: ProfileScope): AccountWorkspace = error("Not exercised")

        override suspend fun readConfiguration(scope: ProfileScope): ProfileDetails = ProfileDetails(configFor(scope), Instant.EPOCH)

        override suspend fun readConfigurationForCompare(scope: ProfileScope): ProfileDetails =
            ProfileDetails(configFor(scope), Instant.EPOCH)

        override suspend fun updateSecuritySetting(
            scope: ProfileScope,
            setting: ProfileSetting,
            enabled: Boolean,
        ): SettingUpdateResult {
            if (scope == failingScope) throw AccountFailure(AccountError.FORBIDDEN)
            val updated = configFor(scope).copy(settings = configFor(scope).settings + (setting to enabled))
            configs[scope] = updated
            return SettingUpdateResult(ProfileDetails(updated, Instant.EPOCH), verified = true)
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
