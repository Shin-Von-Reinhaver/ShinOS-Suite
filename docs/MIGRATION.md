# Migration and integration status

## Unified Android application

- The distributable target is **one ShinOS APK** built from `apps/ShinLaunch`, with application ID `id.shinlaunch`.
- ShinLaunch is the host launcher application.
- ShinKey's keyboard source, resources, and IME service are included in the host app source tree and registered in the host manifest. The separate `apps/ShinKey` project is retained as an upstream/source snapshot and is not the intended second APK for the unified distribution.
- ShinManager is an Android library module at `apps/ShinLaunch/shinmanager/`. Its navigation root is reachable from **ShinOS Settings → ShinManager** and its files screen opens in SAF mode by default.
- ShinTools is surfaced from **ShinOS Settings → ShinTools** as a native offline utility hub. It currently includes percentage calculation, text analysis, password generation, JSON formatting/validation, and Base64 encode/decode; this is not yet a full port of every upstream web tool.

## Source preservation

- Original source repositories remain separate and intact as backups/upstream references.
- Imported source snapshots and migration notes are kept in this monorepo.
- Debug signing keystores and private credentials are not committed. Release signing must be configured locally or through a secure external signing process.

## Storage access model

- The default file browser uses Android Storage Access Framework (SAF), requiring the user to select the folder tree it may access.
- Persistent URI grants are retained where Android's document provider supports them.
- The legacy advanced file screen remains available as an optional mode and some of its capabilities require Android's `MANAGE_EXTERNAL_STORAGE` special access. It is not requested automatically.
- The SAF browser supports ZIP creation/extraction and listing archive contents without extraction. ZIP listing/extraction limits entry counts and expanded bytes; recursive copy and ZIP creation also use bounded entry/depth/byte guards.
- Android restrictions and user consent still apply to package visibility, APK installation, app cloning/re-signing, system settings, and protected app data.

## ToolsWeb selection

The upstream ToolsWeb project contains a much larger browser suite (PDF, image, video, audio, QR, text, utility, and developer tools; its README describes about 150 tools) plus a WhatsApp bot. Only selected QR, text, and utility JavaScript modules are included under `integrations/ToolsWeb/` as source references; the full 150-tool suite is **not yet ported into ShinOS**. Those scripts depend on the browser hub/runtime and are not wired into the APK. A safe native port or a fully local, audited WebView package is still required; simply copying the scripts is insufficient.

The upstream `ToolsWeb/android` Bot Manager is explicitly an experimental profile-management scaffold, not a working embedded WhatsApp runtime. Its own runtime decision requires a verified Node.js >=20 Android runtime and device compatibility tests before Start/QR/pairing can be enabled. It is therefore retained upstream and is not presented as a working ShinOS feature. The original MIT license for selected modules is retained beside them. Before any WebView integration, audit dependencies, offline behavior, validation, file access, and JavaScript/native bridge boundaries; never expose unrestricted native bridges to untrusted content.

## Validation status

- GitHub Actions is configured to run unit tests, debug APK assembly, and emulator UI smoke checks.
- The CI workflow is intentionally being held while the account's Actions billing/usage restriction is unresolved; no additional Actions jobs should be started until the user explicitly authorizes it.
- Static source review can continue, but it does not replace Kotlin compilation, unit tests, APK installation, or physical-device checks.
- The migration must not be described as fully verified until the unified APK builds, tests pass, and launcher, keyboard IME, ShinManager, widgets, and Android permission flows are checked on supported devices.
