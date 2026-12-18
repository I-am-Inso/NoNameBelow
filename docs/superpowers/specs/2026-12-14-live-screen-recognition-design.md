# Live screen recognition and fresh-frame diagnostics

Date: 2026-12-14
Status: Implementation complete; CI PASS; physical-device verification pending

## Intent

Make the bot classify the screen currently visible in No Name Below and expose whether the displayed classification comes from a recent, successfully analyzed capture frame. Fix the confirmed false negative on the dungeon-entry menu shown in the user's 2026-12-14 screenshot.

## Evidence

The supplied local screenshot is 691×1536. Applying the current recognizer's exact normalized ROIs, sample step and RGB predicates gives:

- Entry-menu title light-neutral ratio: 7.598% (required 6.0%) — passes.
- Descend-button warm-gold ratio: 3.926% (required 4.5%) — fails.
- Back-button warm-gold ratio: 3.365% (required 2.5%) — passes.
- Minimap warm-gold ratio: 0.0795% (must be below 2.0%) — passes.
- HOME enter-text warm-gold ratio: 2.647% (required 2.0%) — passes.
- HOME enter-icon warm-gold ratio: 0.0777% (required 1.5%) — fails.

Therefore this exact frame must not be classified as HOME, but the current entry-menu detector rejects it because the descend-button threshold is too high. The overlay currently displays only the last completed observation and does not show the analyzed frame timestamp/age or distinguish received frames from analyzed frames. Its one-second analysis throttle also delays reaction to a screen transition.

## Goals

- Recognize the supplied entry-menu screen as DUNGEON_ENTRY_MENU and expose only DESCEND_DUNGEON as its actionable target.
- Keep HOME detection from overriding stronger, distinct known screen classifications.
- Add a real-frame regression fixture derived from the supplied screenshot, kept in this private repository and processed locally.
- Make the overlay diagnostics distinguish received and analyzed frames and display the last analyzed frame age so stale status is visible.
- Reduce the floating overlay's footprint, text size and button height while preserving readable status and emergency controls (210–220 dp status width, 40 dp controls).
- Reduce the fixed analysis throttle from 1000 ms to a responsive bounded interval while retaining one in-flight analysis and stale-frame fail-safe behavior.
- Ensure a processed UNKNOWN/stale result replaces the previous displayed state rather than leaving a misleading old HOME label.

## Non-goals

- No full rewrite of GameAutomationEngine or a parallel state machine.
- No cloud vision, paid API, external frame transfer, YOLO/ONNX model, or new CV dependency.
- No changes to tap coordinates, input transport, focus guard, navigation planner, or emergency-stop semantics.
- No claim of real-time correctness on the phone until the updated APK is exercised in the game.

## Approaches

1. **Tune the existing structural recognizer and instrument its live loop — selected.** This fixes the measured false negative with a screenshot-backed test and adds frame-age evidence without introducing a second perception system or a dependency.
2. Add OCR/template matching/OpenCV as part of this fix — deferred. The current screenshot already identifies the immediate threshold defect; a larger CV stack is not justified until a local representative frame set demonstrates where structural anchors still fail.
3. Replace the entire automation architecture — rejected. GameAutomationEngine already implements observe → decide → guarded action → visual postcondition; the present failure is in screen classification and live-observation visibility, not proof that the entire engine is unusable.

## Design

- Evaluate the dedicated structural screen states (entry menu, loading, combat, combat result) before HOME so a HOME heuristic cannot mask a more specific recognized state.
- Calibrate the descend-button threshold against the measured real frame, retaining the independent title, back-button and minimap checks. The regression test must assert both the classified state and the exact normalized descend target.
- Keep a compact test-only fixture derived from the supplied screenshot. It stores a compressed one-bit match mask for each pixel sampled by the four menu ROIs. The JVM test reconstructs canonical matching/non-matching colors at those exact coordinates, preserving the measured ratios without storing the full screenshot. The full screenshot is not copied into the repository; no network transfer is added.
- In FloatingBotOverlayService, count received frames separately from completed analyses, show the last analyzed frame age and current observation, and make the analysis throttle 250 ms. Keep the existing single in-flight analysis guard and GameAutomationEngine stale-frame check. Compact the overlay using smaller padding, typography and 40 dp controls without removing Pause/Resume/Stop.
- Keep all decision logic on-device. No action is authorized by diagnostic telemetry alone.

## Constraints

Kotlin/Android, package com.nonamebelow.bot; MediaProjection + AccessibilityService; local on-device processing; universal frame-relative geometry; unknown, stale or low-confidence observations fail safe; PR #10 stays OPEN/DRAFT and is not merged.

## Acceptance criteria

1. The screenshot-backed fixture preserves the exact ROI predicate mask: the measured 3.926% descend-button ratio is below the former 4.5% threshold. The regression test passes with the corrected 3.0% threshold.
2. The screenshot is never classified as HOME.
3. The recognized menu exposes DESCEND_DUNGEON at normalized (0.50, 0.928); no unrelated tap target is exposed.
4. Overlay telemetry reports received-frame count, analyzed-frame count and age of the last analyzed frame; stale/unknown observations visibly replace prior state.
5. Focused and full Android unit tests pass on the exact commit. APK packaging is intentionally skipped for commits marked [no-apk].
6. CI passes for the exact commit; no APK is generated or published during this code-review phase.
7. Physical-device/game verification is explicitly recorded separately.


## Verification record

- Push CI [#557](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49313510604) and PR CI [#558](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49313522103): PASS for source commit `8422a402e7f8989e1984897d5eadbd33a2defdf8`.
- Kotlin core checks and the full Android unit-test suite passed. The debug APK build and release steps were skipped by the `[no-apk]` policy.
- Physical-device and in-game verification remain pending.


## HOME false-positive regression guard — 2026-12-18

- A HOME color candidate is no longer sufficient when any independent dungeon HUD cue is present (floor badge, minimap gold, or HUD gold). If the complete floor-map signature is present, FLOOR_MAP wins; if only partial conflicting evidence exists, the frame remains UNKNOWN rather than authorizing the HOME tap.
- This prevents decorative gold regions in dungeon gameplay from resetting floor-local navigation memory and dispatching the fixed HOME-entry coordinate.
- The recognizer records a compact `home-candidate-suppressed` diagnostic with the relevant ratios when this conflict occurs.
- Test-first RED: `homeColoredDecorationsCannotOverrideRecognizedDungeonAnchors` failed on commit `7c20019`; exact implementation `b857260d6d927807fe4a086e21fbbfaf8e91c91a` passed exact-head PR CI #1239.
- Device/game verification remains pending.
