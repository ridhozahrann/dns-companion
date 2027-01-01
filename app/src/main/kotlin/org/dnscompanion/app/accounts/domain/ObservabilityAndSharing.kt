// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.domain

import kotlinx.coroutines.flow.Flow
import java.time.Instant

enum class AnalyticsDimension(
    val path: String,
) {
    STATUS("status"),
    DOMAINS("domains"),
    REASONS("reasons"),
    DEVICES("devices"),
    IPS("ips"),
    PROTOCOLS("protocols"),
    IP_VERSIONS("ipVersions"),
    ENCRYPTION("encryption"),
    QUERY_TYPES("queryTypes"),
    DNSSEC("dnssec"),
    DESTINATIONS("destinations"),
}

data class AnalyticsQuery(
    val dimension: AnalyticsDimension,
    val from: String = "-24h",
    val to: String? = null,
    val device: String? = null,
    val limit: Int? = null,
    val cursor: String? = null,
    val blockedIntervalSeconds: Long? = null,
)

data class AnalyticsEntry(
    val id: String,
    val label: String?,
    val queries: Long?,
)

data class AnalyticsPage(
    val dimension: AnalyticsDimension,
    val entries: List<AnalyticsEntry>,
    val nextCursor: String?,
    val blockedBuckets: List<BlockedQueryBucket> = emptyList(),
)

data class BlockedQueryBucket(
    val from: Instant,
    val to: Instant,
    val count: Long,
)

const val MAX_LIVE_LOG_BUFFER = 500

data class LogsQuery(
    val from: String? = null,
    val to: String? = null,
    val sort: String? = null,
    val limit: Int = 100,
    val cursor: String? = null,
    val device: String? = null,
    val status: String? = null,
    val search: String? = null,
    val raw: Boolean = false,
)

data class LogEntry(
    val timestamp: String,
    val domain: String?,
    val root: String?,
    val status: String?,
    val protocol: String?,
    val encrypted: Boolean?,
    val clientIp: String?,
    val deviceName: String?,
    val deviceId: String?,
    val reasons: List<String> = emptyList(),
    val reasonNames: Map<String, String> = emptyMap(),
    val matchedDomain: String? = null,
)

data class LogPage(
    val entries: List<LogEntry>,
    val nextCursor: String?,
    val streamId: String?,
)

object LiveLogBuffer {
    fun append(
        existing: List<LogEntry>,
        incoming: LogEntry,
        maxSize: Int = MAX_LIVE_LOG_BUFFER,
    ): List<LogEntry> {
        if (maxSize <= 0) return emptyList()
        val combined = existing + incoming
        return if (combined.size > maxSize) combined.takeLast(maxSize) else combined
    }
}

const val MAX_SHARED_MEMBERS = 50

enum class SharedRole(
    val apiValue: String,
) {
    EDITOR("editor"),
    VIEWER("viewer"),
}

data class ProfileMember(
    val email: String,
    val role: ProfileRole,
    val pending: Boolean,
)

object MemberValidator {
    fun validateEmail(input: String): String {
        val email = input.trim()
        val parts = email.split('@')
        if (email.isEmpty() ||
            parts.size != 2 ||
            parts[0].isBlank() ||
            parts[1].isBlank() ||
            '.' !in parts[1] ||
            email.any { it.isWhitespace() || it.isISOControl() }
        ) {
            throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        }
        return email
    }
}

class GetAnalytics(
    private val repository: AccountRepository,
) {
    suspend operator fun invoke(
        scope: ProfileScope,
        query: AnalyticsQuery,
    ): AnalyticsPage = repository.readAnalytics(scope, query)
}

class GetLogs(
    private val repository: AccountRepository,
) {
    suspend operator fun invoke(
        scope: ProfileScope,
        query: LogsQuery,
    ): LogPage = repository.readLogs(scope, query)
}

class StreamLogs(
    private val repository: AccountRepository,
) {
    operator fun invoke(
        scope: ProfileScope,
        lastEventId: String? = null,
    ): Flow<LogEntry> = repository.streamLogs(scope, lastEventId)
}

class DownloadLogsCsv(
    private val repository: AccountRepository,
) {
    suspend operator fun invoke(scope: ProfileScope): String = repository.downloadLogsCsv(scope)
}

class ClearLogs(
    private val repository: AccountRepository,
) {
    suspend operator fun invoke(
        scope: ProfileScope,
        role: ProfileRole,
    ) {
        if (!role.canEditConfiguration()) throw AccountFailure(AccountError.FORBIDDEN)
        repository.clearLogs(scope)
    }
}

class ManageSharing(
    private val repository: AccountRepository,
) {
    suspend fun list(scope: ProfileScope): List<ProfileMember> = repository.listMembers(scope)

    suspend fun invite(
        scope: ProfileScope,
        role: ProfileRole,
        currentCount: Int,
        email: String,
        memberRole: SharedRole,
    ): List<ProfileMember> {
        if (role != ProfileRole.OWNER) throw AccountFailure(AccountError.FORBIDDEN)
        if (currentCount >= MAX_SHARED_MEMBERS) throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        return repository.inviteMember(scope, MemberValidator.validateEmail(email), memberRole)
    }

    suspend fun updateRole(
        scope: ProfileScope,
        role: ProfileRole,
        email: String,
        memberRole: SharedRole,
    ): List<ProfileMember> {
        if (role != ProfileRole.OWNER) throw AccountFailure(AccountError.FORBIDDEN)
        return repository.updateMemberRole(scope, MemberValidator.validateEmail(email), memberRole)
    }

    suspend fun revoke(
        scope: ProfileScope,
        role: ProfileRole,
        email: String,
    ): List<ProfileMember> {
        if (role != ProfileRole.OWNER) throw AccountFailure(AccountError.FORBIDDEN)
        return repository.revokeMember(scope, MemberValidator.validateEmail(email))
    }
}
