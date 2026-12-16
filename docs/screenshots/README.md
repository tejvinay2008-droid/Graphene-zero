# Graphene Zero — Phone Screenshot Capture & Visual Tutorial Guide

This directory stores authentic screenshots captured directly from **Graphene Zero** (`com.echo.musicplayer.zero`) on Android so the [main README gallery](../../README.md#visual-walkthrough--screenshot-tutorial) renders cleanly on GitHub.

> **Important:** Only place genuine screenshots taken from **Graphene Zero** here. Never use or substitute screenshots from SimpMusic or any third-party app.

---

## Option A: Fast Capture via ADB (Windows PowerShell)

Connect your phone (e.g., Nothing Phone (2a) Plus, `1080 × 2412`) with USB Debugging enabled, launch **Graphene Zero**, navigate to each screen below, and capture directly to the exact filename:

```powershell
cd "C:\Users\ykasi\Downloads\MUSIC - Copy - Copy\docs\screenshots"
adb devices

# Capture whichever screen is currently open on your phone:
adb exec-out screencap -p > 01_onboarding.png
adb exec-out screencap -p > 02_home.png
adb exec-out screencap -p > 03_search.png
adb exec-out screencap -p > 04_now_playing_audio.png
adb exec-out screencap -p > 05_now_playing_video.png
adb exec-out screencap -p > 06_equalizer_dsp.png
adb exec-out screencap -p > 07_playlist_hero.png
adb exec-out screencap -p > 08_header_profile.png
adb exec-out screencap -p > 09_settings_themes.png
```

## Option B: On-Device Screenshots + USB Copy

Take normal screenshots on Android (`Power + Volume Down`), copy them to `C:\Users\ykasi\Downloads\MUSIC - Copy - Copy\docs\screenshots\`, and rename each file to match the table below.

---

## Exact 9-Screen Capture Checklist

| # | Target Filename | Codebase Screen / Composable | What Should Be Visible in the Capture |
| :---: | :--- | :--- | :--- |
| 1 | `01_onboarding.png` | `TasteOnboardingScreen` | Language selection pills and circular artist avatar picker used to seed personalized Home picks. |
| 2 | `02_home.png` | `HomeScreen` | `FeaturedSongCard`, `MOST LISTENED` square card alongside the interactive equalizer graph card, recommendation shelves, and `HomeMiniPlayer`. |
| 3 | `03_search.png` | `SearchScreen` | Active query with `Songs`, `Videos`, `Playlist`, `Album`, and `Artist` filter pills and matched results. |
| 4 | `04_now_playing_audio.png` | `NowPlayingScreen` (Audio) | `AUDIO \| VIDEO` segmented toggle set to `AUDIO`, `1:1` square cover art, scrubber bar, and rounded control card/dock (preferably with **Ambient Light** or **Frost Blur** enabled). |
| 5 | `05_now_playing_video.png` | `NowPlayingScreen` (Video) | `AUDIO \| VIDEO` toggle set to `VIDEO` showing adaptive `EchoPlayerVideoSurface` (`TextureView`) playback and active theme/ambient glow. |
| 6 | `06_equalizer_dsp.png` | `EqualizerDialog` | 5-band graphic equalizer (`60Hz`–`14kHz`) plus DSP toggle cards (`Spatial Audio` / `EightDAudioProcessor`, `Cinema Surround` / `AtmosSpatialAudioProcessor`, and `Lossless Audio` / `LosslessAudioProcessor`). |
| 7 | `07_playlist_hero.png` | `PlaylistScreen` / `MostListenedScreen` | Flush-top hero cover with smooth bottom fade revealing `GridMeshBackground` (grid toggle ON) and track rows. |
| 8 | `08_header_profile.png` | `EchoExpandingHeader` & `ProfileScreen` | Expanded top navigation menu (`Home`, `Songs`, `Playlist`, `Artist`, `History`, `Settings`) or User Profile page (`Tracks Played`, `Playlists`, `Following`, `Edit Profile`). |
| 9 | `09_settings_themes.png` | `SettingsScreen` | **App Theme** preview cards (`Default Theme`, `Frost Blur`, `Ambient Theme`), **Player Page Customization**, Playlist Import (YouTube Music / Spotify), and SAF JSON Backup / Auto-Save section. |

---

## Push Screenshots to GitHub

After dropping all 9 PNG files into `docs/screenshots/`:

```powershell
cd "C:\Users\ykasi\Downloads\MUSIC - Copy - Copy"
git add docs/screenshots/*.png README.md docs/screenshots/README.md
git status --short
git commit -m "docs: add Graphene Zero app screenshots and visual tutorial"
git push origin main
```
