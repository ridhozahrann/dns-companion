// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.domain

import java.security.MessageDigest
import java.time.Instant

const val SNAPSHOT_SCHEMA_VERSION = 1
const val MAX_SNAPSHOTS_PER_PROFILE = 10
const val MAX_BACKUP_BYTES = 1024 * 1024

data class ProfileSnapshot(
    val snapshotId: String,
    val scope: ProfileScope,
    val createdAt: Instant,
    val schemaVersion: Int = SNAPSHOT_SCHEMA_VERSION,
    val originLabel: String? = null,
    val configuration: ProfileConfiguration,
    val fingerprint: String,
    val redactionVersion: Int = 1,
)

data class BackupImportResult(
    val configuration: ProfileConfiguration,
    val exportedAt: Instant,
    val originLabel: String?,
    val fingerprint: String,
    val strippedSecretKeys: List<String>,
)

enum class MutationStepStatus { VERIFIED, UNVERIFIED, FAILED }

data class MutationStepOutcome(
    val label: String,
    val status: MutationStepStatus,
    val error: AccountError? = null,
)

data class RestorationOutcome(
    val steps: List<MutationStepOutcome>,
    val finalDetails: ProfileDetails?,
) {
    val allVerified: Boolean
        get() = steps.all { it.status == MutationStepStatus.VERIFIED }
}

object ConfigurationFingerprint {
    fun compute(configuration: ProfileConfiguration): String {
        val canonical =
            buildString {
                append("settings:")
                configuration.settings.entries
                    .sortedBy { it.key.name }
                    .forEach { (k, v) -> append("${k.name}=$v;") }
                append("|retention:").append(configuration.retentionSeconds ?: "")
                append("|location:").append(configuration.logLocation ?: "")
                append("|blocklists:").append(
                    configuration.blocklists
                        .orEmpty()
                        .sorted()
                        .joinToString(","),
                )
                append("|natives:").append(
                    configuration.nativeProtections
                        .orEmpty()
                        .sorted()
                        .joinToString(","),
                )
                append("|services:")
                configuration.parentalServices
                    .orEmpty()
                    .sortedBy { it.id }
                    .forEach { append("${it.id}:${it.active}:${it.recreation};") }
                append("|categories:")
                configuration.parentalCategories
                    .orEmpty()
                    .sortedBy { it.id }
                    .forEach { append("${it.id}:${it.active}:${it.recreation};") }
                append("|recreation:").append(configuration.recreation?.timezone ?: "")
                configuration.recreation
                    ?.times
                    .orEmpty()
                    .entries
                    .sortedBy { it.key.ordinal }
                    .forEach { (d, w) -> append(";${d.name}:${w.start}-${w.end}") }
                append("|allowlist:")
                configuration.allowlist
                    .orEmpty()
                    .sortedBy { it.id }
                    .forEach { append("${it.id}:${it.active};") }
                append("|denylist:")
                configuration.denylist
                    .orEmpty()
                    .sortedBy { it.id }
                    .forEach { append("${it.id}:${it.active};") }
                append("|rewrites:")
                configuration.rewrites
                    .orEmpty()
                    .sortedWith(compareBy({ it.name }, { it.answer }))
                    .forEach { append("${it.name}=${it.answer};") }
            }
        val digest = MessageDigest.getInstance("SHA-256").digest(canonical.encodeToByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}

interface SnapshotRepository {
    suspend fun listSnapshots(scope: ProfileScope): List<ProfileSnapshot>

    suspend fun saveSnapshot(
        scope: ProfileScope,
        originLabel: String?,
        configuration: ProfileConfiguration,
    ): ProfileSnapshot

    suspend fun deleteSnapshot(
        scope: ProfileScope,
        snapshotId: String,
    )

    suspend fun deleteAccountSnapshots(accountId: AccountId)

    suspend fun clearAll() = Unit
}

class MutationCoordinator(
    private val accounts: AccountRepository,
) {
    suspend fun restoreSupportedSettings(
        scope: ProfileScope,
        current: ProfileConfiguration,
        target: ProfileConfiguration,
    ): RestorationOutcome {
        val steps = mutableListOf<MutationStepOutcome>()
        ProfileSetting.entries.forEach { setting ->
            val desired = target.settings[setting]
            if (desired != null && desired != current.settings[setting]) {
                steps +=
                    runStep("setting:${setting.name}") {
                        when (setting.group) {
                            ProfileGroup.SECURITY -> accounts.updateSecuritySetting(scope, setting, desired)
                            ProfileGroup.PRIVACY -> accounts.updatePrivacySetting(scope, setting, desired)
                            ProfileGroup.PARENTAL -> accounts.updateParentalSetting(scope, setting, desired)
                            ProfileGroup.SETTINGS -> accounts.updateSettingsBoolean(scope, setting, desired)
                        }
                    }
            }
        }
        val desiredRetention = target.retentionSeconds
        if (desiredRetention != null && desiredRetention != current.retentionSeconds) {
            steps += runStep("settings:retention") { accounts.updateLogRetention(scope, desiredRetention) }
        }
        val desiredLocation = target.logLocation
        if (desiredLocation != null && desiredLocation != current.logLocation) {
            steps += runStep("settings:location") { accounts.updateLogLocation(scope, desiredLocation) }
        }
        applyCatalogDiff(scope, PrivacyCatalogKind.BLOCKLISTS, current.blocklists, target.blocklists, steps)
        applyCatalogDiff(scope, PrivacyCatalogKind.NATIVES, current.nativeProtections, target.nativeProtections, steps)
        val desiredAllowlist = target.allowlist
        if (desiredAllowlist != null && desiredAllowlist.toSet() != current.allowlist.orEmpty().toSet()) {
            steps +=
                runStep("domain:allowlist") {
                    accounts.replaceDomainList(scope, DomainListKind.ALLOWLIST, desiredAllowlist)
                }
        }
        val desiredDenylist = target.denylist
        if (desiredDenylist != null && desiredDenylist.toSet() != current.denylist.orEmpty().toSet()) {
            steps +=
                runStep("domain:denylist") {
                    accounts.replaceDomainList(scope, DomainListKind.DENYLIST, desiredDenylist)
                }
        }
        val desiredRecreation = target.recreation
        if (desiredRecreation != null && desiredRecreation != current.recreation) {
            steps += runStep("parental:recreation") { accounts.updateRecreationSchedule(scope, desiredRecreation) }
        }
        val finalDetails =
            try {
                accounts.readConfiguration(scope)
            } catch (_: AccountFailure) {
                null
            }
        return RestorationOutcome(steps = steps, finalDetails = finalDetails)
    }

    private suspend fun applyCatalogDiff(
        scope: ProfileScope,
        kind: PrivacyCatalogKind,
        current: List<String>?,
        target: List<String>?,
        steps: MutableList<MutationStepOutcome>,
    ) {
        if (target == null) return
        val currentSet = current.orEmpty().toSet()
        val targetSet = target.toSet()
        (targetSet - currentSet).forEach { id ->
            steps += runStep("${kind.name.lowercase()}:add:$id") { accounts.addPrivacyCatalogItem(scope, kind, id) }
        }
        (currentSet - targetSet).forEach { id ->
            steps += runStep("${kind.name.lowercase()}:remove:$id") { accounts.removePrivacyCatalogItem(scope, kind, id) }
        }
    }

    private suspend fun runStep(
        label: String,
        action: suspend () -> SettingUpdateResult,
    ): MutationStepOutcome =
        try {
            val result = action()
            MutationStepOutcome(
                label = label,
                status = if (result.verified) MutationStepStatus.VERIFIED else MutationStepStatus.UNVERIFIED,
            )
        } catch (failure: AccountFailure) {
            MutationStepOutcome(
                label = label,
                status = MutationStepStatus.FAILED,
                error = failure.error,
            )
        }
}
