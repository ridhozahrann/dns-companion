# Changelog

All notable changes to DNS Companion are documented in this file.
This project adheres to Semantic Versioning once the first stable release is tagged.

## [Unreleased]

## [0.6.0] - 2027-01-02

### Added
- Tap a blocked interval in Analytics to open Logs for the same time range, device, and profile.
- Open Device Activity from Analytics or Logs to see frequently queried domains and recent blocks for that device.
- Save device and status filters locally per profile, and view log rows and their details side by side on wide screens.
- Check the active Android network's Private DNS hostname from Setup, with advanced resolver details available on demand.

### Improved
- Open a query from Recently blocked to see its rule name, matched domain when provided, and related queries.
- Jump from Config search to the relevant setting and inspect per-profile changes during bulk preflight. Yokoffing and Khanh presets retain their source, revision, and license links.
- Restore emulator screenshot uploads in Android checks, including the query detail sheet.

## [0.5.0] - 2026-12-31

### Added
- Allowlist/Denylist conflict detection (`exact` and `parent` domain matches, including paused status indicators) with O(1) indexed lookup.
- Local-only profile color tags (`Default`, `Blue`, `Teal`, `Amber`, `Coral`, `Purple`) with 48dp accessible swatches in the quick profile switcher sheet, applied across `ProfileHeaderCard` and `CompactProfileBar` (cleared on *Clear all local data*).
- `Undo` snackbar action after disabling or removing a domain rule in `Config`, re-applying the previous rule state via existing API mutations.
- Pull-to-refresh on `Home` (`PullToRefreshBox`), matching `Config`, `Analytics`, and `Logs`.
- `All settings` / `Enabled only` filter chips inside `Config` category detail views.
- Floating `Back to top` / `↑ N new · Top` pill and keyboard auto-dismiss on scroll in `Logs`.
- Unit tests for domain conflict detection (`DomainListsTest`) and profile color tag storage (`AppearanceSettingsTest`).

### Changed
- Domain list `Copy` button auto-resets after 1.5s, and domain list items use stable `key` + `animateItem()` transitions.
- Replaced `LocalContext.current.getString(...)` with `LocalResources.current.getString(...)` in `ConfigPage` to satisfy Compose lint.

## [0.4.0] - 2026-12-31

### Added
- `Recently blocked` card on `Home` with inline `Allow` confirmation, haptic feedback, and `View all` jump to blocked logs.
- `Top blocking reasons` card (24h) and factual profile health chips (`Security`, `Blocklists`, `Logging`) on `Home`.
- Android App Shortcuts (`Recently blocked`, `Live logs`) and Quick Settings tile (`Blocked DNS`) opening the target screen directly without background VPN services.
- Global `Search settings` box in `Config` to filter and toggle settings across all available groups.
- Device filter dropdown (`All devices` + active devices) on `Analytics` and `Logs`, plus `Copy domain` and `Filter logs by this domain` actions in the log detail sheet.
- Quick profile switcher `ModalBottomSheet` when tapping the active profile header with multiple profiles available.
- `Appearance` bottom sheet in `More` with System/Light/Dark mode, `Pure black (AMOLED)` toggle, and Android 12+ dynamic color toggle (`AppearancePreferences`).
- Smart URL clipboard paste (`extractHostFromUrlOrDomain`), root domain hint pills, and copy actions on Allowlist/Denylist and DNS Rewrites.
- `DnsShieldArtwork` vector radar illustration for welcome and empty states, plus animated `QueryDonutChart` sweep and Hub ↔ Detail transitions.
- Global `SnackbarHost` feedback and responsive 2-column `Home` layout on screens ≥ 600dp wide.
- Unit tests (`DomainListsTest`, `AppearanceSettingsTest`) and Compose instrumentation tests for global search, log actions, recently blocked, and AMOLED theme.
- Allowlist/Denylist `All / Enabled / Disabled` filter chips and `A–Z` sort toggle.
- Live search in Privacy and Parental catalog pickers, plus grouped cards for active Privacy items.
- Smart block-reason explanations in the Logs detail sheet with direct jump buttons to the relevant Config category.
- Color-coded tonal diff badges (`Changed`, `Same`, `+N`, `−N`, `Planned`, `Skipped`) in `Compare` and `Presets`.
- `ScreenshotGalleryTest` and CI artifact upload (`dns-companion-screenshots`) for automated visual review.
- Updated `README.md` badges/highlights and `fastlane/metadata/android/en-US/full_description.txt`.

### Changed
- Full-screen tool surfaces (`FullScreenToolSurface`) and polished cards for `Snapshots`, `Compare`, `Presets`, `Bulk edit`, and `Sharing`, plus 3-step `Add account` onboarding and per-setting descriptions in `Config`.
- Enabled R8 minification and resource shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`) with `app/proguard-rules.pro` for release builds.
- Replaced the adaptive launcher icon (`ic_launcher_background`, `ic_launcher_foreground`, `ic_launcher_monochrome`) with the original Soft-Gloss Chibi Shield mascot and updated in-app `DnsShieldArtwork` with `HAPPY`, `CALM`, and `CURIOUS` moods.

## [0.3.1] - 2026-12-31

### Added
- `Clear all local data` option in `More` with explicit confirmation (clears saved keys, selections, and snapshots atomically).
- Quick `Allow domain` / `Deny domain` actions inside the `Logs` query detail bottom sheet (with role check and inline confirmation warning).
- Light in-memory cache and distinct error + `Retry` state for the Home 24-hour overview card.
- Direct deep-links from Home `Presets` and `Snapshots` quick actions into their respective tools.

### Changed
- Polished Config detail screens (`DomainListsUi` with Material 3 `Switch` and monospace domains, `DnsRewritesUi` cards and monospace hostnames/answers, `ParentalControlsUi` `FlowRow` and error-colored remove actions).
- Formatted log timestamps to device local time, added keyboard Search action and Clear button on `Logs`, made radio labels full-width selectable in `SharingDialog`, upgraded primary dialog actions to `FilledTonalButton`, and synced `themes.xml` window backgrounds.
- Bounded streaming read caps on log CSV downloads (10 MiB) and SAF JSON imports (`MAX_BACKUP_BYTES`) to prevent out-of-memory crashes.
- Separated `okhttp` version reference from `mockWebServer` in `gradle/libs.versions.toml`.

## [0.3.0] - 2026-12-31

- Hybrid Material 3 Expressive redesign across `Home`, `Config`, `Analytics`, `Logs`, `More`, `Accounts`, `Private DNS setup`, and `About`.
- Added 20 original stroke-based vector drawables (`ic_ui_*.xml`), `DesignComponents.kt`, custom `DnsTypography` with tabular numerals, and updated light/dark palettes (Dynamic Color supported on Android 12+).
- Moved `Config` to a Category Hub → Category Detail flow with live summary subtitles and `BackHandler`.
- Added single-row horizontal filter chips, KPI summary cards, proportional bars in `Analytics`, semantic status pills, and tap-to-open query detail bottom sheet in `Logs`.

## [0.2.0] - 2026-12-31

- Organize the Android app into Home, Config, Analytics, Logs, and More tabs. Group account management and profile tools under More and stop live logs when leaving the tab or putting the app in the background.
- Pin bundled preset references to the verified upstream guide and license revisions. Show attribution in the picker and keep it in exported presets.
- Add emulator coverage for landscape navigation at 200% font scale and account/profile isolation across Config, Analytics, and Logs.

This release keeps the `org.dnscompanion.app` application ID and requires Android 9 or newer. The maintainer deferred live NextDNS and manual device checks for the private GitHub release. F-Droid submission remains separate.

## [0.1.0] - 2026-12-31

### Added
- **Phase 0 (Foundation):** Offline-first Android foundation (minSdk 28, targetSdk 37, provisional package `org.dnscompanion.app`), GPL-3.0-only licensing, Material 3 theme, no-backup / no-cleartext rules, and GitHub Actions CI.
- **Phase 1 (F01 — Accounts & profiles):** Multi-account API key storage encrypted with Android Keystore AES-GCM, isolated account switching, active profile selection, read-only profile details (stripping `setup`/`updateToken`), owner/editor/viewer lifecycle actions (create, rename, delete, leave) with fresh role checks, and confirmed local account removal.
- **Phase 2 (F02–F07, F13 — Configuration & setup):**
  - F02: 17 documented security boolean toggles with single-attempt transport and read-back verification.
  - F03: Privacy switches plus dynamic blocklist and native tracking protection catalogs (safe rendering of unknown IDs).
  - F04: Parental controls toggles, dynamic service/category catalogs (`PATCH` sends both `active` and `recreation`), and validated weekly recreation schedule editor (IANA timezone, half-hour intervals, `24:00:00` end, replace/clear review).
  - F05: Allowlist/denylist search, Punycode/bare-TLD normalization, add/toggle/remove, and bulk import / full-array `PUT` replacement preview (5,000-entry / 1 MiB limits).
  - F06: DNS rewrites with IPv4/IPv6/CNAME validation, conflict checks, 500-entry cap, and non-atomic edit reporting.
  - F07: Settings toggles routed to documented sub-paths, 9-option log retention picker, and log storage region selector (`us`/`eu`/`ch`) with history-loss warning.
  - F13: Manual Android Private DNS setup guidance (`<profileId>.dns.nextdns.io`), copy action, resolver addresses, Settings shortcut, and strict stripping of `linkedIp.updateToken`.
- **Phase 3 (F11, F12 — Data protection):** Local Keystore-encrypted snapshots (10 per profile, cascaded on account removal), redacted JSON backup export/import (schema version + SHA-256 fingerprint + secret-key scrubbing), read-only profile comparison (`Changed only` toggle), and step-by-step non-atomic `MutationCoordinator`.
- **Phase 4 (F10, F15 — Presets & bulk editing):** 3 clean-room starter preset references (no auto-apply), SAF JSON import/export, retired-field/catalog validation with skip reasons, selective preview/apply, and account-scoped bulk editing with preflight and independent per-target outcomes.
- **Phase 5 (F08, F09, F14 — Observability & sharing):** 11-dimension analytics (`null` vs `0`, cursor pagination), paginated query logs with privacy-omission support, bounded 500-entry in-memory SSE live stream, unauthenticated CSV export (no `X-Api-Key` forwarding), irreversible clear confirmation, and owner-only sharing with URL-encoded email path segments.
- **Phase 6 (Polish):** Adaptive & monochrome launcher icons (`mipmap-anydpi-v26`), `locales_config.xml`, `<plurals>` fix for `config_seconds`, dark-mode + 200% font scale instrumentation test, and F-Droid `fastlane/metadata/android/en-US` metadata.
- **Phase 7 (Release prep):** `dependenciesInfo` disabled for F-Droid reproducibility, optional env-var release signing config, and manual `release.yml` workflow producing SHA-256 checksums.

### Fixed
- Nullable OkHttp `ResponseBody` handling in log streaming and CSV download.
- Invalid IPv4 strings (e.g. `999.0.0.1`) rejected instead of falling through to CNAME validation.
- Explicit percent-encoding for `+` and `@` in sharing member email path segments.

### Verification
- GitHub Actions run `52885696346` (`15f6e81`) passed `spotlessCheck`, `:app:lintDebug`, 52/52 JVM unit/MockWebServer tests, debug/test APK assembly, and 20/20 Android 15 emulator UI & Keystore tests using synthetic data.

### Known open release gates
- Live smoke tests against an approved disposable NextDNS account/profile.
- Manual TalkBack, landscape, and real-device verification.
- Final review of app name, package ID (`org.dnscompanion.app`), upstream preset commit pinning/licenses, offline release signing key, GitHub Release tag, and F-Droid submission.
