# Security Policy

## Supported Versions

Only the latest release / `main` branch of **Graphene Zero** (`com.echo.musicplayer.zero`) targeting Android 8.0+ (`minSdk = 26`, `targetSdk = 35`) receives active security fixes.

| Version | Supported |
| :--- | :--- |
| `main` (`0.1.x` / `zero` flavor) | :white_check_mark: Active |
| Older / unmaintained snapshots | :x: Not supported |

---

## Reporting a Vulnerability

**Please do not disclose security vulnerabilities publicly in GitHub Issues.**

Instead, please report security issues privately using one of the following channels:
1. Open a private draft via **GitHub Security Advisories** on [`tejvinay2008-droid/Graphene-zero`](https://github.com/tejvinay2008-droid/Graphene-zero/security/advisories/new).
2. If advisories are unavailable, contact the repository maintainer (`@tejvinay2008-droid`) directly before sharing exploit details.

Please include:
* Affected component (`WebView` JS bridge, `FileProvider`, SAF backup restore, Media3 `DataSource`, etc.)
* Android version and device model
* Minimal steps to reproduce and potential impact

We aim to acknowledge reports within **72 hours** and release a fix as quickly as practical once reproduced.

---

## Scope & Third-Party Service Disclaimer

* **Local Data Ownership:** Graphene Zero stores playback state, playlists, search history, and backups strictly on-device (`Room` + `SAF`) with zero third-party analytics or crash-reporting SDKs.
* **WebView Isolation (`YouTubeWebPoEngine`):** Attestation scripts execute inside an offscreen Chromium `WebView` scoped specifically to attestation/cipher resolution without accessing user local files.
* **Third-Party API & Stream Terms:** Metadata/lyrics integrations (MusicBrainz, Cover Art Archive, iTunes, LRCLIB, Wikipedia, Audius, Internet Archive, Jamendo) and optional online stream resolvers operate independently of Graphene Zero. Users and contributors are solely responsible for ensuring API credentials (`JAMENDO_CLIENT_ID`, self-hosted `STREAM_RESOLVER_BASE_URL`) remain private in `local.properties` and are used in compliance with third-party Terms of Service and local laws.
