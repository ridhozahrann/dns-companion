// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.domain

import java.time.Instant

data class ProfileSetupInfo(
    val scope: ProfileScope,
    val privateDnsHostname: String,
    val ipv4: List<String> = emptyList(),
    val ipv6: List<String> = emptyList(),
    val dnscrypt: String? = null,
    val linkedIpServers: List<String> = emptyList(),
    val linkedIpDdns: String? = null,
    val fetchedAt: Instant = Instant.EPOCH,
)

class GetProfileSetup(
    private val repository: AccountRepository,
) {
    suspend operator fun invoke(scope: ProfileScope): ProfileSetupInfo = repository.readSetup(scope)
}
