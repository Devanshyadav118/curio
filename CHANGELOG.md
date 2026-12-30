# Changelog

All notable changes to Curio are recorded here.

## Unreleased

### Added
- On-demand stream resolution contract (`StreamResolution`) with Room schema **v2** migration (`MIGRATION_1_2`) storing ephemeral cache metadata (`resolverKey`, `streamResolvedAtEpochMs`, `streamExpiresAtEpochMs`).
- Adaptive HLS/DASH offline downloads via **Media3 `DownloadService`** (`CurioMediaDownloadService`, `AdaptiveDownloadBridge`, `AdaptiveDownloadScheduler`, `SimpleCache`, `StandaloneDatabaseProvider`, `media3-database`, `foregroundServiceType="dataSync"`, and runtime `POST_NOTIFICATIONS` on Android 13+), keeping permitted progressive HTTP downloads on WorkManager.
- Room schema **v3** migration (`MIGRATION_2_3`) adding `downloadKind` (`progressive_http` / `adaptive_media3`) and `progressPercent` for accurate HLS/DASH progress bars.
- Migrated dependency injection to **Dagger Hilt `2.61`** (`@HiltAndroidApp`, `@AndroidEntryPoint`, `@HiltViewModel`, `DownloadWorkerEntryPoint`, and `MediaDownloadServiceEntryPoint`) in preparation for TeamNewPipe NewPlayer.
- Opt-in reproducible composite-build hook (`-Pcurio.newplayer.dir`) in `settings.gradle.kts` for linking a pinned Codeberg `TeamNewPipe/NewPlayer` checkout.
- `NewPlayerHostScreen` displaying stream resolution status, metadata, Watch Later/Completed/Download actions, and safe external handoff.
- Unit tests (`StreamResolutionTest` and `AdaptiveDownloadRoutingTest`) verifying expiry safety buffer, adaptive detection, download routing, MIME resolution, Media3 state mapping, and progress calculations.
- Open-source repository standards: `DEPENDENCIES.md`, expanded `SOURCES_AND_ATTRIBUTION.md` Attribution Register, `THIRD_PARTY_NOTICES.md`, `LICENSE_AUDIT.md`, `CITATION.cff`, and `.github/` issue/PR templates.

### Removed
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
