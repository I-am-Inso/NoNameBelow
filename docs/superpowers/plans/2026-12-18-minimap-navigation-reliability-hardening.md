# Minimap navigation reliability hardening — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make minimap frontier navigation recover cleanly from unconfirmed taps and reject ambiguous player localization before issuing movement input.

**Architecture:** Extend the existing `GameAutomationEngine`, `NavigationProgressTracker`, `DungeonScreenRecognizer`, `MinimapFrameAnalyzer`, and `FrontierRoutePlanner`; do not add another planner or input loop. Keep deferred minimap terminal attempts distinct from physically failed WALKABLE edges, and preserve the existing one-action/postcondition model.

**Tech Stack:** Kotlin, Android, existing JUnit test suite; no new dependencies.

**Spec:** `docs/superpowers/specs/2026-12-18-minimap-navigation-reliability-hardening-design.md`

## Global Constraints

- All image processing and decision-making remain local on the Android device.
- No root, anti-cheat bypass, stealth, protocol manipulation, cloud inference or external frame transfer.
- Use the existing 60×65 minimap grid, normalized captured-frame coordinates and existing MediaProjection/AccessibilityService input path.
- UNKNOWN remains unknown; a failed click is not proof of a wall.
- Keep one bounded action at a time; no blind retry or multi-tap burst.
- Preserve combat interruption, focus guard, stale-frame checks, pause/stop and emergency stop.
- Publish an APK only after exact-head Kotlin Core Checks and Android Unit Tests pass and the user has authorized the build. Device/game verification is never implied by CI.

## Review Focus

- Player already on a frontier: exact terminal reveal must confirm even though the player remains on the frontier.
- Minimap tap timeout: stale pending fields must not survive into resume or cause a repeated tap; a fresh confirmed intermediate WALKABLE position after partial progress must permit safe replanning.
- Unknown terminal versus wall: a failed attempt suppresses only that directed attempt and never marks the cell as physically blocked.
- Marker ambiguity: multiple plausible gold/violet components or tied nearest WALKABLE cells must yield no navigation target.
- Combat/focus interruption: must not be misclassified as a failed pathfinding attempt.

---

### Task 1: Correct minimap frontier postconditions and timeout lifecycle

**Files:**
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/GameAutomationPolicy.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/GameAutomationEngine.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/NavigationProgressTracker.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/DungeonScreenRecognizer.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/MinimapFrameAnalyzer.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/FrontierRoutePlanner.kt`
- Test: `app/src/test/java/com/nonamebelow/bot/automation/GameAutomationEngineTest.kt`
- Test: `app/src/test/java/com/nonamebelow/bot/automation/NavigationProgressTrackerTest.kt`
- Test: `app/src/test/java/com/nonamebelow/bot/automation/FrontierRoutePlannerTest.kt`

**Interfaces:**
- `NavigationMemoryAwareRecognizer.updateNavigationMemory(visitedCells, failedEdges)` remains backward-compatible; add a default minimap-attempt-memory method rather than replacing the existing method.
- `NavigationProgressTracker.deferredMinimapDestinations` exposes immutable directed frontier→terminal attempts.
- `FrontierRoutePlanner.propose(..., deferredMinimapDestinations)` filters only UNKNOWN terminal candidates; BFS over WALKABLE cells is unchanged.

- [ ] **Step 1: RED — already-at-frontier reveal test**
  - Added in this test-only checkpoint: `minimapFrontierRevealIsConfirmedWhenPlayerStartsOnFrontier`.
  - Expected current failure: no `MOVEMENT_CONFIRMED` event because the engine currently reuses the movement-progress anchor for reveal confirmation, while the policy correctly leaves that anchor null when `frontierCell == start`.
  - Run exact test and confirm the failure is the missing confirmation, not a compile/setup error.

- [ ] **Step 2: GREEN — preserve the current frontier as the progress anchor**
  - Keep `progressAnchorPlayerCell = proposal.frontierCell?.takeIf { it != proposal.start }` so the current player cell is never treated as movement progress.
  - Add a distinct `frontierRevealPlayerCell = proposal.frontierCell` and have the engine use it only for exact-terminal reveal confirmation. Keep exact-destination WALKABLE, same-frame snapshot, map-revision and confidence checks unchanged.
  - Run the focused test and the full Android unit suite.

- [ ] **Step 3: RED — timeout/resume regression**
  - Add an engine test that dispatches one minimap terminal, leaves it UNKNOWN until timeout, resumes, and proves the old pending action is not awaited or tapped again.
  - Add a planner test proving a deferred terminal is excluded while another frontier remains selectable; reverse direction and WALKABLE BFS remain unaffected.
  - Run tests and confirm they fail on current behavior.

- [x] **Step 4: GREEN — separate deferred minimap attempts from failed map edges**
  - Add floor-local directed deferred-terminal memory to `NavigationProgressTracker`.
  - Pass this memory to the recognizer/analyzer/planner using a backward-compatible interface extension.
  - On a minimap timeout, record the frontier→terminal attempt only while the terminal is still UNKNOWN; clear every pending movement field and timer exactly once.
  - Replan only from a fresh frame when the player remains at the last accepted progress cell and the current grid confirms it WALKABLE. This may be the original frontier or an intermediate cell after partial movement; it need not equal the original frontier. Pause when player/map evidence is missing, stale, contradictory or non-WALKABLE. Never infer a wall from the attempt.
  - Clear a deferred attempt only when that exact terminal becomes WALKABLE or a confirmed new floor/run resets navigation memory.
  - Run focused engine/tracker/planner tests and full Android unit tests.

- [x] **Step 5: Verify interruption and safety negatives**
  - Prove combat/focus/stop cancellation does not add a deferred attempt.
  - Prove unrelated map revisions do not clear a deferred terminal.
  - Prove a newly WALKABLE exact terminal clears deferral and becomes traversable.
  - Prove a missing player marker pauses without dispatching another action.

### Task 2: Make player-marker localization fail closed when ambiguous

**Files:**
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/MinimapFrameAnalyzer.kt`
- Modify: `app/src/test/java/com/nonamebelow/bot/automation/MinimapFrameAnalyzerTest.kt`
- Modify: `app/src/test/java/com/nonamebelow/bot/automation/MinimapRealScreenshotValidationTest.kt`

- [ ] **Step 1: RED — add candidate diagnostics tests**
  - Record all plausible gold/violet connected components across the ten existing real minimap fixtures, including area, bounds, aspect ratio, compactness and marker-to-grid alignment.
  - Add synthetic hard negatives with two equally plausible markers, a larger non-player gold/violet icon, and a marker equidistant from multiple WALKABLE cells.
  - Confirm ambiguity currently selects a candidate or produces an overconfident player cell.

- [x] **Step 2: GREEN — conservative unique marker selection**
  - Evaluate candidate components using evidence supported by the real fixture set.
  - Reject ambiguous/malformed candidates and non-unique nearest-cell snaps.
  - Added scale-relative top-center compass rejection and a narrow large-diffuse-glow exception measured from `door-top-2`; short dense passage bars remain negative. Existing confidence floor is retained. Confidence remains area-derived after geometry/uniqueness gates; full calibration and tied-snap rejection are still open limitations.
  - Preserve all ten annotated player locations and both supported capture scales.

- [x] **Step 3: Verify**
  - Run all minimap analyzer and real-screenshot validation tests.
  - Run full Android unit tests and Kotlin Core checks.
  - If the available real fixtures cannot distinguish player markers from other icons, leave the detector fail-closed and document the missing evidence rather than inventing thresholds.

### Task 3: Integration acceptance and device validation

- [ ] Review the full navigation path: frame freshness → player stabilization → grid → BFS/frontier → policy → coordinate transform → one tap → exact postcondition → memory update/replan.
- [ ] Verify side/diagonal/unknown-route hard negatives and current-frontier edge cases.
- [x] Verify timeout → deferred target → alternative route → no repeated tap in Android tests; physical-game confirmation remains pending.
- [x] Verify combat interruption and pause/resume preserve floor-local memory in Android tests.
- [x] Verify exact-head PR CI #1251 passes: Kotlin Core Checks, Android Unit Tests, APK build and release publication.
- [x] APK build/publication authorized by the user and completed only after exact-head CI PASS.
- [ ] Supervised device test: install `ci-build-1251-1`; verify one connected dark-corridor minimap tap, partial-progress timeout recovery, alternative target selection, exact minimap reveal and JSONL events.
- [ ] Do not mark minimap navigation game-verified until the supervised device test passes.

## Progress ledger

- 2026-12-18 audit: confirmed the current-frontier reveal check was incorrectly coupled to the movement-progress anchor, plus the minimap-timeout stale-pending branch. Player-marker candidate selection is largest-component/area-only with a radius-two WALKABLE snap.
- 2026-12-18 correction: separate `progressAnchorPlayerCell` from `frontierRevealPlayerCell`; per-floor deferred UNKNOWN terminal memory; timeout cleanup and replan from the last same-frame confirmed WALKABLE player cell, including intermediate progress; top-center compass exclusion and narrow large-diffuse player-glow exception. The `door-top-2` real fixture measured area 473, aspect 2.65 and fill 0.13; short solid passage bars remain negative. Exact-head CI #1251 (run `50298983373`) PASS; APK `ci-build-1251-1` published, SHA-256 `9e29b7a2cf546b099eb3b4bc4dd8be99232a576490d4ddb252ad63628c6f70a3`. No phone/game test yet.
