# Temple Dash

<p align="center">
  <img src="docs/temple-dash-icon.jpg" alt="Temple Dash App Icon" width="160" style="border-radius: 32px;" />
</p>

<p align="center">
  <strong>A native Android Temple Run–style endless runner built with Kotlin &amp; Jetpack Compose.</strong>
</p>

<p align="center">
  <a href="https://github.com/Asd1agd/anti-gravity/releases/download/v1.0.0/TempleDash.apk">
    <strong>⬇️ Download TempleDash.apk (v1.0.0 · 1.5 MB)</strong>
  </a>
</p>

---

## Direct APK Download

- **Latest release APK:** [**Download `TempleDash.apk` (1.5 MB)**](https://github.com/Asd1agd/anti-gravity/releases/download/v1.0.0/TempleDash.apk)
- **All releases:** [github.com/Asd1agd/anti-gravity/releases](https://github.com/Asd1agd/anti-gravity/releases)
- **Always-latest link:** `https://github.com/Asd1agd/anti-gravity/releases/latest/download/TempleDash.apk`

### APK Info
| Field | Value |
| --- | --- |
| Package ID | `com.antigravity.templedash` |
| Version | `1.0.0` (`versionCode 1`) |
| Android Compatibility | Android 7.0+ (`minSdk 24` · `targetSdk 35`) |
| Size | `1.5 MB` (`1,532,801` bytes, R8-minified & resource-shrunk) |
| Signature | APK Signature Scheme v2 verified (debug-signed for direct sideloading) |
| SHA-256 | `3069030d7ebe0b536542278d79f7af3daa183c5514af92b061449aa9f3b28866` |

### How to Install on Android
1. Tap [**Download `TempleDash.apk`**](https://github.com/Asd1agd/anti-gravity/releases/download/v1.0.0/TempleDash.apk) on your Android phone.
2. Open the downloaded `.apk` file from your notifications or Files app.
3. If prompted, allow **Install unknown apps** for your browser/Files app.
4. Tap **Install**, then launch **Temple Dash**!

---

## Controls
- **Swipe Left / Right (`← →`):** Switch lanes to dodge mossy idol pillars
- **Swipe Up (`↑`):** Jump over glowing ember fire barriers
- **Swipe Down (`↓`):** Slide under carved temple arches (also fast-falls from mid-air directly into a slide!)

## Features
- **Pseudo-3D Perspective Canvas Engine** (`TempleRenderer.kt`) running natively at 60–120 Hz:
  - Dynamic sky shifts as you run farther (Golden Dawn → Sunset Crimson → Mystic Night)
  - Scrolling sandstone causeway with glowing turquoise edge runes, side tiki totems, drifting dust motes, and distant stepped temple archway
  - Articulated runner animation with flowing crimson scarf, jump/slide poses, shield aura, turbo trail, speed lines, and chasing demon eyes
- **Fair Pattern Spawner & Power-Ups** (`GameEngine.kt`):
  - Escalating speed curve with guaranteed passable obstacle patterns
  - **Coin Magnet**, **Shield**, and **Turbo Dash** power-ups + bonus smashing
- **Synthesized Audio & Haptics** (`SoundEffects.kt`):
  - Zero-asset PCM `AudioTrack` sound effects with mute toggle + tactile feedback
- **Persistent High Scores** (`ScoreStore.kt`):
  - Local best score, best distance, and total coins via `SharedPreferences`
- **Custom Adaptive Launcher Icon** (`mipmap-mdpi` through `mipmap-xxxhdpi` + `mipmap-anydpi-v26`)

## Project Structure
```text
app/src/main/
├── AndroidManifest.xml
├── java/com/antigravity/templedash/
│   ├── MainActivity.kt              # Edge-to-edge immersive host activity
│   ├── game/
│   │   ├── GameEngine.kt            # Physics, collisions, spawner, particles, progression
│   │   ├── Models.kt                # Entities, state enums, constants
│   │   ├── ScoreStore.kt            # SharedPreferences high-score persistence
│   │   └── SoundEffects.kt          # Procedural AudioTrack PCM SFX synthesizer
│   └── ui/
│       ├── TempleDashScreen.kt      # Compose HUD, swipe gestures, overlays, frame loop
│       ├── TempleRenderer.kt        # Hardware-accelerated pseudo-3D Canvas renderer
│       └── theme/Theme.kt           # Material 3 color palette & typography
└── res/                             # Adaptive & legacy mipmap icons, strings, themes
```

## Build from Source
Open this repository in **Android Studio** (or build via Gradle CLI with JDK 17/21 and Android SDK 35):

```bash
# Add local.properties pointing to your Android SDK, e.g.:
# sdk.dir=/path/to/Android/Sdk

gradle assembleDebug
# or for the compact R8-minified APK:
gradle assembleRelease
```

---

> Built with Kotlin `2.0.21`, Jetpack Compose BOM `2024.10.01`, Material 3, AGP `8.6.1`, and Gradle `8.8`.
