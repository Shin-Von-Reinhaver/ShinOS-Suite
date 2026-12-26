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
- Persistent URI grants are retained where Android's document provider supports them. If Android refuses a persistent grant, ShinManager reports the failure and does not save a folder URI that would stop working after the temporary grant expires.
- The legacy advanced file screen remains available as an optional mode and some of its capabilities require Android's `MANAGE_EXTERNAL_STORAGE` special access. It is not requested automatically.
- The SAF browser supports ZIP creation/extraction and listing archive contents without extraction. ZIP listing and extraction count actual expanded payload bytes (including malformed directory entries), cap entries at 10,000, and reject excessive extraction path depth; recursive copy and ZIP creation also use bounded entry/depth/byte guards.
- Android restrictions and user consent still apply to package visibility, APK installation, app cloning/re-signing, system settings, and protected app data.

## ToolsWeb integration

- The upstream ToolsWeb repository's eight app pages are bundled under `apps/ShinLaunch/app/src/main/assets/toolsweb/` and opened from **ShinOS Settings → ToolsWeb**. This brings the suite's roughly 150 browser tools into the same ShinOS APK rather than requiring a separate app or an online website.
- The WebView loads only packaged assets through AndroidX WebViewAssetLoader. Network requests are blocked by default; external links open outside the WebView only when explicitly tapped. PWA service-worker registration is disabled because the content is already packaged in the APK.
- File selection uses Android's document picker (SAF). Blob exports are routed to Android's Save As picker with a conservative 32 MiB limit. The native download bridge is limited to bundled tool pages; user-selected HTML previews run in an opaque sandbox with scripts only, without same-origin access or camera/microphone/clipboard capabilities.
- Camera and microphone permissions are requested only when a ToolsWeb feature actually asks to use the camera or microphone; users can deny either request. QR scanning also supports image selection. Features requiring remote APIs/CDNs (for example live exchange rates or hosted OCR/formatter scripts) may be unavailable offline.
- The upstream Android Bot Manager is not included as a working bot runtime. It remains an experimental profile-management scaffold pending a verified Node.js >=20 Android runtime and device compatibility tests.
- The upstream MIT license is bundled beside the local pages. Keep the local HTML pages and vendor/runtime content synchronized with upstream only through reviewed updates.
## Validation status

- GitHub Actions is configured to run unit tests, debug APK assembly, and emulator UI smoke checks.
- The CI workflow is intentionally being held while the account's Actions billing/usage restriction is unresolved; no additional Actions jobs should be started until the user explicitly authorizes it.
- Static source review can continue, but it does not replace Kotlin compilation, unit tests, APK installation, or physical-device checks.
- The migration must not be described as fully verified until the unified APK builds, tests pass, and launcher, keyboard IME, ShinManager, widgets, and Android permission flows are checked on supported devices.
