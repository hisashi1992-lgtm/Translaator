# Translaator · 一键中文

Android 11+ screen translation MVP. [Figma design](https://www.figma.com/design/wUBC91HB1p3xM0POqwhNNL).

## Install and use
Build with JDK 17, Gradle 8.9 and Android SDK 35: `gradle :app:assembleDebug`. GitHub Actions also uploads a debug APK artifact after tests.
Open the app, download common offline language models (Wi-Fi recommended), then explicitly enable the accessibility service in Android Settings. For sideloaded apps, Android may require allowing restricted settings in App info. Drag the floating 译 button to a comfortable position. Tap it and choose 中文 or English. Tap 原文 to clear. Scrolling or switching windows clears stale results. Disable the accessibility service to stop the floating button.

## Architecture
- User-triggered screenshot via AccessibilityService (Android 11+); no continuous screenshots or automatic interactions.
- Bundled ML Kit Chinese/Latin text recognition; ML Kit language identification and on-device translation. Models download on first use. No cloud translation, API key or paid server.
- Heuristic Manglish normalization, Han/Latin segmentation and language identification. The dictionary is intentionally small; mixed-language syntax is best-effort, not a generative AI engine.
- Non-touchable translation overlay plus separately touchable floating controls. Secure screenshot restrictions are respected; password nodes and locked screens are excluded. Screenshot bitmaps remain in memory and are discarded. No app-side screenshot/text storage or upload.
- OCR boxes are approximate; text can overlap for long translations. Chinese/Latin OCR does not cover every script. Some apps, keyboards and secure windows cannot be captured. Service survival is subject to Android/OEM policies.

## Test checklist
Run unit tests; on a physical device verify permissions, screenshot capture, model downloads and offline mode, WhatsApp mixed text, Chinese/English options, drag, scrolling, orientation, secure screens and disable behavior. Never use machine translation as the sole basis for medical, financial or legal decisions.
