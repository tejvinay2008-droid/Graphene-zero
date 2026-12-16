# Graphene Zero (ECHO Music Player)

**Graphene Zero** is a clean, independent Android music player built with **Kotlin Multiplatform**, **Jetpack Compose**, **AndroidX Media3**, **Room**, **Retrofit + OkHttp**, and **WorkManager**, targeting **Android 8.0 (API 26)** through **Android 17 (API 37)**. It installs cleanly alongside Graphene Music via the `zero` product flavor (`com.echo.musicplayer.zero`).

---

## Core Features & Preserved Design

- **Signature Visual Identity**:
  - Dark mode (`#4C4B4D` background, `#2D2328` cards/containers, `#ADA5A9` text/accents) and Light mode (`#EFEEED`).
  - Scoped background grid strictly on **Player**, **Artist**, and **Playlist** screens (clean background on **Home**, **Library**, **Songs**, **Search**, **History**, **AI**, and **Settings**).
  - Custom expanding header navigation (`Playlist -> Artist -> History -> AI -> Settings`) with scroll restoration.
  - Full-width **Favorite** banner card, 2-column playlist grid, **Library Albums** create/delete flows, and **5-band Hardware Graphic Equalizer** (`60Hz`–`14kHz`).
- **Unified Local & Authorized Online Library**:
  - Offline `MediaStore` audio scanning across API 26–37 permissions (`READ_EXTERNAL_STORAGE` / `READ_MEDIA_AUDIO`).
  - Independent online search (`Local | Online` toggle in Search) backed by rate-limited **MusicBrainz WS/2** (1 req/sec + HTTP 503 backoff), **Cover Art Archive**, **iTunes Search API**, **LRCLIB** lyrics lookup, and configurable authorized streaming catalog endpoints.
  - Persistent **Room** database (`GrapheneDatabase` v2 with additive migrations preserving all existing user data) and **WorkManager** HTTP `Range`-resumable track downloads.

---

## Modular Package Architecture

- `core/`: `AppResult` / `NetworkError`, `DispatcherProvider`, `ApiRateLimiter`, and `AndroidStoragePermissionCompat` (API 26–37).
- `domain/`: Clean models (`TrackItem`, `ArtistItem`, `AlbumItem`, `PlaylistItem`, `PlaybackSource`, `DownloadTask`, `DownloadState`) and repository contracts.
- `network/`: Retrofit + OkHttp clients (`GrapheneZero/1.0` `User-Agent`), DTOs, and `MusicBrainzClient`.
- `metadata/`: `MetadataRepository` with `CoverArtArchiveResolver`, `ItunesMetadataResolver`, and `AuthorizedLyricsResolver`.
- `data/`: `GrapheneDatabase` (`DownloadEntity`, `SearchHistoryEntity`, `CachedMetadataEntity`, `TrackSourceEntity`), `OnlineCatalogRepositoryImpl`, `RoomUnifiedLibraryRepository`, and ECHO's `MusicRepository`.
- `player/`: `GraphenePlaybackController` wrapping Media3 `ExoPlayer` and `EchoMediaSessionService`.
- `downloads/`: `DownloadManagerControllerImpl` and `TrackDownloadWorker`.
- `di/`: `GrapheneServices` (`commonMain`) and lazy `GrapheneContainer` (`androidMain`).
- `ui/`: Jetpack Compose screens (`Home`, `Library`, `Songs`, `Playlist`, `Artist`, `History`, `AI`, `Settings`, `Search`, `NowPlaying`, `Lyrics`) and shared components.

---

## Build Commands

```powershell
cd android
.\gradlew.bat :app:assembleZeroDebug
.\gradlew.bat :app:assembleZeroRelease
```

---

## Licensing

Licensed under the **Apache License, Version 2.0** — see [LICENSE](LICENSE), [NOTICE](NOTICE), and [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md).
