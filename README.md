# همراه فارسی

A Persian-first, local Android voice assistant.

## What is included

- Offline Persian speech recognition through the Sherpa-ONNX runtime. The compact Persian ASR model is downloaded once, stored privately, and then used offline; no online speech-recognition fallback is used.
- Offline Persian text-to-speech only. No network voice fallback.
- Local Persian phrase matching and command routing.
- Opens the email app or prepares an email draft when an explicit recipient address is supplied. WhatsApp and Telegram commands prepare a text-only share handoff after spoken confirmation; the user selects the recipient and performs the final send inside that app. Joyride does not silently send third-party messages or claim that a share sheet is a completed send.
- Executes supported phone calls after the one-time CALL_PHONE permission, resolves contact numbers only with READ_CONTACTS, and sends SMS only after an explicit spoken confirmation. For a spoken command that explicitly includes a post-call keypad sequence, it attempts to open the in-call keypad and send DTMF only after the in-call UI exposes a recognizable active-call marker and accessible keypad controls; otherwise it tells the user to enter the digits manually. SMS sent/delivery callbacks report the network result; carrier delivery reports are not guaranteed. It also reads visible screen text, opens web search, plays a chosen local audio file, controls supported media sessions, and opens settings, camera, maps, calendar, contacts, files and timers.
- Media volume controls; direct brightness changes only after the user grants Android's special Modify System Settings permission.
- The floating assistant orb is enabled by default on first launch and requests Android overlay permission. Its foreground service owns the bubble independently of the Activity. Tapping the bubble starts on-device listening directly without opening or bringing the main assistant Activity to the foreground. The user can disable it in the app. When the bubble is disabled, one-shot sessions started from the main screen keep pending call/SMS/share confirmations and multi-step plans alive until the user completes or cancels them, or the 60-second safety timeout expires; tap the main microphone again to answer a follow-up.
- Explicitly sequenced multi-step commands can be split into up to twenty supported steps. Every step must be recognized before the plan is accepted; if any step is unsupported, ambiguous, negated, a phone call, or an SMS, the whole sequence is rejected and no earlier step is run. Each accepted step is confirmed by voice before continuing; SMS retains its separate send confirmation. Pending model confirmations, SMS confirmations, and multi-step continuations expire after 60 seconds. Manually stopping listening cancels pending confirmations and plans. With opt-in continuous listening enabled, confirmations do not require another tap.
- Continuous listening is optional. After the user enables it and starts the bubble once, the foreground service re-arms offline recognition after each reply until the user says «شنیدن پیوسته رو خاموش کن». Android still requires a user-initiated start and may prevent microphone restart after force-stop/reboot; this is not a system wake-word integration.

## Sign-in and privacy

The app has no account system and does not contain ChatGPT/OpenAI sign-in code, login screens, authentication services, browser authentication, or account credentials. Launching the app opens the Persian assistant directly. No account login is required.

The optional model is not bundled. A compatible model file must be supplied by the user; model loading and Persian quality have not been validated against a specific model/device combination. The compact first candidate is Gemma 3 270M IT in LiteRT-LM format (instruction-tuned, multilingual, CPU path). The app's Persian-first prompts use it only as a constrained semantic fallback; it is not a Persian-only model and its quality for colloquial Persian must be measured on the target phone. The official model page is https://huggingface.co/litert-community/gemma-3-270m-it. Access to that model is gated by the publisher's terms and may require a Hugging Face account/acceptance; this is external to the app. The app itself has no sign-in. Only import a .litertlm file no larger than 500 MB.

The app uses Internet access for the one-time Persian ASR model download and for no cloud inference. Explicit web-search commands open the external browser; the browser performs the search. After the model download, speech recognition, phrase matching, intent routing, Gemma inference and speech output run locally. No paid API or subscription is required.

## Android limitations

Android protects sensitive actions. The user must grant runtime/special permissions once for microphone, contacts, direct calls, SMS, overlay and Modify System Settings. Reading screen content, reading browser search results, toggling protected settings and speakerphone routing require the user to enable the app's Accessibility service. The in-app permissions screen explains why it is needed, opens the service-specific Accessibility details page when Android supports it (otherwise the general Accessibility settings page), and checks the enabled-service list again when the user returns. Android does not let the app grant this permission on the user's behalf. Controlling another music app requires Notification Listener access; otherwise the user can select one audio file once through the system document picker for local playback. These are Android security requirements and cannot be silently granted by the app. Some OEM settings pages and in-call layouts may not expose a compatible accessible switch; in that case the app reports that the change was not verified.

## Build

Requirements: JDK 21, Android SDK 36, Android Build Tools 36.0.0.

```sh
./gradlew assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

MIT License. Original Joyride project by fun.inc; this branch contains the standalone Persian assistant.


## Optional on-device language model

A compatible `.litertlm` language model can be imported from the assistant screen with **انتخاب مدل هوش مصنوعی آفلاین**. The model is copied to app-private storage and loaded locally with the LiteRT-LM Android runtime (`com.google.ai.edge.litertlm:litertlm-android:0.16.1`) on the CPU. It is not bundled in the APK and is not downloaded automatically. For the downloaded Gemma 3 270M IT Q8 file (`gemma3-270m-it-q8.litertlm`), open the Android file picker from that button, choose the file in Downloads, and wait for the app to initialize it; a successful import is reported by the app. Do not try to execute the `.litertlm` file in Termux: it is model data, not an executable. After the first import, the app attempts to load the saved model on later launches. Imports are limited to 500 MB; choose a genuinely compact, quantized model compatible with LiteRT-LM. The first compact candidate is **Gemma 3 270M IT** from the official LiteRT Community page linked above. It is instruction-tuned and multilingual, not Persian-only; the app instructs it to prioritize Persian and uses it as a constrained semantic classifier. The exact `.litertlm` artifact size and performance must be checked before import. The model page is gated and may require accepting Gemma terms and a Hugging Face account. This is an external model-download requirement, not an account inside the app. The model remains a separate optional file, so it does not increase the APK download size. The project does not bundle multi-gigabyte weights. No API key, subscription, or cloud inference is used.

The local language model answers general questions and uses recent local conversation context. Android actions still use a conservative on-device command allowlist; model-generated text is never executed as a device command. Late model callbacks are ignored after the owning Activity or foreground service is destroyed. A compatible model file is a separate user-provided requirement.


## Conversation memory controls

Recent conversation history is stored only in the app's private local preferences and is limited to 16 turns. Direct phone, SMS, email, credentials and financial secrets are excluded; older history and saved preferences are re-filtered and sensitive legacy entries are purged before they can enter local model context. The assistant screen includes a **پاک کردن حافظه گفتگو** action with a confirmation step. Clearing it removes the conversation history and any pending multi-step plan; it does not remove the separately imported local language model.


The floating shortcut is enabled by default on first launch and requires Android overlay permission. The service checks the saved preference before restarting, so a disabled shortcut is not automatically revived by Android service restart behavior. When enabled and overlay permission is still granted, a boot receiver requests restoration of the bubble after device startup and app replacement; microphone access is not started by the receiver and still requires an explicit bubble tap. Android force-stop, OEM battery policies, and revoked overlay permission can prevent automatic restoration.

## Persian language understanding

Voice transcripts pass through Persian text normalization and a structured intent layer before the Android action router. The intent layer extracts a supported target (for example Wi-Fi, Bluetooth, location, brightness, volume, camera, music, maps, alarms, phone, messages, calendar, contacts, files or timers), an operation (enable/disable/open/increase/decrease), and a request kind (action/question/search/negation/ambiguity). It recognizes common colloquial forms such as «نت رو قطع کن», «اینترنت بی‌سیم رو وصل کن», and polite requests such as «میشه ... رو خاموش کنی؟».

If deterministic understanding cannot classify a sentence, an optional installed LiteRT-LM model may act as a **semantic classifier only**. Its JSON response is parsed into strict enums and a confidence threshold; unknown targets, low-confidence results, and arbitrary model-generated commands are rejected. The model cannot supply Android intents, package names, URLs, code, or executable instructions. Every accepted intent still goes through the app's fixed allowlisted Android handlers.

Without a compatible local model loaded, the built-in Persian grammar still handles the supported phrase patterns, but open-ended or unfamiliar sentences may require clarification. The local model prompt includes compact Persian colloquial-language and context-resolution guidance; this improves how a compatible small model is instructed, but it does not copy Gemma model weights or give a small model Gemma-level intelligence. No general-purpose language model is bundled in the APK.

## Consent-based preference memory and voice conversation

The app keeps short conversation history locally for continuity, and separately offers an opt-in **preference memory** that is off by default. The user must enable it and explicitly say phrases such as «یادت باشه ...» before a preference is stored. Saved preferences remain in app-private storage, are included only in local model context, and can be cleared separately from conversation history. No preference or conversation is uploaded by this app.

An optional background continuous-listening mode can be enabled from the permissions page. After the user enables the mode and grants microphone access, the foreground service starts listening from the permissions screen and listens again after replies, including while another app is open. Say «شنیدن پیوسته رو خاموش کن» to stop it. The microphone remains active as a foreground-service capability while this mode is enabled; Android's microphone indicator and permission controls remain in force. It cannot auto-start microphone capture after a reboot or force-stop.

For unfamiliar Persian sentences, the optional local model receives only a short recent local conversation context and returns a constrained intent classification. Model-inferred actions require an explicit spoken confirmation and must pass target/operation compatibility checks before reaching the fixed Android action router.

### Floating assistant lifecycle

The floating bubble is enabled by default on first launch. The app requests the Android "display over other apps" permission; after the user grants it, a foreground service owns the bubble independently of the assistant Activity. Dismissing the app from Recents does not intentionally stop this service, and the bubble position is saved locally and restored when Android recreates the service. The user can explicitly turn the bubble off in the assistant screen. Android force-stop, battery-management policies, revoked overlay permission, and system/security screens can still prevent or hide overlays; the app does not bypass those Android controls.

## Voice, natural-language, and communication improvements

- Persian command matching includes common colloquial call and message phrases, Persian/Arabic digit normalization, and explicit phone-number parsing.
- A command that names a contact (for example, «به علی زنگ بزن» or «به علی پیام بده») requests the Android `READ_CONTACTS` runtime permission. If granted, the bubble searches matching local phone records only when that command is issued. A unique number can be called directly or receive a prepared SMS; multiple matches are not guessed. SMS requires an explicit spoken confirmation before transmission. The permission can be denied or revoked in Android settings.
- Calls use TelecomManager after the user grants CALL_PHONE; contact-based calls also need READ_CONTACTS. SMS is prepared from the spoken recipient/body and is sent only after the user says «بله». SmsManager sent and optional delivery callbacks are surfaced as notifications. A successful send callback means the carrier accepted the message, not necessarily that the recipient received it.
- The optional LiteRT-LM classifier is still user-supplied and runs locally. Its classification now preserves the original spoken phrase so phone numbers and other command details are not discarded. Model output is routed through the same allowlisted handlers and confirmation flow as deterministic commands.
- Continuous on-device speech recognition retries after temporary no-match and timeout errors. If an offline Persian TTS voice is unavailable, the app does not silently switch to a network voice.
- The floating bubble stores its position and clamps it to the current screen bounds when recreated. Drag behavior, reboot restoration, and persistence across display sizes and OEM power-management settings still require physical-device testing.

Protected Wi-Fi, Bluetooth, location, airplane-mode and hotspot controls are attempted through the official settings UI using the explicitly enabled Accessibility service; success is reported only when the target switch state is observed. Speakerphone is attempted only against a matching checkable control in a recognized in-call UI. Android/OEM versions may use inaccessible or differently labelled controls, so these actions still require real-device verification. CI unit tests pass, but no physical-device test has yet verified call placement, SMS carrier callbacks, speakerphone, music playback, search-result reading, continuous microphone re-arming, overlay persistence, or Gemma quality.

### Focus-safe accessibility actions

Automatic settings toggles and post-call keypad entry only inspect the currently focused Android accessibility window. Background Settings or Phone windows are ignored, preventing stale hidden screens from receiving clicks. If the intended screen is not focused or its controls cannot be identified, the action remains unconfirmed and the assistant reports that it could not complete it rather than interacting with another window.
