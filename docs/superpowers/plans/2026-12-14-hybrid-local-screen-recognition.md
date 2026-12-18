# Hybrid Local Screen Recognition Implementation Plan

> **For agentic workers:** execute task-by-task with test-first changes. Keep this work on the existing active branch.

**Goal:** Add reliable local Russian OCR as a supporting signal for the existing structural game-screen recognizer, without allowing OCR alone to authorize taps.

**Architecture:** Replace the current Latin-only ML Kit OCR backend with a reusable Tesseract4Android instance and bundled Russian fast model. Extend existing floor-HUD and dungeon-entry recognition paths; retain geometry as the source of targets and the engine's temporal/postcondition guards.

**Tech Stack:** Kotlin, Android, Tesseract4Android 4.9.0 / Tesseract 5.5.1, `tessdata_fast/rus.traineddata`, existing JUnit tests.

**Spec:** `docs/superpowers/specs/2026-12-14-hybrid-local-screen-recognition-design.md`

## Global Constraints
- All OCR and frame processing stays local on the phone.
- Use bounded frame-relative ROIs and a single sequential OCR instance.
- OCR is corroborating evidence only; geometric anchors remain mandatory.
- Never derive a tap coordinate from OCR.
- Preserve two-frame first-action confirmation, postcondition checks and fail-safe UNKNOWN behavior.
- No OpenCV/YOLO/ONNX or speculative vision dependency.
- Keep PR #10 OPEN/DRAFT; do not merge or retarget it.

## Review Focus
- Cyrillic descriptor is recognized without assuming a fixed dungeon name.
- Wrong/low-confidence button text cannot turn an unrelated screen into an open menu.
- Correct OCR text with missing/misaligned geometry cannot create a target.
- A locked menu cannot be upgraded to open by OCR.
- Missing/corrupt model, init failure, cancellation or close during OCR returns no reading and never crashes the observe loop.
- Slow OCR never runs on main thread or concurrently on the same native instance.

### Task 1: Test OCR evidence contracts
**Files:** modify `FloorHudOcrInterpreterTest.kt`; create `DungeonEntryOcrInterpreterTest.kt`; modify `CombatScreenAnalyzerTest.kt`.
**Interfaces:** `HudOcrLine(text, top, bottom, confidence)`; `DungeonEntryOcrEvidence(descendLabelConfidence, backLabelConfidence)`; `DungeonEntryOcrInterpreter.interpret(descendText, descendConfidence, backText, backConfidence)`.
- [x] Test Cyrillic descriptor, line-confidence propagation and malformed/low-confidence input.
- [x] Test that cached floor OCR timestamps do not count as independent confirmations.
- [x] Test Russian descend/back labels, punctuation normalization, unrelated text and low confidence.
- [x] Test OCR cannot resolve a menu without independent panel/action/back geometry.
- [x] Test stale OCR evidence is rejected and OCR-assisted menu confidence remains above the policy safety threshold.
- [ ] Run focused tests and observe expected RED before implementation.

### Task 2: Add bundled local Russian OCR runtime
**Files:** modify `app/build.gradle.kts`, `settings.gradle.kts`, `gradle/libs.versions.toml`, `LocalFloorHudOcrReader.kt`; add `app/src/main/assets/tessdata/rus.traineddata`; add Apache-2.0 notices.
**Interfaces:** `LocalFloorHudOcrReader(context: Context)`; existing `FloorHudFrameReader.read(frame)`; new `DungeonEntryTextFrameReader.readEntryMenu(frame)`.
- [x] Add Tesseract4Android 4.9.0 from JitPack and remove the unsupported ML Kit Latin-only dependency.
- [x] Bundle the pinned `rus.traineddata` model and preserve its license.
- [x] Initialize lazily on IO, copy model to app-private storage and reuse one API instance.
- [x] Serialize native API access; close only after in-flight reads complete.
- [x] OCR only floor badge or entry-button ROIs, never the full screen.
- [x] Keep blocking native OCR work off the main thread.

### Task 3: Integrate OCR as corroborating evidence
**Files:** modify `CombatScreenAnalyzer.kt`, `DungeonScreenRecognizer.kt`, `FloatingBotOverlayService.kt`.
- [x] Invoke OCR only for structurally ambiguous entry-menu candidates.
- [x] Require expected button labels plus independent geometric panel/action/back anchors and agreeing transforms.
- [x] Keep descend coordinate from the template matcher only.
- [x] Pass one OCR reader to floor-HUD and entry-menu paths.
- [x] Initialize the Android-dependent reader after service attachment and close it safely.

### Task 4: Verify and document
**Files:** modify `docs/PROJECT_ROADMAP.md`, `docs/adr/ADR-004-native-android-game-bots-and-isometric-navigation-roadmap.md`; CI workflow only if test-report retention is needed.
- [x] Run the full Android unit-test suite; focused cases are included in the suite.
- [x] Resolve the shifted-entry-menu regression from CI diagnostics without lowering template thresholds or weakening the test.
- [x] Run Kotlin core checks and all Android unit tests on app-code commit `fd7e5157`; build and package debug APK on exact build commit `cb9d8820` after successful push CI.
- [x] Record third-party licenses, CI, app/build commits, APK size (33,367,644 bytes), release and SHA-256; device/game OCR behavior remains unverified.
- [x] Keep PR #10 OPEN/DRAFT; no APK was published before exact-commit CI PASS.


## Implementation status — 2026-12-14

- The Russian OCR runtime, model acquisition/hash verification, bounded ROI readers, shared service lifecycle and both HUD/entry-menu integration paths are present in code.
- Regression investigation found two independent causes in the shifted-menu test: coarse offset quantization reduced the button-template score; after pixel refinement, a fixed title-ratio gate still rejected a menu whose three geometric anchors were strong. The matcher now refines offsets in quarter-pixel steps, and the analyzer allows strong independent anchors to confirm without title contrast. Partial matches still require title or OCR evidence.
- Added/updated tests cover strong geometry without title contrast, OCR resolution of partial geometry, stale OCR rejection, no OCR-only target, and locked-menu fail-closed behavior.
- Push CI #653 and PR CI #654 PASS for code commit `fd7e5157` (Kotlin core checks + 159 Android unit tests). The commit was tagged `[no-apk]`; the next normal push commit is intended to build and publish the APK after CI PASS.
- Physical-device OCR accuracy/latency and real-game entry have not been tested.


## APK build result — 2026-12-14

- Push CI #655 and PR CI #656 PASS. Kotlin core checks, all 159 Android unit tests and debug APK packaging succeeded.
- Published pre-release: `ci-build-655-1`, source commit `cb9d8820c8eac010427f79960b9b5f4a37b3ea74`.
- APK: 33,367,644 bytes; SHA-256 `ddcf768549b52b75b0996015630cdd2a9045a9dfc515f1c442d829be7e6e0521`.
- Device install, OCR latency/accuracy and real-game dungeon entry are still pending.


## First real-device result — 2026-12-14

- User installed release `ci-build-655-1` and confirmed it reached the in-game floor map.
- Log confirms two-frame geometric open-menu match, DESCEND dispatch, loading UNKNOWN wait, DUNGEON_ENTRY, FLOOR_MAP and `POSTCONDITION_CONFIRMED FLOOR_MAP`.
- Entry diagnostics did not contain `open-ocr`; Russian entry-button OCR was not exercised. No `FLOOR_IDENTITY_INITIALIZED` event appeared during the repeated FLOOR_MAP frames, so the HUD OCR path is not yet validated on device.
- One MAP_FRONTIER action was dispatched; the user stopped 7.774 seconds later, before the 15-second movement timeout. No movement success/failure can be concluded.


## Follow-up device result — 2026-12-15

- User confirms correct screen identification and transitions. The JSONL from the supervised run supports this for HOME → menu → loading → DUNGEON_ENTRY → FLOOR_MAP.
- Successful menu classification was structural (`entry-menu=open`), using panel/action/Back template anchors with agreeing transforms; it was not an OCR-assisted (`open-ocr`) decision.
- Descend click coordinates came from the template match, then were dispatched in captured-frame coordinates. Loading/UNKNOWN was handled by waiting, and FLOOR_MAP was confirmed as the postcondition.
- This is device/game validation of entry recognition and clicks. It is not proof of OCR HUD initialization or movement/navigation; no `FLOOR_IDENTITY_INITIALIZED` appeared and the first frontier action was stopped before the 15 s timeout.
