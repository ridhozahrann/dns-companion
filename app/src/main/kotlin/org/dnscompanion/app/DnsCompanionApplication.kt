// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app

import android.app.Application
import kotlinx.coroutines.Dispatchers
import org.dnscompanion.app.accounts.data.AccountsFile
import org.dnscompanion.app.accounts.data.AccountsRepository
import org.dnscompanion.app.accounts.data.AndroidAccountKeyCipher
import org.dnscompanion.app.accounts.data.NextDnsProfilesClient
import org.dnscompanion.app.accounts.domain.AccountRepository
import java.io.File

class DnsCompanionApplication : Application() {
    val accounts: AccountRepository by lazy {
        AccountsRepository(
            AccountsFile(
                File(noBackupFilesDir, "accounts-v1.json"),
                AndroidAccountKeyCipher("dns-companion.accounts.v1"),
            ),
            NextDnsProfilesClient(),
            Dispatchers.IO,
        )
    }
}
