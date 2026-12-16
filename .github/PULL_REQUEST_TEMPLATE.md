## Summary
<!-- Briefly describe what this PR implements or fixes -->

## Category
- [ ] Bug fix
- [ ] Feature / UI enhancement
- [ ] Media3 playback / DSP change
- [ ] Documentation / build configuration

## Clean-Room & KMP Verification Checklist
- [ ] **Clean-Room Rule:** All changes are 100% original or permissively licensed (Apache-2.0 / MIT / BSD); no GPL-3.0/AGPL source code or proprietary/trademarked media added.
- [ ] **KMP Boundaries:** Shared UI & contracts remain in `commonMain`; Android-specific Media3/Room/SAF APIs remain in `androidMain`; `wasmJsMain` `actual` declarations remain valid.
- [ ] **UI & Scaling:** Preserves `#4C4B4D` / `#2D2328` / `#EFEEED` theme tokens, `.sdp`/`.ssp` proportional scaling (`412dp × 915dp`), and strict `GridMeshBackground` gating (Player, Artist, Playlist, Most Listened only).
- [ ] **Database Safety:** Any Room schema changes include additive `Migration` objects and updated `schemas/` JSON.
- [ ] **Build Verified:** `cd android && .\gradlew.bat :app:assembleZeroDebug --console=plain` passes cleanly.
