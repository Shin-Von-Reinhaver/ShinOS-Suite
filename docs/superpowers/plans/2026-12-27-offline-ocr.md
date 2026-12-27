# Offline OCR Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make photo and PDF OCR work fully offline in ShinTools.

**Architecture:** Vendor the pinned Tesseract.js runtime, worker, v5 WebAssembly cores, and Indonesian/English trained data. A shared local helper initializes OCR from app assets; both existing tools use it without enabling network access.

**Tech Stack:** Android assets, WebViewAssetLoader, HTML/JavaScript, Tesseract.js 5.1.0, Tesseract.js-core 5.1.0.

**Spec:** docs/superpowers/specs/2026-12-27-offline-ocr-design.md

## Global Constraints
- Work only on next.
- Keep settings.blockNetworkLoads = true.
- Keep Indonesian and English OCR choices.
- Do not add an API key, remote endpoint, or photo-upload behavior.
- Do not use GitHub Actions.

## Review Focus
- Offline initialization when no network is available.
- Indonesian and English language data path resolution.
- PDF page loops reusing the worker without losing page order/progress.
- Image/PDF errors when a vendor file is missing or corrupt.
- Android WebView local asset URL resolution and worker cross-origin behavior.

---
### Task 1: Vendor the pinned OCR runtime

**Files:**
- Create: apps/ShinLaunch/app/src/main/assets/toolsweb/vendor/tesseract/tesseract.min.js
- Create: apps/ShinLaunch/app/src/main/assets/toolsweb/vendor/tesseract/worker.min.js
- Create: apps/ShinLaunch/app/src/main/assets/toolsweb/vendor/tesseract/core/*
- Create: apps/ShinLaunch/app/src/main/assets/toolsweb/vendor/tesseract/lang/ind.traineddata.gz
- Create: apps/ShinLaunch/app/src/main/assets/toolsweb/vendor/tesseract/lang/eng.traineddata.gz
- Modify: THIRD_PARTY_NOTICES.md

**Interfaces:**
- Provides local runtime URLs rooted at /assets/toolsweb/vendor/tesseract/.
- Pins both Tesseract.js and tesseract.js-core to 5.1.0.

- [ ] Fetch official npm package artifacts and verify package version, license, file sizes, and SHA-256 before committing.
- [ ] Include all four core files required by v5.
- [ ] Include ind and eng trained data.
- [ ] Add upstream attribution/license notice.
- [ ] Reject any download that is HTML/error content or does not match the expected artifact.

### Task 2: Add a shared local OCR loader

**Files:**
- Create: apps/ShinLaunch/app/src/main/assets/toolsweb/vendor/tesseract/shin-ocr.js
- Create: apps/ShinLaunch/app/src/test/.../OcrAssetContractTest.kt (use the repository's existing test package/layout)

**Interfaces:**
- window.ShinOcr.createWorker(language, logger) returns a Tesseract worker promise.
- It configures explicit local workerPath, corePath, and langPath.
- It accepts only ind and eng; rejects unsupported language values.
- No network fallback.

- [ ] Write static contract tests for local paths, allowed languages, and no CDN references; verify they fail against current HTML/runtime.
- [ ] Implement the shared loader with bounded, explicit local paths and clear initialization errors.
- [ ] Run the focused test and repository-available static checks.

### Task 3: Migrate photo OCR

**Files:**
- Modify: apps/ShinLaunch/app/src/main/assets/toolsweb/tools/image-tools.html
- Test: extend OCR asset contract tests.

- [ ] Remove the CDN script and load the local runtime/helper.
- [ ] Replace direct Tesseract.recognize use with the shared worker API.
- [ ] Preserve Indonesian/English selection, image preprocessing, confidence display, and copyable text.
- [ ] Ensure worker termination on completion/error and no misleading internet-required message.
- [ ] Verify local script references and language wiring.

### Task 4: Migrate PDF OCR

**Files:**
- Modify: apps/ShinLaunch/app/src/main/assets/toolsweb/tools/pdf-tools.html
- Test: extend OCR asset contract tests.

- [ ] Remove the CDN script and load the local runtime/helper.
- [ ] Reuse one worker across selected PDF pages; preserve page order and progress.
- [ ] Preserve Indonesian/English selection and copy/save output.
- [ ] Terminate the worker on completion/error and show actionable local-asset errors.
- [ ] Verify no remote OCR dependencies remain.

### Task 5: Verify and document

**Files:**
- Modify: docs/SHINOS_FEATURE_AUDIT.md
- Modify: README.md if OCR behavior needs user-facing documentation.

- [ ] Run the focused static tests and all locally available tests without Actions.
- [ ] Inspect the final diff for licensing, asset integrity, accidental network use, and excessive APK growth.
- [ ] Record any unavailable build/device checks explicitly; do not claim runtime verification without it.
- [ ] Commit changes to next only.