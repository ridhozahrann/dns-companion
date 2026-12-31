# ADR 0001 · Android foundation

Start with a single application module and two offline Compose destinations, Welcome and About. The app uses Material 3 with system light/dark mode, dynamic colors on Android 12 and later, and the design-system fallback palette. Production dependencies are focused on the UI. Account, persistence, and networking dependencies will be introduced with their feature use cases. MockWebServer is scoped to host-side tests.

Use JDK 17, Gradle 9.4.1, AGP 9.2.1 with built-in Kotlin, and Compose compiler 2.3.10. The build targets Android 17 (API 37), supports Android 9 and newer, and pins Android Build-Tools 36.0.0. See the [AGP compatibility matrix](https://developer.android.com/build/releases/agp-9-2-0-release-notes), [Android SDK setup](https://developer.android.com/about/versions/17/setup-sdk), [Compose BOM](https://developer.android.com/develop/ui/compose/resources), and [Gradle checksums](https://gradle.org/release-checksums/#9.4.1).

Use `org.dnscompanion.app` as the provisional application ID until distribution review confirms the name and namespace. Changing the ID after distribution requires a separate install. This scaffold has no previous data schema or settings to migrate.

The source uses GPL-3.0-only. Gradle Wrapper files retain their [Apache 2.0 license](https://github.com/gradle/gradle/blob/v9.4.1/LICENSE). Review the complete resolved license inventory before distribution.
