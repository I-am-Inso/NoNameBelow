# Hybrid local screen recognition — design

Date: 2026-12-14
Status: Approved by direct implementation request; device validation pending

## Intent
Improve recognition reliability without replacing the Kotlin/Android observe-decide-act engine. Combine structural computer vision, local Russian OCR, and the temporal confirmation already present in the engine. Immediate use cases: dungeon-entry menu disambiguation and floor-HUD descriptor reading.

## Current findings
- `DungeonScreenRecognizer` and `CombatScreenAnalyzer` already use bounded ROIs, color/geometry anchors and reference templates.
- `LocalFloorHudOcrReader` now uses Tesseract4Android 4.9.0 / Tesseract 5.5.1 with the pinned Apache-2.0 Russian `tessdata_fast` model; the former Latin-only ML Kit backend is not used.
- `FloorHudIdentityTracker` requires two consecutive high-confidence readings before accepting a new floor identity.
- `GameAutomationEngine` requires a second frame before the first entry-transition tap and verifies the expected state after every action.
- `DungeonEntryTemplateMatcher` provides the geometric target point. Its coarse normalized search now receives quarter-pixel per-axis refinement. OCR must never calculate or independently authorize a tap.

## Implementation and verification status (2026-12-14)
- Tesseract runtime/model, floor-HUD integration and entry-button OCR integration are implemented in the existing service/recognizer path; no second OCR engine was added.
- Entry recognition requires independent panel/action/back anchors and agreeing transforms. Strong anchors can confirm despite weak title contrast; partial anchors require fresh OCR evidence. Locked-menu handling remains fail-closed.
- Push CI #655 and PR CI #656 PASS on build commit `cb9d8820`: Kotlin core checks, 159 Android unit tests and debug APK packaging. Release `ci-build-655-1` is published (33.4 MB; SHA-256 `ddcf768549b52b75b0996015630cdd2a9045a9dfc515f1c442d829be7e6e0521`). A supervised real-game run confirmed geometric entry-menu recognition and HOME→menu→loading→FLOOR_MAP. It did not demonstrate `open-ocr`, and no `FLOOR_IDENTITY_INITIALIZED` event appeared; Russian OCR accuracy/latency remains unverified. The first frontier movement was stopped before its 15-second postcondition timeout.

## Approaches considered
1. Keep ML Kit Latin and add a second Cyrillic OCR engine — rejected for now because two OCR runtimes increase APK size, memory and CPU work.
2. Replace the current OCR backend with Tesseract 5 via Tesseract4Android and the Russian `tessdata_fast` model — selected: one local OCR engine, explicit Cyrillic support, small fast model, no cloud/runtime model download.
3. Add OpenCV plus a learned object detector — deferred until representative labeled game frames and device benchmarks justify it.

## Design
- Keep structural CV/template matching as the primary screen-state and coordinate source.
- Replace the Latin-only ML Kit backend with Tesseract4Android 4.9.0 / Tesseract 5.5.1, using the Apache-2.0 `rus` fast model generated into app assets at build time from pinned source commit `923915d4ced2a7235221788285785a29c4a42d4a`, verified against Git blob SHA-1 `b146cb2263acbc6383f8e92ea0ce759537687bb8`. Download and verify it during the build, then copy it once into app-private storage and initialize one reusable Tesseract instance.
- Run OCR only on bounded relevant regions and off the main thread. Reuse the same instance sequentially; never process concurrently on one native API instance.
- Read floor-HUD descriptor/layer/total from the existing badge ROI. Preserve the strict parser and two-frame floor identity tracker; propagate OCR confidence.
- When structural entry-menu analysis returns an ambiguous menu candidate, OCR only the known descend and back button ROIs. `СПУСТИТЬСЯ` and `НАЗАД` may corroborate an open menu only when panel/action/back geometric anchors also pass minimum checks and estimated transforms agree.
- OCR alone, text outside expected ROIs, low-confidence OCR, or disagreement with geometry returns UNKNOWN/WAIT. OCR never supplies tap coordinates; the matcher remains the only source of the descend point.
- Reuse a positive entry-menu OCR result for at most 900 ms while rechecking structural geometry on every new frame. Keep the existing two-frame first-action confirmation and postcondition checks in `GameAutomationEngine`; OCR cache reuse is not a substitute for the second geometric frame.
- Keep all processing on-device. No screenshot or OCR text is uploaded.

## Constraints and non-goals
- Kotlin/Android, package `com.nonamebelow.bot`, minSdk 26.
- No root, anti-cheat bypass, stealth, network-protocol manipulation or cloud OCR.
- Universal frame-relative ROIs; no device model, fixed resolution or density.
- No OpenCV/YOLO/ONNX in this change.
- Initial OCR model: Russian. Other game locales require a separately justified model.
- Record actual APK size and OCR latency from CI/device testing; do not claim performance until measured.

## Acceptance criteria
1. Cyrillic floor descriptors are preserved; malformed or low-confidence readings do not update floor identity.
2. OCR resolves an ambiguous open-entry menu only with expected Russian action/back labels plus independent geometric anchors.
3. OCR without matching geometry never exposes `DESCEND_DUNGEON`.
4. Tap point always comes from `DungeonEntryTemplateMatcher`.
5. Locked-menu behavior remains fail-closed.
6. Existing two-frame confirmation and postcondition checks remain intact.
7. Kotlin checks, Android unit tests and APK packaging pass on one exact commit before an APK is offered.
8. Physical-device OCR latency/accuracy and game behavior remain unverified until tested on Android.


## 2026-12-15 — Device validation of structural screen transitions

The installed CI APK was verified in the real game for HOME → open dungeon-entry menu → loading → DUNGEON_ENTRY → FLOOR_MAP. The menu was recognized by three independent geometric template anchors (panel, descend action and Back) with agreeing transforms; the diagnostics were `entry-menu=open`, so Russian OCR did not participate in this successful recognition. The matcher supplied the normalized descend target; OCR is not a coordinate source. The engine waited through loading/UNKNOWN frames and confirmed `POSTCONDITION_CONFIRMED FLOOR_MAP`.

This validates the structural entry recognition and click/postcondition pattern on the tested device. It does not validate HUD OCR: no `FLOOR_IDENTITY_INITIALIZED` event appeared. It also does not validate movement, since the frontier action was stopped before its 15-second timeout. Keep OCR as corroboration only and preserve the two-frame/action-postcondition guards.
