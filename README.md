# Curio

**Feed your curiosity.**

Curio is an independent, local-first, open-source Android application for intentional media discovery and consumption. It pairs a familiar YouTube/PipePipe-inspired video-feed layout with finite feeds, user-controlled sources, bounded Intentional Sessions, a Share Intent Inbox, on-demand stream resolution, and permitted progressive + adaptive HLS/DASH offline downloads.

- **Official Repository:** [https://github.com/Devanshyadav118/curio](https://github.com/Devanshyadav118/curio)
- **Suggested GitHub Topics:** `android`, `kotlin`, `jetpack-compose`, `material3`, `hilt`, `room`, `media3`, `rss`, `intentional-tech`, `digital-wellbeing`, `open-source`, `local-first`

> **Status:** Early active development. Screenshots and release APKs will be added once the TeamNewPipe NewPlayer composite-build integration and visual audit are complete.

---

## Core Principles

- **Less scrolling. More discovering. Better consumption.**
- **Finite feeds:** Explicit **Load more** pagination instead of endless scrolling.
- **No autoplay by default:** User-controlled setting inside Settings.
- **Zero fabricated metrics:** Every count, duration, playback state, expiry timestamp, and free-storage readout comes strictly from real local data, device APIs, or parsed source feeds.
- **On-demand stream resolution:** Canonical item identity is stored separately from ephemeral stream cache metadata so expiring URLs can be refreshed through their owning source adapter.
- **Local-first & private:** No mandatory account, no backend service, no ads, and no analytics tracking.

## Features Implemented

### 4 Primary Destinations (Adaptive `NavigationBar` / `NavigationRail` at `>= 600.dp`)

1. **Home** — Original Curio wordmark, search, topic filter chips, Intentional Session launcher and live countdown bar, featured item row, and finite feed with explicit **Load more**.
2. **Discover** — Source filter chips, curated picks derived from synced sources, horizontal carousels, OkHttp stream header inspector, and RSS/Atom + HackerTube public dataset manager.
3. **Library** — Watch Later, **Share Intent Inbox** (`ACTION_SEND` links saved with optional personal notes), Playlists, Continue Watching, History, and All Saved.
4. **Downloads** — WorkManager + OkHttp resumable downloads for permitted progressive HTTP media files and RSS enclosures, **plus Media3 `DownloadService` (`SimpleCache` + `HlsDownloader` / `DashDownloader`, `dataSync` foreground service)** for permitted adaptive HLS/DASH streams, alongside live device free-storage readout via `StatFs`.

### Playback Architecture

- **Sole Target Player:** Full **TeamNewPipe NewPlayer** (`https://codeberg.org/TeamNewPipe/NewPlayer`) via reproducible composite build and **Dagger Hilt `2.61`** (`@HiltAndroidApp`, `@AndroidEntryPoint`, `@HiltViewModel`).
- **No Parallel Media3 Player UI:** The temporary standalone Media3 player UI and controller have been removed. `NewPlayerHostScreen` handles on-demand stream resolution/refresh, Watch Later/Completed/Download actions, and safe external playback handoff until a pinned NewPlayer Codeberg checkout is linked.
- Media3 core/HLS/DASH/database modules remain solely for NewPlayer internals and offline `DownloadService` caching (reusable via `CacheDataSource.Factory`).

## Building from Source

### Requirements

- Android Studio / JDK 11+ (matching `compileOptions` in `app/build.gradle.kts`)
- Android SDK `compileSdk = 37`, `minSdk = 24`

### Standard Build

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

### Attaching TeamNewPipe NewPlayer (Composite Build Hook)

After verifying a pinned Codeberg commit/tag of `TeamNewPipe/NewPlayer` and its exact SPDX licence headers:

```bash
./gradlew :app:assembleDebug -Pcurio.newplayer.dir=/path/to/pinned/NewPlayer
```

See `docs/ARCHITECTURE.md` for architecture details and `ROADMAP.md` for upcoming milestones.

## Upstream Acknowledgements

Curio is built independently and does **not** currently copy source code from NewPipe, NewPlayer, PipePipe, or HackerTube.

- **TeamNewPipe (`NewPlayer`, `NewPipe`, `NewPipeExtractor`)** — Target sole playback framework (`NewPlayer`) and architectural inspiration for decoupled, privacy-respecting Android media clients.
- **PipePipe (`InfinityLoop1308/PipePipe`)** — Conceptual inspiration for multi-source capability modelling and familiar Android video UX.
- **HackerTube (`hackertube.org`)** — Conceptual inspiration for calm, non-algorithmic curation via user-supplied public JSON/JSONL datasets.
- **Core Stack:** Kotlin, Jetpack Compose, Material 3, AndroidX Media3, Room, DataStore, WorkManager, Dagger Hilt, OkHttp, Coil, and OFL-1.1 fonts (`Space Grotesk`, `Inter`, `JetBrains Mono`).

For the full attribution register, see [`SOURCES_AND_ATTRIBUTION.md`](SOURCES_AND_ATTRIBUTION.md), [`DEPENDENCIES.md`](DEPENDENCIES.md), and [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).

## Licensing

Curio's root `LICENSE` file is intentionally **pending maintainer finalisation** until the exact SPDX licence identifier (`GPL-3.0-or-later` vs `GPL-3.0-only`) is verified across all files of the pinned `TeamNewPipe/NewPlayer` Codeberg commit. Zero GPL source code has been copied into this workspace. See [`LICENSE_AUDIT.md`](LICENSE_AUDIT.md) for the complete audit and redistribution checklist.

## Contributing

Contributions aligned with intentional, transparent, open-source engineering are welcome. Read [`CONTRIBUTING.md`](CONTRIBUTING.md) and [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md) before opening an issue or pull request.

## Affiliation Disclaimer

Curio is an independent project and is not affiliated with, endorsed by, or sponsored by TeamNewPipe, PipePipe, HackerTube, YouTube, Instagram, Reddit, or Google.
