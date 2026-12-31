# Roadmap

Curio is in public alpha. The roadmap is intentionally focused: make the first public version reliable, understandable, and easy to install before adding major new surfaces.

## Now — first public preview

- [x] Publish the first public APK through GitHub Releases
- [x] Add the GPL-3.0-or-later licence and complete public attribution
- [x] Rewrite the README around Curio's purpose and philosophy
- [x] Add issue templates, Discussions, security reporting, Dependabot, and Android CI
- [ ] Collect device and playback reports from early testers
- [ ] Add clean, current screenshots to the README and release page
- [ ] Fix the highest-impact playback, download, and first-launch issues from alpha feedback

## Next — reliability and distribution

- [ ] Decide the final Android package identity before stable release
- [ ] Create and back up long-term release signing keys; document the upgrade path from preview builds
- [ ] Expand on-device testing across Android versions, screen sizes, and network conditions
- [ ] Improve error messages and recovery when a source or stream is unavailable
- [ ] Add Fastlane/F-Droid metadata and reproducible release documentation
- [ ] Publish signed stable releases with checksums and clear upgrade notes

## Later — deepen intentional discovery

- [ ] Better source management for RSS, datasets, and saved links
- [ ] More transparent local personalisation controls
- [ ] Session summaries that help users reflect without streaks or guilt mechanics
- [ ] Accessibility and large-screen polish
- [ ] Optional import/export of library data in an open format

## Non-goals

Curio will not add infinite scrolling, autoplay by default, advertising, analytics tracking, manipulative streaks, or DRM/download-restriction bypasses. A feature that increases time spent by reducing user control is a regression, even if it looks like engagement growth.

## Foundations already built

- Native Kotlin/Jetpack Compose Android app with Home, Discover, Library, and Downloads
- Built-in HackerTube discovery with topics, Hacker News context, related videos, and local personalisation
- TeamNewPipe NewPlayer playback and NewPipeExtractor stream resolution
- RSS/Atom sources, dataset imports, Share Intent Inbox, playlists, history, and Intentional Sessions
- Resumable progressive downloads and adaptive HLS/DASH offline caching where permitted
- Local-first Room/DataStore storage with no Curio account, ads, or analytics
