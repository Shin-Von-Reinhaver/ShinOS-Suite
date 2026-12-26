# ShinOS

ShinOS combines the ShinLaunch home experience, ShinKey keyboard, ShinTools, ShinFile Manager, and ShinManager workspace in **one installable Android APK**.

## Unified app
- Home/launcher: home pages, app drawer, widgets, gestures, search, dashboard, backup and settings.
- Keyboard: Android IME service, language dictionaries, suggestions, clipboard, shortcuts, voice input and preferences.
- ShinTools: native offline percentage calculator, text statistics, secure password generation, JSON formatter/validator, and Base64 tools, opened from **Settings → ShinTools**.
- ToolsWeb: bundled local suite of 8 tool pages (about 150 tools across PDF, image, video, audio, QR, text, utility, and developer categories), opened from **Settings → ToolsWeb**.
- ShinFile Manager: SAF folder picker and persistent folder access without requesting broad all-files permission.
- ShinManager: embedded advanced file workspace, opened from **Settings → ShinManager**, with SAF-first file browsing, tabs/dual-pane navigation, file operations, trash, ZIP tools, text/hex viewers, storage analysis, app inspection and APK utilities.
- One package: `id.shinlaunch`. Set ShinOS as the Android Home app and enable ShinOS Keyboard in Android keyboard settings.

Keyboard preferences are reachable from **Settings → Keyboard ShinKey**. Android still requires the user to explicitly enable/select an input method in system settings.

## Build
JDK 17, from `apps/ShinLaunch`:
```bash
./gradlew :app:testDebugUnitTest :shinmanager:testDebugUnitTest :app:assembleDebug
```
APK: `apps/ShinLaunch/app/build/outputs/apk/debug/app-debug.apk`.

## Storage access notes
ShinFile Manager uses Android's Storage Access Framework and only accesses folders the user selects. Some advanced ShinManager operations still rely on Android's all-files access capability; it is not requested automatically when opening the workspace. Android restrictions and user consent apply to APK installation, package visibility, and app-management actions.

## Source layout
- `apps/ShinLaunch/` — unified Android app and primary build.
- `apps/ShinKey/` — preserved upstream source snapshot and migration reference.
- `apps/ShinLaunch/shinmanager/` — ShinManager integrated as an Android library module.
- `integrations/ToolsWeb/` — selected browser utilities retained as integration candidates; further native migration remains ongoing.
- Original source repositories remain separate and intact.

See `docs/MIGRATION.md` and `THIRD_PARTY_NOTICES.md`.
