# ShinOS

ShinOS combines the ShinLaunch home experience and ShinKey keyboard input method in **one installable Android APK**.

## Unified app
- Home/launcher: home pages, app drawer, widgets, gestures, search, dashboard, backup and settings.
- Keyboard: Android IME service, language dictionaries, suggestions, clipboard, shortcuts, voice input and preferences.
- One package: `id.shinlaunch`. Set ShinOS as the Android Home app and enable ShinOS Keyboard in Android keyboard settings.

Keyboard preferences are reachable from **Settings → Keyboard ShinKey**. Android still requires the user to explicitly enable/select an input method in system settings.

## Build
JDK 17, from `apps/ShinLaunch`:
```bash
./gradlew testDebugUnitTest assembleDebug
```
APK: `apps/ShinLaunch/app/build/outputs/apk/debug/app-debug.apk`.

## Source layout
- `apps/ShinLaunch/` — unified Android app and primary build.
- `apps/ShinKey/` — preserved upstream source snapshot and migration reference.
- `integrations/ToolsWeb/` — selected browser utilities retained as integration candidates; not yet wired into native screens.

See `docs/MIGRATION.md` and `THIRD_PARTY_NOTICES.md`.
