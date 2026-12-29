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

### ShinManager — file-operation hardening follow-up

- SAF rename now rejects renaming the selected tree root, locates the actual parent by walking the granted tree, checks sibling names without treating the current document as a conflict, and refreshes the returned URI after rename where the provider exposes it.
- SAF operations share one exception-mapping boundary: revoked permissions become `ACCESS_REVOKED`, while I/O/provider failures become `IO_ERROR`. ZIP rollback and recursive-copy cleanup remain inside their operations and rethrow to the shared boundary.
- Installed-app version metadata is fetched for the requested package only; exporting one APK no longer loads and maps the full installed-app list just to obtain its version.
- APK cloning now converts key-store and unexpected I/O exceptions into a failure result while allowing coroutine cancellation to propagate.
- APK cloning now writes repack and signed artifacts to unique same-directory temporary files. Final APK publication uses a no-replace move and retries a newly selected output name if another clone wins the same name; predictable stale `.repack`/`.shinpart` files are never opened or truncated.
- Local recursive directory copies are all-or-nothing: a failed child copy rolls back the partial destination tree. Each file copy uses a unique same-directory temporary file and a no-replace move, so stale temporary files and concurrent copies cannot silently overwrite another result.
- ZIP extraction and creation now allocate unique same-directory temporary files and publish them with a no-replace move. A stale file named like the former predictable `.shinpart` path is preserved; a concurrent destination creation is not overwritten.
- Text editor saves now use unique same-directory temporary files, flush the completed bytes, and prefer an atomic replacement with a fallback only when atomic moves are unsupported. A stale predictable `.shinpart` file is not reused or truncated; the existing external-change conflict check remains in place.
- Hex viewer page reads now reject negative offsets, non-positive lengths, and requests larger than the 4 KiB page limit before allocating a buffer. File access and permission failures return the viewer's normal read-failure state instead of escaping as an unchecked exception.
- Trash metadata accepts only a single safe payload name and ignores symlinked trash entries/payloads, preventing a crafted metadata file from restoring a path outside its trash item.
- Regression tests were authored for rename conflict detection and trash metadata traversal. Tests are NOT RUN.

### ShinKey — keyboard privacy and clipboard retention

- The integrated keyboard already supports local dictionaries, suggestions, autocorrection, swipe typing, clipboard history, shortcuts, and configurable privacy behavior; the standalone `apps/ShinKey` tree is retained as the upstream/migration reference while the shipped keyboard source lives in the unified ShinLaunch app.
- Clipboard retention now compares timestamps against a bounded cutoff rather than subtracting arbitrary imported timestamps. This prevents signed 64-bit overflow from keeping malformed/extreme old clipboard entries indefinitely.
- Pinned and future-dated entries remain protected from automatic expiry; zero or negative retention continues to disable expiry.
- Added JVM regression coverage for exact cutoff boundaries, pinned/future entries, disabled retention, and extreme timestamps. Tests are authored but NOT RUN.

### ShinTools — optional Shizuku/Sui connection helper

- Source dependency: `dev.rikka.shizuku:api:13.1.5` and `dev.rikka.shizuku:provider:13.1.5`.
- License: MIT. Attribution is recorded in `THIRD_PARTY_NOTICES.md`. The separate Sui project is GPL-3.0 and is not bundled or copied.
- Integration: optional Shizuku tab in the native ShinTools hub; Binder and permission calls are isolated behind `ShizukuAccessMonitor`, while pure authorization decisions live in `ShinAccessPolicy`. This is the first ShinAccess boundary, not yet a unified SAF/Shizuku/root provider registry; SAF remains implemented in ShinManager.
- Implemented scope:
  - Detect whether the Shizuku/Sui Binder is connected.
  - Observe Binder connect/disconnect events.
  - Refresh Binder and permission state manually. **Limitation:** Shizuku API 13.1.5 caches a previously granted permission in-process; revocation performed outside ShinOS may not be reflected until the ShinOS process restarts. The UI now discloses this rather than promising a guaranteed live permission refresh.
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

## ShinLaunch — account and cloud-sync reliability

- Automatic sync no longer consumes its one-shot attempt when the setting is disabled. Enabling automatic sync later in the same app session can still trigger the first attempt.
- Cloud sync and conflict-resolution coroutines now rethrow cancellation instead of converting lifecycle cancellation into a visible sync failure.
- Conflict resolution now explicitly rethrows `CancellationException` as well, matching the normal sync path; lifecycle cancellation is no longer reported as a failed upload/download.
- Google Drive file IDs returned by the API are validated before being interpolated into download/update URLs. Drive metadata parsing now rejects missing/invalid IDs and modification timestamps instead of treating malformed metadata as epoch zero.
- Added JVM regression coverage for all sync decision branches and invalid RFC 3339 timestamps. Tests are authored but NOT RUN.
- Google sign-in, OAuth consent, Drive network behavior, conflict resolution, and account lifecycle still require configured-client and device/runtime verification.

## OSCore — local JSON persistence

- Structured local data remains in app-private JSON files and is written through a same-directory temporary file.
- Writes flush the temporary file before replacement, prefer an atomic move, and fall back only when atomic moves are unsupported; the previous destination is never deleted first.
- Reads now distinguish malformed JSON from storage failures: only `SerializationException` triggers a quarantine attempt and default value. File read I/O errors propagate instead of moving a potentially valid file to `.corrupt`.
- Malformed JSON is moved to a unique same-directory `.corrupt.*.bak` backup created without reusing an existing name. If quarantine itself fails, the storage error propagates instead of silently returning defaults while leaving the malformed source in place.
- JSON writes also use unique same-directory temporary files. Separate `JsonFileStore` instances targeting the same destination no longer share and truncate a predictable `.tmp` path.
- Regression tests were added for read I/O failure preservation and malformed JSON quarantine. Tests are authored but NOT RUN.
- Backup import now rejects payloads above 10 Mi characters before JSON parsing, then bounds layout items, folder children, tasks, widgets, settings, and text fields before restore. It also validates item coordinates/spans, widget slots and dimensions, and task identifiers. Regression tests cover oversized payloads, excessive collections, and malformed task/widget metadata; tests are authored but NOT RUN.

Status: `IN_PROGRESS` — source changes are committed to `next`; Gradle/JUnit execution and Android runtime behavior remain unverified.

## ShinTools — native JSON formatter

- The native JSON tool now uses the bundled Kotlin serialization JSON parser instead of limiting accepted roots to objects and arrays.
- Valid JSON objects, arrays, strings, numbers, booleans, and `null` are formatted locally with two-space indentation for compound values.
- Parsing is strict; trailing non-JSON content is rejected. No network access or additional dependency is required.
- Regression tests cover object/array formatting, primitive roots, and trailing content. Tests are authored but NOT RUN.
- The native password generator now guarantees at least one uppercase letter, lowercase letter, digit, and symbol, then shuffles the result with `SecureRandom`. Its accepted length remains 8–48 characters; generated output is kept out of Compose saved-instance state.
- Base64 text decoding now rejects invalid alphabet data and malformed UTF-8 rather than silently replacing invalid byte sequences. Whitespace between encoded lines is accepted; processing remains local.
- Text analysis, JSON, and Base64 editor contents/results now use transient Compose state rather than saved-instance state. This avoids placing potentially sensitive pasted text or decoded output into Android's activity state Bundle; only non-sensitive UI preferences remain saveable.
- Password generator regression tests were authored but NOT RUN.
- Base64 UTF-8 round-trip, multiline whitespace, invalid alphabet, and malformed UTF-8 regression tests were authored but NOT RUN.

Status: `IN_PROGRESS` — source and test changes are committed to `next`; Gradle/JUnit execution and UI runtime behavior remain unverified.

## ToolsWeb — offline photo and PDF OCR

- Replaced the blocked Tesseract CDN loading path with Google ML Kit Text Recognition v2 bundled Latin model (com.google.mlkit:text-recognition:16.0.1).
- Photo and PDF OCR now share the native ShinOcrBridge and local shin-ocr.js client. The Android layer validates the per-screen token, request ID, image MIME type, Base64 length, decoded byte size, and bitmap dimensions before recognition.
- The Latin recognizer handles Indonesian and English together; the old language dropdown was removed because this API selects script rather than language.
- WebView network loads remain blocked. No API key, cloud endpoint, photo upload, or first-run model download is part of this implementation.
- Service-worker activation now deletes only obsolete caches with the `shin-tools-` namespace. It no longer clears unrelated Cache Storage entries belonging to other applications hosted on the same origin; a source-contract regression test covers the namespace boundary.
- User-selected HTML preview frames do not receive the OCR token; the token is injected only into bundled local tool pages. The recognizer is closed when ToolsWeb is disposed.
- Bitmap downsampling now checks rounded-up decoded dimensions, matching `BitmapFactory` allocation behavior for odd-sized images. This closes a case where the estimated 2× decode could exceed the 12 MP budget; a regression test covers that boundary. Test authored but NOT RUN.
- Limitation: this change provides offline OCR only. A broader online OCR/font-recognition service is not implemented and would require a separately chosen provider and credentials.

Status: IN_PROGRESS — source and contract tests have been added to next; tests, Gradle build, APK assembly, and device/runtime verification have not been run in this environment.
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

- [2026-12-27] Follow-up source changes committed to `next`: SAF rename/error-boundary cleanup, trash metadata path hardening, targeted APK metadata lookup, clone failure-state handling, unique OSCore corruption quarantine, and balanced ShinTools password generation. Regression tests were added but NOT RUN. Gradle build, unit tests, APK assembly, device testing, and GitHub Actions remain intentionally unrun.
- [2026-12-28] Additional hardening committed to `next`: ShinManager recursive copy rollback and unique no-overwrite temporary files; OSCore JSON writes now use isolated temporary files. Regression tests were authored but NOT RUN. Build, tests, APK assembly, device testing, and GitHub Actions remain unrun.
- [2026-12-28] ShinTools update committed to `next`: Base64 decoding validates UTF-8 strictly and accepts multiline whitespace; generated passwords are excluded from saved-instance state. Regression tests were authored but NOT RUN. Build, tests, APK assembly, device testing, and GitHub Actions remain unrun.
- [2026-12-28] ShinManager ZIP operations now use unique same-directory temporary files and no-replace publication for extraction and archive creation. Regression tests cover preservation of stale predictable temp files; tests remain NOT RUN. Build, tests, APK assembly, device testing, and GitHub Actions remain unrun.
- [2026-12-28] ShinTools text analysis, JSON, and Base64 input/output state no longer uses Compose saved-instance persistence, preventing pasted content and decoded values from entering the activity state Bundle. Build, tests, APK assembly, device testing, and GitHub Actions remain unrun.
- [2026-12-28] ShinManager text editor saves now use unique temporary files, fsync completed content, and atomic replacement where supported. A regression test covers preservation of the former predictable temporary path; tests remain NOT RUN. Build, tests, APK assembly, device testing, and GitHub Actions remain unrun.
- [2026-12-28] ShinManager APK cloning now uses isolated temporary repack/signing files and no-replace final publication with collision retry. Regression test covers preservation of stale predictable temporary files; tests remain NOT RUN. Build, APK assembly, device testing, and GitHub Actions remain unrun.
- [2026-12-28] ShinManager hex viewer now validates page offsets and caps requested reads at 4 KiB before allocating memory; invalid ranges and permission failures return a safe read failure. Regression tests were added but NOT RUN. Build, tests, APK assembly, device testing, and GitHub Actions remain unrun.

- [2026-12-27] Repository/branch audit: only `main` and `next` exist; `next` contains the integration work and `main` remains the stable branch. Commit counts are intentionally omitted because they change with each follow-up commit.
- [2026-12-27] Source audit: Shizuku-API repository is public and MIT-licensed; Maven Central publishes API/provider 13.1.5.
- [2026-12-27] Static code changes: dependency catalog, app dependency declarations, protected provider manifest entry, ShinTools UI helper, README and notices updated on `next`.
- [2026-12-27] Official Shizuku API source reviewed for Binder/permission listener signatures and permission caching behavior. Calls were moved out of the Compose screen into `ShizukuAccessMonitor`; the UI consumes a StateFlow snapshot.
- [2026-12-27] Added pure status-mapping unit tests for disconnected, outdated, permission-required, and authorized states. Tests are authored but NOT RUN.
- NOT RUN: Gradle build, unit tests, emulator, real-device Shizuku/Sui permission flow.
- CI: intentionally not triggered while Actions billing/usage is unresolved.
- [2026-12-27] Offline OCR implementation: bundled ML Kit dependency, native token-protected bridge, bounded image payload/bitmap processing, shared local JS client, and image/PDF migrations committed to `next`.
- [2026-12-27] OCR static checks: image/PDF helper wiring, absence of Tesseract/CDN references, no OCR network fallback, local-tool-only token injection, WebView network blocking, and sequential PDF progress all passed. Inline JavaScript syntax parsed successfully (3 image scripts, 8 PDF scripts, and shared helper).
- NOT RUN: OCR JUnit tests, Gradle build, APK assembly, emulator/device OCR accuracy and offline runtime checks. No GitHub Actions workflow was triggered.

- [2026-12-28] ShinManager source follow-up: stale-result guards added to file-hash, APK metadata, and ToolsController async flows; README and localized UI copy corrected to reflect split APK cloning and no longer imply automated tests have passed. Obsolete split-clone rejection text removed. Runtime/build verification not performed.

## Active implementation priorities

1. Finish split APK preflight validation: resolve `uses-split`, `configForSplit`, feature/config relationships, version consistency, and ABI/density/language targeting before labeling a set install-ready.
2. Harden asynchronous file and APK inspection flows against stale results, cancellation races, and rapid navigation.
3. Continue improving archive and file-operation safety, including source mutation checks and explicit handling of archive link metadata.
4. Continue migrating useful ToolsWeb utilities into native ShinTools while preserving offline-first behavior.
5. Keep feature states accurate across the UI: implemented, limited, or planned; never expose nonfunctional placeholder actions.
