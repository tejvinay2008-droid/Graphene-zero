<div align="center">

<img src="android/app/src/zero/res/mipmap-xxxhdpi/ic_launcher_round.png" width="108" alt="Graphene Zero App Icon" />

# Graphene Zero

**An online-first, dual-mode Audio & Video music player built with Kotlin Multiplatform, Compose Multiplatform, and AndroidX Media3.**

[![Platform](https://img.shields.io/badge/Platform-Android%208.0%2B%20(API%2026--35)-3DDC84?style=flat-square&logo=android&logoColor=white)](android/app/build.gradle.kts)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](android/build.gradle.kts)
[![Compose Multiplatform](https://img.shields.io/badge/Compose%20Multiplatform-1.7.1-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](android/build.gradle.kts)
[![Media3](https://img.shields.io/badge/AndroidX%20Media3-1.5.0-0F9D58?style=flat-square)](android/app/build.gradle.kts)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg?style=flat-square)](LICENSE)

Co-installable package ID: `com.echo.musicplayer.zero` • Clean-room architecture • Zero telemetry

[Features](#verified-feature-showcase) • [Screenshots Showcase](#screenshots--feature-showcase) • [Data Sources & Privacy](#data-sources-integrations--privacy) • [Build From Source](#installation--build-from-source) • [Architecture](#tech-stack--directory-architecture)

</div>

---

## Overview & Key Differentiators

**Graphene Zero** (`com.echo.musicplayer.zero`) is an online-first, clean-room Android music player built for instant audio and video streaming, scoped online catalog discovery, and playlist importing—paired with high-contrast dark aesthetics (`#4C4B4D` charcoal canvas, `#2D2328` elevated cards, `#ADA5A9` / `#FFFFFF` accents, `#EFEEED` light theme), smooth 90Hz/120Hz Compose navigation, and full local/SAF offline library ownership.

Key engineering highlights:
* **Online-First Streaming & Discovery:** Live scoped search (`Songs`, `Videos`, `Playlist`, `Album`, `Artist`), YouTube Music & Spotify playlist import, multi-provider catalog fallback (`InnerTube` alongside `Audius`, `Internet Archive`, and optional `Jamendo`), and dynamic 5-song Home recommendations.
* **Local & Offline Library Ownership:** Unified `MediaStore` scanner (`READ_MEDIA_AUDIO` / legacy `READ_EXTERNAL_STORAGE`), Storage Access Framework (SAF) folder downloads, offline-capable `Room` persistence (`GrapheneDatabase` v6), and full JSON library backups.
* **Seamless `AUDIO | VIDEO` Switching:** Toggle between square audio cover art and dynamic-aspect `TextureView` video playback inside `NowPlayingScreen` while preserving playback state and position.
* **Custom Media3 Software PCM DSP:** Three original `BaseAudioProcessor` stages wired directly into ExoPlayer's `DefaultAudioSink` alongside hardware `Equalizer`, `BassBoost`, and `LoudnessEnhancer`.
* **Kotlin Multiplatform Code Sharing:** Shared Compose UI, design tokens, scaling primitives (`412dp × 915dp` baseline `.sdp`/`.ssp`), and repositories in `commonMain`, backed by Android platform bridges (`androidMain`) and a `wasmJsMain` target.

---

## Verified Feature Showcase

### Offline & Local Library
* **Device Audio Scanning:** `AndroidMediaStoreScanner` indexes local tracks across Android 8–15+ (`API 26–35` target; storage/notification permissions tailored for modern Android versions).
* **Custom Playlists & Drag-to-Reorder:** Create user playlists, reorder queue/playlist songs via gesture drag (`EchoDragReorder`), and maintain dedicated `Favorite` (`pl_liked`) and `Download` (`PLAYLIST_DOWNLOAD_ID`) playlists.
* **Rich Cover Media (Image, GIF & Video):** Assign local images, animated GIFs, or muted looping videos as covers for playlists, Most Listened collections, and songs (`GrapheneCoverMedia`), displayed with flush-top hero fade and optional grid reveal (`EchoHeroFadeGridScaffold`).
* **Most Listened & History:** Tracks playback counts and listening history, surfacing a dedicated `MostListenedScreen` alongside `HistoryScreen`.

### Dual-Mode Audio & Video Player
* **Persistent Mini-Player & Full Player:** Anchored mini-player bar across root screens and a responsive `NowPlayingScreen` supporting seamless `AUDIO | VIDEO` mode toggling, queue drawer, sleep timer, and context-aware options (`MoreOptionsMenu`).
* **Adaptive Video Viewport:** Reads live ExoPlayer `VideoSize` telemetry (`EchoPlayerVideoSurface`) to dynamically morph the player video frame aspect ratio without forced letterboxing.
* **Background Playback Compliance:** Foreground `MediaSessionService` (`GraphenePlaybackService`) with `CacheBitmapLoader` notification art, audio focus management, and cross-protocol `GrapheneOkHttpDataSource`.

### Audio DSP & 5-Band Equalizer
* **Hardware 5-Band Equalizer (`PlatformAudioEffectManager`):** `60Hz`, `230Hz`, `910Hz`, `3.6kHz`, and `14kHz` bands, curated presets, Bass Boost, and Loudness Enhancer persisted across sessions.
* **Spatial Audio (`EightDAudioProcessor`):** Real-time Media3 software PCM binaural/azimuth head-orbit panning with smooth wet/dry transitions.
* **Spatial Surround (`AtmosSpatialAudioProcessor`):** Software stereo-width and soundstage spatialization inside ExoPlayer's `AudioSink`.
* **Software Lossless Engine (`LosslessAudioProcessor`):** 64-bit internal PCM float/16-bit DSP processing pipeline tuned cleanly for ExoPlayer `AudioProcessingPipeline`.

### Themes & Ambient Customization
* **3 App-Wide Visual Themes:** Switch live between **Default Theme**, **Frost Blur** (backdrop frosted glass layer via `RenderEffect` / Compose blur), and **Ambient Theme** (dynamic palette glow derived from active media artwork).
* **3 Player Background Modes:** Configure `NowPlayingScreen` independently with **Classic Grid**, **Frost Blur**, or **Ambient Light** edge diffusion.
* **Scoped Background Grid:** Toggleable `GridMeshBackground` gated strictly to grid-enabled surfaces (Player, Artist, Playlist, and Most Listened).

### Discovery, Lyrics & Metadata Enrichment
* **Scoped Search (`Local | Online`):** Root search and in-page playlist/song filtering; online search includes `Songs`, `Videos`, `Playlist`, `Album`, and `Artist` filter pills (`SearchScreen`).
* **First-Run Taste Onboarding & Dynamic Home Picks:** Language pill selector and circular artist avatar grid (`TasteOnboardingScreen`) feeding personalized `HomeRecommendationService` shelves with recent-track exclusion.
* **Synced & Editable Lyrics:** `LyricsScreen` powered by `LRCLIB` with time-synced auto-scroll and an in-app manual `.lrc` / plain-text editor (`ManualLyricsSheet`).
* **Provider-Based Enrichment (`ai/`):** Notice that the `ai/` package is a deterministic **multi-provider metadata, artwork, artist bio, and lyrics enrichment engine** (`EchoAIEnrichmentManager` combining MusicBrainz, Cover Art Archive, iTunes Search API, LRCLIB, Wikipedia, AcoustID, and local filename heuristics)—**not** an LLM chatbot.

### SAF Downloads & Scheduled Backups
* **Resumable WorkManager Downloads (`TrackDownloadWorker`):** Foreground `dataSync` transfers supporting HTTP `Range` pause/resume, `AdaptiveMediaMuxer` muxing for separate video+audio streams into `.mp4`/`.mkv`, and Storage Access Framework (`SAF`) / `MediaStore` commits.
* **Playlist Import (`PlaylistImportService`):** Import public YouTube Music and Spotify playlists directly into Room-backed local playlists.
* **Scheduled Auto-Save Backups (`GrapheneDataBackupManager` & `AutoBackupWorker`):** Export/restore playlists, listening stats, history, and preferences to a user-selected SAF folder automatically every `5 hr`, `12 hr`, `1 day`, or `1 week`.

---

## Screenshots & Feature Showcase

All **17** cards below showcase genuine screenshots from **Graphene Zero** (`com.echo.musicplayer.zero`) framed cleanly for both GitHub Light and Dark themes. Regenerate anytime from raw captures via [`scripts/generate_showcase_cards.py`](scripts/generate_showcase_cards.py).

<table align="center">
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/cards/card_01.png" width="100%" alt="Pick Your Languages" />
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/cards/card_02.png" width="100%" alt="Follow Top Artists" />
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/cards/card_03.png" width="100%" alt="Dynamic Home Picks" />
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/cards/card_04.png" width="100%" alt="Fast Scoped Search" />
    </td>
  </tr>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/cards/card_05.png" width="100%" alt="Classic Grid Player" />
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/cards/card_06.png" width="100%" alt="Ambient Light Glow" />
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/cards/card_07.png" width="100%" alt="Time-Synced Lyrics" />
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/cards/card_08.png" width="100%" alt="Pro Equalizer &amp; DSP" />
    </td>
  </tr>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/cards/card_09.png" width="100%" alt="Unified Songs Library" />
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/cards/card_10.png" width="100%" alt="Custom Cover Playlists" />
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/cards/card_11.png" width="100%" alt="Seamless Hero Fade" />
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/cards/card_12.png" width="100%" alt="Sort &amp; Custom Order" />
    </td>
  </tr>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/cards/card_13.png" width="100%" alt="Live GIF &amp; Video Art" />
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/cards/card_14.png" width="100%" alt="Followed Artists Hub" />
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/cards/card_15.png" width="100%" alt="Artist Discography" />
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/cards/card_16.png" width="100%" alt="3 App &amp; Player Themes" />
    </td>
  </tr>
</table>

<table align="center">
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/cards/card_17.png" width="100%" alt="Import &amp; Auto-Backup" />
    </td>
  </tr>
</table>

### Feature-by-Feature Breakdown

| # | Screen | Highlighted Capabilities |
| :-: | :--- | :--- |
| **01** | **Pick Your Languages** | First-launch onboarding step selecting preferred music languages to tailor Home recommendations. |
| **02** | **Follow Top Artists** | Searchable artist avatar picker (`3+` selections) that seeds Home shelves and Followed Artists immediately. |
| **03** | **Dynamic Home Picks** | Featured playback card, **Most Listened** shortcut, interactive 5-band EQ preview, filter pills & fresh 5-song mixes. |
| **04** | **Fast Scoped Search** | Pill-filtered search (`Songs`, `Videos`, `Playlist`, `Album`, `Artist`) with persistent **Recent Searches** history and auto-dismissing keyboard. |
| **05** | **Classic Grid Player** | Iconic charcoal grid player canvas featuring `1:1` square art, `AUDIO \| VIDEO` switcher, scrubber & full transport dock. |
| **06** | **Ambient Light Glow** | Soft edge-bleeding glow sampled live from album artwork or video frames without hard seams. |
| **07** | **Time-Synced Lyrics** | Smooth auto-scrolling `LRCLIB` lyrics card inside Now Playing with built-in `.lrc` / plain-text editing support. |
| **08** | **Pro Equalizer & DSP** | Interactive 5-band EQ (`60Hz`–`14kHz`) plus real-time **Spatial Audio** (GIF preview) & **Lossless Audio** (waveform preview) DSP toggles. |
| **09** | **Unified Songs Library** | Unified `SONGS` catalog combining downloaded offline tracks (`MP3` / `MP4` / `MKV`) and local audio with quick actions, delete, and instant queue start. |
| **10** | **Custom Cover Playlists** | Grid playlists overview with pinned **Favorite** banner, **DOWNLOAD** collection & custom photo/GIF/video covers. |
| **11** | **Seamless Hero Fade** | Flush-top cover art (`Favorite / Liked Songs`) smoothly fading downward into the signature grid lines and tracklist. |
| **12** | **Sort & Custom Order** | Shuffle, Play all, custom track ordering & drag-to-reorder inside any local or imported playlist. |
| **13** | **Live GIF & Video Art** | Muted looping videos and animated GIFs playing directly inside playlist hero banners and previews. |
| **14** | **Followed Artists Hub** | Clean 2-column **Artist** showcase tracking followed creators with persistent mini-player bar controls. |
| **15** | **Artist Discography** | Artist detail view with header controls, online top tracks, one-tap stream/video playback & authorized downloads. |
| **16** | **3 App & Player Themes** | Settings Customization card switching **Default Theme**, **Frost Blur**, and **Ambient Light** with Havana preview cards & grid toggle. |
| **17** | **Import & Auto-Backup** | Import public YouTube Music / Spotify playlists directly into Room playlists and schedule automatic SAF JSON backups. |

---

## Data Sources, Integrations & Privacy

| Integration / Storage | Purpose | Privacy & Rate Policy |
| :--- | :--- | :--- |
| **Android `MediaStore` & `SAF`** | Local audio scanning & downloaded file storage | 100% on-device; user controls folder URIs via SAF |
| **`Room` (`GrapheneDatabase` v6)** | Offline downloads metadata, playback state, search history & caches | Stored locally in app-private SQLite; additive non-destructive migrations |
| **MusicBrainz WS/2 & Cover Art Archive** | Track/artist metadata & official album cover art | Rate-limited (`1,050 ms` min interval via `ApiRateLimiter`) with custom `GrapheneZero/1.0` `User-Agent` |
| **iTunes Search API & LRCLIB** | Fallback high-res artwork lookup & time-synced lyrics | Public read-only REST queries |
| **Wikipedia REST API & AcoustID** | Artist bios and fingerprint/metadata enrichment | Query-only public endpoints |
| **Audius, Internet Archive & Jamendo** | Open/CC catalog search & secondary audio fallbacks | Jamendo activates only if `JAMENDO_CLIENT_ID` is configured in `local.properties` |
| **YouTube Music InnerTube & BotGuard WebPO** | Online catalog discovery (`WEB_REMIX`) & stream playback (`YouTubeWebPoEngine`) | On-device offscreen WebView attestation + optional self-hosted `STREAM_RESOLVER_BASE_URL` |
| **Zero Telemetry Guarantee** | — | **No analytics, ad SDKs, Firebase/Crashlytics, or user tracking** |

> **Important Note on Third-Party Streams:** Accessing external streaming catalogs is provided for interoperability with publicly accessible endpoints and user-configured sources (`AuthorizedEndpointRegistry` / `STREAM_RESOLVER_BASE_URL`). Users are responsible for complying with the Terms of Service and copyright laws applicable in their jurisdiction.

---

## Installation & Build From Source

### Prerequisites
* **JDK 17** (`JavaVersion.VERSION_17`)
* **Android SDK Platform 35** (`compileSdk = 35`, `minSdk = 26`)
* Android Studio Ladybug / Meerkat+ or command-line Gradle (`8.11.1` wrapper included)

### Optional Local Configuration (`android/local.properties`)
Copy [`android/local.properties.example`](android/local.properties.example) to `android/local.properties` and point `sdk.dir` to your Android SDK. Never commit `local.properties` to Git.
```properties
sdk.dir=/path/to/Android/Sdk
# Optional: BotGuard WebPO attestation keys for YouTube Music InnerTube playback
WAA_API_KEY=
WAA_REQUEST_KEY=
# Optional: enable Jamendo Creative Commons catalog search
JAMENDO_CLIENT_ID=your_jamendo_client_id
# Optional: self-hosted stream resolver companion URL
STREAM_RESOLVER_BASE_URL=
```

### Release Signing (`android/keystore.properties`)
To produce signed release APKs/AABs, copy [`android/keystore.properties.example`](android/keystore.properties.example) to `android/keystore.properties` (gitignored) and provide your keystore details (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). If `keystore.properties` is omitted or incomplete, Gradle still configures and builds unsigned release artifacts cleanly.

### Build Commands
From Windows PowerShell:
```powershell
cd android
# Public release-style build (Provider Diagnostics hidden)
.\gradlew.bat :app:assembleZeroPublicDebug --console=plain
# Developer build (Provider Diagnostics enabled in Settings)
.\gradlew.bat :app:assembleZeroDevDebug --console=plain
```

From macOS / Linux:
```bash
cd android
./gradlew :app:assembleZeroPublicDebug :app:assembleZeroDevDebug --console=plain
```

Release build (`Graphene Zero` flavor, `.zero` suffix):
```powershell
cd android
.\gradlew.bat :app:assembleZeroPublicRelease --console=plain
```

---

## Tech Stack & Directory Architecture

### Technology Stack
* **Language & Multiplatform:** Kotlin `2.0.21`, Kotlin Coroutines `1.8.0`, `kotlinx.serialization-json` `1.7.3`
* **UI:** Compose Multiplatform `1.7.1`, Material 3 `1.3.1`, Nothing Phone (2a) Plus reference scaling (`412dp × 915dp` `.sdp`/`.ssp` via `LocalGrapheneScale`)
* **Media & DSP:** AndroidX Media3 `1.5.0` (`ExoPlayer`, `MediaSessionService`, `CacheBitmapLoader`, custom `BaseAudioProcessor`s)
* **Persistence & Background Work:** Room `2.6.1` (KSP `2.0.21-1.0.27`), WorkManager `2.10.0`, DocumentFile `1.0.1`
* **Networking:** OkHttp `4.12.0`, Retrofit `2.11.0`, custom `GrapheneOkHttpDataSourceFactory`
* **Dependency Injection:** Manual lazy singleton graph (`GrapheneContainer` in `androidMain` bound to `GrapheneServices` in `commonMain`)

### Directory Tree
```text
.
├── .github/                      # Bug report, feature request & PR templates
├── android/
│   ├── build.gradle.kts          # AGP 8.7.3, KMP 2.0.21, Compose 1.7.1, KSP
│   ├── settings.gradle.kts
│   └── app/src/
│       ├── commonMain/           # Shared UI screens, themes, scaling, AI enrichment, Room-free repos
│       ├── androidMain/          # Media3 service, DSP processors, Room DB (v6), WorkManager, InnerTube & WebPO
│       ├── wasmJsMain/           # Compose for Web target & NotoSans OFL fonts
│       ├── main/                 # AndroidManifest, FileProvider, shared drawables & raw animations
│       ├── zero/                 # Co-installable `zero` flavor adaptive & mipmap launcher icons
│       ├── commonTest/           # Cross-platform unit tests
│       └── androidUnitTest/      # Android/HTTP unit tests
├── docs/screenshots/cards/       # Generated promotional showcase cards (`card_01.png`..`card_17.png`)
├── scripts/generate_showcase_cards.py  # Pillow showcase card generator script
├── CHANGELOG.md
├── CODE_OF_CONDUCT.md
├── CONTRIBUTING.md
├── LICENSE                       # Apache License 2.0
├── NOTICE                        # Third-party copyright & license summary
├── SECURITY.md
└── THIRD_PARTY_LICENSES.md       # Complete resolved dependency & asset license audit
```

---

## FAQ

**Can I install Graphene Zero alongside Graphene Music?**  
Yes. The `zero` product flavor configures `applicationIdSuffix = ".zero"` (`com.echo.musicplayer.zero`) and `${applicationId}.fileprovider`, allowing side-by-side installation.

**Does Graphene Zero use an LLM or paid AI APIs?**  
No. The `ai/` package coordinates deterministic local filename heuristics alongside MusicBrainz, Cover Art Archive, iTunes, LRCLIB, Wikipedia, and AcoustID lookups.

**Where are my downloads and backups stored?**  
Downloads commit to user-chosen Storage Access Framework (SAF) folders or `MediaStore` music/video directories; backups export standard JSON snapshots into the SAF folder you choose.

---

## Legal Disclaimer & Terms of Use

### 1. 100% Free, Open-Source & Strictly Non-Commercial
**Graphene Zero** is a fully open-source project (FOSS) created purely for educational purposes and personal use. We do not sell this application, nor do we monetize it in any way. There are no advertisements, no premium features, no subscriptions, and no hidden fees within the app. This project has absolutely no commercial value or financial intent.

### 2. A Custom Client with Content Filtering
**Graphene Zero** acts strictly as a specialized, third-party media client and browser. It parses publicly available website content and APIs (such as YouTube, YouTube Music, and open public catalogs), rendering them in a custom user interface. The ad-free experience it provides is fundamentally no different from using a standard web browser (like Chrome, Firefox, or Brave) equipped with a common ad-blocking extension.

### 3. Support Content Creators
We deeply respect the hard work of artists, musicians, and content creators. We strongly encourage all users to subscribe to YouTube Premium or support artists directly through official platforms. Purchasing a Premium subscription is the best way to financially support the creators you listen to and ensure the continued growth of the platform. **Graphene Zero** is built as a proof-of-concept for developers and enthusiasts, not to harm creators' revenues.

### 4. No Hosting of Copyrighted Material
We do not host, upload, distribute, or store any audio, video, or copyrighted media files on our own servers. All online content accessed through this application is stored entirely on third-party servers (such as Google/YouTube or public catalog hosts) and remains the property of their respective copyright owners. The app merely acts as a conduit to stream publicly accessible links alongside the user's own local files.

### 5. User Responsibility & Legal Contact
The software is provided **"AS IS"**, without warranty of any kind. The developers of **Graphene Zero** do not encourage or condone piracy. Users are solely responsible for ensuring their usage of this app complies with their local copyright laws and the Terms of Service of the platforms they access.

Because we do not host any media files, we cannot process DMCA takedown requests for audio or video content. However, if you represent a copyright holder or have legal concerns regarding the open-source code itself, please contact us via email at: **tejvinay2008@gmail.com**

---

## Contributors

- **Tej Vinay** ([@tejvinay2008-droid](https://github.com/tejvinay2008-droid)) — Creator & Lead Maintainer

### AI Development Assistance
- **Gemini** — Architecture design, debugging, and engineering guidance
- **Antigravity** — Agentic code implementation and build automation

## Acknowledgements

- **[SimpMusic](https://github.com/maxrave-dev/SimpMusic)** — UI/UX and open-source repository presentation inspiration
- **[InnerTune](https://github.com/z-huang/InnerTune)** — InnerTube architecture research inspiration
- **Open-Source Libraries & Catalogs** — Kotlin Multiplatform, Compose Multiplatform, AndroidX Media3, Room, WorkManager, OkHttp, Retrofit, MusicBrainz, Cover Art Archive, LRCLIB, Audius, Internet Archive, and Jamendo

*Graphene Zero is implemented independently from scratch under Apache-2.0 with zero shared GPL-3.0 source code.*

---

## Contributing & License

* **Contributing:** See [CONTRIBUTING.md](CONTRIBUTING.md) and our [Code of Conduct](CODE_OF_CONDUCT.md). **Strict Clean-Room Rule:** Do not paste GPL-3.0 or external copyleft source code into pull requests.
* **Security:** See [SECURITY.md](SECURITY.md) for responsible vulnerability reporting.
* **License:** **Graphene Zero** is licensed under the **Apache License 2.0** — see [LICENSE](LICENSE), [NOTICE](NOTICE), and [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md).

---

## Roadmap
- [ ] Optional remote stream-resolver companion deployment guide (`STREAM_RESOLVER_BASE_URL`)
- [ ] Tablet / foldable multi-pane player layout enhancements
- [ ] Automated release APK signing & checksum verification workflow via GitHub Actions
- [ ] Additional lossless DSP presets and customizable crossfade transitions
