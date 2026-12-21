# همراه فارسی

A Persian-first, local Android voice assistant.

## What is included

- Persian speech recognition through Android's on-device recognition API only. No online recognition fallback.
- Offline Persian text-to-speech only. No network voice fallback.
- Local Persian phrase matching and command routing.
- Opens Android settings, camera, clock, installed music apps, local audio picker, maps, web search, installed apps, dialer, messaging composer, calendar, contacts, document picker and timer setup. Calls and messages are never sent automatically; the user reviews and confirms them in the target app.
- Media volume controls; direct brightness changes only after the user grants Android's special Modify System Settings permission.
- The floating assistant orb is enabled by default on first launch and requests Android overlay permission. Its foreground service owns the bubble independently of the Activity. Tapping the bubble starts on-device listening directly without opening or bringing the main assistant Activity to the foreground. The user can disable it in the app.
- Explicitly sequenced multi-step commands can be split into up to four supported steps. Each step requires a separate user tap before it runs.
- The microphone permission is requested only when the user starts voice input (or taps the explicitly enabled orb). The microphone is not kept open in the background. Android restricts background microphone access; this is not an always-listening wake-word engine.

## Sign-in and privacy

The app has no account system and does not contain ChatGPT/OpenAI sign-in code, login screens, authentication services, browser authentication, or account credentials. Launching the app opens the Persian assistant directly. No account login is required.

The optional model is not bundled. A compatible model file must be supplied by the user; model loading and Persian quality have not been validated against a specific model/device combination. The compact first candidate is Gemma 3 270M IT in LiteRT-LM format (instruction-tuned, multilingual, CPU path). The app's Persian-first prompts use it only as a constrained semantic fallback; it is not a Persian-only model and its quality for colloquial Persian must be measured on the target phone. The official model page is https://huggingface.co/litert-community/gemma-3-270m-it. Access to that model is gated by the publisher's terms and may require a Hugging Face account/acceptance; this is external to the app. The app itself has no sign-in. Only import a .litertlm file no larger than 500 MB.

The app itself does not request Android's Internet permission. An explicit web-search command opens the user's external browser with a search URL; the browser handles network access. Speech recognition, phrase matching and speech output stay on-device. No paid API or subscription is required.

## Android limitations

Android protects certain system actions. For those commands, this app opens the official Android settings screen instead of bypassing system permissions. Offline speech recognition requires an installed on-device Persian language model; offline speech output requires an installed offline Persian TTS voice. If these are unavailable, the app reports that limitation rather than using an online service.

## Build

Requirements: JDK 21, Android SDK 36, Android Build Tools 36.0.0.

```sh
./gradlew assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

MIT License. Original Joyride project by fun.inc; this branch contains the standalone Persian assistant.


## Optional on-device language model

A compatible `.litertlm` language model can be imported from the assistant screen with **انتخاب مدل هوش مصنوعی آفلاین**. The model is copied to app-private storage and loaded locally with the LiteRT-LM Android runtime (`com.google.ai.edge.litertlm:litertlm-android:0.16.1`) on the CPU. It is not bundled in the APK and is not downloaded automatically. For the downloaded Gemma 3 270M IT Q8 file (`gemma3-270m-it-q8.litertlm`), open the Android file picker from that button, choose the file in Downloads, and wait for the app to initialize it; a successful import is reported by the app. Do not try to execute the `.litertlm` file in Termux: it is model data, not an executable. After the first import, the app attempts to load the saved model on later launches. Imports are limited to 500 MB; choose a genuinely compact, quantized model compatible with LiteRT-LM. The first compact candidate is **Gemma 3 270M IT** from the official LiteRT Community page linked above. It is instruction-tuned and multilingual, not Persian-only; the app instructs it to prioritize Persian and uses it as a constrained semantic classifier. The exact `.litertlm` artifact size and performance must be checked before import. The model page is gated and may require accepting Gemma terms and a Hugging Face account. This is an external model-download requirement, not an account inside the app. The model remains a separate optional file, so it does not increase the APK download size. The project does not bundle multi-gigabyte weights. No API key, subscription, or cloud inference is used.

The local language model answers general questions and uses recent local conversation context. Android actions still use a conservative on-device command allowlist; model-generated text is never executed as a device command. A compatible model file is a separate user-provided requirement.


## Conversation memory controls

Recent conversation history is stored only in the app's private local preferences and is limited to 16 turns. The assistant screen includes a **پاک کردن حافظه گفتگو** action with a confirmation step. Clearing it removes the conversation history and any pending multi-step plan; it does not remove the separately imported local language model.


The floating shortcut is enabled by default on first launch and requires Android overlay permission. The service checks the saved preference before restarting, so a disabled shortcut is not automatically revived by Android service restart behavior. When enabled and overlay permission is still granted, a boot receiver requests restoration of the bubble after device startup and app replacement; microphone access is not started by the receiver and still requires an explicit bubble tap. Android force-stop, OEM battery policies, and revoked overlay permission can prevent automatic restoration.

## Persian language understanding

Voice transcripts pass through Persian text normalization and a structured intent layer before the Android action router. The intent layer extracts a supported target (for example Wi-Fi, Bluetooth, location, brightness, volume, camera, music, maps, alarms, phone, messages, calendar, contacts, files or timers), an operation (enable/disable/open/increase/decrease), and a request kind (action/question/search/negation/ambiguity). It recognizes common colloquial forms such as «نت رو قطع کن», «اینترنت بی‌سیم رو وصل کن», and polite requests such as «میشه ... رو خاموش کنی؟».

If deterministic understanding cannot classify a sentence, an optional installed LiteRT-LM model may act as a **semantic classifier only**. Its JSON response is parsed into strict enums and a confidence threshold; unknown targets, low-confidence results, and arbitrary model-generated commands are rejected. The model cannot supply Android intents, package names, URLs, code, or executable instructions. Every accepted intent still goes through the app's fixed allowlisted Android handlers.

Without a compatible local model loaded, the built-in Persian grammar still handles the supported phrase patterns, but open-ended or unfamiliar sentences may require clarification. The local model prompt includes compact Persian colloquial-language and context-resolution guidance; this improves how a compatible small model is instructed, but it does not copy Gemma model weights or give a small model Gemma-level intelligence. No general-purpose language model is bundled in the APK.

## Consent-based preference memory and voice conversation

The app keeps short conversation history locally for continuity, and separately offers an opt-in **preference memory** that is off by default. The user must enable it and explicitly say phrases such as «یادت باشه ...» before a preference is stored. Saved preferences remain in app-private storage, are included only in local model context, and can be cleared separately from conversation history. No preference or conversation is uploaded by this app.

An optional turn-taking voice conversation mode can be started and stopped from the assistant screen. When enabled, the app listens after its spoken reply while the assistant screen remains in the foreground. It stops listening when the activity is no longer visible. This is not an always-on background microphone or wake-word service.

For unfamiliar Persian sentences, the optional local model receives only a short recent local conversation context and returns a constrained intent classification. Model-inferred actions require an explicit confirmation dialog and must pass target/operation compatibility checks before reaching the fixed Android action router.

### Floating assistant lifecycle

The floating bubble is enabled by default on first launch. The app requests the Android "display over other apps" permission; after the user grants it, a foreground service owns the bubble independently of the assistant Activity. Dismissing the app from Recents does not intentionally stop this service, and the bubble position is saved locally and restored when Android recreates the service. The user can explicitly turn the bubble off in the assistant screen. Android force-stop, battery-management policies, revoked overlay permission, and system/security screens can still prevent or hide overlays; the app does not bypass those Android controls.

## Voice, natural-language, and communication improvements

- Persian command matching includes common colloquial call and message phrases, Persian/Arabic digit normalization, and explicit phone-number parsing.
- A command that names a contact (for example, «به علی زنگ بزن» or «به علی پیام بده») requests the Android `READ_CONTACTS` runtime permission. If granted, the bubble searches matching local phone records only when that command is issued. One unique number opens the system dialer or SMS composer; multiple matches are not guessed. The permission can be denied or revoked in Android settings.
- Calls open `ACTION_DIAL`; the user must press the call button in the dialer. SMS opens the system messaging composer; a clearly spoken message body may be prefilled, but the app never sends it.
- The optional LiteRT-LM classifier is still user-supplied and runs locally. Its classification now preserves the original spoken phrase so phone numbers and other command details are not discarded. Model output is routed through the same allowlisted handlers and confirmation flow as deterministic commands.
- Continuous on-device speech recognition retries after temporary no-match and timeout errors. If an offline Persian TTS voice is unavailable, the app does not silently switch to a network voice.
- The floating bubble stores its position and clamps it to the current screen bounds when recreated. Drag behavior, reboot restoration, and persistence across display sizes and OEM power-management settings still require physical-device testing.

Android restricts direct changes to some system toggles. For those controls, the assistant opens the relevant system settings panel rather than bypassing Android permissions or security restrictions. The app cannot directly enable/disable every protected setting. No physical-device test has yet verified the listed flows, contact-picker behavior, offline Persian recognition/TTS availability, overlay persistence, or model quality.
