# Dependencies

Exact active dependencies, test dependencies, build plugins, and bundled font assets configured in `gradle/libs.versions.toml` and `app/build.gradle.kts`. Commented-out template dependencies (e.g., Firebase, CameraX, Retrofit, Moshi, Navigation Compose, `media3-ui`) are **not** bundled or active in builds.

## Active Runtime Dependencies

| Library / Artifact | Version | SPDX Licence | Official Repository / Source | Role in Curio |
|---|---|---|---|---|
| `androidx.core:core-ktx` | `1.18.0` | `Apache-2.0` | `https://android.googlesource.com/platform/frameworks/support` | Kotlin extensions for Android framework APIs |
| `androidx.activity:activity-compose` | `1.10.1` | `Apache-2.0` | `https://android.googlesource.com/platform/frameworks/support` | `ComponentActivity`, edge-to-edge, Photo Picker, `BackHandler` |
| `androidx.lifecycle:lifecycle-runtime-ktx` | `2.8.7` | `Apache-2.0` | `https://android.googlesource.com/platform/frameworks/support` | Lifecycle coroutines |
| `androidx.lifecycle:lifecycle-runtime-compose` | `2.8.7` | `Apache-2.0` | `https://android.googlesource.com/platform/frameworks/support` | `collectAsStateWithLifecycle` |
| `androidx.lifecycle:lifecycle-viewmodel-compose` | `2.8.7` | `Apache-2.0` | `https://android.googlesource.com/platform/frameworks/support` | Compose `viewModel()` integration |
| `androidx.compose:compose-bom` (UI, Graphics, Tooling Preview, Material 3, Material Icons Core & Extended) | `2026.06.01` | `Apache-2.0` | `https://android.googlesource.com/platform/frameworks/support` | Declarative UI and Material Design 3 components |
| `androidx.room:room-runtime`, `room-ktx`, `room-compiler` (KSP) | `2.7.0` | `Apache-2.0` | `https://android.googlesource.com/platform/frameworks/support` | Local SQLite persistence (`curio.db`, schema v5) |
| `androidx.datastore:datastore-preferences` | `1.1.7` | `Apache-2.0` | `https://android.googlesource.com/platform/frameworks/support` | Local user preferences storage |
| `androidx.work:work-runtime-ktx` | `2.10.0` | `Apache-2.0` | `https://android.googlesource.com/platform/frameworks/support` | Resumable progressive HTTP download worker |
| `androidx.media3:media3-exoplayer`, `media3-exoplayer-hls`, `media3-exoplayer-dash`, `media3-common`, `media3-session`, `media3-ui-compose` (in `:new-player`), `media3-database`, `media3-datasource-okhttp` *(note: `media3-ui` `PlayerView` is disabled in `:app`)* | `1.11.2` | `Apache-2.0` | `https://github.com/androidx/media` | Playback stack for vendored TeamNewPipe NewPlayer & active adaptive HLS/DASH `DownloadService` |
| **`:new-player` (vendored TeamNewPipe NewPlayer)** | `v0.3.2-alpha` (`cdcddc277047`) | `GPL-3.0-or-later` | `https://codeberg.org/TeamNewPipe/NewPlayer` | Genuine embedded/fullscreen/audio/PiP player UI, playback service, notifications, queue, chapters, and controls |
| `androidx.appcompat:appcompat` | `1.7.1` | `Apache-2.0` | `https://android.googlesource.com/platform/frameworks/support` | Required by `:new-player` |
| `com.google.android.material:material` | `1.12.0` | `Apache-2.0` | `https://github.com/material-components/material-components-android` | Required by `:new-player` |
| `androidx.constraintlayout:constraintlayout` | `2.2.1` | `Apache-2.0` | `https://github.com/androidx/constraintlayout` | Required by `:new-player` |
| `androidx.constraintlayout:constraintlayout-compose` | `1.1.1` | `Apache-2.0` | `https://github.com/androidx/constraintlayout` | Required by `:new-player` |
| `androidx.compose.foundation:foundation` | BOM `2026.06.01` | `Apache-2.0` | `https://android.googlesource.com/platform/frameworks/support` | Required by `:new-player` |
| `androidx.fragment:fragment-ktx` | `1.8.8` | `Apache-2.0` | `https://android.googlesource.com/platform/frameworks/support` | Required by `:new-player` |
| `sh.calvin.reorderable:reorderable` | `3.0.0` | `Apache-2.0` | `https://github.com/Calvin-LL/Reorderable` | Drag-to-reorder playlist/queue inside `:new-player` |
| `androidx.compose.material3.adaptive:adaptive-android` | `1.2.0` | `Apache-2.0` | `https://android.googlesource.com/platform/frameworks/support` | Adaptive layout support inside `:new-player` |
| `com.github.teamnewpipe:NewPipeExtractor` (via JitPack) | `v0.27.2` | `GPL-3.0-or-later` | `https://github.com/TeamNewPipe/NewPipeExtractor` | On-demand YouTube stream URL, subtitle, chapter & metadata extraction |
| `com.android.tools:desugar_jdk_libs_nio` | `2.1.5` | `GPL-2.0-with-classpath-exception` | `https://github.com/google/desugar_jdk_libs` | Core library desugaring (`nio`/`time`) for `minSdk = 24` |
| `com.google.dagger:hilt-android`, `hilt-compiler` (KSP) | `2.61` | `Apache-2.0` | `https://github.com/google/dagger` | Application-scoped DI graph wiring Curio and NewPlayer |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core`, `kotlinx-coroutines-android` | `1.10.2` | `Apache-2.0` | `https://github.com/Kotlin/kotlinx.coroutines` | Structured concurrency & reactive `Flow` |
| `com.squareup.okhttp3:okhttp` | `4.10.0` | `Apache-2.0` | `https://github.com/square/okhttp` | HackerTube API/zip, feeds, probing, share capture, HTTP Range downloads, NewPipeExtractor `Downloader`, ExoPlayer upstream |
| `io.coil-kt:coil-compose` | `2.7.0` | `Apache-2.0` | `https://github.com/coil-kt/coil` | Asynchronous thumbnail loading |

## Build Toolchain & Plugins

| Plugin / Toolchain | Version | SPDX Licence | Official Repository |
|---|---|---|---|
| Android Gradle Plugin (`com.android.application`, `com.android.library`) | `9.1.1` | `Apache-2.0` | `https://android.googlesource.com/platform/tools/base` |
| Kotlin, Compose Compiler & Parcelize Plugins (`org.jetbrains.kotlin.plugin.compose`, `kotlin-parcelize`) | `2.4.21` | `Apache-2.0` | `https://github.com/JetBrains/kotlin` |
| KSP (`com.google.devtools.ksp`) | `2.3.14` | `Apache-2.0` | `https://github.com/google/ksp` |
| Dagger Hilt Gradle Plugin (`com.google.dagger.hilt.android`) | `2.61` | `Apache-2.0` | `https://github.com/google/dagger` |
| R8 / D8 Compiler (`com.android.tools:r8` override in `settings.gradle.kts`) | `9.6.3` | `BSD-3-Clause` | `https://r8.googlesource.com/r8` |
| Secrets Gradle Plugin (`com.google.android.libraries.mapsplatform.secrets-gradle-plugin`) | `2.0.1` | `Apache-2.0` | `https://github.com/google/secrets-gradle-plugin` |
| Google Services Plugin (`com.google.gms.google-services`) | `4.5.0` | `Apache-2.0` | `https://github.com/google/play-services-plugins` |

*(Note: `firebase-bom` `35.1.0` is currently declared as a platform in `app/build.gradle.kts` from the project template, though no Firebase library artifacts are enabled.)*

## Test & Debug Dependencies

| Library / Artifact | Version | SPDX Licence | Official Repository |
|---|---|---|---|
| `junit:junit` | `4.13.2` | `EPL-1.0` | `https://github.com/junit-team/junit4` |
| `androidx.test.ext:junit` | `1.3.0` | `Apache-2.0` | `https://github.com/android/android-test` |
| `androidx.test:core` | `1.6.1` | `Apache-2.0` | `https://github.com/android/android-test` |
| `androidx.test:runner` | `1.6.2` | `Apache-2.0` | `https://github.com/android/android-test` |
| `androidx.test.espresso:espresso-core` | `3.7.0` | `Apache-2.0` | `https://github.com/android/android-test` |
| `org.jetbrains.kotlinx:kotlinx-coroutines-test` | `1.10.2` | `Apache-2.0` | `https://github.com/Kotlin/kotlinx.coroutines` |
| `org.robolectric:robolectric` | `4.16.1` | `MIT` | `https://github.com/robolectric/robolectric` |
| `androidx.compose.ui:ui-tooling`, `ui-test-manifest`, `ui-test-junit4` | BOM `2026.06.01` | `Apache-2.0` | `https://android.googlesource.com/platform/frameworks/support` |

## Bundled Typography Assets

| Font Asset | File | SPDX Licence | Official Repository | Designer / Copyright |
|---|---|---|---|---|
| Space Grotesk | `app/src/main/res/font/space_grotesk.ttf` | `OFL-1.1` | `https://github.com/floriankarsten/space-grotesk` | Florian Karsten |
| Inter | `app/src/main/res/font/inter.ttf` | `OFL-1.1` | `https://github.com/rsms/inter` | Rasmus Andersson |
| JetBrains Mono | `app/src/main/res/font/jetbrains_mono.ttf` | `OFL-1.1` | `https://github.com/JetBrains/JetBrainsMono` | JetBrains s.r.o. |

## Vendored Upstream Module

| Component | Module | Pinned Version | SPDX Licence | Upstream Repository |
|---|---|---|---|---|
| **TeamNewPipe NewPlayer** | `:new-player` (`new-player/`) | `v0.3.2-alpha` (`cdcddc277047`) | `GPL-3.0-or-later` | `https://codeberg.org/TeamNewPipe/NewPlayer` |

*(Only `new-player/build.gradle.kts` was adapted to Curio's version catalog, AGP/Kotlin toolchain, and SDK settings; `new-player/src/` is kept verbatim with original TeamNewPipe/NewPipe e.V. GPL-3.0-or-later headers.)*

## Maintenance Policy

Whenever any dependency is added, removed, or updated:
1. Verify its official upstream repository and SPDX licence.
2. Update this file (`DEPENDENCIES.md`).
3. Update `THIRD_PARTY_NOTICES.md` if copyright/redistribution notices change.
4. Update `SOURCES_AND_ATTRIBUTION.md` if the relationship changes.
5. Update `LICENSE_AUDIT.md` if licensing implications change.
