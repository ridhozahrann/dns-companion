// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.domain

import java.time.Instant

enum class PrivateDnsStatus { MATCHES, DIFFERENT, NO_NAMED_PROVIDER, UNAVAILABLE }

fun privateDnsStatus(
    expectedHostname: String,
    networkAvailable: Boolean,
    active: Boolean,
    providerHostname: String?,
): PrivateDnsStatus =
    when {
        !networkAvailable -> PrivateDnsStatus.UNAVAILABLE
        !active || providerHostname.isNullOrBlank() -> PrivateDnsStatus.NO_NAMED_PROVIDER
        providerHostname.trimEnd('.').equals(expectedHostname.trimEnd('.'), ignoreCase = true) -> PrivateDnsStatus.MATCHES
        else -> PrivateDnsStatus.DIFFERENT
    }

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
