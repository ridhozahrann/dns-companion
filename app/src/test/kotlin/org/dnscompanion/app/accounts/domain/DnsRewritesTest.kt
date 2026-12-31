// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class DnsRewritesTest {
    @Test
    fun classifiesIpv4Ipv6AndCnameTargets() {
        val v4 = RewriteValidator.validate("Printer.Example", "192.0.2.10")
        assertEquals("printer.example", v4.name)
        assertEquals(RewriteTargetType.IPV4, v4.targetType)

        val v6 = RewriteValidator.validate("printer.example", "2001:db8::1")
        assertEquals(RewriteTargetType.IPV6, v6.targetType)

        val cname = RewriteValidator.validate("alias.example", "Target.Example")
        assertEquals("target.example", cname.content)
        assertEquals(RewriteTargetType.CNAME, cname.targetType)
    }

    @Test
    fun rejectsInvalidAddressesDuplicatesAndCnameAddressConflicts() {
        val invalid =
            try {
                RewriteValidator.validate("printer.example", "999.0.0.1")
                throw AssertionError("Expected rejection")
            } catch (failure: AccountFailure) {
                failure.error
            }
        assertEquals(AccountError.PROFILE_WRITE_REJECTED, invalid)

        val existing = listOf(ProfileRewrite("printer.example", "A", "192.0.2.10", id = "rw-1"))
        val conflict =
            try {
                RewriteValidator.checkConflict(existing, RewriteValidator.validate("printer.example", "target.example"))
                throw AssertionError("Expected conflict")
            } catch (failure: AccountFailure) {
                failure.error
            }
        assertEquals(AccountError.PROFILE_WRITE_REJECTED, conflict)

        val duplicate =
            try {
                RewriteValidator.checkConflict(existing, RewriteValidator.validate("printer.example", "192.0.2.10"))
                throw AssertionError("Expected duplicate")
            } catch (failure: AccountFailure) {
                failure.error
            }
        assertEquals(AccountError.DUPLICATE_ENTRY, duplicate)

        // Editing the same rewrite ID does not conflict with itself.
        RewriteValidator.checkConflict(
            existing,
            RewriteValidator.validate("printer.example", "target.example"),
            replacingId = "rw-1",
        )
    }
}
