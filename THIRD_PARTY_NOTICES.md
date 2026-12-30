# Third-Party Notices

Curio incorporates or bundles the third-party software and typeface assets listed below. Full licence texts and copyright notices must accompany redistributed builds in compliance with each applicable licence.

## Active Software Dependencies

| Component | Artifact | Version | SPDX Licence | Copyright Holder / Project |
|---|---|---|---|---|
| AndroidX Core / Activity / Lifecycle | `androidx.core`, `activity`, `lifecycle` | `1.18.0` / `1.10.1` / `2.8.7` | `Apache-2.0` | The Android Open Source Project |
| Jetpack Compose & Material 3 | `androidx.compose:compose-bom` | `2026.06.01` | `Apache-2.0` | The Android Open Source Project |
| AndroidX Room | `androidx.room:*` | `2.7.0` | `Apache-2.0` | The Android Open Source Project |
| AndroidX DataStore | `androidx.datastore:datastore-preferences` | `1.1.7` | `Apache-2.0` | The Android Open Source Project |
| AndroidX WorkManager | `androidx.work:work-runtime-ktx` | `2.10.0` | `Apache-2.0` | The Android Open Source Project |
| AndroidX Media3 (`exoplayer`, `hls`, `dash`, `common`, `session`, `ui-compose` in `:new-player`, `database`, `datasource-okhttp`) | `androidx.media3:*` | `1.11.2` | `Apache-2.0` | The Android Open Source Project |
| **TeamNewPipe NewPlayer** (vendored `:new-player` module) | `net.newpipe.newplayer` | `v0.3.2-alpha` (`cdcddc277047`) | `GPL-3.0-or-later` | NewPipe e.V. / TeamNewPipe & contributors |
| AndroidX AppCompat / Fragment / ConstraintLayout / Material / Adaptive | `androidx.appcompat`, `fragment-ktx`, `constraintlayout*`, `com.google.android.material`, `adaptive-android` | `1.7.1` / `1.8.8` / `2.2.1` / `1.1.1` / `1.12.0` / `1.2.0` | `Apache-2.0` | The Android Open Source Project / Google LLC |
| Reorderable | `sh.calvin.reorderable:reorderable` | `3.0.0` | `Apache-2.0` | Calvin Liang |
| Dagger Hilt | `com.google.dagger:hilt-android`, `hilt-compiler` | `2.61` | `Apache-2.0` | Google LLC |
| TeamNewPipe NewPipeExtractor | `com.github.teamnewpipe:NewPipeExtractor` | `v0.27.2` | `GPL-3.0-or-later` | TeamNewPipe & contributors |
| JDK Library Desugaring (`nio`) | `com.android.tools:desugar_jdk_libs_nio` | `2.1.5` | `GPL-2.0-with-classpath-exception` | Google LLC / OpenJDK |
| Kotlin & Coroutines | `org.jetbrains.kotlin*`, `kotlinx-coroutines-*` | `2.4.21` / `1.10.2` | `Apache-2.0` | JetBrains s.r.o. |
| OkHttp | `com.squareup.okhttp3:okhttp` | `4.10.0` | `Apache-2.0` | Block, Inc. / Square, Inc. |
| Coil | `io.coil-kt:coil-compose` | `2.7.0` | `Apache-2.0` | Coil Contributors |

## Data Sources (Fetched at Runtime — Not Bundled in APK)

| Dataset / Service | Upstream Source | SPDX / Licence | Attribution |
|---|---|---|---|
| HackerTube live API & export (`hackertube-data.zip`) | `https://hackertube.org` / `https://hackertube.org/download/hackertube-data.zip` | `ODC-By-1.0` (published export) | HackerTube (Andrej Karpathy) & `open-index/hacker-news` |
| YouTube video content | `https://www.youtube.com` | Creator copyrights / YouTube ToS | Rights belong exclusively to respective video creators |

## Test-Only Dependencies

| Component | Version | SPDX Licence | Copyright Holder / Project |
|---|---|---|---|
| JUnit 4 | `4.13.2` | `EPL-1.0` | JUnit Team |
| Robolectric | `4.16.1` | `MIT` | Robolectric Contributors |
| AndroidX Test & Espresso | `1.3.0` / `1.6.1` / `1.6.2` / `3.7.0` | `Apache-2.0` | The Android Open Source Project |

## Bundled Font Assets

| Typeface | Asset Path | SPDX Licence | Copyright Holder / Designer |
|---|---|---|---|
| Space Grotesk | `app/src/main/res/font/space_grotesk.ttf` | `OFL-1.1` | Florian Karsten (derived from Colophon Foundry's Space Mono) |
| Inter | `app/src/main/res/font/inter.ttf` | `OFL-1.1` | Rasmus Andersson |
| JetBrains Mono | `app/src/main/res/font/jetbrains_mono.ttf` | `OFL-1.1` | JetBrains s.r.o. (Philipp Nurullin & Konstantin Bulenkov) |

## Redistribution Obligations

- **Apache License 2.0 (`Apache-2.0`):** Retain copyright notices, include a copy of the Apache-2.0 licence text, preserve any upstream `NOTICE` files, and clearly state modifications made to upstream files.
- **SIL Open Font License 1.1 (`OFL-1.1`):** Font files may be bundled inside software, must not be sold standalone, and must preserve copyright and OFL-1.1 licence notices (respecting any Reserved Font Names on modified fonts).
- **Eclipse Public License 1.0 (`EPL-1.0`) / MIT License (`MIT`):** Test-only dependencies; not packaged in release APKs.
- **GNU GPL v3 (`GPL-3.0-or-later`):** **Both `TeamNewPipe/NewPlayer v0.3.2-alpha` (`cdcddc277047`, vendored in `:new-player`) and `NewPipeExtractor v0.27.2` are actively linked.** Every redistributed build must include the root GPLv3 `LICENSE` file (to be added by the project maintainer before public distribution), preserved copyright headers, exact dependency/build instructions, and complete corresponding source code.
- **Open Data Commons Attribution License 1.0 (`ODC-By-1.0`):** Applies to the HackerTube published export (`hackertube-data.zip`), not to Curio source code or YouTube video copyrights. Always retain attribution to HackerTube and `open-index/hacker-news`.
