# Reuse Game Bot Vision and Navigation — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a conservative Kotlin navigation pipeline for No Name Below, reusing proven visual-tracking, map-segmentation, pathfinding, and progress-safety techniques without replacing the working Android capture/input layer.

**Architecture:** Keep MediaProjection, RGBA ScreenFrame, AccessibilityService and GameAutomationEngine. Add pure Kotlin minimap extraction/segmentation, confidence-aware occupancy grid, player continuity, pathfinding and no-progress guards. No movement is enabled until the map and player are validated against real gameplay frames.

**Tech Stack:** Kotlin/JVM, Android app, JUnit, existing ScreenFrame and NormalizedPoint abstractions. OpenCV is deferred until a measured need is demonstrated.

**Spec:** `docs/superpowers/specs/2026-12-13-reuse-game-bot-vision-navigation-design.md`

## Global Constraints

- Preserve the current MediaProjection and AccessibilityService implementation.
- All image coordinates remain normalized or explicitly tied to the source frame dimensions.
- Unknown map cells are blocked for route planning.
- Only positively recognized targets may become route goals.
- Initially issue one movement action, then re-observe and verify.
- Emergency stop always overrides pending actions.
- No automatic skill use in this iteration.
- Keep processing local and bounded; no cloud model calls or continuous video storage.

## Review Focus

- **Resolution / crop changes:** region extraction must not assume the 691×1536 preview is the phone's native resolution.
- **Unknown or low-confidence pixels:** never silently classify unknown as walkable.
- **Missing / false player detection:** reset tracking and pause rather than continue from a stale location.
- **Map shifts and minimap animation:** don't merge map revisions until alignment confidence is sufficient.
- **Blocked transitions / oscillation:** mark failed edges for the current map revision and stop after bounded no-progress actions.

---

### Task 1: Region and minimap frame extraction

**Files:**
- Create: `app/src/main/java/com/nonamebelow/bot/automation/MinimapRegion.kt`
- Create: `app/src/test/java/com/nonamebelow/bot/automation/MinimapRegionTest.kt`
- Modify only if needed: `ScreenFrame.kt` (prefer no changes)

**Interfaces:**
- Produces `PixelRegion(left: Int, top: Int, width: Int, height: Int)` and a bounds-checked pixel accessor / crop view over `ScreenFrame`.
- Region definitions are normalized and validated against each frame.

- [ ] **Step 1: Write failing tests** for normalized region conversion at 691×1536 and 1220×2712, clipping, invalid/empty regions, and RGBA indexing.
- [ ] **Step 2: Run the focused JVM tests** and confirm failure.
- [ ] **Step 3: Implement region conversion and read-only crop access** without copying the entire frame.
- [ ] **Step 4: Run focused tests** and confirm pass.

### Task 2: Confidence-aware minimap segmentation

**Files:**
- Create: `app/src/main/java/com/nonamebelow/bot/automation/MinimapSegmenter.kt`
- Create: `app/src/main/java/com/nonamebelow/bot/automation/MinimapMask.kt`
- Create: `app/src/test/java/com/nonamebelow/bot/automation/MinimapSegmenterTest.kt`

**Interfaces:**
- `MinimapSegmenter.segment(frame: ScreenFrame, region: PixelRegion): MinimapMask`
- `MinimapMask` contains width, height, per-cell/per-pixel class (WALKABLE, BLOCKED, PLAYER_CANDIDATE, TARGET_CANDIDATE, UNKNOWN) and confidence.
- Thresholds are configurable and testable; do not hard-code claims about actual game terrain from one screenshot.

- [ ] **Step 1: Write failing synthetic-frame tests** for each class, ambiguous pixels, overlays, and empty/black minimap.
- [ ] **Step 2: Run focused tests** and confirm failure.
- [ ] **Step 3: Implement bounded sampling / color-feature classification** using the existing RGBA byte array.
- [ ] **Step 4: Ensure ambiguous pixels become UNKNOWN** and run focused tests.

### Task 3: Occupancy grid and pathfinding

**Files:**
- Create: `app/src/main/java/com/nonamebelow/bot/automation/NavigationGrid.kt`
- Create: `app/src/main/java/com/nonamebelow/bot/automation/Pathfinder.kt`
- Create: `app/src/test/java/com/nonamebelow/bot/automation/PathfinderTest.kt`

**Interfaces:**
- `NavigationGrid` stores cell classification, confidence, and map revision.
- `Pathfinder.findPath(grid, start, goal, minimumConfidence): List<GridPoint>?`
- A* or Dijkstra uses 4-way neighbors initially; blocked and unknown cells are not traversable.

- [ ] **Step 1: Write failing tests** for direct route, detour around walls, disconnected goal, unknown-cell blocking, out-of-bounds endpoints, and deterministic tie handling.
- [ ] **Step 2: Run focused tests** and confirm failure.
- [ ] **Step 3: Implement the grid and shortest-path search** with bounded memory/time.
- [ ] **Step 4: Run focused tests** and confirm pass.

### Task 4: Player continuity and blocked-transition memory

**Files:**
- Create: `app/src/main/java/com/nonamebelow/bot/automation/NavigationProgressTracker.kt`
- Create: `app/src/test/java/com/nonamebelow/bot/automation/NavigationProgressTrackerTest.kt`
- Reuse / review: `PlayerLocator.kt`, `PlayerTracker.kt`

**Interfaces:**
- Track last confirmed player cell, expected next cell, map revision, visited cells, failed directed edges, and consecutive no-progress actions.
- A failed transition is ignored only until the map revision changes or a fresh observation proves it traversable.
- Expose a stop/pause decision after bounded repeated failures; never auto-retry the same blocked edge indefinitely.

- [ ] **Step 1: Write failing tests** for stable movement, missing player, sudden jump, repeated blocked edge, map-revision reset, and loop/no-progress stop.
- [ ] **Step 2: Run focused tests** and confirm failure.
- [ ] **Step 3: Implement tracker state and bounded policies.**
- [ ] **Step 4: Run focused tests** and confirm pass.

### Task 5: Recognition and route-selection integration (no live movement yet)

**Files:**
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/GameModel.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/GameAutomationPolicy.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/GameAutomationEngine.kt`
- Create: `app/src/test/java/com/nonamebelow/bot/automation/NavigationDecisionTest.kt`

**Interfaces:**
- Observations may include minimap/grid confidence, player cell, target cell, and map revision.
- Policy returns WAIT/PAUSE unless all required evidence is present and the target is reachable.
- First integration exposes a proposed next step in diagnostics only; it does not dispatch movement taps.

- [ ] **Step 1: Write failing tests** for no target, uncertain map, uncertain player, unreachable target, valid path proposal, stale frame, and emergency stop.
- [ ] **Step 2: Run focused tests** and confirm failure.
- [ ] **Step 3: Integrate proposed route decisions into observation/policy/diagnostics** with movement dispatch disabled.
- [ ] **Step 4: Run all unit tests and Android debug build.**

### Task 6: Validate with real game frames before enabling movement

**Files:**
- Add sanitized test fixtures under: `app/src/test/resources/frames/` (only if repository size and test policy permit).
- Add: `docs/navigation-validation.md`

- [ ] **Step 1:** Validate segmentation and player localization against at least two different real No Name Below dungeon frames.
- [ ] **Step 2:** Record which minimap features are reliably distinguishable and which remain UNKNOWN.
- [ ] **Step 3:** Validate a proposed route visually; no taps are sent.
- [ ] **Step 4:** Only after successful evidence review, prepare a separate small change enabling one-step movement with immediate visual verification.
- [ ] **Step 5:** Run CI and review the PR before merging or publishing an APK.

---

## Self-review

- Spec coverage: all pipeline stages, conservative unknown handling, bounded actions, no-progress protection, and real-frame acceptance criteria are assigned to tasks.
- Type consistency: all new interfaces use `ScreenFrame`, `PixelRegion`, `MinimapMask`, `NavigationGrid`, and `GridPoint`; define these in the owning tasks before use.
- Safety: Task 5 explicitly disables movement dispatch; Task 6 gates any later activation on real screenshot validation.
- Proportion: the plan separates independently testable image segmentation, graph navigation, progress tracking, and integration.
