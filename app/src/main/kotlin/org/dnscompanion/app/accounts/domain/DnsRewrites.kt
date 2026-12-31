// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.domain

import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException

const val MAX_REWRITES = 500

enum class RewriteTargetType { IPV4, IPV6, CNAME }

data class ValidatedRewrite(
    val name: String,
    val content: String,
    val targetType: RewriteTargetType,
)

data class RewriteEditOutcome(
    val added: Boolean,
    val removedOld: Boolean,
    val details: ProfileDetails?,
    val verified: Boolean,
)

object RewriteValidator {
    private val IPV4_PATTERN = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")
    private val IPV6_CHARS_PATTERN = Regex("^[0-9a-fA-F:.]+$")

    fun validate(
        rawName: String,
        rawContent: String,
    ): ValidatedRewrite {
        val name = DomainNormalizer.normalize(rawName)
        val content = rawContent.trim()
        if (content.isEmpty() || content.any { it.isWhitespace() || it.isISOControl() }) {
            throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        }
        return when {
            isValidIpv4(content) -> ValidatedRewrite(name, content, RewriteTargetType.IPV4)
            IPV4_PATTERN.matches(content) -> throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
            ':' in content -> {
                val canonical = canonicalIpv6(content) ?: throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
                ValidatedRewrite(name, canonical, RewriteTargetType.IPV6)
            }
            else -> {
                val normalized = DomainNormalizer.normalize(content)
                if (normalized.split('.').last().all { it.isDigit() }) {
                    throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
                }
                ValidatedRewrite(name, normalized, RewriteTargetType.CNAME)
            }
        }
    }

    fun checkConflict(
        existing: List<ProfileRewrite>,
        candidate: ValidatedRewrite,
        replacingId: String? = null,
    ) {
        if (replacingId == null && existing.size >= MAX_REWRITES) {
            throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        }
        val others = existing.filter { replacingId == null || it.id != replacingId }
        val candidateIsCname = candidate.targetType == RewriteTargetType.CNAME
        others.forEach { other ->
            val otherName =
                try {
                    DomainNormalizer.normalize(other.name)
                } catch (_: AccountFailure) {
                    other.name.lowercase()
                }
            if (otherName == candidate.name) {
                if (other.answer.equals(candidate.content, ignoreCase = true)) {
                    throw AccountFailure(AccountError.DUPLICATE_ENTRY)
                }
                val otherIsCname =
                    when (other.type?.uppercase()) {
                        "CNAME" -> true
                        "A", "AAAA" -> false
                        else ->
                            try {
                                validate(otherName, other.answer).targetType == RewriteTargetType.CNAME
                            } catch (_: AccountFailure) {
                                false
                            }
                    }
                if (candidateIsCname != otherIsCname) {
                    throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
                }
            }
        }
    }

    private fun isValidIpv4(value: String): Boolean {
        val match = IPV4_PATTERN.matchEntire(value) ?: return false
        return match.groupValues.drop(1).all { part ->
            val octet = part.toIntOrNull() ?: return@all false
            octet in 0..255 && (part == "0" || !part.startsWith('0'))
        }
    }

    private fun canonicalIpv6(value: String): String? {
        if (!IPV6_CHARS_PATTERN.matches(value)) return null
        return try {
            val address = InetAddress.getByName(value)
            if (address is Inet6Address) address.hostAddress else null
        } catch (_: UnknownHostException) {
            null
        }
    }
}

class ManageDnsRewrites(
    private val repository: AccountRepository,
) {
    suspend fun add(
        scope: ProfileScope,
        existing: List<ProfileRewrite>,
        name: String,
        content: String,
    ): SettingUpdateResult {
        val candidate = RewriteValidator.validate(name, content)
        RewriteValidator.checkConflict(existing, candidate)
        return repository.addRewrite(scope, candidate.name, candidate.content)
    }

    suspend fun remove(
        scope: ProfileScope,
        rewriteId: String,
    ): SettingUpdateResult {
        val id = rewriteId.trim()
        if (id.isEmpty() || id == "." || id == ".." || id.any { it.isISOControl() }) {
            throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        }
        return repository.removeRewrite(scope, id)
    }

    suspend fun replace(
        scope: ProfileScope,
        existing: List<ProfileRewrite>,
        oldRewriteId: String,
        name: String,
        content: String,
    ): RewriteEditOutcome {
        val id = oldRewriteId.trim()
        if (id.isEmpty() || id == "." || id == ".." || id.any { it.isISOControl() }) {
            throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        }
        val candidate = RewriteValidator.validate(name, content)
        RewriteValidator.checkConflict(existing, candidate, replacingId = id)
        return repository.replaceRewrite(scope, id, candidate.name, candidate.content)
    }
}
