# همراه فارسی (Joyride)

A Persian-first Android voice assistant built on the Joyride Android project.

## Current implementation

- Persian speech input using Android's on-device recognizer only; it does not fall back to an online recognition service.
- Persian text-to-speech replies using an installed offline Persian voice only; it does not fall back to network synthesis.
- On-device Persian command matching and execution.
- Opens Android's official Internet, volume, display and general Settings panels.
- Opens camera, clock, installed music apps, a local audio-file picker, maps, web search and matching installed apps. Can adjust media volume and, after the user grants special system-settings access, change screen brightness.
- Microphone access is requested at runtime; listening starts only after the user taps the microphone button.

## Important Android limits

This is a local command assistant, not an unrestricted system controller. Android does not allow ordinary apps to silently change every protected setting or bypass permission prompts. For protected controls this app opens the official Android settings panel for the user to complete the action. Music playback is handed to an installed music app or the user's selected local audio file; this app does not include a bundled music library. Direct brightness changes require the user to grant Android's special Modify System Settings access.

Speech recognition requires Android's on-device recognition service and a compatible Persian language model. Offline speech output also requires an installed offline Persian TTS voice. If either is unavailable, the app reports that limitation rather than falling back to an online provider. Intent parsing and command routing are local; no ChatGPT account or paid AI API is required by this implementation.

## Build

Requirements: JDK 21, Android SDK 36, Build Tools 36.0.0, and Android Gradle Plugin dependencies available.

```sh
./gradlew assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Development notes

The original Skydive/ChatGPT implementation and its supporting source files are retained for now because their references and build/test impact have not yet been fully audited. The launcher now opens the standalone Persian assistant. Do not delete legacy files until a full reference audit and successful Android build/test run prove they are unnecessary.

MIT License. Original Joyride project by fun.inc; this fork's Persian assistant changes are maintained separately.
