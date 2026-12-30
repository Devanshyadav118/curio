# Sources and Attribution

Curio (`https://github.com/Devanshyadav118/curio`) is an independent open-source Android application. This register distinguishes clearly between **active dependencies**, **planned integrations**, **architectural inspiration**, and **unverified user references**.

> **Direct Code Incorporation Status:** Curio does **not** currently copy, fork, or incorporate implementation source code from NewPipe, NewPlayer, NewPipeExtractor, PipePipe, or HackerTube.

## Attribution Register

| Project Name | Original Author / Organisation | Official Repository | Version / Commit | Licence & SPDX | Nature of Usage | Code Status | Required Attribution / Obligations |
|---|---|---|---|---|---|---|---|
| **TeamNewPipe/NewPlayer** | TeamNewPipe | `https://codeberg.org/TeamNewPipe/NewPlayer` (archived GitHub mirror: `https://github.com/TeamNewPipe/NewPlayer`) | Unpinned (composite-build hook ready via `-Pcurio.newplayer.dir`) | `GPL-3.0-or-later` observed in archived `NewPlayerView.kt` header *(must re-verify every file on pinned Codeberg commit before vendoring)* | **Planned sole media player framework** | Not yet copied or linked | Full GPLv3 compliance, licence text, copyright headers, and complete corresponding source code upon integration/redistribution |
| **TeamNewPipe/NewPipe** | TeamNewPipe | `https://github.com/TeamNewPipe/NewPipe` | N/A | `GPL-3.0-or-later` | **Inspiration only** (privacy-respecting, no-account Android video UX) | None — independently implemented | Credit as conceptual inspiration; no GPL code copied |
| **TeamNewPipe/NewPipeExtractor** | TeamNewPipe | `https://github.com/TeamNewPipe/NewPipeExtractor` | N/A | `GPL-3.0-or-later` | **Architectural reference only** (decoupled extraction/source boundary concept) | None — not linked or copied | Credit as reference only; no extraction code included |
| **PipePipe** | InfinityLoop1308 & contributors | `https://github.com/InfinityLoop1308/PipePipe` | N/A | `GPL-3.0` | **Inspiration only** (multi-source capabilities & familiar video-feed UX) | None — independently implemented | Credit as conceptual inspiration; no GPL code copied |
| **PipePipe Plugin Ecosystem** (`PipePipeClient`, `PipePipeExtractor`, `PipePipePluginTemplate`, `awesome-pipepipe-plugins`) | InfinityLoop1308 & contributors | `https://github.com/InfinityLoop1308/awesome-pipepipe-plugins` | N/A | `GPL-3.0` (code repos) / `CC0-1.0` (`awesome-pipepipe-plugins` index metadata) | **Reference only** (plugin boundary & service capability research) | None — not linked or copied | Respect individual licences if any plugin is evaluated later |
| **HackerTube** | `hackertube.org` (inspired by Andrej Karpathy's Hacker News video curation concept) | `https://hackertube.org` | N/A | Website content / public dataset exports *(verify dataset licence per export URL before redistribution)* | **Inspiration & optional user-supplied data source** (`HackerTubeDatasetSource` accepts explicit public JSON/JSONL URLs) | None — independent parser; no undocumented internal endpoints hardcoded | Credit HackerTube as inspiration; users supply explicit dataset URLs |
| **HackerTube Android TV** (`hackertube.tv`) | Ephraim Duncan & contributors | `https://github.com/ephraimduncan/hackertube.tv` | N/A | `MIT` | **Ecosystem reference** (native Android/TV client UX for curated Hacker News videos) | None — independently implemented | Credit as reference; no code copied |
| **`Udhayarajan-A/hackertube-android`** | Referenced by project owner | *Could not be publicly verified at audit time (may be private, renamed, or removed)* | Unverified | Unverified *(do not assume `MIT` without inspecting the live repository `LICENSE`)* | **User-referenced project** | None — zero code copied | Verify repository visibility and `LICENSE` directly before any reuse |
| **AndroidX Media3** | The Android Open Source Project | `https://github.com/androidx/media` | `1.11.2` | `Apache-2.0` | **Active dependency** (core/HLS/DASH/OkHttp modules for NewPlayer internals & planned `DownloadService`; `media3-ui` disabled) | Binary dependency (unmodified) | Preserve Apache-2.0 licence and AOSP attribution |
| **Kotlin & Kotlin Coroutines** | JetBrains s.r.o. | `https://github.com/JetBrains/kotlin` / `https://github.com/Kotlin/kotlinx.coroutines` | `2.4.21` / `1.10.2` | `Apache-2.0` | **Active language & concurrency runtime** | Compiler/library dependency (unmodified) | Preserve Apache-2.0 licence and notices |
| **Jetpack Compose & Material 3** | The Android Open Source Project | `https://android.googlesource.com/platform/frameworks/support` | BOM `2026.06.01` | `Apache-2.0` | **Active UI toolkit & design system** | Library dependency (unmodified) | Preserve Apache-2.0 licence and notices |
| **Dagger Hilt** | Google LLC | `https://github.com/google/dagger` | `2.61` | `Apache-2.0` | **Active DI framework** (required host graph for NewPlayer) | Library dependency (unmodified) | Preserve Apache-2.0 licence and notices |
| **OkHttp** | Block, Inc. / Square, Inc. | `https://github.com/square/okhttp` | `4.10.0` | `Apache-2.0` | **Active HTTP client** (feeds, probing, progressive downloads) | Library dependency (unmodified) | Preserve Apache-2.0 licence and notices |
| **Coil** | Coil Contributors | `https://github.com/coil-kt/coil` | `2.7.0` | `Apache-2.0` | **Active image loader** | Library dependency (unmodified) | Preserve Apache-2.0 licence and notices |
| **Space Grotesk / Inter / JetBrains Mono** | Florian Karsten / Rasmus Andersson / JetBrains s.r.o. | `floriankarsten/space-grotesk`, `rsms/inter`, `JetBrains/JetBrainsMono` | Bundled local TTFs | `OFL-1.1` | **Bundled visual assets** (UI typography) | Unmodified font files | Preserve OFL-1.1 notices; do not sell fonts standalone |
| **YouTube Official Platform** | Google LLC | `https://developers.google.com/youtube` | N/A | Proprietary ToS | **External-open handoff only** (canonical links open official app/browser) | None — no private extraction or DRM bypass | Respect platform terms; no affiliation |

## What Curio Developed Independently

- Application identity (**Curio** — *Feed your curiosity.*), geometric diamond-prism launcher artwork, and Material 3 light/dark colour system.
- Universal `ContentItem`, `SourceCapabilities`, and `StreamResolution` domain models with ephemeral stream cache TTL and Room v2 migration.
- Replaceable `ContentSource` adapters (`RssFeedSource` via `XmlPullParser`, `HackerTubeDatasetSource` for explicit JSON/JSONL URLs).
- `ShareLinkResolver` (`ACTION_SEND` Share Intent Inbox), `OkHttpMediaProbeService`, and WorkManager progressive HTTP download worker (`MediaDownloadWorker`).
- Intentional Session setup/timer/summary flow and the four-tab adaptive Compose UI (`Home`, `Discover`, `Library`, `Downloads`, plus `NewPlayerHostScreen`).

## Affiliations

Curio is not affiliated with, endorsed by, or sponsored by TeamNewPipe, PipePipe, HackerTube, YouTube, Instagram, Reddit, or Google.
