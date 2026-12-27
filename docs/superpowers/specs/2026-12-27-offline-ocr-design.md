# OCR Hybrid Design

## Intent
Make OCR in ShinTools usable without internet for both photos and PDF pages. Extracted text must remain ordinary selectable/copyable text. The user clarified that "one type" refers to a standard printed-font profile, not one language; preserve the existing Indonesian and English language choices.

## Goals
- Load Tesseract.js and its worker from packaged app assets.
- Load the matching WebAssembly core locally, including all four v5 core variants.
- Bundle Indonesian and English trained data so both existing language choices work offline.
- Use the same local OCR runtime for image and PDF tools.
- Keep WebView network loads blocked; OCR must not need a first-run download.
- Give clear errors when packaged OCR assets are missing or cannot initialize.
- Keep extracted output editable, selectable, and copyable.

## Non-goals
- No API key, cloud OCR vendor, remote endpoint, or upload path is included.
- No promise to reproduce the font's visual appearance. OCR extracts text; it does not copy the font design.
- No handwriting/decorative-font accuracy guarantee. Standard printed text is the baseline target.
- No reduction of OCR languages to one language.

## Approaches
1. **Fully local Tesseract bundle (chosen):** package Tesseract.js v5.1.0, worker, four v5 WASM core files, and ind/eng trained data. It fits the existing offline-first WebView and avoids secrets, accounts, network permissions, and privacy risks.
2. **Hide OCR:** removes a broken feature but does not meet the requested functionality.
3. **Remote OCR service:** potentially broader recognition, but requires an endpoint, service operator, privacy policy, and credentials. The user has no API key, so this is not implementable as a working feature now.

## Architecture
- Keep ToolsWebScreen network blocking enabled.
- Store vendor assets under apps/ShinLaunch/app/src/main/assets/toolsweb/vendor/tesseract/.
- Configure Tesseract with explicit local workerPath, corePath, and langPath; do not use CDN fallback.
- Introduce a shared local OCR loader/helper in ToolsWeb assets if the existing HTML pages can share it through the local asset origin.
- Image OCR and PDF OCR call the same helper and retain their existing language selectors.
- Any future online provider must be a separately designed opt-in feature; it must not be implied as available in this change.

## Constraints
- Work only on branch next; do not modify main.
- Do not trigger GitHub Actions because billing previously blocked runs and user has not authorized a retry.
- Pin vendor versions and record upstream license/attribution.
- Do not commit placeholder, truncated, or invalid binary assets.
- Keep local WebView network access disabled.

## Acceptance criteria
- No OCR script, worker, core, or trained-data request points to a CDN or remote host.
- Image OCR initializes and returns text offline using both ind and eng.
- PDF OCR initializes and returns text offline using both ind and eng.
- PDF multi-page progress and text-copy behavior remain intact.
- Missing/corrupt local assets produce a useful error, not an internet prompt.