# Migration notes

## Monorepo structure

ShinKey and ShinLaunch remain separate Android applications in this monorepo. This preserves their independent package IDs, source packages, manifests, permissions, lifecycle, and APK outputs while centralizing source control.

## Imported source

- ShinKey source, resources, tests, Gradle configuration, offline lexicon assets, and DATA_LICENSES.md were migrated from ShinKeys.
- ShinLaunch source, resources, tests, Gradle configuration, wrapper, and Google setup guide were migrated from ShinLaunch.
- Original READMEs are retained as UPSTREAM_README.md in each app directory.
- Debug signing keystores were deliberately excluded. Use local debug signing or secure release signing configured outside this repository.
- Original nested GitHub workflows were not copied; a root-level workflow now builds/tests both apps.

## ToolsWeb selection

Selected QR, text, and utility JavaScript modules are included as integration candidates. They are browser-oriented scripts, not native Android screens and are not wired into either APK yet. Before enabling them in a WebView, audit dependencies, offline behavior, validation, file access, and JavaScript/native bridge boundaries. Never expose unrestricted native bridges to untrusted content.

ToolsWeb's MIT license is retained beside the selected modules. Unverified profile/media assets and third-party vendor bundles were intentionally excluded pending license review.

## Validation

CI is configured to run unit tests and debug APK builds for both applications. The migration is not considered verified until the workflow passes. Physical-device checks remain necessary for keyboard IME behavior, launcher replacement, widgets, services, and Android-version-specific permissions.


## ShinManager

The private `ShinManager` project is being incorporated as an Android library module under `apps/ShinLaunch/shinmanager/`, so its screens and file-domain tools are packaged into the same ShinOS application rather than shipped as a second APK. Keep the upstream `ShinManager` repository intact; sync future changes through reviewed imports. Integration is not considered complete until the app and module unit tests/build pass in CI and the workspace is checked on a physical Android device.
