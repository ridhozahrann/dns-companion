// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.AccountRef
import org.dnscompanion.app.accounts.domain.ApiKey
import org.dnscompanion.app.accounts.domain.ProfileId
import org.dnscompanion.app.accounts.domain.ProfileScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files
import java.security.KeyStore
import java.time.Instant
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AccountsFileTest {
    @Test
    fun savesOnlyCiphertextAndRestoresScopedSelections() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = Files.createTempDirectory(context.noBackupFilesDir.toPath(), "account-test").toFile()
        val file = File(directory, "accounts-v1.json")
        val alias = "dns-companion.test.${UUID.randomUUID()}"
        val cipher = AndroidAccountKeyCipher(alias)
        val a = AccountId("test-a")
        val b = AccountId("test-b")
        val aKey = ApiKey("synthetic-storage-key-a")
        val bKey = ApiKey("synthetic-storage-key-b")
        val profile = ProfileId("shared-test-profile")
        try {
            val store = AccountsFile(file, cipher)
            store.add(account(a, "Home"), aKey)
            store.select(ProfileScope(a, profile))
            store.add(account(b, "Work"), bKey)

            val contents = file.readText()
            assertFalse(contents.contains(aKey.value))
            assertFalse(contents.contains(bKey.value))
            assertFalse(directory.listFiles().orEmpty().any { it.readText().contains(aKey.value) })

            val reopened = AccountsFile(file, AndroidAccountKeyCipher(alias))
            assertEquals(b, reopened.workspace().activeAccountId)
            assertNull(reopened.workspace().activeAccount?.selectedProfileId)
            assertEquals(aKey.value, reopened.key(a).value)
            assertEquals(bKey.value, reopened.key(b).value)
            assertEquals(profile, reopened.activate(a).activeAccount?.selectedProfileId)

            val duplicate = assertThrows(AccountFailure::class.java) { reopened.add(account(b, "hOmE"), bKey) }
            assertEquals(AccountError.DUPLICATE_LABEL, duplicate.error)

            val encrypted = cipher.encrypt(a, aKey)
            assertNotEquals(encrypted.nonce, cipher.encrypt(a, aKey).nonce)
            val swapped = assertThrows(AccountFailure::class.java) { cipher.decrypt(b, encrypted) }
            assertEquals(AccountError.KEY_UNAVAILABLE, swapped.error)

            deleteKey(alias)
            val lostKey = assertThrows(AccountFailure::class.java) { reopened.key(a) }
            assertEquals(AccountError.KEY_UNAVAILABLE, lostKey.error)
            assertEquals(2, reopened.workspace().accounts.size)
        } finally {
            deleteKey(alias)
            directory.deleteRecursively()
        }
    }

    @Test
    fun removingAccountDeletesStoredCiphertextAndAdvancesActiveSelection() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = Files.createTempDirectory(context.noBackupFilesDir.toPath(), "account-remove-test").toFile()
        val file = File(directory, "accounts-v1.json")
        val alias = "dns-companion.test.${UUID.randomUUID()}"
        val cipher = AndroidAccountKeyCipher(alias)
        val a = AccountId("remove-a")
        val b = AccountId("remove-b")
        val aKey = ApiKey("synthetic-remove-key-a")
        val bKey = ApiKey("synthetic-remove-key-b")
        try {
            val store = AccountsFile(file, cipher)
            store.add(account(a, "Home"), aKey)
            store.add(account(b, "Work"), bKey)
            val bCiphertext =
                Regex("\"ciphertext\":\"([^\"]+)\"")
                    .findAll(file.readText())
                    .last()
                    .groupValues[1]

            val afterFirst = store.remove(b)
            assertEquals(listOf(a), afterFirst.accounts.map { it.id })
            assertEquals(a, afterFirst.activeAccountId)
            val contents = file.readText()
            assertFalse(contents.contains(b.value))
            assertFalse(contents.contains(bCiphertext))

            val reopened = AccountsFile(file, AndroidAccountKeyCipher(alias))
            assertEquals(a, reopened.workspace().activeAccountId)
            assertEquals(aKey.value, reopened.key(a).value)
            val missingKey = assertThrows(AccountFailure::class.java) { reopened.key(b) }
            assertEquals(AccountError.LOCAL_STORAGE, missingKey.error)

            val afterLast = reopened.remove(a)
            assertEquals(emptyList<AccountRef>(), afterLast.accounts)
            assertNull(afterLast.activeAccountId)
            assertEquals(emptyList<AccountRef>(), AccountsFile(file, AndroidAccountKeyCipher(alias)).workspace().accounts)
        } finally {
            deleteKey(alias)
            directory.deleteRecursively()
        }
    }

    private fun deleteKey(alias: String) {
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(alias)
    }

    private fun account(
        id: AccountId,
        label: String,
    ) = AccountRef(id, label, Instant.EPOCH, Instant.EPOCH, selectedProfileId = null)
}
