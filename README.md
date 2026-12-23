# ShinOS Suite

Private monorepo for the ShinOS Android application family.

## Applications

- **ShinKey** — Android keyboard (InputMethodService), with Indonesian/English suggestions, autocorrect, swipe input, clipboard tools, themes, and offline lexicon assets.
- **ShinLaunch** — Android launcher with home pages, dock, folders, app drawer, search, widgets, badges, themes, gestures, and backup/restore.

These remain separate Android applications and produce separate APKs. Their original package IDs and app-specific configuration are preserved during migration.

## Repository layout

- `apps/ShinKey/` — migrated ShinKeys Android project.
- `apps/ShinLaunch/` — migrated ShinLaunch Android project.
- `integrations/ToolsWeb/` — selected reusable ToolsWeb utilities and source references (added only after license and integration review).
- `docs/` — architecture, migration notes, and build instructions.

## Build

Each app has its own Gradle project:

```bash
cd apps/ShinKey && ./gradlew test assembleDebug
cd apps/ShinLaunch && ./gradlew test assembleDebug
```

See each app's README for app-specific setup and requirements.

## Migration status

Initial repository bootstrap. Source migration and CI validation are in progress.

## Licensing

Each migrated component retains its original license and attribution. See the app-specific license/data notices and `THIRD_PARTY_NOTICES.md`.
