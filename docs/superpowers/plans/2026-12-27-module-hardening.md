# ShinOS Module Hardening

**Date:** 2026-12-27  
**Branch:** `next`  
**Status:** Implementation items in this plan are committed; runtime verification is intentionally deferred.

## Workflow

1. Inspect the current `next` branch and module boundaries.
2. Identify concrete correctness, data-safety, and offline-first issues.
3. Implement targeted changes alongside regression coverage.
4. Re-read committed sources and perform static contract checks.
5. Do not modify `main` or trigger GitHub Actions without explicit approval.

## ShinManager — SAF root safety

- Resolve the selected document through the granted tree before checking whether it is the tree root.
- Protect the actual root document URI returned by `DocumentFile.fromTreeUri`; the tree URI and root document URI are not necessarily identical.
- Reject moving the root before copying any content.
- Reject deleting the root document.
- Add regression coverage for root-document URI equality and the distinct tree URI form.

## OSCore — local JSON persistence

- Write JSON to a temporary file in the same directory.
- Flush the temporary file to disk before replacing the destination.
- Prefer an atomic filesystem move and fall back to a replace move only when atomic moves are unsupported.
- Never delete the previous destination as a precondition for installing the new file.
- Clean up only the temporary file after a failed write.
- Add regression coverage for successful replacement and preserving the previous file when replacement fails.

## ShinTools — offline asset contract

- Remove Google Fonts and Google Fonts static-host link dependencies from bundled ToolsWeb home, image, PDF, and video pages.
- Keep font rendering on available device/system fonts so these pages do not depend on blocked CDN requests.
- Correct stale help/translation copy that described OCR or decorative fonts as requiring a first-time internet download.
- Add an asset-contract check that rejects remote Google Fonts references.

## Validation record

- Static source checks: passed for the SAF root guards, JSON replacement flow, regression-coverage presence, and removal of Google Fonts references.
- Gradle/JUnit and GitHub Actions were not run. Runtime verification is deferred and is not part of the active implementation queue.

## Active implementation focus

- Continue improving ShinManager's file-operation correctness and archive safety.
- Complete split APK preflight validation, including manifest dependency relationships and version/targeting consistency, before presenting a set as install-ready.
- Review asynchronous file-inspection controllers for stale-result races and cancellation behavior.
- Continue offline-first migration of useful ToolsWeb utilities into native ShinTools where it materially improves integration.
- Keep user-facing feature status accurate: implemented, limited, or planned; do not present placeholders as working tools.
