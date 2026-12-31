# Data model

## Domain entities
AccountRef(local AccountId UUID, displayName, createdAt, lastValidatedAt); CredentialRef(accountId, ciphertextRef) kept outside Room. ProfileRef(accountId, profileId, displayName?, role, fetchedAt). Composite AccountId+ProfileId identifies every profile. ProfileConfig contains typed supported security/privacy/parental/domain lists/settings/rewrites plus observed unknown-fields metadata (not writable).
DomainRule(id, active); Rewrite(remoteId?, name, type, content); Member(email, role, pending); CatalogEntry(id, localizedName, description?); AnalyticsQuery(scope, filters, fixed range, cursor?); LogEntry(all optional privacy-dependent fields, timestamp, status, reason IDs); no persisted log table.
Preset(presetId, schemaVersion, revision, title, upstream source/revision/license, variant, supported operations); Snapshot(snapshotId, scope, createdAt, schemaVersion, configuration, fingerprint, redactionVersion); MutationPlan(planId, target scope, expectedFingerprint, operations, risk, before snapshot); MutationOutcome(step, status, sanitizedCode, verifiedAt).

## Persistence
Room tables proposed: account_meta, profile_meta, snapshot_meta, preset_meta, operation_summary. Foreign keys cascade on account removal for account-scoped data. Encrypt private snapshot payloads as blobs at rest, with independent encryption context and authenticated associated data (scope/schema). DataStore stores theme/locale and nonsecret preferences; active scope must be validated after restore. Keep credential records encrypted, app-private, and scoped to an account. Keep local operation summaries free of domain/IP/email values. Retention for snapshots: proposed default 10 per profile with manual deletion; surface created date and limitation.

Phase 1 stores the small account registry in an atomic schema-versioned document in Android's no-backup directory. A single write commits the account metadata, encrypted credential, and active account together. The key bytes for each account are independently encrypted with Android Keystore AES-GCM, with a fresh nonce and the account UUID authenticated as context. The document also stores each account's last selected profile ID. Profile names and roles are fetched, and the profile list stays in memory. This is the first local schema and a Phase 0 install can start with an empty registry.

Local labels are unique among saved accounts regardless of case. A key that is revoked or unreadable is recovered by connecting a new local account with a different label. The supported API cannot establish that a replacement key identifies the same account, so saved profile choices are not transferred. Local account removal will be implemented separately.

## Serialization
Schema version integer; reject unsupported future import versions with explanation. Unknown NextDNS response values mapped to Unknown rather than silently false. Missing and null differ from false or empty list. Normalize hostname via ASCII/IDN, canonical comparison for IPv6, list ordering independent unless semantics require it; preserve active flags. Never normalize profile IDs as domains. Canonicalize only supported writable fields for fingerprints and diff.

## Export
Versioned JSON object with format, schemaVersion, exportedAt, supported configuration and optional origin label. Omit credentials, tokens, email memberships, device identifiers, linked public IP and histories. Warn that domain lists and rewrites can themselves contain private names. No remote IDs as restore target implicit; user explicitly selects target. Migration must be tested against old fixtures; reject oversized/malformed imports. No implicit destructive schema migration.
