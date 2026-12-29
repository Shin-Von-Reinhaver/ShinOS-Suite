# ShinOS

ShinOS combines the ShinLaunch home experience, ShinKey keyboard, ShinTools, ShinFile Manager, and ShinManager workspace in **one installable Android APK**.

## Unified app
- Home/launcher: home pages, app drawer, widgets, gestures, search, dashboard, backup and settings.
- Keyboard: Android IME service, language dictionaries, suggestions, clipboard, shortcuts, voice input and preferences.
- ShinTools: native offline percentage calculator, text statistics, secure password generation, JSON formatter/validator, and Base64 tools, opened from **Settings → ShinTools**.
- ToolsWeb: bundled local suite of 8 tool pages (about 150 tools across PDF, image, video, audio, QR, text, utility, and developer categories), opened from **Settings → ToolsWeb**. Photo and PDF OCR use the bundled ML Kit Latin model for Indonesian and English text recognition offline; no API key or first-run model download is required.
- Shizuku helper: optional connection and permission status panel in ShinTools. It supports Shizuku/Sui discovery and permission requests only; no privileged command or system mutation is run by this panel.
- ShinFile Manager: SAF folder picker and persistent folder access without requesting broad all-files permission.
- ShinManager: embedded advanced file workspace, opened from **Settings → ShinManager**, with SAF-first file browsing, tabs/dual-pane navigation, file operations, trash, ZIP tools, text/hex/PDF/image viewers, storage analysis, app inspection, APK export, and offline single-APK cloning with a local signing key. Split APK/App Bundle cloning and broader APK editing remain unsupported/planned.
- One package: `id.shinlaunch`. Set ShinOS as the Android Home app and enable ShinOS Keyboard in Android keyboard settings.

Keyboard preferences are reachable from **Settings → Keyboard ShinKey**. Android still requires the user to explicitly enable/select an input method in system settings.

## Build
JDK 17, from `apps/ShinLaunch`:
```bash
./gradlew :app:testDebugUnitTest :shinmanager:testDebugUnitTest :app:assembleDebug
```
APK: `apps/ShinLaunch/app/build/outputs/apk/debug/app-debug.apk`.

## Storage access notes
ShinFile Manager uses Android's Storage Access Framework and only accesses folders the user selects. Some advanced ShinManager operations still rely on Android's all-files access capability; it is not requested automatically when opening the workspace. SAF mode remains available without that broad permission. APK cloning supports single APK files and structurally consistent base + split APK sets. Split dependency completeness and device compatibility are not fully prevalidated; Android PackageInstaller remains the final installation check. Cloned APKs use a separate local signing key, and applications tied to their original signature or package identity may not work. Android's package installer and user consent still control installation.

## Source layout
- `apps/ShinLaunch/` — unified Android app and primary build.
- `apps/ShinKey/` — preserved upstream source snapshot and migration reference; the shipped ShinKey keyboard is integrated under `apps/ShinLaunch/app/src/main/java/com/shinvonreinhaver/keyboard/`.
- `apps/ShinLaunch/shinmanager/` — ShinManager integrated as an Android library module.
- `apps/ShinLaunch/app/src/main/assets/toolsweb/` — bundled local ToolsWeb suite (8 pages, roughly 150 browser tools).
- `integrations/ToolsWeb/` — additional selected browser utilities retained as integration candidates; further native migration remains ongoing.
- Original source repositories remain separate and intact.

See `docs/MIGRATION.md` and `THIRD_PARTY_NOTICES.md`.
