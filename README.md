# Translaator · 一键中文 v0.3.0

Android 11+ screen translation. [Figma design](https://www.figma.com/design/wUBC91HB1p3xM0POqwhNNL).

## Use
1. Install the APK from a trusted distribution channel and keep Play Protect enabled.
2. Open the app and download common offline models (Wi-Fi recommended). For better Malaysian mixed-language translation, optionally obtain a Gemini key from https://aistudio.google.com/apikey and save it in the app.
3. Allow display over other apps, then tap 开始屏幕翻译. Approve Android's screen-sharing dialog for the full display.
4. Drag the floating 译 button, tap and choose 中文 or English.
5. Read translated preview; tap anywhere on it or 原文 to dismiss before interacting with the app. Preview expires after 30 seconds.
6. Stop using the persistent foreground service notification or Android screen-sharing controls. Locking the screen or changing orientation ends the session; restart with consent if necessary.

## Architecture
- Android MediaProjection with explicit user consent and foreground service. No AccessibilityService or accessibility binding permission. Virtual display output is attached only for a user-requested frame, then detached. Screenshots are not uploaded or persisted. With a user-supplied Gemini API key, OCR text is sent to Gemini in one request per screen for contextual translation. Without a key or on API failure, on-device translation is used.
- Bundled ML Kit Chinese/Latin OCR, language identification, on-device translation, Manglish dictionary and Han/Latin segmentation. Model downloads require Internet; translation can work offline after download. Offline mode requires no API key. Optional Gemini 3.5 Flash-Lite smart mode uses your own API key; provider quotas and billing apply. Add the key in the app settings; it is never committed to the repository.
- Protected Android windows are excluded by system capture restrictions; overlays may also be hidden by apps. Avoid translating passwords, payments, or sensitive personal data.
- Android can end screen-sharing sessions; the bubble is not guaranteed to remain active after lock or restart. New consent is required for each new session. No automatic startup or security circumvention.
- OCR bounding boxes and translations are approximate. Device tests required: full-display consent, model downloads, screen capture, both languages, locked/secure screens, overlay dismissal and stopping sharing. No guarantee of installation approval by Play Protect.

## Build
JDK 17, Gradle 8.9, SDK 35. GitHub Actions runs unit tests and uploads debug APK.

## Optional OpenAI GPT
See [gateway setup](gateway/README.md). Configure the private HTTPS gateway URL and token in the Android app to opt in to paid OpenAI translation. GPT falls back to configured Gemini, then offline. No OpenAI key is embedded in Android. A gateway is not deployed automatically.

## Personal APK (preconfigured Gemini)
Set the repository Actions secret GEMINI_API_KEY. A main-branch push or manual main workflow builds the usual key-free demo and, if the secret is set, a separate personal APK encrypted with 7-Zip AES-256 (including archive headers). Download the translaator-personal-encrypted artifact, unzip the outer GitHub ZIP, and extract translaator-personal.7z using your Gemini API key as the password. Install the resulting APK privately. No key entry is required on the phone. The key can be extracted from the APK itself, so do not distribute the decrypted APK. Keep the key restricted to Gemini API and monitor quota. The workflow never uploads the raw key-bearing APK.

The personal build normalizes common copied-key wrappers and masks the normalized key. The archive password is the actual normalized API key (without quotes, prefixes or whitespace). A credential preflight reports only HTTP status; a failed preflight means cloud translation still needs verification.

Both legacy Google API keys and newer Gemini Auth keys (AQ. prefix) are accepted. A dot in a new Auth key is normal. The Google API preflight, not the prefix, determines whether authentication succeeds.
