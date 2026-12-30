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

1. **Home** — Original Curio wordmark, refresh control, search, **`For You`, `Recent`, `Longs`, and real topic chips**, local personalization (`Like` / `Not interested`), Intentional Session launcher and live countdown bar, automatic first-launch HackerTube sync (live API first with automatic `hackertube-data.zip` fallback), import progress banner, and finite feed with explicit **Load more**.
2. **Discover** — Full-catalogue search (titles, channels, descriptions, `whyHnLikesIt`, topics, and HN mentions), **Areas & Topics taxonomy browser** (~150 topics / 16 areas from `taxonomy.json`), source filter chips, horizontal carousels, **Built-in HackerTube source card** (active backend, real imported counts, `Import full dataset`, refresh, optional mirror URL override), custom RSS/Atom & JSON/JSONL imports, and OkHttp stream header inspector.
3. **Library** — **Liked**, Watch Later, Continue Watching, History, Playlists, **Share Intent Inbox** (`ACTION_SEND`), and All Saved.
4. **Downloads** — WorkManager + OkHttp resumable downloads for permitted progressive HTTP media files and RSS enclosures, **plus Media3 `DownloadService` (`SimpleCache` + `HlsDownloader` / `DashDownloader`, `dataSync` foreground service)** for permitted adaptive HLS/DASH streams, alongside live device free-storage readout via `StatFs`.

### Playback Architecture

- **Stream Extraction:** Active **`TeamNewPipe/NewPipeExtractor v0.27.2`** integration (via JitPack + OkHttp `Downloader`) resolving playable YouTube streams and lazy metadata (real duration/long-form status, view count, description) on demand, with honest handling of `Restricted`, `Unavailable`, and `ExternalOnly` responses.
- **Sole Target Player:** Full **TeamNewPipe NewPlayer** (`https://codeberg.org/TeamNewPipe/NewPlayer`) via reproducible composite build and **Dagger Hilt `2.61`** (`@HiltAndroidApp`, `@AndroidEntryPoint`, `@HiltViewModel`).
- **No Parallel Media3 Player UI:** `NewPlayerHostScreen` displays stream resolution status, `Why Hacker News likes it`, collapsible `Hacker News mentions`, `Related videos`, Like/Not interested/Watch Later/Completed/Download actions, and safe external playback handoff until a pinned NewPlayer Codeberg checkout is linked.
- Media3 core/HLS/DASH/database modules remain solely for NewPlayer internals and offline `DownloadService` caching (reusable via `CacheDataSource.Factory`).

## Building from Source

### Requirements

- Android Studio / JDK 17+ (matching `compileOptions` in `app/build.gradle.kts`)
- Android SDK `compileSdk = 37`, `minSdk = 24`

### Standard Build

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

### Publishing an APK to GitHub Releases

Curio includes `.github/workflows/release-apk.yml`. Push a version tag (`v*`) or open **Actions → Release APK → Run workflow** on GitHub to run tests, build the APK with a SHA-256 checksum, and attach it automatically under **Releases**.

- Without release secrets configured, the workflow publishes an installable debug-signed APK (`curio-<tag>-debug.apk`).
- With `RELEASE_KEYSTORE_BASE64` (alias `upload`), `STORE_PASSWORD`, and `KEY_PASSWORD` repository secrets configured, it publishes a signed release APK (`curio-<tag>-release.apk`).

### Attaching TeamNewPipe NewPlayer (Composite Build Hook)

After verifying a pinned Codeberg commit/tag of `TeamNewPipe/NewPlayer` and its exact SPDX licence headers:

```bash
./gradlew :app:assembleDebug -Pcurio.newplayer.dir=/path/to/pinned/NewPlayer
```

### HackerTube Endpoint Defaults & Overrides

On first launch, Curio connects automatically to **`https://hackertube.org/api/*`** and falls back to the official **ODC-By 1.0** export **`https://hackertube.org/download/hackertube-data.zip`** with zero manual setup. You can override either URL at build time if hosting a mirror:

```bash
./gradlew :app:assembleDebug \
  -Pcurio.hackertube.apiBaseUrl=https://your-mirror.example \
  -Pcurio.hackertube.datasetUrl=https://your-mirror.example/hackertube-data.zip
```

See `docs/ARCHITECTURE.md` for architecture details and `ROADMAP.md` for upcoming milestones.

## Upstream Acknowledgements

- **HackerTube (`hackertube.org`) & `open-index/hacker-news`** — Live API and published **ODC-By 1.0** dataset export powering the built-in catalogue, topic taxonomy, HN mentions, and related-video graph.
- **TeamNewPipe (`NewPipeExtractor`, `NewPlayer`, `NewPipe`)** — Active `NewPipeExtractor v0.27.2` binary dependency, target sole playback framework (`NewPlayer`), and conceptual inspiration for privacy-respecting Android media clients.
- **PipePipe (`InfinityLoop1308/PipePipe`)** — Conceptual inspiration for multi-source capability modelling and familiar Android video UX.
- **Core Stack:** Kotlin, Jetpack Compose, Material 3, AndroidX Media3, Room (v5), DataStore, WorkManager, Dagger Hilt, OkHttp, Coil, `desugar_jdk_libs_nio`, and OFL-1.1 fonts (`Space Grotesk`, `Inter`, `JetBrains Mono`).

For the full attribution register, see [`SOURCES_AND_ATTRIBUTION.md`](SOURCES_AND_ATTRIBUTION.md), [`DEPENDENCIES.md`](DEPENDENCIES.md), and [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).

## Licensing

Curio actively links `TeamNewPipe/NewPipeExtractor` (`GPL-3.0-or-later`). The root `LICENSE` file remains **pending maintainer finalisation** until the exact SPDX licence identifier (`GPL-3.0-or-later` vs `GPL-3.0-only`) is verified across all files of the pinned `TeamNewPipe/NewPlayer` Codeberg commit. Note that HackerTube's published dataset export is licensed separately under **ODC-By 1.0**, and all YouTube-hosted video rights remain with their respective creators. See [`LICENSE_AUDIT.md`](LICENSE_AUDIT.md) for the complete audit and redistribution checklist.

## Contributing

Contributions aligned with intentional, transparent, open-source engineering are welcome. Read [`CONTRIBUTING.md`](CONTRIBUTING.md) and [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md) before opening an issue or pull request.

## Affiliation Disclaimer

Curio is an independent project and is not affiliated with, endorsed by, or sponsored by TeamNewPipe, PipePipe, HackerTube, Hacker News, Y Combinator, YouTube, Instagram, Reddit, or Google.
