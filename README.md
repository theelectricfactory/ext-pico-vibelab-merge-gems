# Merge Gems

## Overview

Merge Gems is a mixed-reality puzzle game for PICO headsets. The player throws gems from a floating lotus into a crystal bowl placed in their room; two gems of the same kind that touch merge into the next one, from rose quartz up to the diamond. A run ends when the bowl overflows. Cards celebrate merges, combos, each new gem and a new record, and the best score and the highest gem reached are kept between sessions. The game is available in English and Simplified Chinese, and includes sound, music and gradient-sky settings and a height adjustment for seated play.

Merge Gems is made to be published on **PICO VibeLab**.

## Tech Stack

### Platform

- **PICO OS 6**
- A single full-space **Stage** in **Mixed** style (`StageStyle.Mixed`): the game's 3D content and panels are placed in the user's real room, seen through the headset's video see-through.
- The 2D UI is a set of floating panels (`AttachmentPanel`s) placed in the Stage: start screen, title tagline, in-game HUD, back-to-menu button, game over, hint card, toolbar, and a shared panel for settings and the exit confirmation.

### Language and SDK

- **Kotlin** 2.0.0
- **Jetpack Compose** for the 2D UI, through PICO SpatialUI
- **PICO Spatial SDK** 6.2.8 (`com.pico.spatial:bom`):
  - `com.pico.spatial.core:core`: entity-component system, 3D models and materials, shader-graph materials, physics and collision events.
  - `com.pico.spatial.ui:platform`: the app entry point and the Stage launch activity, and the UI sound-effect player.
  - `com.pico.spatial.ui:foundation`: `SpatialView` and its attachment panels, spatial drag gestures, hover effects and controller haptics.
  - `com.pico.spatial.ui:design`: the `PicoTheme` theme and the base text and icon components.
  - `com.pico.spatial.tracking:tracking`: the headset's pose, so the throwing platform and the panels follow the player.
- **PICO Spatial Editor**, in which the game's shader graphs (the gems, the title, the aiming guide and the sky) were authored. They are already packed into the app as `app/src/main/assets/editor-asset.bundle`, so building the app does not need Spatial Editor.

### Build

| | |
|---|---|
| Gradle | 8.13 (wrapper included) |
| Android Gradle Plugin | 8.13.2 |
| Java | 11 (source and target compatibility) |
| compileSdk / minSdk / targetSdk | 35 / 35 / 35 |
| ABI | `arm64-v8a` |

### Content creation tools

- ElevenLabs
- Tripo AI
- Figma Make
- Weavy
- Blender
- OpenAI

### AI Model

Claude Opus 5.5 (Anthropic).

## Requirements and Setup

- JDK 17 or newer, to run the Android Gradle Plugin 8.13. The code itself targets Java 11.
- Android SDK with API level 35.
- A PICO headset running PICO OS 6, or the PICO emulator.
- Recommended: the PICO CLI (`npm install -g @picoxr/pico-cli`), to run the PICO emulator and install the app on a headset or emulator.

Every dependency comes from public Maven repositories (Google, Maven Central and the Volcengine repository that hosts the PICO Spatial SDK), which Gradle downloads on the first build.

Create a `local.properties` file in the project root (it is per-machine and not tracked by Git), with the path to the Android SDK, or set `ANDROID_HOME` instead:

```properties
sdk.dir=/path/to/Android/sdk
```

On macOS this is usually `~/Library/Android/sdk`.

## Build

For testing, build the debug APK:

```bash
./gradlew :app:assembleDebug
```

It is written to `app/build/outputs/apk/debug/app-debug.apk`, signed with the local debug key, and can be installed on a headset or the emulator.

For release:

```bash
./gradlew assembleRelease
```

It produces an unsigned APK, `app/build/outputs/apk/release/app-release-unsigned.apk`. The project has no release signing configuration on purpose: PICO signs the APK when the app is published.

## Project Structure

```
app/                         The application module
  src/main/java/.../content/   The Stage, its panels, gems, physics, effects, sky and audio
  src/main/java/.../game/      Game rules: gem tiers, scoring, records, notices
  src/main/java/.../settings/  Saved player settings
  src/main/assets/             3D models (models/), effect sprites (fx/) and the packed shader graphs (editor-asset.bundle)
  src/main/res/                Panel artwork, fonts, audio, and English and Chinese strings
editor-asset/                The Spatial Editor project the shader graphs are authored in (not part of the build)
licenses/                    Licenses of the bundled fonts
```
