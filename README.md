<p align="center"><b>Exentis Seal</b><br>Short videos, sealed.</p>

<p align="center">
<a href="https://github.com/exentis-tech/exentis-seal/releases/latest"><img alt="Release" src="https://img.shields.io/github/v/release/exentis-tech/exentis-seal?label=download"></a>
<a href="LICENSE"><img alt="License: MIT" src="https://img.shields.io/badge/license-MIT-gold"></a>
<img alt="Android 8+" src="https://img.shields.io/badge/Android-8%2B-green">
<img alt="No internet permission" src="https://img.shields.io/badge/internet-none-blue">
</p>

Exentis Seal blocks **YouTube Shorts, Instagram Reels and Facebook Reels** while the rest of each
app keeps working. When a short-video player opens, a **"Blocked by Exentis"** screen appears and
you're taken back. Free, open source, no ads, no tracking, and no internet permission at all.

**[⬇ Download the latest APK](https://github.com/exentis-tech/exentis-seal/releases/download/latest-build/ExentisSeal.apk)** · [Website](https://exentis.tech/seal) · [Privacy policy](PRIVACY.md)

## Features
- One shield per platform: YouTube Shorts, Instagram Reels, Facebook Reels
- **Pause** for 5 / 15 / 30 / 60 min (press and hold 1.5 s, a speed bump against impulse scrolling)
- **Quick Settings tile** to pause or resume
- Daily stats: reels blocked, estimated time saved, all-time total
- Animated five-piece Exentis seal, stays 6 s or tap to dismiss
- Precise detection: profiles, pages and channels are never blocked

## Why it barely uses battery
| Choice | Effect |
|---|---|
| `packageNames` filter in `seal_service.xml` | Android only wakes the service for YouTube, Instagram and Facebook. Other apps cost nothing. |
| Event-driven, no polling | No timers, wakelocks or foreground service. When those apps are closed the service sits idle. |
| 300 ms system batching + debounce | A playing video's constant UI updates collapse into at most about 3 cheap checks per second, only while the app is on screen. |
| Native view-ID lookups | `findAccessibilityNodeInfosByViewId` runs inside the system, so the app never walks the whole screen tree. |
| Pause = one timestamp | No alarm is needed for a pause to end; it is checked when the next event arrives. |

## Build the APK (no Android Studio needed)
1. Create a GitHub repo (e.g. `exentis-seal`) and push this folder to `main`.
2. Open **Actions → Build Exentis Seal APK**. After about 3 minutes, download `ExentisSeal-apk` from the run.
3. To publish a public download: `git tag v1.0.0 && git push --tags`. The APK is attached to a GitHub Release at
   `https://github.com/<you>/exentis-seal/releases/latest/download/ExentisSeal.apk`.

With Android Studio instead: *Open* this folder, then *Build → Build APK(s)*.

## Install

### Option A — Obtainium (recommended, automatic updates)
[Obtainium](https://github.com/ImranR98/Obtainium) installs and updates apps straight from GitHub.
Add the app with the URL `https://github.com/exentis-tech/exentis-seal`.
Because Obtainium installs through Android's package installer session, Android 13 and 14
usually do **not** show the "Restricted setting" block, so you can enable the service directly.

### Option B — Direct APK
1. Download the APK and allow "Install unknown apps" for your browser.
2. Open **Exentis Seal → Enable the seal → Open settings → Exentis Seal → On**.
3. **Android 13+:** Android blocks Accessibility for apps installed from a browser or file manager
   (a Google security rule no app can bypass). Tap the switch once, then go to
   **Settings → Apps → Exentis Seal → ⋮ → Allow restricted settings**, and repeat step 2.

### Option C — From a computer
`adb install ExentisSeal.apk` is not treated as a download, so the restricted-setting step is usually skipped.

**Samsung / Xiaomi:** set Exentis Seal's battery mode to **Unrestricted** so the system doesn't stop
the service. It is event-driven, so this costs no extra battery.

## Detection notes
Precision first: one specific signal per app, all language-independent except the Facebook tab label.
- **YouTube:** the Shorts player view (`reel_player_page_container` / `reel_watch_player`) filling the screen.
- **Instagram:** the Reels viewer pager (`clips_viewer_view_pager`) filling the screen.
- **Facebook:** the selected bottom tab "Reels, tab …", or the full-screen reel viewer structure
  (a full-screen scrolling list holding a full-screen long-clickable item holding a full-screen video surface).
- Only the foreground window is checked, and a match must still be there about 350 ms later before
  the seal fires, so screens you pass through while navigating never trigger it.
- Background views that apps keep alive are ignored because they don't fill the screen.

If an app update breaks detection: tap the Exentis logo 5 times, use **Capture in 6 s** on the
reel screen, and look for the player's view ID. Rules are in `Detector.kt`.
Rules were cross-checked against the open-source blocker [Scrolless](https://github.com/DuarteBarbosaDev/Scrolless).

## Build from source
Push to `main` and GitHub Actions builds the APK and publishes it to the `latest-build` release.
Locally: open the project in Android Studio and choose **Build → Build APK(s)**, or run `./gradlew assembleRelease`.

## Privacy
No data is collected, stored remotely or shared. See [PRIVACY.md](PRIVACY.md).

## Contributing & support
Bug reports and pull requests are welcome; see [CONTRIBUTING.md](CONTRIBUTING.md).
Security issues: [SECURITY.md](SECURITY.md).

## Author
**Marwen Mahmoud** — L3 IT Engineer, Microsoft 365 & Intune specialist · [exentis.tech](https://exentis.tech)

## License
[MIT](LICENSE) © 2026 Marwen Mahmoud (Exentis).
YouTube, Instagram and Facebook are trademarks of their respective owners. Exentis Seal is not
affiliated with or endorsed by Google or Meta.
