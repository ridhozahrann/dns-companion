// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileSetupTest {
    @Test
    fun privateDnsStatusRequiresAnActiveNamedProviderOnTheCurrentNetwork() {
        val hostname = "synthetic.dns.nextdns.io"
        assertEquals(PrivateDnsStatus.UNAVAILABLE, privateDnsStatus(hostname, false, false, null))
        assertEquals(PrivateDnsStatus.NO_NAMED_PROVIDER, privateDnsStatus(hostname, true, true, null))
        assertEquals(PrivateDnsStatus.NO_NAMED_PROVIDER, privateDnsStatus(hostname, true, false, hostname))
        assertEquals(PrivateDnsStatus.DIFFERENT, privateDnsStatus(hostname, true, true, "different.dns.nextdns.io"))
        assertEquals(PrivateDnsStatus.MATCHES, privateDnsStatus(hostname, true, true, "SYNTHETIC.dns.nextdns.io."))
    }
}
