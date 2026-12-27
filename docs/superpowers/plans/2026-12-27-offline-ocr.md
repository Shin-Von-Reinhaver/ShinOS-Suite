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
- [ ] Replace the obsolete Tesseract design/plan with this ML Kit architecture.
- [ ] Add the pinned bundled ML Kit text-recognition dependency.
- [ ] Add bundled-model attribution/license information if required by upstream package metadata.

### Task 2 — Add native OCR bridge
- [ ] Write tests first for OCR payload validation: token mismatch, malformed data URI, unsupported MIME, encoded size cap, invalid request ID.
- [ ] Add a small validator with a hard maximum payload size and bounded decoded image dimensions.
- [ ] Add a native bridge that decodes the image, invokes ML Kit Latin recognizer asynchronously, and returns text/errors to JavaScript.
- [ ] Scope token injection to trusted local tool pages only; keep untrusted preview sandbox isolated.
- [ ] Close recognizer and avoid retaining WebView after screen disposal.

### Task 3 — Add shared JavaScript OCR client
- [ ] Write static contract tests for bridge API and no Tesseract/CDN references.
- [ ] Add a shared local helper that sends a canvas/image data URL and resolves text/errors.
- [ ] Reject calls when native bridge is unavailable; no network fallback.

### Task 4 — Migrate photo OCR
- [ ] Remove Tesseract CDN loading and internet-required copy.
- [ ] Preserve preprocessing, progress feedback, editable result, copy, and save.
- [ ] State that Latin OCR recognizes Indonesian and English together.

### Task 5 — Migrate PDF OCR
- [ ] Remove Tesseract CDN loading and internet-required copy.
- [ ] Reuse the shared native bridge for each rendered selected page sequentially.
- [ ] Preserve page order, page labels, progress, editable result, copy, and save.

### Task 6 — Verify and document
- [ ] Run focused tests and all locally available checks if execution environment permits.
- [ ] Inspect the diff for token leakage, untrusted preview exposure, payload limits, licensing, and network use.
- [ ] Update README and feature audit.
- [ ] Record that Gradle build, APK, and device checks remain unverified if unavailable.
- [ ] Commit only to `next`.

## Review focus
- WebView bridge token must not be injected into untrusted preview frames.
- Image payload validation must happen before expensive allocation/decoding.
- ML Kit calls must not block the UI thread.
- PDF page processing must remain sequential and preserve ordering.
- WebView disposal must release recognizer and avoid callbacks into a destroyed view.
