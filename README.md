# DNS Companion

[![Android checks](https://github.com/ridhozahrann/dns-companion/actions/workflows/android.yml/badge.svg)](https://github.com/ridhozahrann/dns-companion/actions/workflows/android.yml)
[![Latest release](https://img.shields.io/github/v/release/ridhozahrann/dns-companion)](https://github.com/ridhozahrann/dns-companion/releases/latest)
[![License: GPL-3.0-only](https://img.shields.io/badge/License-GPL%203.0--only-blue.svg)](LICENSE)

An independent, privacy-first Android manager for NextDNS. It is not an official NextDNS application and is not affiliated with NextDNS.

## Status
DNS Companion implements all F01–F15 feature families with a Material 3 Expressive interface, AMOLED pure-black mode, global settings search, device filters, Android App Shortcuts & Quick Settings tile (`Blocked DNS`), recently-blocked quick Allow, smart block-reason hints, and full-screen management tools. Signed builds are distributed through [GitHub Releases](https://github.com/ridhozahrann/dns-companion/releases) with R8 shrinking enabled for upcoming releases. Live NextDNS and manual device checks remain pending. English is the default. See the [roadmap](docs/ROADMAP.md) and [distribution notes](docs/DISTRIBUTION.md).

## Highlights
- **Multi-account & quick switching:** Android Keystore AES-GCM encrypted API keys, owner/editor/viewer lifecycle controls, and quick profile switcher sheet.
- **Home overview:** Animated 24-hour donut chart, profile health chips, `Recently blocked` quick Allow card, top blocking reasons, and responsive 2-column layout on wide screens (≥ 600dp).
- **Config & rules:** Global `Search settings`, grouped category hub/detail transitions, Privacy & Parental catalog search, Allowlist/Denylist `All/Enabled/Disabled` + `A–Z` filters, smart URL clipboard paste, root-domain hints, and DNS rewrites.
- **Analytics & Logs:** Time-range chips, device filter dropdown, bounded in-memory live SSE stream, CSV export, `Copy domain`, `Filter by domain`, block-reason explanations jumping directly to `Config`, and inline Allow/Deny confirmation.
- **Safety tools:** Local encrypted snapshots, redacted JSON backup/restore (SHA-256), color-coded diff badges in `Compare` / `Presets`, and account-scoped bulk editing.
- **Android polish:** System/Light/Dark + pure-black AMOLED + Dynamic Color (`Appearance`), App Shortcuts (`Recently blocked`, `Live logs`), Quick Settings tile (`Blocked DNS`), and global `SnackbarHost` feedback.
- **Privacy first:** No VPN, DNS interception, proprietary backend, advertising, tracking, or telemetry.

## Start here
1. [Product requirements](docs/PRD.md)
2. [Feature specification](docs/FEATURES.md)
3. [Architecture](docs/ARCHITECTURE.md) and [technology](docs/TECH_STACK.md)
4. [API contract](docs/API.md) and [data model](docs/DATA_MODEL.md)
5. [Presets](docs/PRESETS.md), [UI/UX](docs/UI_UX.md), [design system](docs/DESIGN_SYSTEM.md)
6. [Privacy](docs/PRIVACY.md), [security](SECURITY.md), [localization](docs/LOCALIZATION.md)
7. [Testing](docs/TESTING.md), [roadmap](docs/ROADMAP.md), [distribution](docs/DISTRIBUTION.md)
8. [Contributor guide](CONTRIBUTING.md) and [agent instructions](AGENTS.md)

## Build
Open this directory in Android Studio with JDK 17, Android SDK Platform 37.0, and SDK Build-Tools 36.0.0. For command-line builds, set `JAVA_HOME` and `ANDROID_HOME` to your local tool locations. On Windows PowerShell, run:

```powershell
.\gradlew.bat spotlessCheck :app:lintDebug :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest
```

On macOS or Linux, run `sh ./gradlew` with the same tasks. The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`. See [Testing](docs/TESTING.md) for device checks and verification status.

The [Android checks workflow](.github/workflows/android.yml) builds the APK, runs JVM tests, and runs UI and Keystore tests on an Android 15 emulator hosted by GitHub. After pushing to GitHub, open **Actions → Android checks** to see the results or select **Run workflow** once the workflow is on the default branch. The run can provide `dns-companion-debug` and `dns-companion-emulator-tests` as downloadable artifacts. The automated tests use synthetic data and need no NextDNS credentials.

Keep using the same debug signer to update an existing test installation and retain its local accounts. APKs from different machines or GitHub runners may have different debug signatures. [Android app signing](https://developer.android.com/studio/publish/app-signing)

## License
Original project code is licensed under [GPL-3.0-only](LICENSE). Third-party materials retain their respective licenses. The app name and package ID are provisional pending publication review.
