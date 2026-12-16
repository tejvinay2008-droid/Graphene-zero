# Contributing to Graphene Zero

Thank you for your interest in contributing to **Graphene Zero** (`com.echo.musicplayer.zero`)! Please review these rules carefully before opening an issue or pull request.

---

## 1. Strict Clean-Room Contribution Rule (License Hygiene)

Graphene Zero is licensed under the **Apache License 2.0**. To keep the repository legally clean and redistributable:

1. **Never copy or paste GPL-3.0 / AGPL source code** (including code from SimpMusic, Seal, InnerTune, ViMusic, NewPipe, or `youtubedl-android`) into any pull request.
2. **Never add copyleft Gradle dependencies** (`GPL-3.0`, `AGPL-3.0`) to `android/app/build.gradle.kts`.
3. Only contribute original code that you wrote or permissively licensed code (Apache-2.0 / MIT / BSD) accompanied by proper attribution in `NOTICE` and `THIRD_PARTY_LICENSES.md`.
4. Do not commit copyrighted commercial album art, trademarked logos (e.g., Dolby trademarks), signing keystores (`*.jks`, `*.keystore`), or personal API keys / `local.properties`.

---

## 2. Architecture & Code Conventions

### Kotlin Multiplatform Boundaries (`commonMain` / `androidMain` / `wasmJsMain`)
* **`commonMain`:** Keep all Compose screens, view state, design tokens, scaling helpers, domain interfaces, and repository contracts free of Android-only (`android.*`, `androidx.media3.*`, `androidx.room.*`) imports.
* **`androidMain`:** Implement Media3 `ExoPlayer` / `AudioProcessor`, Room DAOs, WorkManager workers, SAF file pickers, OkHttp/InnerTube clients, and `actual` platform bridges here. Bind singletons lazily through `GrapheneContainer` -> `GrapheneServices`.
* **`wasmJsMain`:** Keep `actual` stubs/adapters compiling cleanly whenever adding a new `expect` declaration in `commonMain`.

### Design System & Visual Rules
* **Theme Tokens:** Preserve Dark Theme (`#4C4B4D` background, `#2D2328` cards/surfaces, `#382E33` variants, `#ADA5A9` / `#FFFFFF` accents) and Light Theme (`#EFEEED`), plus all 3 `AppStyleMode` options (`Default`, `Frost Blur`, `Ambient`).
* **Proportional Scaling:** Use `.sdp` and `.ssp` extensions anchored to `LocalGrapheneScale` (`412dp × 915dp` Nothing Phone (2a) Plus baseline) for consistent proportions across compact phones, tall `20:9` screens, and tablets.
* **Grid Overlay Gating:** `GridMeshBackground` must appear **only** on Player (`NowPlayingScreen`), Artist (`ArtistScreen`), Playlist (`PlaylistScreen`), and Most Listened (`MostListenedScreen`) — never on Home, Songs, Search, History, Profile, or Settings.
* **Touch Feedback:** Use `MutableInteractionSource` + `indication = null` where specified for custom press/card interactions to preserve touch isolation.

---

## 3. Before Opening a Pull Request

1. Verify `:app:assembleZeroDebug` builds cleanly from `android/`:
   ```powershell
   cd android
   .\gradlew.bat :app:assembleZeroDebug --console=plain
   ```
2. Keep non-blocking Frame-0 startup intact—never block the main thread during `Application.onCreate` or `MainActivity.onCreate`.
3. Add additive Room migrations (`GrapheneDatabaseMigrations`) and updated schema JSONs whenever modifying entities (never rely on `fallbackToDestructiveMigration` for user data).
4. Fill out [`.github/PULL_REQUEST_TEMPLATE.md`](.github/PULL_REQUEST_TEMPLATE.md) clearly describing what changed and how it was verified.
