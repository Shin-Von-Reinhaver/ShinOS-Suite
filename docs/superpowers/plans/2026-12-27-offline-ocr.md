# Offline OCR Implementation Plan

**Goal:** Replace the currently broken CDN-based photo/PDF OCR with bundled offline ML Kit OCR.

**Architecture:** Android ML Kit Text Recognition v2 bundled Latin model, exposed through a token-protected and size-bounded bridge to trusted local ToolsWeb pages. Photo and PDF tools share a small JavaScript client.

**Dependency:** `com.google.mlkit:text-recognition:16.0.1` (bundled Latin model).

**Spec:** docs/superpowers/specs/2026-12-27-offline-ocr-design.md

## Global constraints
- Work only on `next`.
- Keep `settings.blockNetworkLoads = true`.
- No API key, remote OCR endpoint, photo upload, or broad storage permission.
- User-selected HTML previews must not receive the OCR token.
- Do not run GitHub Actions.
- Do not claim tests/build/device success without actual execution.

## Tasks

### Task 1 — Update design and dependency
- [x] Replace the obsolete Tesseract design/plan with this ML Kit architecture.
- [x] Add the pinned bundled ML Kit text-recognition dependency.
- [x] Add the upstream ML Kit documentation and terms-review note to THIRD_PARTY_NOTICES.md.

### Task 2 — Add native OCR bridge
- [x] Add OCR payload validation tests for token mismatch, malformed data URI, unsupported MIME, encoded size cap, and invalid request ID (not run).
- [x] Add a strict payload validator and bounded bitmap decoding.
- [x] Add the native asynchronous ML Kit bridge and JavaScript callback path.
- [x] Scope OCR token injection to trusted local tool pages; preserve the untrusted preview sandbox.
- [x] Close the recognizer before destroying the WebView.

### Task 3 — Add shared JavaScript OCR client
- [x] Add static contract tests for the shared bridge and no Tesseract/CDN references (not run).
- [x] Add the shared local helper for canvas-to-JPEG and native result callbacks.
- [x] Reject unavailable bridge calls and provide no network fallback.

### Task 4 — Migrate photo OCR
- [x] Remove Tesseract CDN loading and first-run internet-required OCR copy.
- [x] Preserve image preprocessing, progress, editable result, copy, and save.
- [x] State that Latin OCR recognizes Indonesian and English together.

### Task 5 — Migrate PDF OCR
- [ ] Remove Tesseract CDN loading and internet-required copy.
- [x] Reuse the shared native bridge sequentially for each selected rendered page.
- [x] Preserve PDF page order/labels/progress and existing editable/copy/save controls.

### Task 6 — Verify and document
- [ ] Run focused JUnit tests and Gradle build when a local Gradle environment is available.
- [x] Inspect source paths and run static contract checks for token scope, payload bounds, no CDN/network fallback, and WebView network blocking.
- [x] Update README, feature audit, and third-party notices.
- [x] Record that tests, Gradle build, APK, and device checks remain unverified.
- [x] Commit source and documentation changes only to `next`.

## Review focus
- WebView bridge token must not be injected into untrusted preview frames.
- Image payload validation must happen before expensive allocation/decoding.
- ML Kit calls must not block the UI thread.
- PDF page processing must remain sequential and preserve ordering.
- WebView disposal must release recognizer and avoid callbacks into a destroyed view.
