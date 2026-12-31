// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.domain

import java.net.IDN
import java.util.Locale

enum class DomainListKind { ALLOWLIST, DENYLIST }

const val MAX_DOMAIN_LIST_ENTRIES = 5000
const val MAX_DOMAIN_LIST_BODY_BYTES = 1024 * 1024

data class DomainListDiff(
    val added: List<String>,
    val removed: List<String>,
    val updated: List<String>,
)

object DomainNormalizer {
    private val LABEL_PATTERN = Regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$")
    private val SPLIT_PATTERN = Regex("[\\s,;]+")

    fun normalize(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty() ||
            '*' in trimmed ||
            trimmed.startsWith('.') ||
            trimmed.endsWith('.') ||
            "://" in trimmed ||
            '/' in trimmed ||
            trimmed.any { it.isWhitespace() || it.isISOControl() }
        ) {
            throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        }
        val ascii =
            try {
                IDN.toASCII(trimmed, IDN.USE_STD3_ASCII_RULES).lowercase(Locale.ROOT)
            } catch (_: IllegalArgumentException) {
                throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
            }
        if (ascii.length !in 1..253 || ascii.startsWith('.') || ascii.endsWith('.')) {
            throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        }
        val labels = ascii.split('.')
        if (labels.any { !LABEL_PATTERN.matches(it) }) {
            throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        }
        return ascii
    }

    fun extractHostFromUrlOrDomain(raw: String): String {
        var value = raw.trim()
        val schemeIndex = value.indexOf("://")
        if (schemeIndex >= 0) {
            value = value.substring(schemeIndex + 3)
        }
        value =
            value
                .substringBefore('/')
                .substringBefore('?')
                .substringBefore('#')
        val atIndex = value.lastIndexOf('@')
        if (atIndex >= 0) {
            value = value.substring(atIndex + 1)
        }
        val colonIndex = value.indexOf(':')
        if (colonIndex >= 0 && !value.startsWith('[')) {
            value = value.substring(0, colonIndex)
        }
        return value.trim().trimEnd('.')
    }

    fun rootDomainHint(domain: String): String? {
        val parts =
            domain
                .trim()
                .trimEnd('.')
                .split('.')
                .filter { it.isNotEmpty() }
        if (parts.size < 3) return null
        return "${parts[parts.size - 2]}.${parts[parts.size - 1]}"
    }

    fun parseBulkInput(raw: String): List<String> {
        val seen = linkedSetOf<String>()
        raw.lineSequence().forEach { line ->
            val uncommented = line.substringBefore('#').trim()
            if (uncommented.isNotEmpty()) {
                uncommented.split(SPLIT_PATTERN).forEach { token ->
                    val cleaned = token.trim()
                    if (cleaned.isNotEmpty()) {
                        seen += normalize(cleaned)
                        if (seen.size > MAX_DOMAIN_LIST_ENTRIES) {
                            throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
                        }
                    }
                }
            }
        }
        return seen.toList()
    }
}

fun computeDomainListDiff(
    current: List<ProfileRule>,
    target: List<ProfileRule>,
): DomainListDiff {
    val currentById = current.associateBy { it.id }
    val targetById = target.associateBy { it.id }
    val added = targetById.keys.filter { it !in currentById }
    val removed = currentById.keys.filter { it !in targetById }
    val updated =
        targetById.keys.filter { id ->
            val before = currentById[id]
            val after = targetById[id]
            before != null && after != null && before.active != after.active
        }
    return DomainListDiff(added = added, removed = removed, updated = updated)
}

enum class DomainConflictMatch {
    EXACT,
    PARENT,
}

data class DomainListConflict(
    val matchedDomain: String,
    val match: DomainConflictMatch,
    val oppositeActive: Boolean,
)

fun indexDomainRulesById(rules: List<ProfileRule>?): Map<String, Boolean> =
    rules.orEmpty().associate { it.id.lowercase(Locale.ROOT) to (it.active == true) }

fun findDomainListConflict(
    domainId: String,
    oppositeIndex: Map<String, Boolean>,
): DomainListConflict? {
    if (oppositeIndex.isEmpty()) return null
    val normalized = domainId.trim().trimEnd('.').lowercase(Locale.ROOT)
    oppositeIndex[normalized]?.let { active ->
        return DomainListConflict(
            matchedDomain = normalized,
            match = DomainConflictMatch.EXACT,
            oppositeActive = active,
        )
    }
    var dot = normalized.indexOf('.')
    while (dot >= 0 && dot < normalized.lastIndex) {
        val parent = normalized.substring(dot + 1)
        oppositeIndex[parent]?.let { active ->
            return DomainListConflict(
                matchedDomain = parent,
                match = DomainConflictMatch.PARENT,
                oppositeActive = active,
            )
        }
        dot = normalized.indexOf('.', dot + 1)
    }
    return null
}

class ManageDomainLists(
    private val repository: AccountRepository,
) {
    suspend fun add(
        scope: ProfileScope,
        kind: DomainListKind,
        domain: String,
        active: Boolean = true,
    ): SettingUpdateResult = repository.addDomainRule(scope, kind, DomainNormalizer.normalize(domain), active)

    suspend fun setActive(
        scope: ProfileScope,
        kind: DomainListKind,
        domainId: String,
        active: Boolean,
    ): SettingUpdateResult = repository.updateDomainRuleActive(scope, kind, DomainNormalizer.normalize(domainId), active)

    suspend fun remove(
        scope: ProfileScope,
        kind: DomainListKind,
        domainId: String,
    ): SettingUpdateResult = repository.removeDomainRule(scope, kind, DomainNormalizer.normalize(domainId))

    suspend fun replaceAll(
        scope: ProfileScope,
        kind: DomainListKind,
        entries: List<ProfileRule>,
    ): SettingUpdateResult {
        if (entries.size > MAX_DOMAIN_LIST_ENTRIES) {
            throw AccountFailure(AccountError.PROFILE_WRITE_REJECTED)
        }
        val seen = mutableSetOf<String>()
        val normalized =
            entries.map { entry ->
                val id = DomainNormalizer.normalize(entry.id)
                if (!seen.add(id)) throw AccountFailure(AccountError.DUPLICATE_ENTRY)
                ProfileRule(id = id, active = entry.active ?: true)
            }
        return repository.replaceDomainList(scope, kind, normalized)
    }
}
