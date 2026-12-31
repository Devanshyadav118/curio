# Changelog

All notable changes to Curio are recorded here.

## Unreleased

Nothing yet.

## 1.2.0-alpha.1 — 2027-01-01

First public preview of Curio.

### Highlights

- Native Android discovery experience inspired by Andrej Karpathy's HackerTube.
- Finite Home feed with For You, Recent, Longs, and topic browsing.
- Discover search and topic exploration with Hacker News context and related videos.
- Library with Liked, Watch Later, Continue Watching, History, Playlists, and Share Intent Inbox.
- Intentional Sessions for watching with a chosen purpose and time limit.
- TeamNewPipe NewPlayer playback with mini-player, background playback, and picture-in-picture where supported.
- Resumable downloads and adaptive offline caching where the source permits it.
- Local-first storage with no Curio account, ads, or analytics tracking.
- Public GPL-3.0-or-later licensing, attribution records, issue templates, Discussions, security reporting, and Android CI.

### Known limitations

- This is an alpha preview, not a stable release.
- The APK is debug-signed while long-term release signing and package identity are finalised; a future stable build may require uninstalling the preview first.
- Some videos may fail when YouTube restricts anonymous playback or upstream extraction changes.
- Playback, subtitle, chapter, picture-in-picture, and download behaviour can vary by source and device.

### Detailed pre-release development notes

#### Added
- **YouTube account authentication** (`io.github.devanshyadav118.curio.data.auth`, `YouTubeAuthSheet`, `OkHttpNewPipeDownloader`, `AuthenticatedYouTubePlayerPatch`): PipePipe v4.9.0-modeled WebView login and manual cookie override, `SAPISID` validation, Keystore AES-GCM encrypted session storage, host-scoped `Cookie` + `SAPISIDHASH` headers, InnerTube `WEB`/`TVHTML5` fallback, profile button & Settings management, and full logout cleanup.
- **Strictly non-skipping categorized playback errors** (`PlaybackErrorCategory`, `CurioPlayerCoordinator`, `NewPlayerHostScreen`): playback errors pause on the failed track without advancing the queue, surfacing 9 error categories with Retry, Sign in / Reauthenticate, manual Next, Dismiss, MP4 fallback, and redacted technical details.
- Unit and Robolectric tests (`YouTubeAuthAndErrorTest` and updated `CurioPlayerIntegrationTest`) verifying cookie parsing, `SAPISIDHASH` signing, scoped header injection, session persistence/wipe, all 9 error categories, and non-skipping queue preservation.
- Full native **HackerTube** integration: live API client (`HackerTubeApiClient` covering `/api/feed`, `/api/list`, `/api/browse`, `/api/search`, `/api/video`, `/api/related` with HTTP 429 & HTML guards) with automatic fallback to resumable streaming **`hackertube-data.zip`** import (`HackerTubeZipImporter`, ODC-By 1.0, skipping `embeddings.npy`, preserving user flags across updates).

#### Changed
- Capped the playback speed dialog maximum from **5x** to **3x** and gave its toggles high-contrast colors in both light and dark themes (`PlaybackSpeedDialog`, `SpeedSelector`).
- Brightened `CurioDarkOutline` (`#7B879B`) so dark-mode Material 3 switches and outlines remain clearly visible.

#### Removed
- Removed the **HackerTube** top-left badge overlay from video thumbnails (`ContentFeedItem`), the **+ Sources** button, subtitle, and stats line from Discover (`DiscoverScreen`), the subtitle and policy description from Downloads (`DownloadsScreen`), and the engine attribution footer from the player details screen (`NewPlayerHostScreen`).
- Room schema **v5** migration (`MIGRATION_4_5`) adding `hackertube_topics`, `hackertube_mentions`, `hackertube_related`, `video_topic_cross_ref`, `dataset_import_state`, and recommendation/metadata columns on `content_items`.
- Active **`TeamNewPipe/NewPipeExtractor v0.27.2`** stream resolution via JitPack (`OkHttpNewPipeDownloader`, `NewPipeVideoStreamExtractor`) with `desugar_jdk_libs_nio 2.1.5`, Rhino ProGuard rules, lazy duration/view/thumbnail/description backfill, and `Restricted` error handling.
- Transparent local **`HackerTubeRecommendationEngine`** (likes boost topics/creators/related graph, watched items demote, dismissed items stay hidden) with live signal counts and **Reset personalization** in Settings.
- Upgraded **Home** (`For You`, `Recent`, `Longs`, real topic chips, import progress, Like/Not interested, honest Longs empty state), **Discover** (full-catalogue search incl. HN mentions, Areas & Topics browser, backend/stats card with `Import full dataset`), **Library** (`Liked` tab), and **Detail/NewPlayerHostScreen** (`Why Hacker News likes it`, collapsible `HN mentions`, `Related videos`).
- Unit/Robolectric tests: `HackerTubeApiClientTest`, `HackerTubeRecommendationEngineTest`, and `HackerTubeZipImporterTest`.
- Built-in **Hacker's Tube** source (`builtin_hackertube`) initialized automatically on first launch with conditional HTTP caching (`ETag` / `Last-Modified` / `304 Not Modified`), 6-hour staleness check, deduplication, malformed-line resilience, real category preservation, and optional build-time `-Pcurio.hackertube.datasetUrl` override.
- Room schema **v4** migration (`MIGRATION_3_4`) adding `isBuiltIn`, `isEnabled`, `etag`, `lastModified`, and `lastSyncError` to `feed_sources`.
- `VideoStreamExtractor` seam (`UnlinkedNewPipeExtractor` fallback) and `StreamResolution.Restricted` separating discovery from on-demand playback extraction pending `TeamNewPipe/NewPipeExtractor` SPDX verification.
- Redesigned **Home** empty/loading/offline-cached error retry states and dynamic topic chips derived from actual dataset metadata, plus a dedicated **Built-in Source** card on **Discover**.
- Unit/Robolectric tests (`HackerTubeIntegrationTest`, `StreamResolutionTest`, and `AdaptiveDownloadRoutingTest`) verifying dataset parsing, malformed/duplicate handling, first-launch initialization, conditional 304 caching, offline cache fallback, and stream-resolution routing.
- On-demand stream resolution contract (`StreamResolution`) with Room schema **v2** migration (`MIGRATION_1_2`) storing ephemeral cache metadata (`resolverKey`, `streamResolvedAtEpochMs`, `streamExpiresAtEpochMs`).
- Adaptive HLS/DASH offline downloads via **Media3 `DownloadService`** (`CurioMediaDownloadService`, `AdaptiveDownloadBridge`, `AdaptiveDownloadScheduler`, `SimpleCache`, `StandaloneDatabaseProvider`, `media3-database`, `foregroundServiceType="dataSync"`, and runtime `POST_NOTIFICATIONS` on Android 13+), keeping permitted progressive HTTP downloads on WorkManager.
- Room schema **v3** migration (`MIGRATION_2_3`) adding `downloadKind` (`progressive_http` / `adaptive_media3`) and `progressPercent` for accurate HLS/DASH progress bars.
- Migrated dependency injection to **Dagger Hilt `2.61`** (`@HiltAndroidApp`, `@AndroidEntryPoint`, `@HiltViewModel`, `DownloadWorkerEntryPoint`, and `MediaDownloadServiceEntryPoint`) in preparation for TeamNewPipe NewPlayer.
- Opt-in reproducible composite-build hook (`-Pcurio.newplayer.dir`) in `settings.gradle.kts` for linking a pinned Codeberg `TeamNewPipe/NewPlayer` checkout.
- `NewPlayerHostScreen` displaying stream resolution status, metadata, Watch Later/Completed/Download actions, and safe external handoff.
- Open-source repository standards: `DEPENDENCIES.md`, expanded `SOURCES_AND_ATTRIBUTION.md` Attribution Register, `THIRD_PARTY_NOTICES.md`, `LICENSE_AUDIT.md`, `CITATION.cff`, and `.github/` issue/PR templates.

#### Removed
- Removed the temporary parallel independent Media3 player UI and controller so Curio retains zero duplicate playback UI ahead of TeamNewPipe NewPlayer integration.

## 0.1.0 — Curio Initial Build
- Rebranded application identity, launcher icon, and light-first red-accent theme to **Curio** (*Feed your curiosity.*).
- Implemented strictly 4 primary bottom destinations: **Home**, **Discover**, **Library**, and **Downloads** (adaptive `NavigationRail` on `>= 600.dp`).
- Added universal `ContentItem` model with explicit `SourceCapabilities`.
- Implemented **Room** persistence for content items, feed sources, playlists, and download tasks.
- Implemented **DataStore** settings (light default, autoplay OFF, short-form filter ON, gestures, default speed, session duration).
- Implemented **RssFeedSource** (`XmlPullParser`), **HackerTubeDatasetSource** (explicit public JSON/JSONL dataset URLs), **OkHttpMediaProbeService**, and **ACTION_SEND** Share Intent Inbox (`ShareLinkResolver`).
- Implemented **Intentional Session** setup, active timer bar, and honest end-of-session summary.
- Implemented **WorkManager** + OkHttp resumable downloads with `StatFs` device storage readout.
- Added initial documentation (`README.md`, `LICENSE_AUDIT.md`, `SOURCES_AND_ATTRIBUTION.md`, `THIRD_PARTY_NOTICES.md`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, `ROADMAP.md`).
