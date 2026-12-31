// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.domain

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

enum class BulkTargetStatus { VERIFIED, PARTIAL, SKIPPED, FAILED }

data class BulkTargetPreflight(
    val profile: ProfileRef,
    val canApply: Boolean,
    val skipReason: String?,
    val preview: PresetPreview?,
)

data class BulkTargetOutcome(
    val scope: ProfileScope,
    val profileName: String?,
    val status: BulkTargetStatus,
    val steps: List<MutationStepOutcome> = emptyList(),
    val skipReason: String? = null,
    val error: AccountError? = null,
)

data class BulkExecutionSummary(
    val outcomes: List<BulkTargetOutcome>,
)

class BulkEditCoordinator(
    private val accounts: AccountRepository,
    private val snapshots: SnapshotRepository? = null,
) {
    private val applier = PresetApplier(accounts, snapshots)

    suspend fun preflight(
        accountId: AccountId,
        targets: List<ProfileRef>,
        manifest: PresetManifest,
    ): List<BulkTargetPreflight> =
        targets.map { target ->
            currentCoroutineContext().ensureActive()
            when {
                target.scope.accountId != accountId ->
                    BulkTargetPreflight(target, false, "Different account scope", null)
                !target.role.canEditConfiguration() ->
                    BulkTargetPreflight(target, false, "Read-only role", null)
                else ->
                    try {
                        val current = accounts.readConfigurationForCompare(target.scope).configuration
                        val preview = PresetPlanner.preview(manifest, current)
                        BulkTargetPreflight(target, true, null, preview)
                    } catch (failure: AccountFailure) {
                        BulkTargetPreflight(target, false, failure.error.name, null)
                    }
            }
        }

    suspend fun execute(
        accountId: AccountId,
        targets: List<ProfileRef>,
        manifest: PresetManifest,
    ): BulkExecutionSummary {
        val outcomes = mutableListOf<BulkTargetOutcome>()
        targets.forEach { target ->
            currentCoroutineContext().ensureActive()
            when {
                target.scope.accountId != accountId ->
                    outcomes +=
                        BulkTargetOutcome(
                            scope = target.scope,
                            profileName = target.name,
                            status = BulkTargetStatus.SKIPPED,
                            skipReason = "Different account scope",
                        )
                !target.role.canEditConfiguration() ->
                    outcomes +=
                        BulkTargetOutcome(
                            scope = target.scope,
                            profileName = target.name,
                            status = BulkTargetStatus.SKIPPED,
                            skipReason = "Read-only role",
                        )
                else -> {
                    outcomes += executeTarget(target, manifest)
                }
            }
        }
        return BulkExecutionSummary(outcomes)
    }

    private suspend fun executeTarget(
        target: ProfileRef,
        manifest: PresetManifest,
    ): BulkTargetOutcome =
        try {
            val current = accounts.readConfigurationForCompare(target.scope).configuration
            val preview = PresetPlanner.preview(manifest, current)
            if (preview.planned.isEmpty()) {
                BulkTargetOutcome(
                    scope = target.scope,
                    profileName = target.name,
                    status = BulkTargetStatus.SKIPPED,
                    skipReason = "No changes needed",
                )
            } else {
                val selected = preview.planned.map { it.index }.toSet()
                val outcome = applier.apply(target.scope, target.name, current, preview, selected)
                val failedCount = outcome.steps.count { it.status == MutationStepStatus.FAILED }
                val verifiedCount = outcome.steps.count { it.status == MutationStepStatus.VERIFIED }
                val status =
                    when {
                        failedCount == 0 && outcome.allVerified -> BulkTargetStatus.VERIFIED
                        verifiedCount > 0 -> BulkTargetStatus.PARTIAL
                        else -> BulkTargetStatus.FAILED
                    }
                BulkTargetOutcome(
                    scope = target.scope,
                    profileName = target.name,
                    status = status,
                    steps = outcome.steps,
                    error = outcome.steps.firstOrNull { it.error != null }?.error,
                )
            }
        } catch (failure: AccountFailure) {
            BulkTargetOutcome(
                scope = target.scope,
                profileName = target.name,
                status = BulkTargetStatus.FAILED,
                error = failure.error,
            )
        }
}
