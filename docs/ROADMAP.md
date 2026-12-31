# Incremental development roadmap

No deadlines committed. All F01–F15 required before first stable release; each phase ends with tests and review. Feature priorities proposed within approved scope.

Phase 0 starts with the offline Android app and local test fixtures. See [foundation decisions](adr/0001-android-foundation.md) and [verification status](TESTING.md#foundation-verification).

Phase 1 implementation is complete, including account connection, local account removal, isolated profile lists, active-profile selection, read-only configuration details, and profile creation, rename, delete, and leave. It has been pushed to GitHub Actions for verification. Local account removal remains separate from remote profile management.

Phase 2 implementation is complete: F02 security settings, F03 privacy switches/catalogs, F04 parental controls/recreation schedule, F05 allowlist/denylist domain lists, F06 DNS rewrites, F07 settings, and F13 Android Private DNS setup guidance.

Phase 3 implementation is complete: F11 local Keystore-encrypted snapshots (10 per profile, cascaded on account removal), redacted JSON backup export/import (version + SHA-256 fingerprint + secret-key scrubbing), F12 read-only profile comparison (`Changed only` toggle), and `MutationCoordinator` for step-by-step non-atomic restoration reporting.

Phase 4 implementation is complete: F10 versioned preset manifests (3 clean-room starter references plus SAF JSON import/export, secret scrubbing, retired-field and catalog validation, selective preview/apply) and F15 account-scoped bulk editing with preflight, read-only skipping, cancellation, and per-target outcome reporting.

Phase 5 implementation is complete: F08 analytics (`null` vs `0`, cursor pagination), F09 query logs (omitted privacy fields, bounded in-memory SSE live stream cancelled on dismiss, unauthenticated CSV download without forwarding `X-Api-Key`, irreversible clear confirmation), and F14 owner-only sharing (`GET`/`POST`/`PATCH`/`DELETE /access` with URL-encoded email).

Phase 6 polish is complete: adaptive & monochrome launcher icons (`mipmap-anydpi-v26`), `locales_config.xml`, `config_seconds` plurals lint fix, dark-mode + 200% font scale instrumentation test, and F-Droid `fastlane/metadata/android/en-US` scaffolding. GitHub Actions run `52885696346` (`15f6e81`) passed Spotless, lint, 52/52 JVM unit tests, and 20/20 Android 15 emulator tests.

Phase 7 release preparation is complete: `dependenciesInfo` disabled for F-Droid, optional env-var release signing configured, `CHANGELOG.md` added, and manual `.github/workflows/release.yml` workflow created. Remaining manual release gates: disposable-account live smoke tests, TalkBack/landscape manual check, name/package review, offline signing key, GitHub Release tag, and F-Droid submission.

| Phase | Deliverables | Exit criteria |
|---|---|---|
| 0 Foundation | Gradle, SDK/JDK/version checks, GPL text, original theme/navigation, CI, permission/backup rules, fake API, ADRs | debug build + tests; package/name/license checks; no secrets |
| 1 Accounts & profiles | F01 secure multi-account, role handling, read configuration, home, profile CRUD | role/isolation and duplicate/error paths pass |
| 2 Configuration | F02–F07 security, privacy, parental, lists, rewrites, settings; F13 setup | every documented supported field mapped/tested; destructive reviews |
| 3 Data protection | F11 snapshots/restore/export, F12 comparison, mutation coordinator | snapshot redaction, partial failure and restore tests |
| 4 Presets + bulk | F10 curated versioned mappings, variants/import/custom; F15 bulk | pinned attribution/licenses; catalog validation; preview, conflict/partial outcomes |
| 5 Observability & sharing | F08 analytics, F09 logs/SSE/export/clear, F14 sharing | correct ranges/cursors, no persistence/log leaks, role gates |
| 6 Polish | localization infrastructure, accessibility, performance, security and all feature regression | F01–F15 acceptance criteria pass; no high-risk unresolved defects |
| 7 Release | signed APK, GitHub tag/source/changelog, F-Droid metadata/submission | verified install/upgrade and release evidence; F-Droid acceptance external |

Dependencies: mutation coordinator begins in phase 2, snapshot support required before large changes. API beta compatibility review at every phase. Stop release if unsupported API behavior undermines safe writes; document exceptions instead of fake capabilities. No automatic deployment, iOS, marketplace, background automation or custom DNS client.
