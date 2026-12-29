# Offline OCR Design

## Intent
Make photo and PDF OCR in ShinTools work offline after installation. Extracted text remains ordinary selectable, editable, copyable text. The user clarified that "one type" refers to a standard printed-font profile, not one language; Indonesian and English must both be recognized.

## Chosen approach
Use Google ML Kit Text Recognition v2 with the bundled Latin model:
- Dependency: `com.google.mlkit:text-recognition:16.0.1`.
- The model is packaged with the app and is available immediately after installation.
- The Latin recognizer handles Indonesian and English together; there is no language dropdown because this API selects script, not individual languages.
- No API key, cloud endpoint, upload, or first-run model download.
- This change is offline OCR. A future online enhancement requires a separately designed provider and credentials; do not imply that it exists.

## Architecture
- Android native layer owns ML Kit recognizer and image decoding.
- A narrowly scoped JavaScript bridge accepts only bounded base64 image data and returns recognized text to the originating bundled tool page.
- A random per-screen token protects bridge calls. Inject the token only into bundled `/assets/toolsweb/tools/` pages; do not inject it into user-selected HTML previews.
- Keep `settings.blockNetworkLoads = true`, file access restrictions, and existing opaque sandbox for user-selected HTML.
- Image OCR sends the preprocessed photo to the native bridge.
- PDF OCR rasterizes selected pages in JavaScript and sends one page at a time, preserving page order and progress.
- OCR output remains in existing textareas and existing copy/save actions.

## Resource and security limits
- Reject malformed data URLs and non-image MIME types.
- Bound encoded image input before decoding; bound decoded bytes and bitmap dimensions/pixel count. Compute the decoded pixel budget using rounded-up sampled dimensions, matching BitmapFactory's allocation behavior for odd source dimensions.
- Do not accept arbitrary file paths, URLs, shell commands, or network requests through the bridge.
- Handle native recognizer errors and WebView disposal without retaining the screen.
- Close the recognizer when the screen is disposed.

## Non-goals
- No font-file extraction or reproduction of visual font appearance.
- No handwriting/decorative-font accuracy guarantee; standard printed Latin text is the baseline.
- No cloud OCR or online font-identification service in this change.
- No expansion of Android storage permissions.

## Constraints
- Work only on branch `next`; do not modify `main`.
- Do not trigger GitHub Actions because billing previously blocked runs and the user has not authorized a retry.
- Do not claim a build, device test, or runtime OCR verification unless actually performed.

## Acceptance criteria
- ML Kit bundled Latin dependency is configured.
- No Tesseract CDN script, Tesseract runtime reference, or misleading first-run internet message remains in photo/PDF OCR.
- Both tools call the same native OCR bridge.
- Indonesian and English are described as supported together by Latin recognition.
- PDF multi-page page order/progress and copy/save remain intact.
- Oversized/invalid bridge input is rejected; user-selected HTML preview does not receive the OCR token.
- Static checks/tests are run where possible; unavailable Gradle/build/device checks are explicitly reported.
