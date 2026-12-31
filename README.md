# DNS Companion
An independent, privacy-first Android manager for NextDNS. It is not an official NextDNS application and is not affiliated with NextDNS.

## Status
DNS Companion implements all F01–F15 feature families. [GitHub Actions](https://github.com/ridhozahrann/dns-companion/actions/runs/52925145270) passed 24 Android 15 emulator tests, including landscape navigation at 200% font scale and account/profile isolation across Config, Analytics, and Logs. Signed builds are distributed through [GitHub Releases](https://github.com/ridhozahrann/dns-companion/releases). Live NextDNS and manual device checks remain pending. English is the default. See the [roadmap](docs/ROADMAP.md) and [distribution notes](docs/DISTRIBUTION.md).

## Product
Manage multiple accounts and profiles, their filtering settings, domain lists, rewrites, access, analytics and logs. Optionally apply community or custom presets, compare configurations, back up and restore supported settings, and obtain Android Private DNS setup instructions. No VPN, DNS interception, proprietary backend, advertising, tracking or telemetry.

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
