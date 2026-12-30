# Curio Architecture

Curio is an independent, local-first Android application built with Kotlin, Jetpack Compose, Material 3, Room, DataStore, WorkManager, OkHttp, Dagger Hilt, and AndroidX Media3 (used strictly for NewPlayer internals and adaptive HLS/DASH `DownloadService` caching). It follows MVVM with a Repository pattern, strict separation of UI, business logic, and data layers, and a single shared `ContentItem` domain model.

## Layers

- **Shared Model (`com.example.model`)**
  - `ContentItem`: Canonical content identity (`id`, `sourceType`, `canonicalUrl`, `resolverKey`), descriptive metadata, explicit `SourceCapabilities`, user state, and **ephemeral stream cache metadata** (`streamUrl`, `streamResolvedAtEpochMs`, `streamExpiresAtEpochMs`). Helpers `isAdaptiveStream` and `isStreamExpired(nowMs)` avoid trusting stale URLs or passing HLS/DASH playlists to progressive byte-range downloads.
  - `StreamResolution`: Sealed contract (`Playable`, `ExternalOnly`, `Unavailable`) returned by source adapters and repository stream resolution.
  - `SourceCapabilities`: Explicit flags per item (`supportsSearch`, `supportsFeed`, `supportsDirectPlayback`, `supportsExternalPlayback`, `supportsDownload`, etc.).
  - `FeedSource` & feature models (`DownloadTask`, `Playlist`, `SessionGoal`, `ActiveSession`, `SessionSummary`, `CurioPreferences`, `ThemePreference`).

- **Local Data (`com.example.data.local`)**
  - Room database (`AppDatabase`, `curio.db`, **version 4** with explicit `MIGRATION_1_2`, `MIGRATION_2_3`, and `MIGRATION_3_4`) containing `ContentDao`, `FeedSourceDao` (with `isBuiltIn`, `isEnabled`, `etag`, `lastModified`, `lastSyncError`), `PlaylistDao`, and `DownloadDao`.
  - `PreferencesRepository`: Jetpack DataStore preferences (`autoplayNext = false`, `hideShortForm = true`, `themePreference = LIGHT`, `defaultPlaybackSpeed = 1.0f`, `gesturesEnabled = true`, `defaultSessionMinutes = 20`).

- **Remote, Sources & On-Demand Resolution (`com.example.data.remote`)**
  - `OkHttpClient` configured once via `HttpClientProvider`.
  - `MediaProbeService` (`OkHttpMediaProbeService`): Runs HEAD and Range-GET probes on `Dispatchers.IO`.
  - `ContentSource`: Replaceable interface exposing `fetchItems(...)` and `resolvePlayableStream(item, forceRefresh)`:
    - `RssFeedSource`: Parses RSS/Atom XML feeds and media enclosures via `XmlPullParser`; refreshes expiring enclosure URLs by re-fetching the owning feed source.
    - `HackerTubeDatasetSource`: Built-in source (`builtin_hackertube`) initialized automatically on first launch; parses public JSON/JSONL recommendation datasets with conditional HTTP caching (`If-None-Match` / `If-Modified-Since` / `304 Not Modified`), deduplication, malformed-line resilience, real category preservation, and `resolverKey` tracking. Never hardcodes undocumented internal web endpoints.
  - `VideoStreamExtractor`: Extraction seam separating feed discovery from on-demand playback resolution (`UnlinkedNewPipeExtractor` returns honest `ExternalOnly` until `TeamNewPipe/NewPipeExtractor` is linked after SPDX audit; supports `StreamResolution.Restricted` for private/deleted/DRM content).
  - `ShareLinkResolver`: Extracts and classifies URLs received via Android `ACTION_SEND` into Library Inbox.

- **Downloads (`com.example.data.download`)**
  - **Progressive HTTP (`DownloadKind.PROGRESSIVE_HTTP`)**: `MediaDownloadWorker` (WorkManager + OkHttp HTTP Range resume) handles permitted direct media files and RSS enclosures, saving to app-private storage (`getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)/curio_media`) with live `StatFs` free space reporting.
  - **Adaptive HLS/DASH (`DownloadKind.ADAPTIVE_MEDIA3`)**: `CurioMediaDownloadService` (`foregroundServiceType="dataSync"`, no boot-completed permission) + `AdaptiveDownloadBridge` (`StandaloneDatabaseProvider`, `SimpleCache` in `curio_media3_cache`, `NoOpCacheEvictor`, `DownloadManager` backed by `OkHttpDataSource.Factory`) + `AdaptiveDownloadScheduler` handle permitted `.m3u8`/`.mpd` offline caching and mirror real-time progress percent into `DownloadDao`.

- **Repository (`com.example.data.repository`)**
  - `CurioRepository` (`DefaultCurioRepository`): Single source of truth unifying Room persistence, DataStore preferences, source sync, on-demand stream resolution & expiry refresh persistence, stream probing, share inbox capture, playlists, and progressive/adaptive downloads.

- **Dependency Injection (`com.example.di`)**
  - `CurioHiltModule` (`@InstallIn(SingletonComponent::class)`): Active **Dagger Hilt `2.61`** graph (KSP) providing Room, OkHttp, `AdaptiveDownloadBridge`, `AdaptiveDownloadScheduler`, and repository bindings ready for NewPlayer's `MediaRepository`. Background entry points: `DownloadWorkerEntryPoint` and `MediaDownloadServiceEntryPoint`.

- **Playback (`NewPlayerHostScreen` -> TeamNewPipe NewPlayer)**
  - **No parallel Media3 player UI is retained.** `NewPlayerHostScreen` displays stream metadata, on-demand stream resolution/refresh, Watch Later/Completed/Download actions, and safe external playback handoff.
  - Complete **TeamNewPipe NewPlayer** (`codeberg.org/TeamNewPipe/NewPlayer`) attaches via the opt-in composite build hook (`-Pcurio.newplayer.dir=/path/to/NewPlayer`) once the pinned Codeberg commit/tag is verified for exact SPDX licence identifier. Media3 core/HLS/DASH/database modules remain solely for NewPlayer internals and offline `DownloadService` caching (`AdaptiveDownloadBridge.cacheDataSourceFactory`).

- **UI (`com.example.ui`)**
  - Material 3 Jetpack Compose light-first theme (`CurioTheme`) with complementary dark mode.
  - Strictly **4 top-level destinations** (`TopLevelTab`): **Home**, **Discover**, **Library**, **Downloads** (adaptive `NavigationRail` on widths >= `600.dp`).
  - Zero fabricated data: every count, duration, status, storage readout, and session summary is derived from real local state, device APIs, or parsed source feeds.
