# Contributing to Curio

Thanks for contributing to [Curio](https://github.com/Devanshyadav118/curio)!

Curio exists to help people follow curiosity without an endless, engagement-maximising feed. Contributions should protect that purpose, not merely add features. For questions or early ideas, start in [GitHub Discussions](https://github.com/Devanshyadav118/curio/discussions). For a reproducible bug, open an issue with the device, Android version, Curio version, and exact error.

## Principles for Contributors

- Keep Curio lightweight, local-first, and free of manipulative engagement patterns.
- Do **not** add infinite scrolling, autoplay-by-default, ads, analytics tracking, or DRM/access-control bypasses.
- Prefer real data and honest empty states over fabricated stats, dummy view counts, or placeholder progress.
- Keep discovery adapters decoupled from playback via `ContentSource` and `StreamResolution`.
- Do **not** reintroduce a parallel independent Media3 player UI; in-app playback belongs exclusively to the vendored TeamNewPipe NewPlayer module (via Hilt DI).
- Never copy GPL-licensed or external source code without verifying its exact SPDX identifier and recording the decision in `LICENSE_AUDIT.md`.

## Dependency & Attribution Maintenance

Whenever you add, remove, or update a dependency, asset, or upstream integration:

1. Verify its exact licence / SPDX identifier against the official upstream source.
2. Verify its official upstream repository URL.
3. Update `DEPENDENCIES.md`.
4. Update `THIRD_PARTY_NOTICES.md` with copyright/redistribution notices as required.
5. Update `SOURCES_AND_ATTRIBUTION.md` (distinguishing inspiration, dependency usage, direct incorporation, and modifications).
6. Update `LICENSE_AUDIT.md` if licensing implications change.

## Privacy and Secret Hygiene

- Never commit passwords, cookies, API keys, keystores, `.env` files, or private account data.
- Redact personal information from screenshots, logs, and issue reports.
- Do not add analytics, advertising SDKs, or remote tracking without a prior maintainer-approved design discussion.

## Verification Before Opening a Pull Request

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

## Pull Request Checklist

1. Explain *why* the change supports intentional consumption.
2. Confirm compilation and unit tests pass locally.
3. Update `CHANGELOG.md` and `docs/ARCHITECTURE.md` if architecture or user-visible behaviour changes.
4. Confirm all attribution/licensing docs are updated for any new library, dataset, or asset.
5. Never invent screenshots, metrics, contributor counts, or upstream affiliations.

See `.github/ISSUE_TEMPLATE/` and `.github/PULL_REQUEST_TEMPLATE.md` for reporting bugs, proposing features, or submitting pull requests.
