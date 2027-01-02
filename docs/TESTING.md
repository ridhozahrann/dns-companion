# Test plan

No live testing completed; this is the test specification.

| Level | Cases | Gate |
|---|---|---|
| Unit | domain/Punycode validation, rewrite type/conflict, schedule, role matrix, diff, snapshot redaction, preset schema/version/limits | deterministic tests pass |
| API contract (MockWebServer) | 200 data, 200 errors, 204 empty, 400/403/404/413/429/5xx, invalid JSON/unknown fields, timeout after sent write, catalog changes | no false success, no undocumented request |
| Integration | multiple accounts same profile IDs, switch during request, credential invalidation, cancellation, duplicate writes, stale remote data, Room migrations | zero cross-account leakage, safe recovery |
| Preset/backup | unknown/deprecated field skip, partial list apply, empty list confirmation, unsupported version, tampered checksum, partial failure and fresh rollback | no silent overwrites, secrets absent |
| Analytics/logs | fixed windows, pagination null/repeated cursor, missing privacy fields, SSE disconnect/repeated ID, filter changes, bounded buffer, CSV redirect without auth | accurate display and no secret forwarding |
| UI | all 15 feature paths, owner/editor/viewer, loading/offline/empty/error, TalkBack, dark/light, 200% font, landscape | navigable and accessible |
| Security | filesystem/backup scan for keys, HTTP header redaction, token scrub, malicious imports, no tracker dependencies, cleartext blocked | no critical/high unresolved findings |
| Release | clean reproducible build as practicable, signed APK installation/upgrade, dependency review, privacy/license checks | documented evidence |

## Mandatory regression examples
1. Adding duplicate domain returns HTTP 200 errors; UI says duplicate, not applied.
2. A full array with one omitted entry removes it; preview explicitly lists removal. A single POST preserves others.
3. Extending a preset across two profiles with second failure reports first verified and second failed; no blanket rollback claim.
4. Viewer attempts toggle; no mutation request. Stale editor receives insufficientRole then refreshes role.
5. Timeout after write: fetch and compare; do not repeat until resolved.
6. Account A response returns after switching to B: A never appears on B.
7. Catalog removes ID: skip or block operation with explanation.
8. Reconnection SSE same ID with distinct entries: preserve legitimate entries; close on leaving screen.
9. Sharing invite and CSV redirect scrub credentials; invalid redirect fails safely.
10. Backup import has unexpected credential key; reject or strip with warning; never store secret as preset.

## Live smoke tests
Only after implementation, use explicitly approved disposable profile(s) on a test account; test actual owner/editor/viewer with separate credentials where feasible. Establish baseline snapshot, run minimal read/write per endpoint, verify restore of supported settings. Never test profile delete/log clear on personal data. Record status/code and sanitized result; no live keys in CI.
Trace every F01–F15 acceptance criterion in [FEATURES](FEATURES.md) to tests. Record API documentation date, test environment and known failures.

### Manual smoke test on an Android phone

1. Download and extract the `dns-companion-debug` artifact from the [latest Android checks run](https://github.com/ridhozahrann/dns-companion/actions/workflows/android.yml). Install the APK on a test phone. If that phone already has a build signed by a different key, use another test phone to preserve existing app data. Android requires a matching signer for app updates. [Android app signing](https://developer.android.com/studio/publish/app-signing)
2. Enter a test NextDNS account key directly in **Add account**. Use two disposable profiles, for example `DC Smoke A` and `DC Smoke B`. Create them in the dashboard or via **Create profile** after connecting the test account. Keep keys out of messages, screenshots, reports, and CI. Compare the profile list and role in the app with the dashboard. [NextDNS account](https://my.nextdns.io/account)
3. Select `DC Smoke A`, open **Config**, and tap **Refresh configuration**. Compare a setting with the dashboard. Switch to `DC Smoke B` via **Accounts & profiles**, return to A, and check that the account label, profile name, and settings match across tabs. Close and reopen the app to check restoration.
4. On A and as the owner, use **Snapshots & backup → Save snapshot**. Add `example.org` to **Denylist**. Refresh the dashboard and app and verify that both show exactly one entry. Try adding it again and check that no second entry appears. Remove the test entry and confirm both views return to their starting state.
5. On A, open **Presets**. Check the source revision and license links, preview one preset, and dismiss the preview. Refresh the profile to confirm its configuration is unchanged. To verify writes, apply one reversible boolean change on A, verify it in the dashboard, and restore its original value.
6. If a second test account is available, invite it as a viewer to a disposable profile. Check that it can read the profile and that owner-only actions are unavailable. Leave the shared profile from the viewer account, then check that the owner can still open it. Delete only explicitly designated test profiles after completing measurements.
7. On the phone, repeat profile selection, one details screen, and a delete/leave review in landscape with a larger system font and TalkBack. Check that labels, roles, headings, and consequences are announced in order and buttons stay reachable. Back out of the destructive review.

Record the build or Actions run, Android version, role, step, and expected/observed outcome. Use synthetic profile labels and redact account data from diagnostic material. This checklist does not require Android Private DNS settings changes.

## Foundation verification

The host-side smoke test uses MockWebServer on loopback to serve an empty profiles list from a synthetic fixture. The Compose device test covers Welcome → About → Back. Device coverage includes TalkBack, 200% font size, landscape, and dark mode once an emulator or device is available.

The standard build tasks are [documented in the README](../README.md#build). The device test uses `:app:connectedDebugAndroidTest` when a test device is available. Phase 0 has no real-account tests or remote integration.

On Windows with Temurin JDK 17, Android SDK Platform 37.0, and Build-Tools 36.0.0, the full Gradle check passed on 2026-12-31. Spotless passed, the host test reported one pass, and both the debug and instrumentation APKs assembled. The final offline lint run reported no issues. The preceding online run also reported available upgrades for pinned tool and library versions.

The Phase 0 debug APK manifest confirmed the provisional package ID, minSdk 28, targetSdk 37, disabled backup and cleartext flags, and no Internet permission. Phase 1 added the `INTERNET` permission strictly for HTTPS requests to the official NextDNS API (`api.nextdns.io`). The Compose test APK was built. Device execution and manual accessibility checks remain open.

## Phase 1 account and profile checks

- The host-side API tests exercise the documented `GET /profiles` contract against MockWebServer, including HTTP 200 with an error envelope, an empty list, invalid responses, redirects, and throttling. The repository and ViewModel tests cover validation before persistence, per-account credentials and profile choices, and cancellation when switching accounts.
- The on-device tests exercise Android Keystore encryption and storage restoration with synthetic keys. They also cover Welcome, About, and opening and cancelling the add-account form.
- The Android checks workflow runs the host checks and invokes `:app:connectedDebugAndroidTest` on an Android 15 (API 35) x86_64 GitHub-hosted emulator with hardware acceleration. CI uses synthetic data. Live smoke testing requires an approved disposable NextDNS account.
- The app APK is uploaded as `dns-companion-debug` after the build. HTML and XML emulator reports, when generated, are uploaded as `dns-companion-emulator-tests` even if an emulator test fails. Run the workflow on push or pull request, or start it manually from the Actions tab after it is on the default branch.

Local Windows verification on 2026-12-31 passed Spotless, lint, seven host tests, and both debug assemblies with JDK 17 and SDK Platform 37.0. The final offline lint report listed zero issues. The APK uses the existing local debug signing certificate. The instrumentation APK was compiled; device execution, real-account verification, and the GitHub workflow run remain open.

The [account increment's hosted run](https://github.com/ridhozahrann/dns-companion/actions/runs/52869983052) passed the host checks and all three Android 15 instrumentation tests.

## Phase 1 profile detail checks

- MockWebServer verifies the documented GET path, encoded profile IDs, account key isolation, the returned profile identity, HTTP and envelope errors, and the mapping of omitted, false, and empty values. The synthetic setup token is excluded from the mapped configuration.
- Repository and ViewModel tests cover selection enforcement and a late detail response after switching between accounts with the same profile ID. The emulator suite exercises the read-only settings presentation for a viewer.
- Real-account smoke testing and manual accessibility review remain open.

## Phase 1 profile management checks

- Host tests exercise the documented POST, PATCH, and DELETE wire contracts, name-only payloads, duplicate errors in HTTP 200, and suppression of a transport replay requested by HTTP 503.
- Repository tests verify create and rename, gate delete versus leave according to fresh roles, refuse a changed snapshot, reconcile a disconnected delete or leave through a read, and clear the matching active selection only after verification. An ambiguous create without a returned ID remains unverified.
- An emulator test checks that leaving requires a completed review and an explicit confirmation. CI uses synthetic data. Live mutations on NextDNS remain subject to the disposable-profile approval gate.

## Phase 1 local account removal checks

- Repository and ViewModel tests verify that removing a local account deletes the stored credential with zero remote API writes, cancels an in-flight profile fetch when removing the active account, advances selection to a remaining account (or empty workspace when removing the last), and never leaks a delayed response from the removed account.
- The on-device storage test confirms that removing an account deletes its entry and ciphertext from disk, keeps remaining accounts readable across reopen, and leaves an empty workspace after removing the final account.
- An emulator UI test verifies that `RemoveAccountDialog` shows the local-only consequence copy and requires explicit confirmation before invoking removal.
- Local offline Windows verification on 2026-12-31 (Temurin JDK 17, Android SDK Platform 37.0, Build-Tools 36.0.0) passed `spotlessCheck`, `:app:lintDebug` (0 errors; 1 pre-existing `PluralsCandidate` warning on `config_seconds`), `:app:testDebugUnitTest` (18 passed: 6 repository, 7 client, 5 ViewModel), `:app:assembleDebug`, and `:app:assembleDebugAndroidTest`. Device execution of the new instrumentation tests, real-account smoke testing, manual accessibility review, and the GitHub Actions run remain open.

## Phase 2 security settings checks (F02)

- Host tests cover `PATCH /profiles/{profile}/security` single-field JSON payloads, HTTP 200 `insufficientRole` error envelopes, verification via a follow-up `GET /profiles/{profile}`, reconciliation of a disconnected write without replaying the `PATCH`, rejection of non-security settings, viewer write prevention, and refreshing roles when an editor receives `FORBIDDEN`.
- An emulator UI test checks that an owner can expand Security and toggle a present security switch while viewers remain read-only.
- Local Gradle execution was skipped for this increment per user preference to keep the local laptop light; compilation, formatting (`spotlessCheck`), lint, unit tests, and Android 15 instrumentation tests are pending the next GitHub Actions push at the end of Phase 2.

## Phase 2 privacy settings checks (F03)

- Host tests cover `PATCH /profiles/{profile}/privacy`, dynamic catalog discovery via `GET /privacy/blocklists`, single-item `POST` and `DELETE` for blocklists/natives, HTTP 200 `duplicate` mapped to `DUPLICATE_ENTRY`, preserving sibling selections across add/remove, reconciling a disconnected add without replaying `POST`, viewer write prevention, and exposing catalog load failures cleanly.
- An emulator UI test checks that unknown catalog IDs render safely with a warning label and allow owner removal.
- Local Gradle execution was skipped for F03 per user preference; verification is pending the GitHub Actions run at the end of Phase 2.

## Phase 2 parental controls checks (F04)

- Host tests cover `RecreationScheduleValidator` (IANA zones, half-hour intervals, `24:00:00` midnight end, empty schedule, invalid timezone/minutes/order), `PATCH /profiles/{profile}/parentalControl`, dynamic catalog discovery, `POST`/`PATCH` (both booleans)/`DELETE` for parental rules, full recreation schedule replacement and clearing verification, and viewer write prevention.
- An emulator UI test checks that `RecreationScheduleDialog` shows the clearing warning when `times` is empty and requires explicit confirmation.
- Local Gradle execution was skipped for F04 per user preference; verification is pending the GitHub Actions run at the end of Phase 2.

## Phase 2 domain lists, rewrites, settings, and setup checks (F05–F07, F13)

- Unit tests cover `DomainNormalizer` (Punycode, bare TLD, wildcard/dot rejection, bulk parse, diff), `RewriteValidator` (IPv4/IPv6/CNAME, duplicates, CNAME+address conflict, edit exclusion), MockWebServer contracts for domain CRUD/`PUT`, rewrite `POST`/`DELETE`, settings sub-paths (`logs`, `logs/drop`, `performance`, `settings`), and `GET /setup` token stripping.
- Repository tests verify domain replacement, partial failure on non-atomic rewrite edit when `DELETE` fails after `POST`, and retention/location validation.
- Emulator UI tests verify `ReplaceDomainListDialog` clear warning, `RewriteDialog` non-atomic edit disclosure, `LogLocationDialog` history-loss warning, and `ProfileSetupScreen` hostname + manual disclaimer.
- Local Gradle execution was skipped per user preference; full CI compilation, formatting (`spotlessCheck`), lint, JVM tests, and Android 15 emulator tests are triggered by pushing Phase 2 to GitHub Actions.

## Phase 3 data protection checks (F11, F12, mutation coordinator)

- Unit tests cover `BackupCodec` export redaction and round-trip, tampered fingerprint rejection (`TAMPERED_BACKUP`), future schema version rejection (`UNSUPPORTED_BACKUP_VERSION`), unexpected secret-key scrubbing, `compareConfigurations` diffs, and `MutationCoordinator` partial-failure reporting.
- On-device `SnapshotsFileTest` covers Keystore-encrypted persistence with no plaintext domains on disk, max-10 retention per profile, and cascade deletion on account removal.
- An emulator UI test verifies `CompareProfilesDialog` renders the `Changed only` toggle and difference summary.
- Local Gradle execution was skipped per user preference; CI verification runs on GitHub Actions upon pushing Phase 3.

## Phase 4 presets and bulk editing checks (F10, F15)

- Unit tests cover `PresetCodec` round-trip, future schema rejection, secret-key scrubbing, `PresetPlanner.preview` skipping retired fields (`security.googleSafeBrowsing`) and missing catalog IDs with reasons, and `BulkEditCoordinator.execute` reporting `VERIFIED`, `FAILED`, and `SKIPPED` (viewer) independently across targets.
- An emulator UI test verifies `PresetsDialog` renders curated preset metadata and surfaces skipped reasons after preview.
- Local Gradle execution was skipped per user preference; CI verification runs on GitHub Actions upon pushing Phase 4.
- Provenance tests require full source commits and matching pinned guide and license URLs. They verify attribution round-trips through JSON and older schema v1 presets still read without the new optional metadata.

## Phase 5 observability and sharing checks (F08, F09, F14)

- The synthetic dashboard regression selects a device, opens a blocked time bucket, and checks that the Logs request uses the same credential, profile ID, device, and bucket boundaries with blocked and raw filters.

- MockWebServer tests verify analytics `null` vs `0` and pagination cursors, logs with omitted privacy fields and `LiveLogBuffer` capping/preservation, unauthenticated CSV downloads (asserting `X-Api-Key` is `null` on the second MockWebServer), and sharing with URL-encoded email (`user+tag@example.com`).
- Emulator UI tests verify `ClearLogsDialog` irreversible warning + confirmation and `SharingDialog` owner-only restriction for non-owners.
- Lightweight `spotlessApply` was run locally to normalize Kotlin formatting across Phases 1–5 without running local compilation, lint, or emulators; full verification runs on GitHub Actions.

## Phase 6 polish checks

Config search tests navigate to the matching control and verify edit routing. Setup tests verify hostname guidance, collapsible advanced resolver details, and local hostname status classification. The synthetic dashboard test covers device summaries and reapplying a saved device and status filter.

The screenshot gallery writes synthetic PNGs to the Android Gradle Plugin's instrumentation output directory. Android checks uploads them as `dns-companion-screenshots`. The dashboard regression opens a blocked query from Home, checks the API-provided rule name and matched domain, and verifies the related request carries the blocked status and investigated domain while using the selected account's synthetic credential.

Compose tests exercise the five tabs, the empty profile states, Back from a primary tab, About under More, and cancellation of a synthetic live log stream when the Logs page leaves composition.

- `DashboardRegressionTest` rotates the emulator to landscape, sets the Compose font scale to 200% in dark mode, and checks that all five tabs and About are reachable.
- A separate dashboard test switches between two synthetic accounts that share a profile ID, changes the active profile within one account, and switches back. It checks that Config, Analytics, and Logs render the matching response after every switch. A local OkHttp interceptor returns fixture responses keyed by the synthetic credential and profile URL without using the network.
- Added `darkThemeWithLargeFontRendersProfileDetailsAndSetup` instrumentation test exercising dark mode and `fontScale = 2.0f` on `ProfileDetailsScreen`.
- Converted `config_seconds` to `<plurals>` to resolve the pre-existing `PluralsCandidate` lint warning.
- Added adaptive + monochrome launcher icons, `locales_config.xml`, and `fastlane/metadata/android/en-US` metadata for F-Droid readiness.
- Full verification on GitHub Actions run `52885696346` (`15f6e81`) passed `spotlessCheck`, `:app:lintDebug`, 52/52 JVM unit/MockWebServer tests, debug and instrumentation APK assembly, and 20/20 Android 15 emulator UI & Keystore tests (12m 51s).
- Open before public release: live smoke testing against an approved disposable NextDNS account/profile, manual TalkBack and landscape device review, and signed release APK install/upgrade verification.
