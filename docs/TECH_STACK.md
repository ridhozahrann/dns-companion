# Technology stack

Approved: Kotlin + Jetpack Compose, Android only. Versions are pinned in the [version catalog](../gradle/libs.versions.toml). The account increment uses constructor injection, AndroidX ViewModel and lifecycle, OkHttp, kotlinx.serialization, coroutines, and Android Keystore. Hilt, Retrofit, Room, and DataStore remain candidates for later features.

| Area | Choice | Reason |
|---|---|---|
| Build | Gradle Kotlin DSL, version catalog, wrapper | repeatable builds |
| UI | Compose Material 3, Navigation Compose | native themed accessible UI |
| Presentation | ViewModel, StateFlow, lifecycle-aware collection | immutable UI state |
| Concurrency | Kotlin coroutines, structured cancellation | network and streaming |
| DI | Hilt | explicit dependency boundaries |
| HTTP | OkHttp + Retrofit | typed API client, interceptors |
| JSON | kotlinx.serialization | nullable/unknown-field tolerant adapters |
| Streaming | OkHttp SSE or verified manual parser | foreground logs |
| Storage | Room for snapshot/preset metadata; DataStore for nonsecret preferences | versioned local storage |
| Secrets | Android Keystore-backed authenticated encryption | no plaintext persisted credentials |
| Testing | JUnit, coroutine test, MockWebServer, Compose UI test | contracts and behavior |
| Charts | Compose-native accessible charts; evaluate maintained OSS library | minimal dependencies |

The foundation uses minSdk 28, compileSdk and targetSdk 37, and JVM target 17. The Gradle Wrapper validates the distribution checksum. See the [foundation decisions](adr/0001-android-foundation.md) for upstream version references. Review the resolved dependencies and notices before distribution. Evaluate resource use, binary size, and accessibility before adding libraries.
