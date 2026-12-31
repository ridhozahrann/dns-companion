// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.domain

val ALLOWED_RETENTION_SECONDS =
    listOf(
        3600L,
        21600L,
        86400L,
        604800L,
        2592000L,
        7776000L,
        15552000L,
        31536000L,
        63072000L,
    )

val ALLOWED_LOG_LOCATIONS = listOf("us", "eu", "ch")

class UpdateProfileSetting(
    private val repository: AccountRepository,
) {
    suspend fun toggle(
        scope: ProfileScope,
        setting: ProfileSetting,
        enabled: Boolean,
    ): SettingUpdateResult {
        if (setting.group != ProfileGroup.SETTINGS) throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        return repository.updateSettingsBoolean(scope, setting, enabled)
    }

    suspend fun updateRetention(
        scope: ProfileScope,
        seconds: Long,
    ): SettingUpdateResult {
        if (seconds !in ALLOWED_RETENTION_SECONDS) throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        return repository.updateLogRetention(scope, seconds)
    }

    suspend fun updateLogLocation(
        scope: ProfileScope,
        location: String,
    ): SettingUpdateResult {
        val normalized = location.trim().lowercase()
        if (normalized !in ALLOWED_LOG_LOCATIONS) throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        return repository.updateLogLocation(scope, normalized)
    }
}
