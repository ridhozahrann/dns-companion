// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.ApiKey
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val KEYSTORE = "AndroidKeyStore"
private const val TRANSFORMATION = "AES/GCM/NoPadding"

internal interface AccountKeyCipher {
    fun encrypt(
        accountId: AccountId,
        key: ApiKey,
    ): EncryptedAccountKey

    fun decrypt(
        accountId: AccountId,
        key: EncryptedAccountKey,
    ): ApiKey
}

internal interface SnapshotCipher {
    fun encrypt(
        context: String,
        plaintext: ByteArray,
    ): EncryptedAccountKey

    fun decrypt(
        context: String,
        encrypted: EncryptedAccountKey,
    ): ByteArray
}

internal class AndroidAccountKeyCipher(
    private val alias: String,
) : AccountKeyCipher,
    SnapshotCipher {
    override fun encrypt(
        accountId: AccountId,
        key: ApiKey,
    ): EncryptedAccountKey =
        crypto(AccountError.LOCAL_STORAGE) {
            val store = openKeyStore()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            try {
                cipher.init(Cipher.ENCRYPT_MODE, store.getKey(alias, null) as? SecretKey ?: generateKey())
            } catch (_: KeyPermanentlyInvalidatedException) {
                store.deleteEntry(alias)
                cipher.init(Cipher.ENCRYPT_MODE, generateKey())
            } catch (_: UnrecoverableKeyException) {
                store.deleteEntry(alias)
                cipher.init(Cipher.ENCRYPT_MODE, generateKey())
            }
            cipher.updateAAD(accountContext(accountId))
            val plaintext = key.value.encodeToByteArray()
            try {
                val encoder = Base64.getEncoder()
                EncryptedAccountKey(encoder.encodeToString(cipher.iv), encoder.encodeToString(cipher.doFinal(plaintext)))
            } finally {
                plaintext.fill(0)
            }
        }

    override fun decrypt(
        accountId: AccountId,
        key: EncryptedAccountKey,
    ): ApiKey =
        crypto(AccountError.KEY_UNAVAILABLE) {
            val secret = openKeyStore().getKey(alias, null) as? SecretKey ?: throw AccountFailure(AccountError.KEY_UNAVAILABLE)
            val decoder = Base64.getDecoder()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(128, decoder.decode(key.nonce)))
            cipher.updateAAD(accountContext(accountId))
            val plaintext = cipher.doFinal(decoder.decode(key.ciphertext))
            try {
                ApiKey(plaintext.decodeToString())
            } finally {
                plaintext.fill(0)
            }
        }

    override fun encrypt(
        context: String,
        plaintext: ByteArray,
    ): EncryptedAccountKey =
        crypto(AccountError.LOCAL_STORAGE) {
            val store = openKeyStore()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            try {
                cipher.init(Cipher.ENCRYPT_MODE, store.getKey(alias, null) as? SecretKey ?: generateKey())
            } catch (_: KeyPermanentlyInvalidatedException) {
                store.deleteEntry(alias)
                cipher.init(Cipher.ENCRYPT_MODE, generateKey())
            } catch (_: UnrecoverableKeyException) {
                store.deleteEntry(alias)
                cipher.init(Cipher.ENCRYPT_MODE, generateKey())
            }
            cipher.updateAAD(context.encodeToByteArray())
            val encoder = Base64.getEncoder()
            EncryptedAccountKey(encoder.encodeToString(cipher.iv), encoder.encodeToString(cipher.doFinal(plaintext)))
        }

    override fun decrypt(
        context: String,
        encrypted: EncryptedAccountKey,
    ): ByteArray =
        crypto(AccountError.KEY_UNAVAILABLE) {
            val secret = openKeyStore().getKey(alias, null) as? SecretKey ?: throw AccountFailure(AccountError.KEY_UNAVAILABLE)
            val decoder = Base64.getDecoder()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(128, decoder.decode(encrypted.nonce)))
            cipher.updateAAD(context.encodeToByteArray())
            cipher.doFinal(decoder.decode(encrypted.ciphertext))
        }

    private fun accountContext(id: AccountId): ByteArray = "dns-companion/account-key/v1/${id.value}".encodeToByteArray()

    private fun openKeyStore(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private fun generateKey(): SecretKey {
        val spec =
            KeyGenParameterSpec
                .Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .setKeySize(256)
                .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply { init(spec) }.generateKey()
    }

    private inline fun <T> crypto(
        error: AccountError,
        action: () -> T,
    ): T =
        try {
            action()
        } catch (_: GeneralSecurityException) {
            throw AccountFailure(error)
        } catch (_: IOException) {
            throw AccountFailure(error)
        } catch (_: ProviderException) {
            throw AccountFailure(error)
        } catch (_: IllegalArgumentException) {
            throw AccountFailure(error)
        }
}
