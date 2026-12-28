# ShinManager Manual Audit — 2026-12-28

Scope: read-only source inspection on branch `next`, commit `1036f3b2f808bf114b17c89ab58eb9ee2074e7b8`. No Gradle build, unit tests, APK assembly, emulator/device test, or GitHub Actions run.

## Confirmed findings

### APK clone and split APK handling

1. `AppRepository.sourceFiles(packageName)` correctly collects `ApplicationInfo.sourceDir` followed by `splitSourceDirs`. Installed applications can therefore be enumerated as a base APK plus split APK paths.
2. `CloneController.openCloneForInstalled(details)` currently rejects every installed app whose `sourcePaths.size != 1`. Installed split-APK applications cannot enter the clone flow.
3. `CloneController.openCloneForSelectedApk()` accepts exactly one selected `.apk` file. There is no selected-set workflow for a base APK and its companion splits.
4. `ApkCloner.clone()` explicitly rejects a manifest with a `split` attribute (`CloneProblem.SPLIT_APK`). Its implementation is single-APK only.
5. `ApkSetInspector` is an inspection foundation only. It checks ZIP/manifest readability, package-name consistency, one base, unique split names, and basic split-name safety. It does not resolve `uses-split`, `configForSplit`, feature dependencies, ABI/density/language selection, or prove that a set is installable.
6. The current APK handoff in `FilesScreen.openWithOtherApp()` uses `Intent.ACTION_VIEW` for one APK. No `PackageInstaller.Session` implementation was found in the inspected ShinManager source. A split set therefore has no atomic multi-package install path yet.

### AXML and current inspector tests

1. `ApkSetInspectorTest` uses `AxmlDocument.parse`, mutable `AxmlElement.attributes`, `AxmlAttribute`, `addString`, and `toBytes`; these APIs and constructor parameters match the current `Axml.kt` declarations on branch `next`.
2. The referenced `src/test/resources/shinmanager-manifest.bin` fixture exists in the repository tree.
3. This is a source-level consistency check only. It does not establish that the test compiles or passes.

## Work required before split cloning can be considered complete

- Transform the base and every split manifest consistently while preserving split identity and dependency metadata.
- Validate split dependency relationships and reject incomplete/incompatible sets before writing output.
- Repack every APK and sign every output with the same local clone key.
- Publish the complete output set without exposing partial results; clean up all temporary artifacts on failure/cancellation.
- Install the complete set through one `PackageInstaller.Session`, with clear user confirmation and session failure reporting.
- Add regression tests for transformation, dependency validation, output rollback, and install-session orchestration.

## Status

Manual source review: completed for the APK clone/split pipeline files listed above.

Runtime verification: not performed by instruction. No claim is made that the current code builds, tests pass, or split cloning works.
