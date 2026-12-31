// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DomainListsTest {
    @Test
    fun normalizesIdnToPunycodeLowercasesAndAllowsBareTld() {
        assertEquals("xn--bcher-kva.example", DomainNormalizer.normalize(" Bücher.Example "))
        assertEquals("zip", DomainNormalizer.normalize("ZIP"))
        assertEquals("example.com", DomainNormalizer.normalize("example.com"))
    }

    @Test
    fun rejectsWildcardsLeadingDotsUrlsAndSpaces() {
        listOf("", "*.example.com", ".example.com", "example.com.", "https://example.com", "a b.com", "-bad.com").forEach { raw ->
            val error =
                try {
                    DomainNormalizer.normalize(raw)
                    throw AssertionError("Expected rejection for: $raw")
                } catch (failure: AccountFailure) {
                    failure.error
                }
            assertEquals(AccountError.PROFILE_WRITE_REJECTED, error)
        }
    }

    @Test
    fun parsesBulkInputDeduplicatesAndComputesDiff() {
        val parsed = DomainNormalizer.parseBulkInput("# comment\nExample.COM, bücher.example\nexample.com  zip # tail")
        assertEquals(listOf("example.com", "xn--bcher-kva.example", "zip"), parsed)

        val current = listOf(ProfileRule("example.com", true), ProfileRule("old.example", true))
        val target = listOf(ProfileRule("example.com", false), ProfileRule("new.example", true))
        val diff = computeDomainListDiff(current, target)
        assertEquals(listOf("new.example"), diff.added)
        assertEquals(listOf("old.example"), diff.removed)
        assertEquals(listOf("example.com"), diff.updated)
    }

    @Test
    fun extractsHostFromUrlsAndProvidesRootDomainHint() {
        assertEquals("ads.example.com", DomainNormalizer.extractHostFromUrlOrDomain("https://ads.example.com/track?id=1#top"))
        assertEquals("sub.example.org", DomainNormalizer.extractHostFromUrlOrDomain("  http://user@sub.example.org:8443/path. "))
        assertEquals("example.com", DomainNormalizer.extractHostFromUrlOrDomain("example.com."))
        assertEquals("example.com", DomainNormalizer.rootDomainHint("ads.tracker.example.com"))
        assertNull(DomainNormalizer.rootDomainHint("example.com"))
        assertNull(DomainNormalizer.rootDomainHint("zip"))
    }

    @Test
    fun detectsExactAndParentDomainConflicts() {
        val opposite =
            indexDomainRulesById(
                listOf(
                    ProfileRule("example.com", active = true),
                    ProfileRule("paused.org", active = false),
                ),
            )
        val exact = findDomainListConflict("Example.COM", opposite)
        assertEquals(DomainListConflict("example.com", DomainConflictMatch.EXACT, true), exact)

        val parent = findDomainListConflict("ads.tracker.example.com", opposite)
        assertEquals(DomainListConflict("example.com", DomainConflictMatch.PARENT, true), parent)

        val paused = findDomainListConflict("sub.paused.org", opposite)
        assertEquals(DomainListConflict("paused.org", DomainConflictMatch.PARENT, false), paused)

        assertNull(findDomainListConflict("unrelated.net", opposite))
        assertNull(findDomainListConflict("example.com", indexDomainRulesById(null)))
    }
}
