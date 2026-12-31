// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.data

import android.util.AtomicFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import org.dnscompanion.app.accounts.domain.AccountId
import org.dnscompanion.app.accounts.domain.ConfigurationFingerprint
import org.dnscompanion.app.accounts.domain.MAX_SNAPSHOTS_PER_PROFILE
import org.dnscompanion.app.accounts.domain.ProfileConfiguration
import org.dnscompanion.app.accounts.domain.ProfileId
import org.dnscompanion.app.accounts.domain.ProfileScope
import org.dnscompanion.app.accounts.domain.ProfileSnapshot
import org.dnscompanion.app.accounts.domain.SNAPSHOT_SCHEMA_VERSION
import org.dnscompanion.app.accounts.domain.SnapshotRepository
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.UUID

private val snapshotJson = Json { encodeDefaults = true }

internal class SnapshotsFile(
    file: File,
    private val cipher: SnapshotCipher,
    private val io: CoroutineDispatcher,
    private val clock: Clock = Clock.systemUTC(),
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : SnapshotRepository {
    private val file = AtomicFile(file)

    override suspend fun listSnapshots(scope: ProfileScope): List<ProfileSnapshot> =
        withContext(io) {
            synchronized(this@SnapshotsFile) {
                readDocument()
                    .entries
                    .filter { it.accountId == scope.accountId.value && it.profileId == scope.profileId.value }
                    .sortedByDescending { Instant.parse(it.createdAt) }
                    .map { entry ->
                        val plaintext = cipher.decrypt(aad(entry), entry.payload)
                        val configuration =
                            try {
                                BackupCodec.decodeConfiguration(plaintext.decodeToString(), scope)
                            } finally {
                                plaintext.fill(0)
                            }
                        ProfileSnapshot(
                            snapshotId = entry.snapshotId,
                            scope = scope,
                            createdAt = Instant.parse(entry.createdAt),
                            schemaVersion = entry.schemaVersion,
                            originLabel = entry.originLabel,
                            configuration = configuration,
                            fingerprint = entry.fingerprint,
                        )
                    }
            }
        }

    override suspend fun saveSnapshot(
        scope: ProfileScope,
        originLabel: String?,
        configuration: ProfileConfiguration,
    ): ProfileSnapshot =
        withContext(io) {
            synchronized(this@SnapshotsFile) {
                val now = clock.instant()
                val snapshotId = newId()
                val fingerprint = ConfigurationFingerprint.compute(configuration)
                val encoded = BackupCodec.encodeConfiguration(configuration).encodeToByteArray()
                val context =
                    "dns-companion/snapshot/v$SNAPSHOT_SCHEMA_VERSION/" +
                        "${scope.accountId.value}/${scope.profileId.value}/$snapshotId"
                val encrypted =
                    try {
                        cipher.encrypt(context, encoded)
                    } finally {
                        encoded.fill(0)
                    }
                val entry =
                    SavedSnapshot(
                        snapshotId = snapshotId,
                        accountId = scope.accountId.value,
                        profileId = scope.profileId.value,
                        createdAt = now.toString(),
                        schemaVersion = SNAPSHOT_SCHEMA_VERSION,
                        originLabel = originLabel?.takeIf { it.isNotBlank() },
                        fingerprint = fingerprint,
                        payload = encrypted,
                    )
                val existing = readDocument().entries
                val others = existing.filterNot { it.accountId == entry.accountId && it.profileId == entry.profileId }
                val forProfile =
                    (existing.filter { it.accountId == entry.accountId && it.profileId == entry.profileId } + entry)
                        .sortedByDescending { Instant.parse(it.createdAt) }
                        .take(MAX_SNAPSHOTS_PER_PROFILE)
                writeDocument(SnapshotsDocument(entries = others + forProfile))
                ProfileSnapshot(
                    snapshotId = snapshotId,
                    scope = scope,
                    createdAt = now,
                    schemaVersion = SNAPSHOT_SCHEMA_VERSION,
                    originLabel = entry.originLabel,
                    configuration = configuration,
                    fingerprint = fingerprint,
                )
            }
        }

    override suspend fun deleteSnapshot(
        scope: ProfileScope,
        snapshotId: String,
    ) = withContext(io) {
        synchronized(this@SnapshotsFile) {
            val doc = readDocument()
            val remaining =
                doc.entries.filterNot {
                    it.accountId == scope.accountId.value &&
                        it.profileId == scope.profileId.value &&
                        it.snapshotId == snapshotId
                }
            writeDocument(doc.copy(entries = remaining))
        }
    }

    override suspend fun deleteAccountSnapshots(accountId: AccountId) =
        withContext(io) {
            synchronized(this@SnapshotsFile) {
                val doc = readDocument()
                val remaining = doc.entries.filterNot { it.accountId == accountId.value }
                if (remaining.size != doc.entries.size) {
                    writeDocument(doc.copy(entries = remaining))
                }
            }
        }

    override suspend fun clearAll() =
        withContext(io) {
            synchronized(this@SnapshotsFile) {
                writeDocument(SnapshotsDocument())
            }
        }

    private fun aad(entry: SavedSnapshot): String =
        "dns-companion/snapshot/v${entry.schemaVersion}/${entry.accountId}/${entry.profileId}/${entry.snapshotId}"

    private fun readDocument(): SnapshotsDocument =
        storageOp {
            val bytes =
                try {
                    file.readFully()
                } catch (_: FileNotFoundException) {
                    return@storageOp SnapshotsDocument()
                }
            val doc = snapshotJson.decodeFromString<SnapshotsDocument>(bytes.decodeToString())
            doc.entries.forEach { entry ->
                require(entry.schemaVersion == SNAPSHOT_SCHEMA_VERSION)
                Instant.parse(entry.createdAt)
                ProfileId(entry.profileId)
            }
            doc
        }

    private fun writeDocument(document: SnapshotsDocument) =
        storageOp {
            val bytes = snapshotJson.encodeToString(document).encodeToByteArray()
            val stream = file.startWrite()
            try {
                stream.write(bytes)
                stream.fd.sync()
            } catch (error: IOException) {
                file.failWrite(stream)
                throw error
            }
            file.finishWrite(stream)
        }

    private inline fun <T> storageOp(action: () -> T): T =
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
private data class SnapshotsDocument(
    val entries: List<SavedSnapshot> = emptyList(),
)

@Serializable
private data class SavedSnapshot(
    val snapshotId: String,
    val accountId: String,
    val profileId: String,
    val createdAt: String,
    val schemaVersion: Int,
    val originLabel: String? = null,
    val fingerprint: String,
    val payload: EncryptedAccountKey,
)
