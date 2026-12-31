// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app

import android.app.Application
import kotlinx.coroutines.Dispatchers
import org.dnscompanion.app.accounts.data.AccountsFile
import org.dnscompanion.app.accounts.data.AccountsRepository
import org.dnscompanion.app.accounts.data.AndroidAccountKeyCipher
import org.dnscompanion.app.accounts.data.NextDnsProfilesClient
import org.dnscompanion.app.accounts.data.SnapshotsFile
import org.dnscompanion.app.accounts.domain.AccountRepository
import org.dnscompanion.app.accounts.domain.SnapshotRepository
import java.io.File

class DnsCompanionApplication : Application() {
    private val keyCipher by lazy { AndroidAccountKeyCipher("dns-companion.accounts.v1") }

    val accounts: AccountRepository by lazy {
        AccountsRepository(
            AccountsFile(File(noBackupFilesDir, "accounts-v1.json"), keyCipher),
            NextDnsProfilesClient(),
            Dispatchers.IO,
        )
    }

    val snapshots: SnapshotRepository by lazy {
        SnapshotsFile(
            File(noBackupFilesDir, "snapshots-v1.json"),
            keyCipher,
            Dispatchers.IO,
        )
    }
}
