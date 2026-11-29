# Exentis Seal

**Short videos, sealed.** An Android app by [Exentis](https://exentis.tech) that blocks
YouTube Shorts, Instagram Reels and Facebook Reels. When one opens, a full-screen
**"Blocked by Exentis"** seal appears, the app presses *back* for you, and the seal fades away.

## Features
- One switch per platform: YouTube Shorts, Instagram Reels, Facebook Reels
- **Pause** for 5 / 15 / 30 / 60 min. You have to hold the button for 1.5 s, a small speed bump against impulse scrolling
- **Quick Settings tile**: tap to pause for 15 min, tap again to resume
- Daily stats: reels dodged, estimated time saved, all-time count, pauses today
- Animated five-piece seal (it twists 72°, one fifth of a turn, as it assembles)
- No internet permission, no ads, no third-party libraries, so the APK is tiny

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

## Install on the phone
1. Open the APK and allow "Install unknown apps" for your browser or file manager.
2. Open **Exentis Seal → Enable the seal → Open settings → Exentis Seal → On**.
3. **Android 13 and newer:** if it says *"Restricted setting"*, go to **Settings → Apps → Exentis Seal → ⋮ (top right) → Allow restricted settings**, then repeat step 2.
4. Samsung/Xiaomi: if the seal stops working after a while, set Exentis Seal's battery mode to **Unrestricted**. The service is event-driven, so this doesn't cost battery; it only stops the phone's battery optimiser from killing it.

## Detection notes
- **YouTube / Instagram:** matched by internal view IDs, which works in any app language.
- **Facebook:** IDs are obfuscated, so it matches the "Reels" header or a selected Reels tab (English/French UI).
- If an app update breaks detection, add the new view ID in `Detector.kt`.
  To find it, run `adb shell uiautomator dump` while a reel is open and look for the player's `resource-id`.

## Website
`web/seal/index.html` is a self-contained download page for `exentis.tech/seal`.
Replace `YOUR_GITHUB` in it with your GitHub username.
