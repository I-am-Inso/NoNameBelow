# Minimap-first corridor exploration implementation plan

> Required workflow: implement task-by-task with tests first on the existing feature branch.

**Goal:** Route exploration through the minimap by clicking one unknown terminal cell only when a confirmed open corridor visibly continues straight into it.

**Architecture:** Extend the existing BFS frontier proposal and NavigationProposal; do not add a second planner or input loop. Keep all known route cells confirmed WALKABLE, validate one UNKNOWN terminal cell, and extend the existing movement postcondition to accept either the terminal or its preceding known frontier.

**Tech Stack:** Existing Kotlin Android code and JUnit/Kotlin test suite; no new dependencies.

**Spec:** docs/superpowers/specs/2026-12-17-minimap-frontier-continuation-design.md

## Global Constraints

- All frame analysis and decisions remain local on-device.
- No root, anti-cheat bypass, stealth, network-protocol manipulation or external frame transfer.
- Unknown/low-confidence/stale states fail closed.
- One bounded action at a time; preserve pause, stop, combat cancellation and emergency stop.
- Key-required doors are out of scope.
- Do not publish an APK in this slice.

## Review Focus

- A side/diagonal UNKNOWN cell must never be mistaken for a corridor continuation.
- A wall or UNKNOWN cell inside the known route must never be treated as traversable.
- A stale frame or out-of-minimap coordinate must never authorize a click.
- Player marker may remain on the last known frontier while the minimap reveals the terminal.
- Combat interruption and timeout must not create a false blocked-edge result or duplicate tap.

## Tasks

### Task 1: Planner terminal proposal

Files: FrontierRoutePlanner.kt; FrontierRoutePlannerTest.kt.

- [x] Add a failing test for a straight corridor ending in one UNKNOWN cell.
- [x] Add a negative test for side/diagonal continuation.
- [x] Extend NavigationRouteProposal with frontierCell and optional minimapDestination.
- [x] BFS must traverse WALKABLE only; append at most one UNKNOWN terminal when the last two known route cells and terminal are collinear.
- [x] Prefer a valid minimap continuation over a frontier with no straight continuation; retain shortest-path tie-breaking within each class.
- [x] Run planner tests and full Android unit tests.

### Task 2: Policy and recognizer contract

Files: GameModel.kt, DungeonScreenRecognizer.kt, GameAutomationPolicy.kt; tests in GameAutomationPolicyTest.kt and DungeonScreenRecognizerTest.kt.

- [x] Carry the known frontier cell separately from the minimap terminal.
- [x] Map the UNKNOWN terminal cell to its normalized minimap coordinate.
- [x] Prefer valid minimap frontier targets regardless of route length.
- [x] Accept a single UNKNOWN terminal only after validating every known route cell, alignment, frame timestamp and minimap ROI.
- [x] Preserve long known-WALKABLE travel and game-field fallback.
- [x] Stop live ordinary door/passage detection; retain detector implementation for later key-lock work.
- [x] Test short minimap route, fallback, malformed terminal, stale frame and live door-scan exclusion.

### Task 3: Movement postcondition

Files: GameModel.kt, GameAutomationEngine.kt; test GameAutomationEngineTest.kt.

- [x] Add an optional alternate expected player cell to a tap command.
- [x] Confirm arrival at either the UNKNOWN terminal after reveal or the immediately preceding known frontier.
- [x] Calculate intermediate progress against the nearer of the two accepted endpoints.
- [x] Clear minimap source-revision state on success, timeout, stop, combat interruption and floor reset.
- [x] Test frontier arrival after a changed map fingerprint and ensure only one minimap tap is dispatched.

### Task 4: Documentation and verification

Files: ADR-011, this spec/plan, PROJECT_ROADMAP.md, AI_AGENT_WORKFLOW.md.

- [x] Record implementation commit, PR, exact-head CI, and device/game verification boundary.
- [x] Run the full Android unit-test suite and Kotlin core checks on the exact implementation HEAD.
- [x] Keep APK publication skipped.
- [x] Keep PR #9 and #10 OPEN/DRAFT; do not merge or close.

## Movement postcondition implementation checkpoint — 2026-12-17

- Implemented in commit `52e6e58020e7188e9821ab2bb02b55490e597461`; event-detail correction in `2dd313ef0801e8906925151c3e57809cad7278cc`.
- The engine stores the minimap walkability fingerprint at dispatch. A player at the known frontier is confirmed only after a changed fingerprint and high-confidence FLOOR_MAP/player observations; unchanged-map frontier arrival remains progress only.
- Regression test checks tracker state before and after reveal and verifies no duplicate tap.
- Exact-head CI #1137/#1138 was running at this documentation checkpoint; Kotlin Core Checks PASS, Android Unit Tests pending. No APK or device/game verification.

## Exact destination reveal guard checkpoint — 2026-12-17

- RED test commit: `8fe566e0e19946afb898dae9beb1c57a060690a7`; push CI #1141 failed exactly the unrelated-cell-revision assertion (232/233 tests passed).
- Fix commit: `3af32d02ecd8d53edb63925102b45cc5a8805d80`.
- `NavigationProposal.gridSnapshot` carries the same-frame `NavigationGrid`; the model verifies its revision matches `mapRevision`. The recognizer attaches it for both route-present and route-absent observations and includes the source frame timestamp.
- The frontier postcondition now additionally requires the exact pending terminal cell to be WALKABLE at the existing grid-confidence threshold. A global fingerprint change caused by another cell is insufficient.
- Regression test covers unchanged-map progress, unrelated map change with the target still UNKNOWN, and exact target reveal. It verifies tracker state and exactly one minimap tap.
- Exact-head CI: push #1143 (`50121020950`) and PR #1144 (`50121032559`) both SUCCESS; Kotlin Core Checks and full Android Unit Tests passed. Push test step 7m34s; PR test step 7m.
- No APK built or published. No physical-device/game verification. PR #9 and #10 remain OPEN/DRAFT.
- Next: supervised phone validation of a connected minimap frontier tap, reveal, timeout safety, and JSONL evidence.


## Corridor/frontier acceptance-matrix audit — 2026-12-17

- Planner coverage verified in `FrontierRoutePlannerTest`: straight two-cell continuation, side/diagonal rejection, exactly-one continuation at the current frontier, ambiguous opposite continuations, no confirmed frontier, and unknown start.
- Policy coverage verified in `GameAutomationPolicyTest`: short minimap terminal, long known-WALKABLE travel, game-field fallback, malformed/stale route evidence, and entry/combat no-input states.
- Engine/tracker coverage verified in `GameAutomationEngineTest` and `NavigationProgressTrackerTest`: second distinct frontier, movement timeout, intermediate progress followed by no-progress pause, combat interruption, repeated no-progress pause, and one-tap exact-cell reveal confirmation.
- The planned corridor/frontier safety matrix is represented by existing tests; no duplicate test scaffolding was added. The exact-cell reveal regression is green in exact app-code CI #1143/#1144.
- Remaining validation is physical: one supervised real-phone minimap tap, reveal confirmation, failed-path timeout, and JSONL evidence. No APK has been authorized or built.


### Task 5: Per-floor deferred UNKNOWN minimap terminals

**Files:**
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/NavigationProgressTracker.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/GameAutomationEngine.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/DungeonScreenRecognizer.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/MinimapFrameAnalyzer.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/FrontierRoutePlanner.kt`
- Test: `NavigationProgressTrackerTest.kt`, `FrontierRoutePlannerTest.kt`, `GameAutomationEngineTest.kt`

**Interfaces:**
- `NavigationProgressTracker.deferredMinimapDestinations: Set<GridPoint>` returns an immutable snapshot.
- `NavigationProgressTracker.deferMinimapDestination(destination: GridPoint)` remembers a timed-out UNKNOWN terminal without adding a failed directed edge.
- `NavigationMemoryAwareRecognizer.updateDeferredMinimapDestinations(destinations: Set<GridPoint>)` is a default no-op extension, preserving existing recognizer implementations.
- `MinimapFrameAnalyzer.analyze(..., deferredMinimapDestinations: Set<GridPoint> = emptySet())` passes the set to the planner.
- `FrontierRoutePlanner.propose(..., deferredMinimapDestinations: Set<GridPoint> = emptySet())` excludes deferred cells only as UNKNOWN terminal destinations; it never changes their cell class.

- [x] **Step 1: Write failing tests.** Add `deferredMinimapDestinationsPersistAcrossMapRevisionsAndClearOnNewFloor`, `skipsDeferredUnknownTerminalAndChoosesAnotherStraightCorridor`, `doesNotReproposeDeferredUnknownTerminalWhenPlayerIsAlreadyAtFrontier`, `analyzerSkipsDeferredUnknownTerminalWithoutChangingItsCellClass`, and `resumePreservesVisitedCellsAndFailedDirectedEdges`; extend `minimapTimeoutClearsPendingActionAndAllowsFreshReplanWithoutResume` to assert timeout memory reaches the recognizer.
- [x] **Step 2: Run the exact-HEAD Android unit suite and confirm RED** on the missing deferred-memory behavior/API. Do not interpret a compiler failure as a behavioral test result; the implementation run must later show these same tests green.
- [x] **Step 3: Implement bounded per-floor memory** in the existing tracker. Preserve it across map revisions and pause/resume; clear it only on confirmed floor/run reset.
- [x] **Step 4: Propagate memory through the existing engine → recognizer → analyzer → planner path.** On the already-validated safe UNKNOWN-terminal timeout only, defer the exact destination and emit `MINIMAP_DESTINATION_DEFERRED`. Keep the cell UNKNOWN and do not add a failed edge.
- [x] **Step 5: Exclude deferred coordinates from terminal candidates.** Keep normal WALKABLE BFS and all geometry/confidence gates unchanged; allow other independent frontiers to win.
- [x] **Step 6: Run Kotlin core checks and the complete Android unit suite.** Expected: all tests pass; no APK steps run under `[no-apk]`.
- [x] **Step 7: Commit implementation and update roadmap with exact CI result, no APK, and no device/game test.**


**Verification checkpoint — 2026-12-18**
- Test-only RED: CI #1231 / run `50250221868` failed on the expected missing deferred-memory API references after Kotlin Core Checks passed.
- Implementation: `f888e06e379d80029bf06ace59b6508ef9295cef`.
- Exact-head GREEN: CI #1232 / run `50250667695`; Kotlin Core Checks PASS and Android Unit Tests PASS; Gradle `BUILD SUCCESSFUL in 8m 12s`. APK build/publication skipped.
- Self-review: no critical or important code issues found. The timeout remains fail-closed without safe evidence; deferred cells remain UNKNOWN and do not become failed edges. No device/game verification.
