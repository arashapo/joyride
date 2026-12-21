# Changelog

## Audited assistant build — 2026-12-21

- Distinguish a requested OFF state (for example, «بلوتوث روشن نباشه» or «نمی‌خوام بلوتوث روشن باشه») from a prohibition (for example, «بلوتوث روشن نشه» or «بلوتوث رو روشن نکن») across Wi-Fi, Bluetooth, airplane mode, location, battery saving, hotspot and speakerphone.
- Keep one-shot sessions alive while a call, SMS, external-share confirmation or multi-step plan is pending, even when the floating bubble is disabled.
- Filter and purge legacy sensitive conversation turns and saved preferences before they can enter local model context, including colloquial call/message requests classified by the optional model.
- Remove a redundant no-op service lifecycle override; retain public helper methods covered by the test suite.

## 0.1.25

- Switch ChatGPT accounts or workspaces from the **•••** menu. Joyride now sends
  the selected workspace ID when starting a Skydive session, if available.

- Show an English Galaxy walkthrough only in the existing help video area after returning
  from Accessibility with the service off. Keep Joy and the app icons on the introduction
  and retry screens. Allow a direct return to Accessibility if no restriction warning appeared.
- Label debug builds **Joyride Dev** and their accessibility service **Joyride Controls (Dev)**.
- Match the Galaxy menu icons, adjacent rows and spacing to Android 13–17 examples.
  Scroll to Installed apps and center the animated highlight on each target.
