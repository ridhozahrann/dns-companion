// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.domain

data class FieldDiff(
    val section: ProfileGroup,
    val key: String,
    val leftValue: String?,
    val rightValue: String?,
    val changed: Boolean,
)

data class ListDiffSummary(
    val key: String,
    val added: List<String>,
    val removed: List<String>,
    val unchangedCount: Int,
)

data class ConfigurationComparison(
    val leftScope: ProfileScope,
    val rightScope: ProfileScope,
    val fieldDiffs: List<FieldDiff>,
    val listDiffs: List<ListDiffSummary>,
) {
    val hasDifferences: Boolean
        get() = fieldDiffs.any { it.changed } || listDiffs.any { it.added.isNotEmpty() || it.removed.isNotEmpty() }
}

fun compareConfigurations(
    left: ProfileConfiguration,
    right: ProfileConfiguration,
): ConfigurationComparison {
    val fieldDiffs =
        buildList {
            ProfileSetting.entries.forEach { setting ->
                val l = left.settings[setting]?.toString()
                val r = right.settings[setting]?.toString()
                add(FieldDiff(setting.group, setting.name, l, r, l != r))
            }
            val lRet = left.retentionSeconds?.toString()
            val rRet = right.retentionSeconds?.toString()
            add(FieldDiff(ProfileGroup.SETTINGS, "retentionSeconds", lRet, rRet, lRet != rRet))
            add(
                FieldDiff(
                    ProfileGroup.SETTINGS,
                    "logLocation",
                    left.logLocation,
                    right.logLocation,
                    left.logLocation != right.logLocation,
                ),
            )
            val lRec = formatSchedule(left.recreation)
            val rRec = formatSchedule(right.recreation)
            add(FieldDiff(ProfileGroup.PARENTAL, "recreation", lRec, rRec, lRec != rRec))
        }
    val listDiffs =
        listOf(
            diffStringList("blocklists", left.blocklists.orEmpty(), right.blocklists.orEmpty()),
            diffStringList("natives", left.nativeProtections.orEmpty(), right.nativeProtections.orEmpty()),
            diffRules("services", left.parentalServices.orEmpty(), right.parentalServices.orEmpty()),
            diffRules("categories", left.parentalCategories.orEmpty(), right.parentalCategories.orEmpty()),
            diffRules("allowlist", left.allowlist.orEmpty(), right.allowlist.orEmpty()),
            diffRules("denylist", left.denylist.orEmpty(), right.denylist.orEmpty()),
            diffStringList(
                "rewrites",
                left.rewrites.orEmpty().map { "${it.name}=${it.answer}" },
                right.rewrites.orEmpty().map { "${it.name}=${it.answer}" },
            ),
        )
    return ConfigurationComparison(
        leftScope = left.scope,
        rightScope = right.scope,
        fieldDiffs = fieldDiffs,
        listDiffs = listDiffs,
    )
}

private fun diffStringList(
    key: String,
    left: List<String>,
    right: List<String>,
): ListDiffSummary {
    val lSet = left.toSet()
    val rSet = right.toSet()
    return ListDiffSummary(
        key = key,
        added = (rSet - lSet).sorted(),
        removed = (lSet - rSet).sorted(),
        unchangedCount = (lSet intersect rSet).size,
    )
}

private fun diffRules(
    key: String,
    left: List<ProfileRule>,
    right: List<ProfileRule>,
): ListDiffSummary =
    diffStringList(
        key = key,
        left = left.map { ruleToken(it) },
        right = right.map { ruleToken(it) },
    )

private fun ruleToken(rule: ProfileRule): String =
    if (rule.recreation != null) {
        "${rule.id} (active=${rule.active}, recreation=${rule.recreation})"
    } else {
        "${rule.id} (active=${rule.active})"
    }

private fun formatSchedule(schedule: RecreationSchedule?): String? {
    if (schedule == null) return null
    val times =
        schedule.times
            .orEmpty()
            .entries
            .sortedBy { it.key.ordinal }
            .joinToString(",") { (day, window) -> "${day.name.lowercase()}:${window.start}-${window.end}" }
    return "${schedule.timezone.orEmpty()}|$times"
}
