# ShinOS Module Hardening

**Date:** 2026-12-27  
**Branch:** `next`  
**Status:** Implementation complete; Gradle/JUnit execution pending.

## Workflow

1. Inspect the current `next` branch and module boundaries.
2. Identify concrete correctness, data-safety, and offline-first issues.
3. Implement the smallest targeted changes with regression tests.
4. Re-read the committed sources and perform static contract checks.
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
- Add tests for successful replacement and for preserving the previous file when replacement fails.

## ShinTools — offline asset contract

- Remove Google Fonts and Google Fonts static-host link dependencies from the bundled ToolsWeb home, image, PDF, and video pages.
- Keep font rendering on available device/system fonts so these pages do not depend on blocked CDN requests.
- Correct stale help/translation copy that described OCR or decorative fonts as requiring a first-time internet download.
- Add an asset-contract test that rejects remote Google Fonts references.

## Validation record

- Static source checks: passed for the SAF root guards, JSON replacement flow, regression-test presence, and removal of Google Fonts references.
- Gradle/JUnit: not executed in this session; no local build environment was used.
- GitHub Actions: not triggered.

## Follow-up backlog

- Evaluate an actually offline font-identification approach (model/data licensing, APK size, supported scripts, and device performance) before presenting font recognition as implemented.
- Run the ShinLaunch unit-test suite and Android build locally or in an explicitly approved CI run.
- Continue the next development cycle in this order: Superpowers workflow, ShinManager, OSCore, then ShinTools.
