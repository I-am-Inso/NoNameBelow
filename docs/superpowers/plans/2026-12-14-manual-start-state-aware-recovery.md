# Manual start and state-aware recovery Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Keep capture permission separate from bot start and make the first action depend on a freshly confirmed game screen, with bounded re-observation retries.

**Architecture:** MainActivity prepares capture and shows an idle overlay. FloatingBotOverlayService starts the engine only from the user's overlay button. GameAutomationEngine records the initial screen, waits for a consistent second frame before the first tap, and retries failed UI transitions only after a new observation confirms the same source screen.

**Tech Stack:** Kotlin, Android MediaProjection, AccessibilityService, existing GameAutomationEngine/GameAutomationPolicy, GitHub Actions.

**Spec:** `docs/superpowers/specs/2026-12-14-manual-start-state-aware-recovery.md`

## Global Constraints

- Keep BotControlRuntime STOPPED after capture permission; no automated input before the overlay Start click.
- Preserve local-only frame processing and universal frame-relative coordinates.
- UNKNOWN/stale/low-confidence observations never authorize taps.
- Retry no more than 2 times after the original UI transition tap.
- Never merge or close PR #10.

## Review Focus

- Permission granted while the app is resumed: overlay appears but bot stays STOPPED.
- Capture service not yet publishing frames while STOPPED: Start remains available only after capture readiness.
- Start while already in COMBAT: no navigation tap.
- Start while already in FLOOR_MAP: wait for stable player/map evidence before movement.
- HOME/entry menu remains visible after a tap: fresh detection is required before each retry; after the retry limit the bot pauses.

---

### Task 1: Engine startup classification and bounded transition retry

**Files:**
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/GameAutomationEngine.kt`
- Test: `app/src/test/java/com/nonamebelow/bot/automation/GameAutomationEngineTest.kt`

**Interfaces:**
- Preserve `GameAutomationEngine.start()`, `process(ScreenFrame)`, and `AutomationResult`.
- Add no parallel state-machine component.

- [x] Add tests: `initialScreenIsClassifiedBeforeFirstTap`, `failedTransitionIsReobservedAndRetriedAtMostTwice`, `differentRecognizedScreenSupersedesPendingTransition`.
- [ ] Run the focused CI/unit test and confirm the new behavior fails before implementation.
- [x] Add initial classification event and require a second same-state frame before the first entry-control tap.
- [x] Track source state for UI transition taps; on timeout retry only while the current recognized state remains the source state.
- [ ] Verify the three tests and full Android unit-test suite.

### Task 2: Explicit manual start after capture preparation

**Files:**
- Modify: `app/src/main/java/com/nonamebelow/bot/MainActivity.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/platform/FloatingBotOverlayService.kt`

**Interfaces:**
- MainActivity starts capture and sends ACTION_SHOW only.
- Floating overlay's Start control is the only user action that calls BotControlRuntime.start()/resume().

- [x] Remove BotControlRuntime.start()/ACTION_START from the MediaProjection success callback.
- [x] When capture is already active, show the overlay without starting/resuming the bot.
- [x] Gate the overlay Start control on CAPTURING + enabled Accessibility; update its label/status for STOPPED, PAUSED and RUNNING.
- [x] Verify by code review that no permission callback or ACTION_SHOW path starts BotControlRuntime.

### Task 3: Project memory, CI and release

**Files:**
- Modify: `docs/PROJECT_ROADMAP.md`
- Modify: `docs/superpowers/plans/2026-12-14-manual-start-state-aware-recovery.md`

- [ ] Record final successful CI run, APK/release and SHA-256 (pending CI #465).
- [x] Record that phone/game verification is still pending.
- [ ] Review the final diff and inspect all CI jobs after CI #465 completes.
- [ ] Keep PR #10 OPEN/DRAFT and do not merge.

## Verification

- GitHub Actions Kotlin checks and Android unit tests must pass for the final source commit.
- Debug APK must be built by CI for that exact commit before providing its download link.
- Physical-device and in-game verification are separate and remain pending until observed.
