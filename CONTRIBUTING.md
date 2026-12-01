# Contributing to Exentis Seal

Thanks for helping! Bug reports and pull requests are welcome.

## Reporting a detection problem
Apps change their screens often. When something is blocked by mistake, or a reel isn't blocked:
1. Open Exentis Seal and tap the logo 5 times to show **Diagnostics**.
2. Tap **Capture in 6 s**, switch to the screen in question, wait for "captured", come back.
3. Tap **Copy** and paste the text into a new issue, with your app version (e.g. YouTube 20.x).

## Code guidelines
- Precision over coverage: a rule must match only the short-video player, never profiles or pages.
- Battery first: no polling, no wakelocks, no network, no new permissions.
- No third-party libraries or trackers.
- Detection rules live in `app/src/main/java/tech/exentis/seal/Detector.kt`.

By contributing you agree your code is released under the MIT License.
