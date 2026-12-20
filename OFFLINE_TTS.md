# Offline Persian female voice for Joyride

Joyride can use the open-source **tiny-ava v2** Android TTS engine as a separate installed Android service. This branch detects the engine package `com.oncillaai.tinyava` and binds to it directly; the Android system-wide default TTS engine does not need to be changed.

## Install once

1. Install the latest ARM64 APK from https://github.com/mallahyari/tiny-ava/releases/latest .
2. Open **آوا (tiny-ava)** once and choose either **پریسا (Parisa)** or **مانا (Mana)** in its voice settings. Both are Persian female voices.
3. Open Joyride. When tiny-ava is installed, Joyride binds to its TTS service and prefers Parisa, then Mana. If neither tiny-ava voice is available, Joyride falls back only to an installed offline Persian system voice.
4. Use the Joyride voice test / assistant reply while offline to verify that audio is actually produced.

## Offline and size notes

- tiny-ava v2's unified ONNX model is about 34.4 MB; its Android APK is larger because it bundles the model and runtime.
- The model runs locally on CPU. After installation, speech synthesis does not need an internet connection.
- Joyride itself does not gain the Android INTERNET permission from this integration.
- The tiny-ava APK remains a separate install; its model is not embedded in Joyride's APK in this branch.
- tiny-ava model weights are CC BY 4.0; retain attribution to the model authors if redistributing the model or a derivative. The tiny-ava application code is Apache-2.0.

## Validation status

Source integration is committed on this feature branch. A successful Android build and an offline playback test on a physical Samsung device are still required before describing the voice as verified on-device.
