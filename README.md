# همراه فارسی (Joyride)

A Persian-first Android voice assistant built on the Joyride Android project.

## Current implementation

- Persian speech input using Android's speech-recognition service, preferring Android's on-device recognizer when available.
- Persian text-to-speech replies using the device's installed TTS engine.
- On-device Persian command matching and execution.
- Opens Android's official Internet, volume, brightness and general Settings panels.
- Opens camera, clock, installed music apps, maps, web search and matching installed apps.
- Microphone access is requested at runtime; listening starts only after the user taps the microphone button.

## Important Android limits

This is a local command assistant, not an unrestricted system controller. Android does not allow ordinary apps to silently change every protected setting or bypass permission prompts. For protected controls this app opens the official Android settings panel for the user to complete the action. Music playback is handed to an installed music app; this app does not include a bundled music library.

Speech recognition is offline only when the device has a compatible on-device Persian recognition model installed. Otherwise Android may use its configured recognition provider. Intent parsing and command routing are local; no ChatGPT account or paid AI API is required by this implementation.

## Build

Requirements: JDK 21, Android SDK 37, Build Tools 37.0.0 or 36.0.0, and Android Gradle Plugin dependencies available.

```sh
./gradlew assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Development notes

The original Skydive/ChatGPT implementation and its supporting source files are retained for now because their references and build/test impact have not yet been fully audited. The launcher now opens the standalone Persian assistant. Do not delete legacy files until a full reference audit and successful Android build/test run prove they are unnecessary.

MIT License. Original Joyride project by fun.inc; this fork's Persian assistant changes are maintained separately.
