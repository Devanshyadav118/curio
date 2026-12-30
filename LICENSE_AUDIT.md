# License Audit

**Status:** Curio's root `LICENSE` file is **intentionally pending final maintainer selection** until every file header on the pinned Codeberg commit of `TeamNewPipe/NewPlayer` (`https://codeberg.org/TeamNewPipe/NewPlayer`) is audited directly for `GPL-3.0-or-later` vs `GPL-3.0-only`.

## Upstream Project Licence Verification

| Project | Hosting | SPDX Verification Evidence | Redistribution Impact | Curio Status |
|---|---|---|---|---|
| **TeamNewPipe/NewPlayer** | Codeberg (`codeberg.org/TeamNewPipe/NewPlayer`; GitHub mirror archived) | Archived GitHub source headers (e.g., `NewPlayerView.kt`) state *"either version 3 of the License, or (at your option) any later version"* (`GPL-3.0-or-later`), while summary metadata sometimes says `GPL-3.0`. **Action required:** inspect `LICENSE` and all file headers on the pinned Codeberg commit before vendoring. | Strong copyleft. Combined work must follow the verified GPLv3 SPDX identifier with full source availability, copyright headers, and licence text. | **Sole target player** (parallel Media3 UI removed; composite-build hook ready via `-Pcurio.newplayer.dir`). Zero GPL code copied. |
| **TeamNewPipe/NewPipe** & **NewPipeExtractor** | GitHub (`TeamNewPipe/NewPipe`, `TeamNewPipe/NewPipeExtractor`) | `GPL-3.0-or-later` | Strong copyleft if incorporated or linked. | **Inspiration / reference only.** Zero code copied or linked. |
| **InfinityLoop1308/PipePipe** & `PipePipeClient` / `PipePipeExtractor` / `PipePipePluginTemplate` | GitHub | `GPL-3.0` (verify exact file headers before any future reuse) | Strong copyleft if incorporated. | **Inspiration / reference only.** Zero code copied. |
| **InfinityLoop1308/awesome-pipepipe-plugins** | GitHub | `CC0-1.0` (index metadata only) | Individual plugins carry independent licences. | **Reference only.** |
| **ephraimduncan/hackertube.tv** | GitHub | `MIT` | Permissive with copyright/licence notice. | **Reference only.** Zero code copied. |
| **Udhayarajan-A/hackertube-android** | Referenced repository | **Unverified** — not publicly reachable/indexed at audit time | Do **not** assume `MIT` without inspecting the actual repository `LICENSE`. | **No code copied.** |
| **YouTube APIs** | Google | Proprietary ToS | Does not supply raw playable streams via Data API; legacy Player API deprecated. | External-open fallback to official app/browser intent. |

## GPL-3.0-only vs GPL-3.0-or-later vs Apache-2.0 / MIT

- **`GPL-3.0-or-later`:** One-way compatible with `Apache-2.0` dependencies; requires redistributed binaries/derivatives to ship under GPLv3 (or later) with full corresponding source code and notices.
- **`GPL-3.0-only`:** Same strong copyleft obligations, **without** permission to upgrade to a future GPL version. Never assume `GPL-3.0-or-later` if any upstream file specifies `GPL-3.0-only`.
- **`MIT` / `Apache-2.0`:** Permissive licences allowing closed-source forks, **but** incompatible with embedding/linking `GPL-3.0` code such as NewPlayer or PipePipe.

## Active Dependency Compatibility Summary

All currently bundled runtime dependencies (`AndroidX`, `Compose`, `Material 3`, `Room`, `DataStore`, `WorkManager`, `Media3`, `Dagger Hilt`, `OkHttp`, `Coil`, `Kotlin Coroutines`) are **`Apache-2.0`**. Bundled font assets (`Space Grotesk`, `Inter`, `JetBrains Mono`) are **`OFL-1.1`**. Test-only dependencies include `JUnit 4` (`EPL-1.0`) and `Robolectric` (`MIT`). See `DEPENDENCIES.md` for exact versions and repositories.

## Compliance Checklist Before Publishing First Release with NewPlayer

1. Pin an exact Codeberg commit hash or verified release tag of `TeamNewPipe/NewPlayer`.
2. Inspect `LICENSE` and every source file header on that pinned commit to verify `GPL-3.0-or-later` vs `GPL-3.0-only`.
3. Add the matching full GNU GPL v3 `LICENSE` file to the root of `github.com/Devanshyadav118/curio`.
4. Confirm build reproducibility using `-Pcurio.newplayer.dir` and document exact commit pin and build steps.
5. Verify `DEPENDENCIES.md`, `THIRD_PARTY_NOTICES.md`, `SOURCES_AND_ATTRIBUTION.md`, and Settings About copy match the shipped APK.
