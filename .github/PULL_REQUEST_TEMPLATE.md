## Summary
What changed and *why* it supports Curio's intentional-consumption goals.

## Type of Change
- [ ] Bug fix
- [ ] Feature
- [ ] Documentation / attribution
- [ ] Refactor / build / dependency update

## Verification
- [ ] `./gradlew :app:assembleDebug` succeeds
- [ ] `./gradlew :app:testDebugUnitTest` succeeds
- [ ] Tested on real data / honest empty states (no fabricated metrics or screenshots)

## Attribution & Architecture Checklist
- [ ] No parallel independent Media3 player UI introduced (in-app playback reserved for the vendored TeamNewPipe NewPlayer module).
- [ ] No undocumented external APIs or DRM/download-restriction bypasses added.
- [ ] If any dependency/asset was added, removed, or updated:
  - [ ] Official upstream repository and exact SPDX licence verified
  - [ ] `DEPENDENCIES.md` updated
  - [ ] `THIRD_PARTY_NOTICES.md` updated
  - [ ] `SOURCES_AND_ATTRIBUTION.md` updated
  - [ ] `LICENSE_AUDIT.md` updated (if licensing implications changed)
- [ ] `CHANGELOG.md` and `docs/ARCHITECTURE.md` updated where applicable.
