<div align="center">

# Curio

### Feed your curiosity, not the algorithm.

A native Android app for discovering worthwhile videos without falling into an endless feed.

[![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)](https://www.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![License: GPL-3.0-or-later](https://img.shields.io/badge/License-GPL--3.0--or--later-blue.svg)](LICENSE)
[![GitHub release](https://img.shields.io/github/v/release/Devanshyadav118/curio?include_prereleases&label=preview)](https://github.com/Devanshyadav118/curio/releases)

[**Download the first public preview**](https://github.com/Devanshyadav118/curio/releases) ·
[Report a bug](https://github.com/Devanshyadav118/curio/issues/new?template=bug_report.md) ·
[Join the discussion](https://github.com/Devanshyadav118/curio/discussions)

</div>

> **Curio is in public alpha.** The first preview is usable, but playback and downloads still depend on upstream services and extraction libraries. Expect rough edges, and please report what breaks on your device.

<p align="center">
  <img src="docs/screenshots/00-home.png" alt="Curio home feed" width="160">
  <img src="docs/screenshots/09-discover.png" alt="Curio Discover playlists" width="160">
  <img src="docs/screenshots/02-player.png" alt="Curio player with Hacker News context" width="160">
  <img src="docs/screenshots/04-session.png" alt="Intentional Session setup" width="160">
  <img src="docs/screenshots/08-search.png" alt="Curio search" width="160">
  <img src="docs/screenshots/11-discover-detail.png" alt="Curio playlist detail" width="160">
  <img src="docs/screenshots/06-settings.png" alt="Curio settings" width="160">
</p>

## Why Curio exists

I built Curio because I wanted to replace doomscrolling with something that did not leave me feeling like my time had simply been taken away.

Andrej Karpathy's [HackerTube](https://hackertube.org/) came close to what I was looking for: a video catalogue built from videos people on Hacker News had repeatedly recommended, rather than from an engagement-maximising recommendation feed. But I wanted that experience as a native Android app, with a library, downloads, sessions, and controls designed for a phone.

Curio is that attempt. It brings HackerTube discovery into Android and builds on existing open-source projects instead of pretending everything had to be reinvented. The goal is not to make you “productive” every minute. It is to make opening a video app feel more like following curiosity and less like surrendering attention.

**Less scrolling. More discovering. Better consumption.**

## What makes Curio different

- **Finite feeds** — new items load when you ask for them, not through endless scrolling.
- **No autoplay by default** — finishing a video does not automatically start another one.
- **Recommendations with context** — see topics, Hacker News mentions, related videos, and why Hacker News liked a video.
- **Intentional Sessions** — choose a purpose and a time limit before you start watching.
- **Sources you control** — use the built-in HackerTube catalogue, add RSS/Atom feeds, import supported datasets, or save links shared from other apps.
- **Local-first by design** — no Curio account, no ads, and no analytics tracking. Your library, history, preferences, and personalisation signals stay on your device.
- **Honest interface** — counts, durations, storage, and progress come from real local or source data rather than invented engagement metrics.

## Features

### Discover

- HackerTube catalogue with **For You**, **Recent**, **Longs**, and topic browsing
- Search across titles, channels, descriptions, topics, and Hacker News mentions
- Areas and topics browser, curated collections, related videos, and “Why Hacker News likes it”
- Custom RSS/Atom sources and supported JSON/JSONL dataset imports
- Local Like / Not interested signals with an option to reset personalisation

### Watch

- Native Android playback built around TeamNewPipe's NewPlayer
- Embedded, fullscreen, background, audio, and picture-in-picture playback where supported
- Queue, chapters, subtitles, playback speed, and quality selection where the source provides them
- Mini-player so playback can continue while you browse your library

### Keep

- Liked videos, Watch Later, Continue Watching, History, and Playlists
- Share Intent Inbox for links sent to Curio from other apps
- Intentional Sessions with a visible countdown and an end-of-session summary

### Download

- Resumable downloads for permitted progressive media and RSS enclosures
- Adaptive HLS/DASH offline caching where the source permits it
- Real on-device storage information before and during downloads

Curio does not bypass DRM or platform download restrictions.

## Download and install

1. Open the [Releases page](https://github.com/Devanshyadav118/curio/releases).
2. Download the latest `curio-*.apk` and its `SHA256SUMS.txt` file.
3. Install the APK on Android 7.0 or newer. Android may ask you to allow installs from your browser or file manager.
4. Verify the download if you want to check it before installing:

   ```bash
   sha256sum -c SHA256SUMS.txt
   ```

The first public preview is **debug-signed** while Curio's long-term release signing and package identity are finalised. A future stable build may therefore require uninstalling the preview before installing it. This will be called out clearly in that release's notes.

## Project status

Curio is actively developed and currently best suited to early testers who are comfortable installing an APK from GitHub.

Known limitations include:

- Some videos may fail to play when YouTube restricts anonymous playback or upstream extraction changes.
- Playback quality, subtitles, chapters, picture-in-picture, and downloads can vary by video and device.
- The HackerTube catalogue and other remote sources can change or become unavailable.
- Stable signing is still on the roadmap; the final package identity is in place.

See the [roadmap](ROADMAP.md) for what is planned and the [changelog](CHANGELOG.md) for release history.

## Build from source

### Requirements

- JDK 21 (required by the Robolectric unit tests)
- Android Studio or the Android SDK
- Android SDK platform 37

Clone the repository and build the debug APK:

```bash
git clone https://github.com/Devanshyadav118/curio.git
cd curio
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

The debug build expects a local `debug.keystore` in the repository root. If you do not already have one, generate a throwaway local keystore with:

```bash
keytool -genkeypair -v \
  -keystore debug.keystore \
  -storepass android \
  -alias androiddebugkey \
  -keypass android \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000 \
  -dname "CN=Android Debug,O=Android,C=US"
```

Never commit a keystore, password, API key, cookie, or `.env` file.

For implementation details, read the [architecture notes](docs/ARCHITECTURE.md).

## Built on open source

Curio exists because other people published their work openly:

- [HackerTube](https://hackertube.org/) by Andrej Karpathy — the discovery idea and public catalogue that inspired Curio's built-in source.
- [TeamNewPipe](https://github.com/TeamNewPipe) — NewPlayer provides the in-app playback experience and NewPipeExtractor resolves supported streams.
- [PipePipe](https://github.com/InfinityLoop1308/PipePipe) — an important reference for multi-source Android video-client behaviour and user experience.
- Kotlin, Jetpack Compose, Material 3, AndroidX Media3, Room, DataStore, WorkManager, Dagger Hilt, OkHttp, and Coil.

The full credit and licence record is kept in [SOURCES_AND_ATTRIBUTION.md](SOURCES_AND_ATTRIBUTION.md), [DEPENDENCIES.md](DEPENDENCIES.md), and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Contributing

Bug reports, device-testing notes, documentation fixes, and carefully scoped code contributions are welcome.

Before opening a pull request, please read [CONTRIBUTING.md](CONTRIBUTING.md). Features that introduce infinite scrolling, autoplay by default, ads, tracking, manipulative streaks, or DRM bypasses are outside Curio's philosophy and will not be merged.

For questions and ideas that are not yet actionable issues, use [GitHub Discussions](https://github.com/Devanshyadav118/curio/discussions). For security reports, follow [SECURITY.md](SECURITY.md).

## Licence

Curio is free software licensed under the **GNU General Public License v3.0 or later**. See [LICENSE](LICENSE) for the full text and [LICENSE_AUDIT.md](LICENSE_AUDIT.md) for the upstream licence audit.

HackerTube's published dataset is licensed separately under ODC-By 1.0. Videos remain the property of their respective creators and rights holders.

## Disclaimer

Curio is an independent project. It is not affiliated with, endorsed by, or sponsored by Andrej Karpathy, HackerTube, Hacker News, Y Combinator, TeamNewPipe, PipePipe, YouTube, or Google.
