<p align="center">
  <img src="docs/banner.png" alt="HBAJEE Finger Chooser" width="100%">
</p>

<h1 align="center">HBAJEE Finger Chooser</h1>

<p align="center">
  <b>Everyone puts a finger down. One gets picked.</b><br>
  A party picker for Android: who goes first, who pays, who's on which team. In <b>English</b> and <b>বাংলা</b>.
</p>

<p align="center">
  <img alt="Platform" src="https://img.shields.io/badge/platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Offline" src="https://img.shields.io/badge/internet-not%20required-000000">
  <img alt="Permissions" src="https://img.shields.io/badge/permissions-none-9B3DF0">
  <img alt="Languages" src="https://img.shields.io/badge/languages-English%20%7C%20Bengali-1E88E5">
</p>

---

## How it works

1. Everyone puts one finger on the screen. Each finger gets its own coloured, pulsing circle.
2. When nobody adds or lifts a finger, a ring fills around each circle and a **3 · 2 · 1** countdown runs (about 3 seconds in all). Any change restarts it.
3. **1 winner:** one finger is picked at random. Its circle grows and ripples, the others fade.
   **Teams:** the fingers are split at random into 2 or 3 balanced teams, each with its own colour and number.
4. Lift all fingers to play again.

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/01_home_en.png" width="230"><br><sub>Ready</sub></td>
    <td align="center"><img src="docs/screenshots/02_fingers_en.png" width="230"><br><sub>Fingers down, hold still</sub></td>
    <td align="center"><img src="docs/screenshots/03_countdown_en.png" width="230"><br><sub>Countdown</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/04_winner_en.png" width="230"><br><sub>The winner</sub></td>
    <td align="center"><img src="docs/screenshots/05_teams2_en.png" width="230"><br><sub>Two teams</sub></td>
    <td align="center"><img src="docs/screenshots/06_teams3_en.png" width="230"><br><sub>Three teams</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/07_language_en.png" width="230"><br><sub>Language switch</sub></td>
    <td align="center"><img src="docs/screenshots/08_countdown_bn.png" width="230"><br><sub>বাংলা: countdown</sub></td>
    <td align="center"><img src="docs/screenshots/09_winner_bn.png" width="230"><br><sub>বাংলা: winner</sub></td>
  </tr>
</table>

## Features

- 👆 **Multi-touch:** up to 10 fingers at once, each tracked by its pointer id.
- 🏆 **1 winner** or 👥 **2 / 3 teams**, chosen with the switch at the top. The choice is remembered.
- 🎨 **HBAJEE look:** black background, the logo's lilac-to-indigo purple, white outlines.
- 📳 **Haptics:** a tap for every new finger, a tick for each countdown number and a firm buzz for the result.
- 🌐 **Two languages:** English and Bengali. The app follows the phone's language, or switch any time from ⋮ → Language.
- 🪶 **Light:** one custom Canvas view drawing plain circles, so it stays smooth on low-end phones.
- 📴 **100% offline:** no internet, no ads, no tracking.
- 🔒 **No permissions:** the CI build fails if the debug or release APK ever declares or requests one.

## Download

Every push to `main` builds the APKs with GitHub Actions. Open the latest
**Build APK** run under the *Actions* tab and download the `hbajee-finger-chooser-debug-apk` artifact.

## Build it yourself

**Android Studio:** open this folder, let Gradle sync, then press Run.

**Command line** (JDK 17, Android SDK, Gradle 8.9):

```bash
gradle assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Refreshing the screenshots and banner

`adb shell input tap` can only press one finger, so the screenshot script starts **debug** builds
with intent extras that place fake fingers (`app/src/debug/.../DemoHook.kt`). Release builds use an
empty stub from `app/src/release/`, so the hook never ships.

1. Run the **Screenshots** workflow from the *Actions* tab and download its `screenshots` artifact into `docs/screenshots/`.
2. Rebuild the banner with `python scripts/make-banner.py` (needs Pillow).
3. If the logo changes, replace `docs/logo-source.jpg` and run `python scripts/prepare-logo.py`.

## Project layout

| Path | Purpose |
| --- | --- |
| `app/src/main/java/.../ChooserView.kt` | Multi-touch Canvas view: circles, countdown, picking, teams, haptics |
| `app/src/main/java/.../MainActivity.kt` | Mode switch, team count, language menu |
| `app/src/debug/java/.../DemoHook.kt` | Debug-only fake fingers for screenshots |
| `app/src/main/res/values/strings.xml` | English text |
| `app/src/main/res/values-bn/strings.xml` | Bengali text |
| `scripts/take-screenshots.sh` | Emulator script used by the Screenshots workflow |
| `scripts/make-banner.py` | Builds `docs/banner.png` |

Built with Kotlin, AndroidX AppCompat and Material 3. minSdk 26, targetSdk 34.
