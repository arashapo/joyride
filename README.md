# همراه فارسی

A Persian-first, local Android voice assistant.

## What is included

- Persian speech recognition through Android's on-device recognition API only. No online recognition fallback.
- Offline Persian text-to-speech only. No network voice fallback.
- Local Persian phrase matching and command routing.
- Opens Android settings (including Wi-Fi and mobile-data settings), camera, clock, installed music apps, local audio picker, maps, web search, installed apps, dialer, messaging composer, calendar, contacts, document picker and timer setup. Calls and messages are never sent automatically; the user reviews and confirms them in the target app.
- Media volume increase/decrease and explicit percentage setting; screen brightness can be increased/decreased or set to a percentage after the user grants Android's special Modify System Settings permission. Percentage requests accept Persian digits and common spoken Persian numbers.
- Persian command parsing recognizes common desired-state forms such as «نمیخوام خاموش بشه» separately from refusal forms such as «خاموش نکن».
- Spoken timers accept compound numbers (for example, «بیست و پنج دقیقه»); alarm parsing accepts half-hour times (for example, «هفت و نیم»), converts explicit morning/noon/afternoon/evening/night periods correctly, rejects conflicting period words, and asks for clarification when AM/PM is ambiguous.
- The floating assistant orb is enabled by default on first launch and requests Android overlay permission. Tapping it opens the assistant and starts a voice request. The user can disable it in the app. Its saved position is clamped to the visible display after configuration changes; if Android blocks foreground-service startup, the app reports the failure instead of claiming the bubble is active.
- Explicitly sequenced multi-step commands can be split into up to twenty supported steps, including punctuation before «سپس» or «بعدش». Each step requires a separate user tap before it runs, and a visible cancel control can stop the remaining steps.
- Short Persian follow-ups such as «همون رو خاموش کن» can refer to the most recent supported device target from the local conversation history. Unsupported operations on that target are rejected instead of guessed.
- Conditional requests using «اگر»، «در صورتی که»، «به شرطی که» or «وگرنه» are explicitly rejected for clarification until safe conditional branching is implemented; the app does not silently execute only one branch.
- A request such as «متن "سلام خوبی" را برای علی ارسال کن» asks which channel to use before searching contacts. After the user chooses SMS, the app searches local contacts; if several people match the name, it lists their names and numbers and waits for one explicit spoken selection (such as «دومی»). It never sends to every matching contact.
- After a screen has been read, a follow-up such as «همین متن را برای علی پیامک کن» can select a contact and prepare the exact captured text in the default SMS app. The assistant shows the recipient and message for explicit confirmation first. After confirmation, it attempts to tap Send only in the system's default SMS app and only when both the exact message text and destination number are visible; if either cannot be verified or the app blocks accessibility interaction, the message remains ready for the user to send manually. The temporary send authorization expires after 30 seconds.\n- A user-invoked screen reader can read visible text from the underlying app/page (for example a browser page or chat) when the user says «صفحه فعلی رو بخون». It requires the user to enable the app's Android Accessibility Service. The service reads only on that explicit request, skips password and editable fields, does not retain or transmit extracted text, and is limited by what the foreground app exposes through Android accessibility nodes.\n- The microphone permission is requested only when the user starts voice input (or taps the explicitly enabled orb). The microphone is not kept open in the background. Android restricts background microphone access; this is not an always-listening wake-word engine.

## Sign-in and privacy

The app has no account system and does not contain ChatGPT/OpenAI sign-in code, login screens, authentication services, browser authentication, or account credentials. Launching the app opens the Persian assistant directly. No account login is required.

The language model is not bundled in the APK. The primary Persian model is Qwen3.5-0.8B Persian Agent, full-parameter fine-tuned on about 38,000 examples for Persian conversation and instruction following. Its Q4_K_M GGUF file is about 533 MB and is loaded locally through the CPU-only llama.cpp Android runtime; the app import limit is 600 MB. The model weights are separate from the APK. A legacy LiteRT-LM .litertlm import path remains available, but the Persian GGUF model takes priority when installed. The model is Apache-2.0 according to its model card; model quality, latency and memory use have not yet been validated on the target Samsung A73.

The app requests Android's Internet permission only for a user-confirmed first-time download of the public Persian model (about 533 MB). Downloading is never automatic. After the model is installed, language-model inference and conversation remain on-device; the app does not upload transcripts, prompts, contacts or conversation history. An explicit web-search command opens the user's external browser with a search URL. Speech recognition and speech output remain on-device. No paid API or subscription is required.

## Android limitations

Android protects certain system actions. For those commands, this app opens the official Android settings screen instead of bypassing system permissions. Offline speech recognition requires an installed on-device Persian language model; offline speech output requires an installed offline Persian TTS voice. If these are unavailable, the app reports that limitation rather than using an online service.

## Build

Requirements: JDK 21, Android SDK 36, Android Build Tools 36.0.0.

```sh
./gradlew assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

MIT License. Original Joyride project by fun.inc; this branch contains the standalone Persian assistant.


## Persian-first on-device language model

The primary model target is **Qwen3.5-0.8B Persian Agent** (Apache-2.0), a Persian-first model fine-tuned across about 38,000 examples. The smallest published GGUF quantization is **Q4_K_M, about 533 MB**, with a stated minimum RAM estimate of about 1 GB. The project imports this model separately from the APK and runs it locally through the CPU/NEON llama.cpp Android runtime. The app's import ceiling is 600,000,000 bytes. The model is not bundled in the APK. It can be imported from a local file or downloaded once after the user explicitly confirms the 533 MB download.

Model page: https://huggingface.co/MohammadBeigi/Qwen3.5-0.8B-Persian-Agent
GGUF files: https://huggingface.co/MohammadBeigi/Qwen3.5-0.8B-Persian-Agent-GGUF

The GGUF runtime is a separate MIT-licensed Android library (dev.ffmpegkit-maintained:llama-android). It uses the CPU path only; no paid API, cloud inference, subscription, GPU entitlement or network access is required during inference. The model itself is separate from the app package. Importing a .gguf file selects the Persian-first runtime; legacy .litertlm files remain supported as a compatibility path.

The model card reports full-parameter fine-tuning and a lower Persian held-out perplexity than its base model. These are publisher-reported measurements, not independent validation by this project. The exact model has not yet been benchmarked on the Samsung A73, so response speed, thermal behavior, and peak RAM remain unverified.

## Conversation memory controls

Recent conversation history is stored only in the app's private local preferences and is limited to 16 turns. The assistant screen includes a **پاک کردن حافظه گفتگو** action with a confirmation step. Clearing it removes the conversation history and any pending multi-step plan; it does not remove the separately imported local language model.


The floating shortcut is enabled by default on first launch and requires Android overlay permission. The service checks the saved preference before restarting, so a disabled shortcut is not automatically revived by Android service restart behavior.

## Persian language understanding

Voice transcripts pass through Persian script normalization, colloquial morphology handling, phrase/intent extraction and contextual model interpretation. The deterministic layer recognizes common commands and protects actions; when it cannot classify an unfamiliar utterance, the Persian-first GGUF model is asked to interpret the whole sentence and recent local dialogue. The model returns a constrained JSON intent, not executable code. The action router still checks the target/operation allowlist and asks for confirmation before model-inferred actions. The aim is to understand Persian standard and colloquial speech, word attachment, pronouns, negation, indirect/polite requests, corrections and multi-part requests; this is a development target, not a claim of perfect understanding.

If the Persian GGUF model is not installed, an imported legacy LiteRT-LM model may act as a **semantic classifier only**. The Qwen3.5 GGUF runtime has priority whenever it is loaded. Each model's JSON response is parsed into strict enums and a confidence threshold; unknown targets, low-confidence results, and arbitrary model-generated commands are rejected. A model cannot supply Android intents, package names, URLs, code, or executable instructions. Every accepted intent still goes through the app's fixed allowlisted Android handlers.

Without a compatible local model loaded, the built-in Persian grammar still handles the supported phrase patterns, but open-ended or unfamiliar sentences may require clarification. The local model prompt includes compact Persian colloquial-language and context-resolution guidance. Prompt instructions do not replace model training and cannot guarantee perfect understanding. Qwen3.5 weights are imported separately; no language-model weights are bundled in the APK.

## Consent-based preference memory and voice conversation

The app keeps short conversation history locally for continuity, and separately offers an opt-in **preference memory** that is off by default. The user must enable it and explicitly say phrases such as «یادت باشه ...» before a preference is stored. Saved preferences remain in app-private storage, are included only in local model context, and can be cleared separately from conversation history. No preference or conversation is uploaded by this app.

An optional turn-taking voice conversation mode can be started and stopped from the assistant screen. When enabled, the app listens after its spoken reply while the assistant screen remains in the foreground. It stops listening when the activity is no longer visible. This is not an always-on background microphone or wake-word service.

For unfamiliar Persian sentences, the optional local model receives only a short recent local conversation context and returns a constrained intent classification. Model-inferred actions require an explicit confirmation dialog and must pass target/operation compatibility checks before reaching the fixed Android action router.

### Floating assistant lifecycle

The floating bubble is enabled by default on first launch. The app requests the Android "display over other apps" permission; after the user grants it, a foreground service owns the bubble independently of the assistant Activity. Dismissing the app from Recents does not intentionally stop this service, and the bubble position is saved locally and restored when Android recreates the service. The user can explicitly turn the bubble off in the assistant screen. Android force-stop, reboot before a boot-resume feature is configured, battery-management policies, and system/security screens can still prevent or hide overlays; the app does not bypass those Android controls.

## Voice, natural-language, and communication improvements

- Persian command matching includes common colloquial call and message phrases, Persian/Arabic digit normalization, and explicit phone-number parsing.
- Calling a contact uses Android's contact picker without requesting broad contacts access. A call number is shown for confirmation and opened in the system dialer; the app does not place calls itself.
- SMS opens the system messaging composer. Text is prefilled only when the user explicitly marks it (for example, `متن پیام: ...`); the user reviews and sends it.
- The Persian-first GGUF model is user-supplied and runs locally on CPU through llama.cpp. Its classification preserves the original spoken phrase so phone numbers and other command details are not discarded. Model output is routed through the same allowlisted handlers and confirmation flow as deterministic commands. The legacy LiteRT-LM classifier remains a compatibility fallback.
- Continuous on-device speech recognition retries after temporary no-match and timeout errors. If an offline Persian TTS voice is unavailable, the app does not silently switch to a network voice.
- The floating bubble stores its position and clamps it to the current screen bounds when recreated. Drag behavior and restoration still require physical-device testing across rotations, display sizes, and OEM power-management settings.

Android restricts direct changes to some system toggles. For those controls, the assistant opens the relevant system settings panel rather than bypassing Android permissions or security restrictions. The app cannot directly enable/disable every protected setting. No physical-device test has yet verified the listed flows, contact-picker behavior, offline Persian recognition/TTS availability, overlay persistence, or model quality.
