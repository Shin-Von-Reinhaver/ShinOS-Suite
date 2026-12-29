# ShinOS — Premium Dark Bento UI Redesign

## Design snapshot

- **Product:** ShinOS Android suite (ShinLaunch, ShinManager, ShinFile Manager, ShinTools, ToolsWeb and ShinKey).
- **Platform:** Android, Kotlin + Jetpack Compose + Material 3.
- **Direction:** premium dark, futuristic, Bento Experience.
- **Primary goal:** make the suite feel like one coherent operating environment while keeping each module optimized for its own task.
- **Implementation principle:** visual overhaul without rewriting domain logic, storage access, navigation contracts, or Android platform integrations.

## Design foundation

### Color tokens

| Token | Value | Usage |
|---|---|---|
| Canvas | `#080B12` | App background |
| Surface | `#111827` | Standard cards and sheets |
| Surface elevated | `#192235` | Bento panels and menus |
| Surface highest | `#202D43` | Selected/active surfaces |
| Electric cyan | `#55E6FF` | Primary highlight, active navigation |
| Neon violet | `#9B7CFF` | Secondary highlight and AI surfaces |
| Text primary | `#F4F7FF` | Main text |
| Text secondary | `#AAB7CC` | Supporting text |
| Outline | `#2B3A52` | Borders and separators |
| Error | `#FF7185` | Destructive/error states |
| Success | `#65E6B1` | Positive status |

The user's configured accent, theme mode, dynamic color preference, wallpaper text color and corner radius remain authoritative. The premium dark palette is the default dark foundation, not a forced override of user preferences.

### Layout and typography

- 4 dp base spacing scale; 8 dp rhythm for major layout grouping.
- Bento card radius: 24 dp; controls: 16 dp; compact chips: 12 dp.
- Minimum interactive target: 48 dp.
- Strong display typography for screen titles; readable 14–16 sp body copy.
- Prefer solid tonal surfaces and restrained edge highlights over heavy blur/glass effects.
- Use cyan/violet as accents, not as large continuous backgrounds.

## Information architecture

1. **Home** — clock/date, glanceable widgets, pinned apps, search and dock.
2. **Workspace** — ShinManager, file operations, recent files and project shortcuts.
3. **Tools** — ShinTools utilities and ToolsWeb.
4. **Keyboard** — ShinKey settings and keyboard entry point.
5. **Assistant** — AI entry point, with clear online status and offline fallback.
6. **Settings** — appearance, launcher layout, gestures, apps, permissions, backup, storage and module settings.

Navigation should expose the most frequent destinations first. Deep settings remain grouped by task rather than by implementation module.

## Screen specifications

### ShinLaunch — Home
- Large clock/date block paired with compact weather or system glance cards when those providers are configured.
- Main app grid remains wallpaper-aware and supports current drag/drop, folders, badges and widgets.
- Search becomes a prominent pill with a clear affordance and semantic label.
- Dock is a distinct elevated surface with restrained transparency.
- Keep pager gestures, edge-dwell page creation, widget resize/pick, app shortcuts and accessibility actions intact.

### ShinLaunch — Panel / Dashboard
- Responsive Bento grid: primary welcome/profile card, quick actions, device status, frequent apps and optional glance cards.
- Large cards reserved for high-value actions; secondary cards use compact density.
- Cards must preserve existing move, hide, reorder and settings affordances.

### ShinManager
- Workspace overview with recent work, storage summary and clearly separated tool categories.
- File, archive, APK and editor actions should be discoverable through task-oriented cards.
- Destructive operations require explicit confirmation and clear target names.
- Preserve existing module navigation and all underlying file/editor operations.

### ShinFile Manager
- File browser prioritizes location/breadcrumb, search, sort, view mode and selection state.
- File rows expose type, name, metadata and a consistent overflow menu.
- Multi-select actions appear in a contextual bottom action bar.
- Archive extraction/creation and copy/move/rename/delete retain their existing SAF permission behavior.
- Never imply access to Android-protected directories when the OS has not granted it.

### ShinTools
- Tool categories become compact Bento tiles with recognizable icons and one-line descriptions.
- Tool screens use consistent input, output, copy, clear and validation patterns.
- Offline tools remain usable without network access; online-only functions show explicit connectivity state.

### ToolsWeb
- Browser-like top controls remain compact: URL/search, navigation, reload and tabs where supported.
- Web content gets maximum viewport space.
- Network failures use a clear offline/error state rather than a blank surface.

### ShinKey
- Keyboard theme previews share the same palette and shape language.
- Keep key contrast, pressed state, suggestion strip and candidate text legible.
- Preserve IME lifecycle, input connections and system keyboard settings integration.

### Settings
- Group settings into Appearance, Home & Layout, Interaction, Apps & Search, Privacy & Access, Backup & Data, and About.
- Each setting row has a clear title, concise explanation, current value and accessible touch target.
- Use confirmation sheets for irreversible actions and inline feedback for reversible preferences.

## Component rules

- **BentoCard:** tonal surface, 24 dp radius, optional icon/eyebrow, title, supporting text and a single clear primary action.
- **ActionTile:** icon container, short label and optional status; minimum 48 dp target.
- **SectionHeader:** title plus optional concise action.
- **StatusPill:** text + icon; never rely on color alone.
- **EmptyState:** explain why the region is empty and provide one next action.
- **ErrorState:** state what failed, whether data is safe, and the recovery action.
- **BottomActionBar:** only appears when selection/context makes actions relevant.

## Motion and performance

- Use short, interruptible transitions (roughly 160–240 ms) for card and navigation feedback.
- Respect the existing animation speed and Reduce Motion settings.
- Avoid expensive blur, shader effects, oversized shadows and continuous background animation.
- Prefer lazy lists/grids and stable keys for large file/app collections.
- Do not animate large file thumbnails or all dashboard cards simultaneously on lower-end devices.

## Accessibility and content

- Maintain readable contrast for primary and secondary text.
- Every icon-only action needs a content description.
- Keep touch targets at least 48 dp and provide visible selected/focused states.
- Use text/icon in addition to status color.
- Support font scaling and long localized labels without clipping.
- Confirm destructive actions and announce operation results.

## Preservation constraints

The redesign must not remove or regress:
- Launcher pager, gestures, drag/drop, folders, widgets, badges and dock.
- Android SAF document access and user-granted directory permissions.
- File copy/move/rename/delete, ZIP creation/extraction and file-type routing.
- ShinManager editor, APK/archive and workspace capabilities.
- ShinTools offline utilities.
- ToolsWeb WebView behavior.
- ShinKey IME behavior.
- Existing settings persistence, backup/restore and account flows.

## Rollout and validation

1. Introduce shared tokens and theme foundation.
2. Migrate shared surfaces and navigation primitives.
3. Redesign Home and Panel, then Settings.
4. Redesign ShinManager and ShinFile Manager screens without changing their domain layer.
5. Migrate ShinTools, ToolsWeb and ShinKey.
6. Run Gradle unit tests and assemble debug APK.
7. Manually verify light/dark/dynamic themes, font scaling, Reduce Motion, gestures, widget flows, SAF permissions, archive operations and offline behavior.

A module is not considered migrated until its primary, empty, loading, error, selected and destructive-confirmation states are reviewed.


## Implementation status — single rollout branch

All implementation commits are kept on the single branch `redesign/premium-dark-bento` and proposed through PR #24. No per-module branches are created.

### Migrated in this rollout
- ShinLaunch: shared theme tokens, typography, spacing, reusable Bento components, Panel dashboard, launcher dock and settings surfaces.
- ShinManager: matching palette, home dashboard, settings preference groups, SAF browser, dual-pane dialog, file rows, tools lists, storage views and planned-feature empty state.
- ShinFile Manager: selected-folder workspace surface, file list rows, search and operation context styling. Existing SAF permission and ZIP workflows remain unchanged.
- ShinTools: utility dialog, tabs, result surfaces and offline privacy message.
- ToolsWeb: offline browser top bar and portal default theme/palette. Existing bundled assets and network isolation are preserved.
- ShinKey: default dark keyboard theme and settings palette in both standalone and unified app source sets.

### Validation notes
- The first CI run exposed an existing ToolsWeb compile error: the WebView client override did not match the project's available API. The implementation now uses the platform `WebViewClient` base class with the same request filtering logic.
- CI must pass on the latest branch head before this PR is considered complete.
- Emulator review remains necessary for small-screen layouts, font scaling, keyboard IME, SAF folder selection, archive operations and gesture/widget regressions.

### Completion criteria
1. Latest GitHub Actions run passes unit tests and debug APK assembly.
2. Emulator UI smoke test passes.
3. Review light/dark/dynamic settings and reduced-motion behavior.
4. Confirm the single PR contains all modules and no extra rollout branches.
