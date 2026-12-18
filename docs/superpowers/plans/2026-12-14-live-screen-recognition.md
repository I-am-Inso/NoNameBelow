# Live screen recognition and fresh-frame diagnostics Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans or superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Correct the measured dungeon-entry-menu false negative and make the overlay show whether its screen classification is fresh.

**Architecture:** Extend the existing DungeonScreenRecognizer/CombatScreenAnalyzer and instrument the existing FloatingBotOverlayService frame loop. Keep GameAutomationEngine as the sole observe-decide-act loop; no parallel recognizer or new runtime dependency.

**Tech Stack:** Kotlin, Android MediaProjection, existing JVM unit tests, GitHub Actions.

**Spec:** `docs/superpowers/specs/2026-12-14-live-screen-recognition-design.md`

## Global Constraints

- Keep all game-frame processing and decisions local on-device.
- Use normalized frame-relative ROIs; do not hard-code device model, resolution or density.
- Unknown, stale or low-confidence frames must never authorize taps.
- Keep the existing single in-flight analysis guard and emergency-stop/focus guard.
- Keep PR #10 OPEN/DRAFT; do not merge or close it.

## Review Focus

- A menu screenshot with a partially textured/gold descend button must still classify correctly without weakening unrelated HOME recognition.
- A genuine HOME frame must still be classified as HOME and retain its existing target.
- A loading/combat frame must not be misclassified as HOME due to overlapping decorative colors.
- A stale frame or recognizer exception must not leave a previous HOME status presented as current.
- A slow analysis must not cause concurrent processing or allow old queued frames to replace newer observations.

---

### Task 1: Screenshot-backed dungeon-entry recognition regression

**Files:**
- Create: `app/src/test/resources/fixtures/dungeon-entry-menu-2026-12-14.samples.gz.b64`
- Modify: `app/src/test/java/com/nonamebelow/bot/automation/CombatScreenAnalyzerTest.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/DungeonScreenRecognizer.kt` (only if state precedence needs adjustment)
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/CombatScreenAnalyzer.kt`

**Interfaces:**
- Preserve `CombatScreenAnalyzer.classify(ScreenFrame): CombatVisualState`.
- Preserve `DungeonScreenRecognizer.recognize(ScreenFrame): GameObservation`.
- Preserve the existing DESCEND_DUNGEON normalized point (0.50, 0.928).

- [x] Add a JVM test that reconstructs a real ScreenFrame from the exact per-sample predicate mask derived from the supplied screenshot and asserts DUNGEON_ENTRY_MENU, not HOME.
- [x] Assert the resulting GameObservation exposes only DESCEND_DUNGEON at (0.50, 0.928), and GameAutomationPolicy selects BotCommand.Tap(DESCEND_DUNGEON).
- [x] Confirm the real-frame descend ROI is 3.926%, below the former 4.5% threshold; the screenshot regression passes with the corrected 3.0% threshold.
- [x] Change only the necessary threshold/precedence so the real screenshot passes while the other structural anchors remain required.
- [x] Run focused recognizer tests and verify GREEN, including existing synthetic HOME/menu/loading/combat cases.
- [x] Commit the test fixture and recognizer fix.

### Task 2: Fresh-frame analysis telemetry and responsive cadence

**Files:**
- Modify: `app/src/main/java/com/nonamebelow/bot/platform/FloatingBotOverlayService.kt`
- Create: `app/src/main/java/com/nonamebelow/bot/platform/OverlayFrameDiagnostics.kt` (small immutable formatter/state helper only).
- Test: `app/src/test/java/com/nonamebelow/bot/platform/OverlayFrameDiagnosticsTest.kt`.

**Interfaces:**
- Preserve `CaptureServiceRuntime.frames` and `GameAutomationEngine.process(ScreenFrame)`.
- Keep one in-flight analysis job; do not process frames concurrently.
- Keep the engine's maximum-frame-age fail-safe.

- [x] Track received frames and completed analyses separately.
- [x] Display the last analyzed frame age and analyzed-frame count in the overlay diagnostic text.
- [x] Ensure an analysis result with null observation (including stale-frame rejection) replaces the previous screen label with an explicit unavailable/stale label.
- [x] Reduce `ANALYSIS_INTERVAL_MS` from 1000 ms to 250 ms; retain the single in-flight guard.
- [x] Verify no old observation is retained after a completed null/stale result and no concurrent analysis can start.
- [x] Add compact overlay sizing: tighter padding, smaller status/header text, 40 dp buttons and 210–220 dp bounded width while preserving Pause/Resume/Stop.
- [x] Run the full Android unit-test suite; inspect the diff and CI result for the exact commit. Do not run assembleDebug or publish an APK in this phase.
- [x] Update `docs/PROJECT_ROADMAP.md` with commit, CI, explicit no-APK status, device/game status and next step.

## Task 3: Compact floating overlay

**Files:**
- Modify: `app/src/main/java/com/nonamebelow/bot/platform/FloatingBotOverlayService.kt`

- [x] Reduce overlay padding, header/status font sizes, minimum width and button height without changing button actions or input safety.
- [x] Keep the emergency Stop and Pause/Resume controls visible and legible.

## Verification

- Focused and full Android unit tests: PASS in push CI [#557](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49313510604) and PR CI [#558](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49313522103).
- APK build: intentionally skipped for this phase (`[no-apk]` commit policy).
- GitHub Actions passed for exact source commit `8422a402e7f8989e1984897d5eadbd33a2defdf8`; APK build and release steps were skipped.
- Phone/game behavior remains unverified until the user installs that exact APK and observes HOME → dungeon-entry menu → descend → loading → floor map.


## Verification result (2026-12-14)

- Push #557 and PR #558: PASS for `8422a402e7f8989e1984897d5eadbd33a2defdf8`.
- APK build/release: skipped intentionally; no APK artifact was published for this source commit.
- Phone/game: not tested. Keep PR #10 OPEN/DRAFT.


## HOME false-positive regression guard — 2026-12-18

- [x] Reproduce a dungeon HUD frame with gold patches matching both HOME button ROIs; confirm the old recognizer incorrectly returns HOME.
- [x] Evaluate complete floor-map evidence before HOME and veto HOME when floor badge, minimap or HUD gold evidence is present.
- [x] Fail closed to UNKNOWN when only partial conflicting dungeon evidence exists; do not issue the HOME tap.
- [x] Add suppressed-candidate diagnostics and verify genuine HOME fixtures retain their existing target.
- [x] Exact-head PR CI #1239 for `b857260d6d927807fe4a086e21fbbfaf8e91c91a`: Kotlin Core Checks and Android Unit Tests PASS.
- [ ] Physical-device/game verification: pending.
