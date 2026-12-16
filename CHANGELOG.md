# Changelog

All notable changes to **Graphene Zero** (`com.echo.musicplayer.zero`) are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.1.0] - 2026-12-16

### Added
* **Kotlin Multiplatform & Co-Installable `zero` Flavor:** Shared `commonMain` Compose UI (`1.7.1`), `androidMain` Media3/Room/WorkManager runtime, `wasmJsMain` target, custom adaptive launcher icons, and `com.echo.musicplayer.zero` package isolation.
* **Unified Offline & Online Playback (`GraphenePlaybackService`):** Media3 `ExoPlayer` `1.5.0` foreground `MediaSessionService`, `GrapheneOkHttpDataSource`, seamless `AUDIO | VIDEO` switching, dynamic video aspect-ratio adaptation, and persisted queue state (`Room` v5).
* **Custom Software DSP & Hardware Equalizer:** 5-band hardware Equalizer (`60Hz`–`14kHz`), Bass Boost, Loudness Enhancer, `Spatial Audio` (`EightDAudioProcessor`), `Cinema Surround` (`AtmosSpatialAudioProcessor`), and `Lossless Audio` (`LosslessAudioProcessor`).
* **Personalization, Themes & Profiles:** First-run language & artist onboarding (`TasteOnboardingScreen`), 3 App Themes (`Default`, `Frost Blur`, `Ambient`), 3 Player Background styles (`Classic Grid`, `Frost Blur`, `Ambient Light`), customizable user profile (`ProfileScreen`), expanding top header (`EchoExpandingHeader`), and toggleable grid overlay.
* **Playlists, Rich Covers & Drag Reordering:** Favorite (`pl_liked`), Download (`PLAYLIST_DOWNLOAD_ID`), and custom playlists supporting image, animated GIF, and muted looping video covers with hero bottom fade, drag-to-reorder tracks, and Most Listened tracking.
* **Online Search, Metadata & Lyrics:** Scoped `Songs | Videos | Playlist | Album | Artist` online search, dynamic 5-song Home recommendations, YouTube Music & Spotify playlist import, plus multi-provider enrichment (`MusicBrainz`, `Cover Art Archive`, `iTunes`, `LRCLIB`, `Wikipedia`, `AcoustID`, `Audius`, `Internet Archive`, optional `Jamendo`).
* **SAF Downloads & Scheduled Backups:** Resumable WorkManager downloads with `AdaptiveMediaMuxer` (`.mp4`/`.mkv`), SAF folder selection, and scheduled JSON backups (`5 hr` / `12 hr` / `1 day` / `1 week`).
* **Open-Source Release Preparation:** Apache-2.0 `LICENSE`, `NOTICE`, `THIRD_PARTY_LICENSES.md`, clean procedural preview artwork/animations, and GitHub templates.
