// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.MAX_SNAPSHOTS_PER_PROFILE
import org.dnscompanion.app.accounts.domain.ProfileConfiguration
import org.dnscompanion.app.accounts.domain.ProfileId
import org.dnscompanion.app.accounts.domain.ProfileRule
import org.dnscompanion.app.accounts.domain.ProfileScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files
import java.security.KeyStore
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class SnapshotsFileTest {
    @Test
    fun encryptsSnapshotsCapsRetentionAndCascadesAccountDelete() =
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val directory = Files.createTempDirectory(context.noBackupFilesDir.toPath(), "snapshot-test").toFile()
            val file = File(directory, "snapshots-v1.json")
            val alias = "dns-companion.snaptest.${UUID.randomUUID()}"
            val cipher = AndroidAccountKeyCipher(alias)
            val scope = ProfileScope(AccountId("acct-a"), ProfileId("prof-1"))
            try {
                var seconds = 1L
                val repo =
                    SnapshotsFile(
                        file = file,
                        cipher = cipher,
                        io = Dispatchers.IO,
                        clock = Clock.fixed(Instant.ofEpochSecond(seconds), ZoneOffset.UTC),
                        newId = { "snap-${seconds++}" },
                    )
                val secretDomain = "private-domain-fixture.example"
                val config = ProfileConfiguration(scope, "Home", allowlist = listOf(ProfileRule(secretDomain, true)))
                repeat(MAX_SNAPSHOTS_PER_PROFILE + 2) {
                    repo.saveSnapshot(scope, "Home", config)
                }

                assertFalse(file.readText().contains(secretDomain))
                assertEquals(MAX_SNAPSHOTS_PER_PROFILE, repo.listSnapshots(scope).size)
                val savedAllowlist =
                    repo
                        .listSnapshots(scope)
                        .first()
                        .configuration.allowlist
                assertEquals(listOf(ProfileRule(secretDomain, true)), savedAllowlist)

                repo.deleteAccountSnapshots(scope.accountId)
                assertTrue(repo.listSnapshots(scope).isEmpty())
            } finally {
                KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(alias)
                directory.deleteRecursively()
            }
        }
}
