# Offline Persian female voice for Joyride

Joyride can use the open-source **tiny-ava v2** Android TTS engine as a separate installed Android service. This branch detects the engine package `com.oncillaai.tinyava` and binds to it directly; the Android system-wide default TTS engine does not need to be changed.

## Install once

1. Install the ARM64 APK `tiny-ava-v2.1.2-arm64.apk` (about 71 MB) from https://github.com/mallahyari/tiny-ava/releases/latest .
2. Open **آوا (tiny-ava)** once and choose either **پریسا (Parisa)** or **مانا (Mana)** in its voice settings. Both are Persian female voices.
3. Open Joyride. When tiny-ava is installed, Joyride binds to its TTS service and prefers Parisa, then Mana. If neither tiny-ava voice is available, Joyride falls back only to an installed offline Persian system voice.
4. Use the Joyride voice test / assistant reply while offline to verify that audio is actually produced.

## Offline and size notes

- tiny-ava v2's unified ONNX model is about 34.4 MB; the complete Android ARM64 APK is about 71 MB because it bundles the model, runtime, and app.
- The model runs locally on CPU. After installation, speech synthesis does not need an internet connection.
- Joyride itself does not gain the Android INTERNET permission from this integration.
- The tiny-ava APK remains a separate install; its model is not embedded in Joyride's APK in this branch.
- tiny-ava model weights are CC BY 4.0; retain attribution to the model authors if redistributing the model or a derivative. The tiny-ava application code is Apache-2.0.

## Validation status

The integration uses the published Android TTS engine package `com.oncillaai.tinyava` and its declared voice IDs `fa-IR-parisa-local` and `fa-IR-mana-local`. The Joyride debug APK has passed CI build and unit tests. Offline playback, voice selection, and audio output still require verification on the physical Samsung device.
