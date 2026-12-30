# ShinOS — Premium Dark Bento UI Redesign

## Design direction
Premium dark, futuristic and Bento Experience for ShinLaunch, ShinManager, ShinFile Manager, ShinTools, ToolsWeb and ShinKey.

## Shared tokens
- Canvas: `#080B12`
- Surface: `#111827`
- Elevated surface: `#192235`
- Electric cyan: `#55E6FF`
- Neon violet: `#9B7CFF`
- Primary text: `#F4F7FF`
- Secondary text: `#AAB7CC`
- Outline: `#2B3A52`
- Card radius: 24 dp; control radius: 16 dp; minimum touch target: 48 dp.

User-selected theme, dynamic colors, accent color, wallpaper text contrast, keyboard preferences, SAF permissions and reduced-motion settings remain respected. Heavy blur and continuous animation are avoided for midrange devices.

## Screen migration
- ShinLaunch: shared Compose theme, typography, spacing, Bento components, dashboard, dock and settings rows.
- ShinManager: aligned Material 3 palette, dashboard, settings, SAF browser, dual-pane, tools, storage and file operation surfaces.
- ShinFile Manager: file list, search, selected-folder banner, operation and empty/loading states.
- ShinTools: local utility hub, tabs, result surfaces and privacy microcopy.
- ToolsWeb: offline browser chrome and default dark portal palette. Existing bundled tools and request isolation remain intact.
- ShinKey: default dark key theme and matching settings palette in standalone and unified source sets.

## Preservation constraints
Do not change launcher gestures, widgets, drag/drop, app grid, dock behavior, file operation domain logic, ZIP/APK handling, SAF permissions, offline tool processing, WebView network isolation, keyboard IME lifecycle or settings persistence.

## Validation
Run `:app:testDebugUnitTest`, `:shinmanager:testDebugUnitTest`, `:app:assembleDebug` and the repository emulator UI smoke test. Review light/dark/dynamic theme, font scaling, Reduce Motion, SAF operations, archive flows, launcher gestures and keyboard input.

## Implementation log — 2026-12-30

### ShinManager dashboard — IN_PROGRESS
- Replaced the plain storage progress strip with a custom circular usage indicator driven by the live storage fraction.
- Reorganized used, total, and free capacity into a compact responsive summary.
- Added per-status coverage bars derived from FeatureManifest counts; no illustrative or fabricated metrics are used.
- Kept storage navigation and existing feature-status interactions intact.

### ShinManager settings — IN_PROGRESS
- Added compact color previews for each existing theme option.
- Preserved the existing theme selection and offline-mode persistence flows.

### Validation
- Changes are committed on next.
- Automated Gradle tests, APK assembly, and emulator UI smoke tests have not yet been run in this session. Do not mark these UI changes as VERIFIED until CI or a local build completes successfully.
