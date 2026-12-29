# ShinManager Manual Audit — 2026-12-28

Scope: read-only source inspection on branch `next`. No Gradle build, unit tests, APK assembly, emulator/device test, or GitHub Actions run.

## Confirmed implementation

### APK clone and split APK handling

1. `AppRepository.sourceFiles(packageName)` collects the base APK followed by installed split APK paths.
2. `CloneController.openCloneForInstalled(details)` forwards all installed source paths into the shared clone flow; selected APK files can also be passed as a multi-file selection.
3. `CloneController.startClone()` runs `ApkSetInspector.inspect()` before presenting the clone dialog. The controller selects `ApkCloner` for one APK and `ApkSetCloner` for a base + split set.
4. `ApkSetCloner` transforms each manifest, repacks and signs each APK with the same local key, stages the complete set in a private temporary directory, and publishes the finished directory without replacing an existing result.
5. `ApkSetInstaller` re-inspects the exported set and sends all APKs through one `PackageInstaller.Session`; it does not install only the base APK.
6. `ApkSetSigner` can re-sign a structurally valid set without changing package metadata.

## Remaining functional limitations

1. `ApkSetInspector` validates ZIP/manifest readability, package-name consistency, one base APK, unique split names, safe split names, versionCode consistency when version metadata is present, feature/config split references, and feature dependency cycles.
2. It rejects missing `configForSplit` targets, invalid config-to-feature references, missing `uses-split` targets, invalid feature dependency references, and cycles in the inspected split dependency graph.
3. ABI/density/language targeting compatibility, complete device-specific split selection, and signing-certificate compatibility are still not preflighted. A structurally valid set is not proof that it is complete or installable; PackageInstaller remains the final compatibility gate.
4. DEX inspection remains a metadata/string-pool viewer, not a full disassembler or decompiler.
5. Encrypted ZIP preflight does not fully protect against source-file mutation after preflight. ZIP symlink metadata is not recreated as filesystem symlinks; extracted entries are written as regular files.
6. FileHashController and ApkInfoController now use request generations and cancellation to ignore stale results, including rapid reopen of the same path. ToolsController also guards search, compare, storage-analysis, duplicate-scan, and duplicate-trash results against navigation/cancellation races. Other asynchronous controllers still require review.

## Static source checks performed

- SAF follow-up: recursive document-tree search now calls coroutine cancellation checks for every returned document, including flat directories with no subfolders. This closes the same delayed-cancellation class on the SAF backend; runtime provider behavior remains unverified.
- SAF repository follow-up: `resolve()` and `findParent()` now use iterative document-tree traversal with a 100,000-entry and 128-level ceiling, avoiding recursive stack growth and unbounded provider walks. Descendant checks fail closed when either bound is reached, preventing a truncated scan from authorizing a potentially recursive copy. Provider latency and runtime behavior remain unverified.

- FileTools follow-up: recursive search/storage/duplicate scans now reject a symlink root, tolerate inaccessible directory listings, and check cancellation at individual-entry boundaries; storage analysis preserves partial accounting when cancelled mid-folder and clamps top-N limits. Added JVM regression cases for cancellation during a large folder and non-directory input. Tests were added but not run.
- FileTools diagnostics follow-up: search, storage analysis, and duplicate scans now count unreadable directory listings instead of silently treating them as empty. The tools UI displays a localized warning when any folder could not be read, making partial results explicit; permission-denied runtime behavior still needs device verification. Added JVM regression cases using a deterministic unreadable-directory fixture for all three scanners; tests were added but not run.
- Local file-operation follow-up: directory copies now use an explicit stack and enforce 100,000-entry / 128-level limits; recursive deletion performs a complete bounded preflight before removing anything, so over-limit trees remain untouched. Added JVM regression cases for excessive copy/delete depth. Tests were added but not run.
- Local copy integrity follow-up: regular-file copies now inspect source attributes without following symlinks, open the source channel with `NOFOLLOW_LINKS`, count copied bytes, and re-check source identity (when the filesystem exposes a file key), size, and modification time before publishing the temporary file. Detected source mutation returns `VERIFY_FAILED`; the existing no-replace publish behavior remains. This narrows source-path substitution and mutation windows but cannot eliminate every filesystem race on providers that do not expose stable file keys. Tests/builds were not run.
- APK split preflight follow-up: manifest metadata now checks valid integer versionCode/versionCodeMajor attributes and consistent combined versions, validates configForSplit targets against feature splits, validates uses-split feature dependencies, and rejects dependency cycles. Cycle detection uses iterative depth-first traversal so shared dependencies in an acyclic graph are not mistaken for cycles. Clone failure mapping now covers every inspector problem. Added regression cases for version mismatch, missing config/uses-split dependencies, actual cycles, and an acyclic graph with a shared dependency. Tests were added but not run.

- Verified clone controller dispatches one-file and multi-file flows to their respective cloners.
- Verified set clone stages outputs before publishing the complete directory.
- Verified installer re-inspects the set and writes every APK into one PackageInstaller session.
- Verified the library manifest declares `REQUEST_INSTALL_PACKAGES` and keeps `ApkInstallStatusReceiver` non-exported.
- Removed stale documentation/UI claims that split APK cloning is unsupported or that in-progress features have already passed automated tests.
- Verified all inspected UI source files had balanced braces, parentheses, and brackets; this is a lightweight text check, not a Kotlin parser.
- Re-fetched the three updated controllers and confirmed balanced braces/parentheses and no conflict markers after stale-result guards were added.
- No conflict markers were found in the inspected files.

## Verification boundary

This audit is source-level only. It does not establish that Kotlin compiles, tests pass, APK installation succeeds on a device, or split dependency sets are installable. Runtime verification is intentionally deferred; development continues on implementation and static review.
- Advanced archive follow-up: TAR/7z creation now carries an explicit nesting-depth budget (default 128) through recursive traversal, and TAR/TAR.GZ/7z/RAR extraction rejects normalized paths beyond the same limit before creating output. Added a regression test covering both deep source trees and deep TAR entry paths. Tests/builds were not run.
- Advanced archive storage follow-up: extraction now checks available destination space before writing each decompressed chunk, so a detected shortage raises `NO_SPACE` and follows the existing cleanup path rather than being checked only after a temporary file has already been written. Added byte-budget regression coverage for archive creation and extraction, including destination cleanup. Tests/builds were not run.
- Folder statistics follow-up: recursive storage accounting now rejects a symlink or non-directory root before traversal, preserving the no-follow policy even when the selected root itself is a link. Byte totals use saturating addition to avoid signed `Long` overflow on very large trees. Added regression coverage for invalid and symlink roots. Tests/builds were not run.
- SAF content-hash follow-up: streaming SHA-256 now checks the next byte count against the remaining budget before addition, preventing signed `Long` overflow from bypassing `maxBytes`. Added boundary regression coverage at `Long.MAX_VALUE`, over-budget reads, and invalid counters. Tests/builds were not run.
- Folder comparison follow-up: cancellation during byte-for-byte file comparison now propagates as a cancelled report instead of being misreported as a content difference. Added a regression case that cancels at the content-read boundary. Tests/builds were not run.
- Folder comparison stream follow-up: the fixed-buffer reader now falls back to a single-byte read if a provider returns a zero-length read for a non-empty request, preventing a tight infinite loop on non-conforming streams. Static review only; tests/builds were not run.
- Folder comparison root follow-up: comparison now rejects symbolic-link roots and non-directory roots before traversal, and the tools screen displays an explicit warning instead of silently presenting an empty comparison. Added regression coverage for regular-file and symbolic-link roots. Tests/builds were not run.
- Batch rename follow-up: sequence numbers are now calculated in `Long` before formatting, preventing `Int` overflow when a batch starts at `Int.MAX_VALUE`. Added a boundary regression case. Tests/builds were not run.
- SAF copy guard follow-up: byte-budget checks now compare against the remaining allowance before incrementing, preventing signed `Long` overflow from bypassing the configured copy limit. Constructor limits are validated (positive entry count, non-negative depth and byte budget); added regression coverage for invalid limits. Tests/builds were not run.
- SAF ZIP extraction follow-up: expanded-byte accounting now validates its initial counter/limit and checks each chunk against the remaining allowance before addition, preventing `Long` overflow from bypassing the extraction budget. Added regression cases for `Long.MAX_VALUE`, negative counters, and an initial counter above the configured limit. Tests/builds were not run.
- Integrated legacy SAF file-manager follow-up: the main app's older document-tree copy and ZIP creation paths now enforce entry, nesting-depth, and expanded-byte budgets using a shared JVM-testable guard. ZIP extraction now applies the same entry/depth/1 GiB byte limits, counts malformed directory-entry payloads, and rejects NUL-containing paths. Added unit coverage for guard boundaries and invalid configuration. Tests/builds were not run.
- SAF ZIP listing follow-up: expanded-byte totals now validate their starting state and compare each read against the remaining budget before addition, preventing signed `Long` overflow when callers configure a large limit. Added boundary regression coverage for `Long.MAX_VALUE`, negative counters, and over-limit starting state. Tests/builds were not run.
- Local verification note: the platform-independent `LegacySafOperationGuard` and `SafZipListingReader` byte-accounting helper were compiled with the installed Kotlin compiler, and a small smoke harness exercised their boundary behavior successfully. This does not compile the Android/Compose screen or replace Gradle unit tests, Android build, or device validation.
- SAF copy-guard follow-up: depth validation now rejects negative depth inputs, and entry limits are checked before incrementing so an `Int.MAX_VALUE` configuration cannot wrap the counter and bypass the configured maximum. Added regression coverage for negative depth. Android/Gradle tests were not run.
- APK split-set preflight now rejects input sets above 512 APK files before opening or parsing any archive. This bounds manifest parsing, graph construction, and installer preflight work for directories containing excessive APK files; cloning maps the new failure explicitly and a regression test verifies rejection occurs before file access. Android/Gradle tests were not run.
- Public archive and APK repack limit objects now validate their configuration at construction: entry caps must be positive, byte budgets non-negative, and archive depth non-negative. Added regression cases for invalid `AdvancedArchiveLimits`, `ZipLimits`, and `ApkRepackBudget` values. Android/Gradle tests were not run.
