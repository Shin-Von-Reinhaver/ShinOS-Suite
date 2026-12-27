# ShinOS Feature Audit

Last reviewed: 2026-12-27

This report tracks selected Shizuku-related integration work for the unified ShinOS APK. It does not claim that a feature is tested or verified unless an executable test/build result is recorded below.

## Source audit

| Source | Module | License / compatibility | Decision | Status |
|---|---|---|---|---|
| [RikkaApps/Shizuku-API](https://github.com/RikkaApps/Shizuku-API) | ShinTools | MIT; API/provider 13.1.5. ShinOS minSdk 26 is within the documented Android 6.0+ baseline. Source repository active; Maven artifact release is older and must be monitored. | ADAPT | IN_PROGRESS |
| [RikkaApps/Shizuku](https://github.com/RikkaApps/Shizuku) manager/server | External prerequisite, not bundled | Apache-2.0 source with additional trademark/name/icon restrictions. Requires user setup; ADB and root have different privilege boundaries. | REJECT as bundled app; retain as optional external prerequisite | AUDITED |
| [RikkaApps/Sui](https://github.com/RikkaApps/Sui) | External prerequisite for rooted devices | GPL-3.0 Magisk module; requires rooted/unlocked setup. | DEFER as optional external backend; do not bundle or link its code into ShinOS | AUDITED |

## Selected implementation

### ShinTools — optional Shizuku/Sui connection helper

- Source dependency: `dev.rikka.shizuku:api:13.1.5` and `dev.rikka.shizuku:provider:13.1.5`.
- License: MIT. Attribution is recorded in `THIRD_PARTY_NOTICES.md`. The separate Sui project is GPL-3.0 and is not bundled or copied.
- Integration: optional Shizuku tab in the native ShinTools hub.
- Implemented scope:
  - Detect whether the Shizuku/Sui Binder is connected.
  - Observe Binder connect/disconnect events.
  - Refresh Binder and permission state manually, including after the user changes Shizuku authorization outside ShinOS.
  - Check whether ShinOS has been granted Shizuku permission.
  - Request permission only after the user presses the button.
  - Provide a link to official installation guidance when no Binder is connected.
- Explicitly not implemented:
  - No shell command execution.
  - No root command execution.
  - No UserService or hidden-API access.
  - No automatic system modification.
  - No requirement for Shizuku; core ShinOS tools remain available without it.

Status: `IN_PROGRESS` — code changes are committed to `next`; Gradle build, unit tests, device testing, and runtime permission-flow verification have not been run.

## Existing capabilities — do not duplicate

| ShinOS area | Existing capability observed | Decision |
|---|---|---|
| ShinManager | SAF browser, recursive search, bookmarks, batch rename, ZIP tools, text/hex/PDF/image viewers, checksum/hash and app inspection | Already present in source; audit hardening and finish verification |
| ShinTools | Native percentage, text analysis, password generation, JSON formatting/validation, Base64; bundled ToolsWeb pages | Extend selectively; keep core tools offline |
| ShinLaunch | Launcher, app drawer/search, dashboard, settings and shortcuts | Keep launcher-specific; no system-manager panel duplication |
| ShinKey | Keyboard, dictionaries, suggestions, clipboard and shortcuts | No Shizuku integration selected |

## Deferred / rejected candidates

| Candidate | Decision | Reason |
|---|---|---|
| Bundling the Shizuku manager/server inside ShinOS | REJECT | It is a separate prerequisite app/service with its own setup and lifecycle; bundling would blur product scope and require maintenance of a privileged server. |
| Running arbitrary shell commands from ShinTools | REJECT | Excessive risk and no constrained task contract or confirmation model. |
| Root-only file operations | DEFER | Must remain optional and separately authorized; SAF remains the default path. |
| Shizuku UserService | DEFER | Powerful cross-process privileged execution; requires task-specific AIDL, lifecycle, privilege, and Android-version testing. |
| Hidden API bypass | REJECT for current scope | Non-SDK interfaces are unstable and unnecessary for a connection/permission helper. |
| Shizuku features in ShinKey | REJECT | No direct keyboard use case. |
| System panels in ShinLaunch | REJECT | Not part of launcher responsibilities. |

## Verification log

- [2026-12-27] Repository/branch audit: only `main` and `next` exist; `next` contains the integration work and `main` remains the stable branch. Commit counts are intentionally omitted because they change with each follow-up commit.
- [2026-12-27] Source audit: Shizuku-API repository is public and MIT-licensed; Maven Central publishes API/provider 13.1.5.
- [2026-12-27] Static code changes: dependency catalog, app dependency declarations, protected provider manifest entry, ShinTools UI helper, README and notices updated on `next`.
- [2026-12-27] Official Shizuku API source reviewed for Binder/permission listener signatures; ShinTools now exposes a manual status refresh action.
- NOT RUN: Gradle build, unit tests, emulator, real-device Shizuku/Sui permission flow.
- CI: intentionally not triggered while Actions billing/usage is unresolved.

## Remaining work

1. Run Gradle configuration/build and resolve any compile or manifest-merger issues.
2. Add focused tests for any extracted Shizuku state/permission logic where meaningful.
3. Verify disconnected, Binder-connected, pre-v11, permission-denied, permission-granted, and Binder-death states on supported devices.
4. Only after verification, design a narrowly scoped Shizuku-powered operation (if one is still useful) with explicit permission and confirmation.
5. Re-audit all third-party dependency licenses before release.
