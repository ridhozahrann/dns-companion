// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.domain

import java.time.ZoneId

enum class ParentalCatalogKind { SERVICES, CATEGORIES }

object RecreationScheduleValidator {
    private val TIME_PATTERN = Regex("^(\\d{2}):(00|30):00$")

    fun validate(schedule: RecreationSchedule): RecreationSchedule {
        val timezone = schedule.timezone?.trim().orEmpty()
        if (timezone.isEmpty() || timezone !in ZoneId.getAvailableZoneIds()) {
            throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        }
        val times = schedule.times ?: throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        val normalized =
            buildMap {
                times.forEach { (day, window) ->
                    val start = window.start?.trim().orEmpty()
                    val end = window.end?.trim().orEmpty()
                    val startMinutes = parseMinutes(start, allowMidnightEnd = false)
                    val endMinutes = parseMinutes(end, allowMidnightEnd = true)
                    if (endMinutes <= startMinutes) {
                        throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
                    }
                    put(day, RecreationWindow(start, end))
                }
            }
        return RecreationSchedule(timezone, normalized)
    }

    private fun parseMinutes(
        value: String,
        allowMidnightEnd: Boolean,
    ): Int {
        val match = TIME_PATTERN.matchEntire(value) ?: throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        if (allowMidnightEnd && hour == 24 && minute == 0) return 1440
        if (hour !in 0..23) throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        return hour * 60 + minute
    }
}

class UpdateParentalSetting(
    private val repository: AccountRepository,
) {
    suspend operator fun invoke(
        scope: ProfileScope,
        setting: ProfileSetting,
        enabled: Boolean,
    ): SettingUpdateResult {
        if (setting.group != ProfileGroup.PARENTAL) throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        return repository.updateParentalSetting(scope, setting, enabled)
    }
}

class ManageParentalCatalog(
    private val repository: AccountRepository,
) {
    suspend fun load(
        scope: ProfileScope,
        kind: ParentalCatalogKind,
    ): List<CatalogEntry> = repository.loadParentalCatalog(scope, kind)

    suspend fun add(
        scope: ProfileScope,
        kind: ParentalCatalogKind,
        entryId: String,
        active: Boolean,
        recreation: Boolean,
    ): SettingUpdateResult = repository.addParentalRule(scope, kind, validateEntryId(entryId), active, recreation)

    suspend fun update(
        scope: ProfileScope,
        kind: ParentalCatalogKind,
        entryId: String,
        active: Boolean,
        recreation: Boolean,
    ): SettingUpdateResult = repository.updateParentalRule(scope, kind, validateEntryId(entryId), active, recreation)

    suspend fun remove(
        scope: ProfileScope,
        kind: ParentalCatalogKind,
        entryId: String,
    ): SettingUpdateResult = repository.removeParentalRule(scope, kind, validateEntryId(entryId))

    private fun validateEntryId(input: String): String {
        val id = input.trim()
        if (id.isEmpty() || id == "." || id == ".." || id.any { it.isISOControl() }) {
            throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        }
        return id
    }
}

class UpdateRecreationSchedule(
    private val repository: AccountRepository,
) {
    suspend operator fun invoke(
        scope: ProfileScope,
        schedule: RecreationSchedule,
    ): SettingUpdateResult = repository.updateRecreationSchedule(scope, RecreationScheduleValidator.validate(schedule))
}
