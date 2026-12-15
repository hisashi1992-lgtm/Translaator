# Translaator · 一键中文

Native Android screen translation into Simplified Chinese for Android 11+. [Figma V4.1 design](https://www.figma.com/design/wUBC91HB1p3xM0POqwhNNL/?node-id=39-456).

## How to use

1. Install a trusted APK and keep Play Protect enabled.
2. Open the app, optionally download common offline models in **翻译服务设置** (Wi-Fi recommended), and tap **开启悬浮按钮**. Grant the Android overlay permission if requested. This does not start screen sharing.
3. Drag the gray floating **OFF** button to a convenient position. Tap it to request Android's screen capture consent. Canceling consent returns to OFF.
4. Approve full-display sharing. The bubble changes to amber **翻译**, and the first action menu offers **翻译 / 停止共享**. Approval alone does not capture or translate anything. Choose 翻译 to capture one requested frame, detach the image surface, and retain the authorized MediaProjection session. OCR and translation produce Simplified Chinese. Choose 停止共享 to return to OFF without translating. Closing the menu leaves sharing active.
5. Tap **原文** or the translated preview to restore the original screen without ending sharing. The preview also expires after 30 seconds. The amber **共享中** bubble remains.
6. Tap **共享中** to open **继续翻译 / 停止共享**. Continue captures another frame in the same authorized session; stop releases the projection and returns the bubble to gray **OFF** standby. Long press also opens the menu. The target language is fixed to Simplified Chinese; no language selection is needed. To exit the floating service itself, use **退出悬浮服务** in the main app.

## Repository structure

- `app/` — Native Java Android application, resources, ML Kit OCR, translation, tests.
- `gateway/` — Optional self-hosted HTTPS translation gateway for the OpenAI API.
- `.github/workflows/android.yml` — Android unit tests, APK packaging, optional encrypted personal APK, and latest-demo-artifact cleanup.
- `.github/delivery-cert.pem` — Public certificate used for encrypted personal APK delivery.
- Root Gradle files — Project and dependency configuration.

## Architecture and privacy

The floating overlay service and MediaProjection session have separate lifetimes. Each new sharing session requires explicit Android consent. During an active session only requested frames are read; the capture surface is detached between requests. The Android sharing indicator remains visible until the session ends. Screenshots are processed in memory; the app does not upload or persist them. No AccessibilityService is used.

ML Kit provides Chinese/Latin OCR, language identification and downloadable on-device translation models, with Manglish dictionary support. English and Malay remain supported source languages; the app no longer offers an English translation target. Offline Traditional-to-Simplified normalization uses Android ICU when the transform is available. Offline translation works once the required models are downloaded.

Optional cloud translation sends recognized text (not screenshots) to a configured GPT gateway or Gemini. GPT falls back to Gemini, then on-device translation. Provider quotas and API charges may apply. See [gateway setup](gateway/README.md); ChatGPT Plus does not include API credit. Keep API keys server-side whenever possible.

Protected windows may be excluded by Android capture restrictions and may hide overlays. Do not translate passwords, payment screens or sensitive information. The app cannot guarantee detection of every sensitive screen. Locking the device or changing screen dimensions cancels the current capture/preview. Android may terminate the service; no automatic startup or security bypass is provided.

## Build when ready

Requirements: JDK 17, Gradle 8.9, Android SDK 35.

Run locally:
```sh
gradle :app:testDebugUnitTest :app:assembleDebug
```

Or open GitHub Actions → **Android demo APK** → **Run workflow**, select `main`. The existing workflow also runs on qualifying main pushes and pull requests. The demo APK contains no embedded Gemini key.

The current UI and on-demand capture changes require a successful compilation and real-device testing before release. Check overlay permission, capture consent and denial, first post-consent choice (no automatic capture), stop without translating, single-frame surface detachment, repeated capture within one session, original restoration without stopping sharing, explicit and system stop-sharing behavior, automatic source detection, Chinese-only output, OCR, offline models, orientation changes, lock/secure windows and original-text restoration.

## Codemagic (manual APK builds)

Connect this repository in Codemagic as a native Android application and select the `main` branch. The root `codemagic.yaml` uses Java 17, Gradle 8.9 and Android SDK 35. No automatic builds or store publishing are configured.

Select **Translaator - Personal APK**. Keep the existing application environment variable group `translaator_secrets` with `GEMINI_API_KEY` marked Secret. The workflow checks the key format and Gemini API access before installing build tools; it never prints the key.

After a successful build, download `translaator-personal.apk` (or extract it from the Codemagic artifacts ZIP) and install it directly. No CMS or decryption key is required. This APK embeds your Gemini key: keep the artifact private, never share its download link, and never upload the APK to a public repository or distribute it. An embedded key can be extracted even from a debug APK. For distributed apps use a server-side gateway or enter a key locally instead.

The workflow builds a debug-signed APK for personal testing, not Play Store release. If the signing key differs from a prior APK, Android may reject an in-place update; preserve settings or files before uninstalling. Codemagic does not inherit GitHub Actions secrets automatically.

## Optional personal APK

If the repository Actions secret `GEMINI_API_KEY` is configured, the main workflow can build a separate personal APK and encrypt it to the delivery certificate. Only the encrypted package is uploaded; decrypt it with the corresponding private key outside GitHub. Do not distribute the decrypted APK: embedded credentials are extractable. Use restricted keys and monitor quota.

The workflow accepts both legacy and newer Gemini Auth keys, masks credentials and reports only credential-preflight status. Never commit credentials or the private decryption key.
