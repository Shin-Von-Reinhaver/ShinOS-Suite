# ShinOS Suite

Private monorepo for the ShinOS Android application family.

## Applications

- **ShinKey** — Android keyboard (InputMethodService), migrated from ShinKeys.
- **ShinLaunch** — Android launcher, migrated from ShinLaunch.

Both remain separate Android apps and produce separate APKs. Original application IDs, source packages, manifests, resources, and tests are preserved.

## Repository layout

- `apps/ShinKey/` — keyboard project and offline lexicon data.
- `apps/ShinLaunch/` — launcher project.
- `integrations/ToolsWeb/` — selected QR, text, and utility browser modules as integration candidates.
- `docs/` — migration and architecture notes.

## Build

- ShinKey: `gradle -p apps/ShinKey testDebugUnitTest assembleDebug` (JDK 17, Gradle 8.7).
- ShinLaunch: `cd apps/ShinLaunch && ./gradlew testDebugUnitTest assembleDebug` (JDK 17).

See the app-specific upstream READMEs and `docs/MIGRATION.md`.

## Licensing

Original data and license notices are retained. See `apps/ShinKey/DATA_LICENSES.md`, `integrations/ToolsWeb/LICENSE`, and `THIRD_PARTY_NOTICES.md`.
