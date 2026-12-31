// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.data

import android.util.AtomicFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.AccountRef
import org.dnscompanion.app.accounts.domain.AccountWorkspace
import org.dnscompanion.app.accounts.domain.ApiKey
import org.dnscompanion.app.accounts.domain.ProfileId
import org.dnscompanion.app.accounts.domain.ProfileScope
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.format.DateTimeParseException

private const val SCHEMA_VERSION = 1
private val storageJson = Json { encodeDefaults = true }

internal class AccountsFile(
    file: File,
    private val cipher: AccountKeyCipher,
) : AccountsStore {
    private val file = AtomicFile(file)

    @Synchronized
    override fun workspace(): AccountWorkspace = read().toWorkspace()

    @Synchronized
    override fun add(
        account: AccountRef,
        key: ApiKey,
    ): AccountWorkspace {
        val data = read()
        if (data.accounts.any { it.label.equals(account.label, ignoreCase = true) }) {
            throw AccountFailure(AccountError.DUPLICATE_LABEL)
        }
        if (data.accounts.any { it.id == account.id.value }) {
            throw AccountFailure(AccountError.LOCAL_STORAGE)
        }
        val saved =
            SavedAccount(
                account.id.value,
                account.label,
                account.createdAt.toString(),
                account.lastValidatedAt.toString(),
                cipher.encrypt(account.id, key),
            )
        return write(data.copy(accounts = data.accounts + saved, activeAccountId = saved.id)).toWorkspace()
    }

    @Synchronized
    override fun key(accountId: AccountId): ApiKey {
        val account = read().requireAccount(accountId)
        return cipher.decrypt(accountId, account.secret)
    }

    @Synchronized
    override fun activate(accountId: AccountId): AccountWorkspace {
        val data = read()
        data.requireAccount(accountId)
        return write(data.copy(activeAccountId = accountId.value)).toWorkspace()
    }

    @Synchronized
    override fun remove(accountId: AccountId): AccountWorkspace {
        val data = read()
        data.requireAccount(accountId)
        val remaining = data.accounts.filterNot { it.id == accountId.value }
        val nextActive = if (data.activeAccountId == accountId.value) remaining.firstOrNull()?.id else data.activeAccountId
        return write(data.copy(accounts = remaining, activeAccountId = nextActive)).toWorkspace()
    }

    @Synchronized
    override fun clearAll(): AccountWorkspace = write(AccountsDocument()).toWorkspace()

    @Synchronized
    override fun select(scope: ProfileScope): AccountWorkspace {
        val data = read()
        if (data.activeAccountId != scope.accountId.value) throw AccountFailure(AccountError.LOCAL_STORAGE)
        return update(data, scope.accountId) { it.copy(selectedProfileId = scope.profileId.value) }.toWorkspace()
    }

    @Synchronized
    override fun clearSelection(scope: ProfileScope): Boolean {
        val data = read()
        if (data.requireAccount(scope.accountId).selectedProfileId != scope.profileId.value) return false
        update(data, scope.accountId) { it.copy(selectedProfileId = null) }
        return true
    }

    @Synchronized
    override fun recordValidation(
        accountId: AccountId,
        clock: Clock,
        accessibleProfiles: Set<ProfileId>,
    ) {
        update(read(), accountId) { account ->
            account.copy(
                lastValidatedAt = clock.instant().toString(),
                selectedProfileId = account.selectedProfileId?.takeIf { ProfileId(it) in accessibleProfiles },
            )
        }
    }

    private fun update(
        data: AccountsDocument,
        accountId: AccountId,
        block: (SavedAccount) -> SavedAccount,
    ): AccountsDocument {
        val updated = block(data.requireAccount(accountId))
        return write(data.copy(accounts = data.accounts.map { if (it.id == updated.id) updated else it }))
    }

    private fun read(): AccountsDocument =
        storageOperation {
            val bytes =
                try {
                    file.readFully()
                } catch (e: FileNotFoundException) {
                    val base = file.baseFile
                    if (base.exists() || File(base.path + ".bak").exists()) throw e
                    return@storageOperation AccountsDocument()
                }
            val data = storageJson.decodeFromString<AccountsDocument>(bytes.decodeToString())
            val ids = data.accounts.map { it.id }.toSet()
            require(data.version == SCHEMA_VERSION && ids.size == data.accounts.size)
            require(data.activeAccountId in ids || (data.activeAccountId == null && ids.isEmpty()))
            data.toWorkspace() // Reject malformed account metadata before using stored credentials.
            data
        }

    private fun write(data: AccountsDocument): AccountsDocument =
        storageOperation {
            val bytes = storageJson.encodeToString(data).encodeToByteArray()
            val stream = file.startWrite()
            try {
                stream.write(bytes)
                stream.fd.sync()
            } catch (e: IOException) {
                file.failWrite(stream)
                throw e
            }
            file.finishWrite(stream)
            if (!file.readFully().contentEquals(bytes)) throw IOException()
            data
        }

    private inline fun <T> storageOperation(action: () -> T): T =
        try {
            action()
        } catch (_: IOException) {
            throw AccountFailure(AccountError.LOCAL_STORAGE)
        } catch (_: IllegalArgumentException) {
            throw AccountFailure(AccountError.LOCAL_STORAGE)
        } catch (_: DateTimeParseException) {
            throw AccountFailure(AccountError.LOCAL_STORAGE)
        }
}

@Serializable
internal data class EncryptedAccountKey(
    val nonce: String,
    val ciphertext: String,
)

@Serializable
private data class AccountsDocument(
    val version: Int = SCHEMA_VERSION,
    val accounts: List<SavedAccount> = emptyList(),
    val activeAccountId: String? = null,
) {
    fun requireAccount(id: AccountId): SavedAccount =
        accounts.firstOrNull { it.id == id.value } ?: throw AccountFailure(AccountError.LOCAL_STORAGE)

    fun toWorkspace(): AccountWorkspace =
        AccountWorkspace(
            accounts.map { saved ->
                AccountRef(
                    AccountId(saved.id),
                    saved.label,
                    Instant.parse(saved.createdAt),
                    Instant.parse(saved.lastValidatedAt),
                    saved.selectedProfileId?.let(::ProfileId),
                )
            },
            activeAccountId?.let(::AccountId),
        )
}

@Serializable
private data class SavedAccount(
    val id: String,
    val label: String,
    val createdAt: String,
    val lastValidatedAt: String,
    val secret: EncryptedAccountKey,
    val selectedProfileId: String? = null,
)
