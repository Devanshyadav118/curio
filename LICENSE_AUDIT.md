# License Audit

**Status:** Curio actively vendors **`TeamNewPipe/NewPlayer v0.3.2-alpha` (`cdcddc277047`)** in `:new-player` and links **`TeamNewPipe/NewPipeExtractor v0.27.2`**, both under **`GPL-3.0-or-later`**. Per maintainer direction, the root `LICENSE` file is **intentionally left to be added by the project owner** prior to public redistribution.

## Upstream Project Licence Verification

| Project | Hosting | SPDX Verification Evidence | Redistribution Impact | Curio Status |
|---|---|---|---|---|
| **TeamNewPipe/NewPlayer** | Codeberg (`codeberg.org/TeamNewPipe/NewPlayer`) | Pinned `v0.3.2-alpha` (`cdcddc277047`) source headers under `new-player/src/` state *"either version 3 of the License, or (at your option) any later version"* (`GPL-3.0-or-later`). | Strong copyleft. Combined work must ship under `GPL-3.0-or-later` with full source availability, preserved copyright headers, and root licence text. | **Vendored verbatim in `:new-player` (`new-player/src/`)**; sole player UI (zero parallel Media3 `PlayerView` in `:app`). |
| **TeamNewPipe/NewPipeExtractor** | GitHub (`TeamNewPipe/NewPipeExtractor`) | `GPL-3.0-or-later` | Strong copyleft. | **Active binary dependency (`v0.27.2` via JitPack)** with an independent Kotlin authenticated downloader/InnerTube patch layer (`OkHttpNewPipeDownloader`, `AuthenticatedYouTubePlayerPatch`). |
| **TeamNewPipe/NewPipe** | GitHub (`TeamNewPipe/NewPipe`) | `GPL-3.0-or-later` | Strong copyleft if copied. | **Architecture & error/downloader reference.** Independently implemented in Kotlin (`GPL-3.0-or-later`-compatible). |
| **InfinityLoop1308/PipePipe** & `PipePipeClient` / `PipePipeExtractor` / `PipePipePluginTemplate` | GitHub (`PipePipe` v4.9.0 / Discussion #2158) | `GPL-3.0` | Strong copyleft if verbatim code incorporated. | **Protocol & UX reference** for YouTube WebView cookie login, manual `SAPISID` cookie override, `SAPISIDHASH` header signing, and `TVHTML5`/Web authenticated player fallback. Independently implemented in Kotlin under `com.example.data.auth` and `com.example.data.remote` with zero verbatim `GPL-3.0`-only source files copied. |
| **InfinityLoop1308/awesome-pipepipe-plugins** | GitHub | `CC0-1.0` (index metadata only) | Individual plugins carry independent licences. | **Reference only.** |
| **ephraimduncan/hackertube.tv** | GitHub | `MIT` | Permissive with copyright/licence notice. | **Reference only.** Zero code copied. |
| **Udhayarajan-A/hackertube-android** | Referenced repository | **Unverified** — not publicly reachable/indexed at audit time | Do **not** assume `MIT` without inspecting the actual repository `LICENSE`. | **No code copied.** |
| **YouTube APIs** | Google | Proprietary ToS | Does not supply raw playable streams via Data API; legacy Player API deprecated. | External-open fallback available on errors. |

## GPL-3.0-only vs GPL-3.0-or-later vs Apache-2.0 / MIT

- **`GPL-3.0-or-later`:** One-way compatible with `Apache-2.0` dependencies; requires redistributed binaries/derivatives to ship under GPLv3 (or later) with full corresponding source code and notices.
- **`GPL-3.0-only`:** Same strong copyleft obligations, **without** permission to upgrade to a future GPL version.
- **`MIT` / `Apache-2.0`:** Permissive licences allowing closed-source forks, **but** incompatible with embedding/linking `GPL-3.0` code into closed-source distributions.

## Active Dependency Compatibility Summary

All supporting runtime dependencies (`AndroidX`, `Compose`, `Material 3`, `AppCompat`, `Material Components`, `ConstraintLayout`, `Fragment`, `Adaptive`, `Room`, `DataStore`, `WorkManager`, `Media3`, `Dagger Hilt`, `OkHttp`, `Coil`, `Reorderable`, `Kotlin Coroutines`) are **`Apache-2.0`**. `desugar_jdk_libs_nio` is **`GPL-2.0-with-classpath-exception`**. Bundled font assets (`Space Grotesk`, `Inter`, `JetBrains Mono`) are **`OFL-1.1`**. Test-only dependencies include `JUnit 4` (`EPL-1.0`) and `Robolectric` (`MIT`). See `DEPENDENCIES.md` for exact versions and repositories.

## Compliance Checklist Before Publishing First Release

1. Add the full GNU GPL v3 `LICENSE` file to the root of `github.com/Devanshyadav118/curio` (deferred to maintainer).
2. Keep `new-player/src/` GPL-3.0-or-later copyright headers intact.
3. Document pinned upstream commit (`TeamNewPipe/NewPlayer v0.3.2-alpha` / `cdcddc277047`) and `NewPipeExtractor v0.27.2`.
4. Verify `DEPENDENCIES.md`, `THIRD_PARTY_NOTICES.md`, `SOURCES_AND_ATTRIBUTION.md`, and Settings About copy match the shipped APK.
5. Publish full corresponding source code alongside any distributed APK.
