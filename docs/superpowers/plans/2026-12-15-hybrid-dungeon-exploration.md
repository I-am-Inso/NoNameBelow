# Hybrid Dungeon Exploration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make the bot safely explore a floor using confirmed open minimap cells and game-field movement, maintain a semantic record of rooms and objectives, resolve chests, and descend only after a verified strict full clear.

**Architecture:** Keep `NavigationGrid`/`FrontierRoutePlanner` as the only geometric routing layer. Add a floor-local semantic graph and evidence ledger alongside it; the existing `GameAutomationPolicy` continues to dispatch one bounded action at a time through `GameAutomationEngine`. Long-distance minimap taps are permitted only when the destination and complete route are composed of freshly confirmed open cells; local frontier movement uses one detector-derived tap on the main game field. The two input modes are distinct tap targets, not holds or joystick drags. Both require fresh post-action verification.

**Tech Stack:** Kotlin, existing Android/JVM test setup, existing MediaProjection frame pipeline, AccessibilityService input; no new runtime dependency.

**Spec:** `docs/superpowers/specs/2026-12-15-hybrid-dungeon-exploration-design.md`

## Global Constraints

- All screen analysis and decisions remain local on-device; no cloud vision, paid model, frame upload or network-protocol interaction.
- No root, anti-cheat bypass or automation stealth.
- Every action requires a fresh accepted frame, a recognized safe game state and a current detector-derived target.
- Unknown minimap cells are never treated as open or as valid minimap tap destinations.
- A minimap route must contain only confirmed WALKABLE cells at the required confidence; never tap a guessed coordinate in fog/unknown territory.
- Game-field frontier taps are distinct from minimap destination taps and must be derived from current frame evidence.
- One action/postcondition may be pending at a time; combat, loading, UNKNOWN, stale frames and failed verification cause wait/cancel/pause.
- Preserve visited cells and failed directed edges across incremental map revisions; reset floor state only after a positively confirmed floor transition.
- FULL_CLEAR requires reachable-frontier exhaustion, all discovered required room/POI objectives resolved, and stairs positively confirmed reachable/activated. A BLOCKED FRONTIER resolves only when it carries typed `ConfirmedObstructionEvidence` from one detector across two distinct source frames; free-form detail, failed movement, timeout or generic no-progress never qualifies. BLOCKED room/loot/stairs objectives and all UNCERTAIN objectives remain unresolved. This is not a 100% map-coverage requirement.
- OCR may corroborate labels/counters but never creates tap coordinates or independently authorizes descent.
- Keep existing package `com.nonamebelow.bot` and project Kotlin conventions; no physical screen resolution or device model hard-coding.

## Review Focus

1. **Fog-of-war destination:** a requested minimap tap lands on UNKNOWN or low-confidence terrain — assert no minimap tap is emitted and the planner selects another confirmed route or waits.
2. **Route crosses a narrow unknown gap:** assert the entire path, not only its endpoint, is confirmed WALKABLE and each directed edge is not blocked.
3. **Incremental reveal changes map revision:** assert player visits, blocked edges and graph identity survive; only explicit new-floor confirmation resets them.
4. **Contradictory or disappearing object evidence:** assert confirmed completion is not undone, but a single ambiguous frame cannot create/complete an entity.
5. **Combat or stale frame during an action:** assert pending input is cancelled safely and neither the semantic ledger nor navigation tracker falsely records success/failure.
6. **Frontier replanning:** assert changing the selected target leaves the previous frontier IN_PROGRESS (not UNCERTAIN/BLOCKED) and allows it to be selected and completed after a later verified approach.

---

## File map

### Existing files to modify
- `app/src/main/java/com/nonamebelow/bot/automation/FloorCoverageTracker.kt` — FULL_CLEAR resolution rules for blocked passages versus blocked required objects.
- `app/src/main/java/com/nonamebelow/bot/automation/FrontierObjectiveTracker.kt` — retain abandoned frontier objectives across replanning without manufacturing uncertainty.
- `app/src/main/java/com/nonamebelow/bot/automation/GameModel.kt` — typed evidence/graph references and navigation proposal data only where needed.
- `app/src/main/java/com/nonamebelow/bot/automation/GameAutomationPolicy.kt` — preserve separate game-field/minimap movement paths; add fail-closed minimap target checks.
- `app/src/main/java/com/nonamebelow/bot/automation/GameAutomationEngine.kt` — connect confirmed floor-session lifecycle and graph/ledger updates without changing the input stack.
- `app/src/main/java/com/nonamebelow/bot/automation/MinimapFrameAnalyzer.kt` — expose enough map evidence for validation; do not loosen WALKABLE classification.
- `app/src/main/java/com/nonamebelow/bot/automation/FrontierRoutePlanner.kt` — retain confirmed-walkable BFS and expose/validate route cells if current proposal lacks them.
- `app/src/test/java/com/nonamebelow/bot/automation/FloorCoverageTrackerTest.kt`
- `app/src/test/java/com/nonamebelow/bot/automation/FrontierObjectiveTrackerTest.kt`
- `app/src/test/java/com/nonamebelow/bot/automation/GameAutomationPolicyTest.kt`
- `app/src/test/java/com/nonamebelow/bot/automation/GameAutomationEngineTest.kt`
- `app/src/test/java/com/nonamebelow/bot/automation/NavigationProgressTrackerTest.kt`

### New files
- `app/src/main/java/com/nonamebelow/bot/automation/FloorSemanticGraph.kt` — floor-scoped semantic nodes, relations, evidence identity and monotonic merge rules.
- `app/src/test/java/com/nonamebelow/bot/automation/FloorSemanticGraphTest.kt` — stable association, ambiguity and lifecycle tests.
- `app/src/main/java/com/nonamebelow/bot/automation/SemanticObservation.kt` — typed candidate/confirmed/absent/ambiguous evidence contract only if no equivalent type exists after final code search.
- `app/src/test/java/com/nonamebelow/bot/automation/SemanticObservationTest.kt` — evidence validation/debounce tests if that file is created.

Do not create the optional semantic-observation files if an equivalent existing contract is found during implementation.

---

### Task 1: Make FULL_CLEAR a strict, testable contract

**Files:**
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/FloorCoverageTracker.kt`
- Modify: `app/src/test/java/com/nonamebelow/bot/automation/FloorCoverageTrackerTest.kt`

**Interfaces:**
- Consumes: existing `FloorObjective`, `FloorObjectiveStatus`, `FloorExplorationMode`, `FloorCoverageEvidence`.
- Produces: `canDescend(stairsConfirmedReachable: Boolean): Boolean` and `isFullClearSatisfied`; keep `isPerfectClear` only as a deprecated compatibility alias. A required BLOCKED FRONTIER resolves only as an inaccessible route; BLOCKED ROOM/CHEST/STAIRS and every UNCERTAIN objective remain unresolved. FAST_EXIT remains separate.

- [x] **Step 1: Write failing tests** proving a confirmed BLOCKED FRONTIER does not block FULL_CLEAR after reachable work is resolved; a BLOCKED ROOM/CHEST still blocks; UNCERTAIN frontier/objectives block; and replanning preserves earlier frontiers as IN_PROGRESS and allows later recheck. Added `freeFormBlockedFrontierReasonCannotProveAnActualObstruction` to prove that a missing proof or no-progress text cannot resolve a frontier; typed evidence validation rejects duplicate source-frame IDs.
- [ ] **Step 2: Run the focused Windows test command** with `.\gradlew.bat :app:testDebugUnitTest --tests "*FloorCoverageTrackerTest"`. This standalone focused invocation was not run; the complete Android unit-test suite covered these tests and passed in PR CI.
- [x] **Step 3: Implement the resolution rule** in `FloorCoverageTracker`: required objectives resolve when COMPLETED, or when kind=FRONTIER and status=BLOCKED with typed `ConfirmedObstructionEvidence` containing one detector ID and two distinct source frame IDs. Free-form reasons/timeouts do not qualify. BLOCKED ROOM/CHEST/STAIRS and all UNCERTAIN/DISCOVERED/IN_PROGRESS objectives remain unresolved. FULL_CLEAR still requires a nonempty required ledger, frontier scan completion and reachable stairs. Coverage percentage remains informational; FAST_EXIT remains separate.
- [x] **Step 4: Fix `FrontierObjectiveTracker`** so selecting a different goal does not mark the previous goal UNCERTAIN; both remain IN_PROGRESS until each is reached or explicit evidence resolves it. Re-selecting an old frontier must reuse its objective ID and allow it to complete.
- [x] **Step 5: Run focused and neighboring tests.** Full Android unit tests and Kotlin core checks passed on final app-code commit `394b478569ae29ba89b2c0927a95f85dc5729e0b` in push CI [#49476807745](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49476807745) and PR CI [#49476814696](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49476814696).
- [x] **Step 6: Commit** — original implementation commits `a80df045ee17ab5b3bbc5c956e48f020c4488412`, `12b2f32a0defcffb51a101850ef76394e5eea7b5`, `c4990e6245f273575d850f918db835f2ce79adc8`; evidence-integrity correction `e321ed4a27b16e07731599af11cf92ac49da62ff`; final detail-preservation fix `394b478569ae29ba89b2c0927a95f85dc5729e0b`.

### Task 2: Add a floor-local semantic graph

**Files:**
- Create: `app/src/main/java/com/nonamebelow/bot/automation/FloorSemanticGraph.kt`
- Create: `app/src/test/java/com/nonamebelow/bot/automation/FloorSemanticGraphTest.kt`

**Interfaces:**
- `enum class SemanticNodeKind { ROOM, PASSAGE, DOOR, CHEST, STAIRS, POINT_OF_INTEREST }`
- `enum class SemanticRelationKind { CONNECTS_TO, LOCATED_IN, APPROACHES, LEADS_TO }`
- `enum class SemanticEvidenceState { CANDIDATE, CONFIRMED, ABSENT, AMBIGUOUS }`
- `data class SemanticEvidence(val sourceFrameId: Long, val state: SemanticEvidenceState, val quality: Float, val observedAtMillis: Long, val detectorId: String)`
- `data class SemanticCandidateObservation(val floorSessionId: Long, val kind: SemanticNodeKind, val associationKey: String, val cell: GridPoint?, val evidence: SemanticEvidence)`
- `data class FloorSemanticGraphSnapshot(val floorSessionId: Long, val nodes: List<SemanticNode>, val edges: List<SemanticEdge>)`
- `data class SemanticNode(val id: String, val kind: SemanticNodeKind, val floorSessionId: Long, val cell: GridPoint?, val status: FloorObjectiveStatus, val evidence: List<SemanticEvidence>)`
- `data class SemanticEdge(val fromId: String, val toId: String, val kind: SemanticRelationKind)`
- `class FloorSemanticGraph(initialFloorSessionId: Long) { fun observe(observation: SemanticCandidateObservation): SemanticNode?; fun connect(edge: SemanticEdge): Boolean; fun snapshot(): FloorSemanticGraphSnapshot; fun resetForNewFloor(floorSessionId: Long) }`
- `observe` accepts only CONFIRMED detector evidence, requires two distinct sourceFrameId values with the same floorSessionId/kind/associationKey before creating a confirmed node, and returns null for candidate/absent/ambiguous evidence. Node IDs are deterministic within a floor session from kind + associationKey.
- IDs are floor-session scoped and stable after confirmation; ambiguous evidence cannot merge entities or create actionable tap targets.

- [x] **Step 1: Add graph regression tests.** Combined tests cover candidate/ambiguous rejection, two independent confirmed frames, duplicate-frame rejection, monotonic confirmed nodes, confirmed edge endpoints and floor reset.
- [ ] **Step 2: Run** `.\gradlew.bat :app:testDebugUnitTest --tests "*FloorSemanticGraphTest"`. Expected: tests fail because the graph does not exist.
- [x] **Step 3: Implement the graph** with immutable snapshots and deterministic local IDs. Association must use a stable detector-provided identity/region key plus temporal evidence; never merge on title text or raw one-frame coordinates alone. Require independent fresh frame IDs for confirmation.
- [x] **Step 4: Run graph and coverage tests.** The full Android unit-test suite passed in PR CI #49472380399.
- [x] **Step 5: Commit** — implementation is included in `328d43975732f36a9f876d9a378e85b3cbf250bb` and subsequent PR #10 commits.

### Task 3: Make minimap and game-field movement contracts explicit

**Files:**
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/GameModel.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/FrontierRoutePlanner.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/GameAutomationPolicy.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/MinimapFrameAnalyzer.kt` only if required to expose current confirmed cell/route evidence.
- Modify: `app/src/test/java/com/nonamebelow/bot/automation/GameAutomationPolicyTest.kt`

**Interfaces:**
- Keep `GameTarget.MINIMAP_DESTINATION` for clicking a destination inside the minimap's confirmed open area.
- Keep `GameTarget.MAP_FRONTIER` for clicking the main game field to move toward/reveal a frontier.
- `NavigationProposal` must carry the current map revision and enough route evidence to prove that the selected minimap destination and route are confirmed WALKABLE; it must not be accepted on endpoint coordinates alone.

- [x] **Step 1: Add movement contract regression tests.** Existing combined policy tests cover confirmed long minimap routes, unknown cells anywhere in the route, stale-frame rejection, short game-field frontier movement and safe fallback/wait behavior.
- [ ] **Step 2: Run** `.\gradlew.bat :app:testDebugUnitTest --tests "*GameAutomationPolicyTest"`. Expected: new validation cases fail before implementation.
- [x] **Step 3: Implement fail-closed validation.** For long routes, the tap point must map inside the current minimap ROI and into a WALKABLE cell meeting the existing minimum confidence; all route cells and directed edges must be valid in the same map revision. If not, return Wait/Pause; never silently convert to a game-field tap unless a fresh frontier target exists.
- [x] **Step 4: Verify game-field behavior remains independent.** Short frontier approaches still use a fresh game-field target from the recognizer, and unknown cells are never clicked on the minimap.
- [x] **Step 5: Run** policy, route planner, minimap analyzer and navigation progress tests. The full Android unit-test suite passed in PR CI #49472380399.
- [x] **Step 6: Commit** — implementation is included in `328d43975732f36a9f876d9a378e85b3cbf250bb` and subsequent PR #10 commits.

### Task 4: Integrate graph and objective lifecycle with the existing engine

**Files:**
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/GameAutomationEngine.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/GameModel.kt`
- Modify: `app/src/test/java/com/nonamebelow/bot/automation/GameAutomationEngineTest.kt`
- Modify: `app/src/test/java/com/nonamebelow/bot/automation/NavigationProgressTrackerTest.kt`

**Interfaces:**
- Engine consumes the accepted `GameObservation`, navigation tracker and semantic evidence snapshot.
- Engine updates floor graph/ledger only from confirmed evidence; combat cancels pending actions but preserves the current floor session.
- Floor graph/coverage reset occurs only after a positively confirmed floor identity transition, not on map revision, pause/resume or temporary UNKNOWN.

- [x] **Step 1: Add integration regression coverage.** Equivalent tests cover two-frame graph confirmation, combat preservation/cancellation, UNKNOWN/COMBAT evidence rejection, HUD transition debounce, confirmed floor reset and pause/resume memory. Added `incrementalMapRevisionPreservesSemanticGraphCoverageAndNavigationMemory` to verify the graph, ledger, visited cells and failed directed edges survive a map revision change.
- [ ] **Step 2: Run** `.\gradlew.bat :app:testDebugUnitTest --tests "*GameAutomationEngineTest" --tests "*NavigationProgressTrackerTest"`. Expected: new lifecycle assertions fail.
- [x] **Step 3: Integrate the graph** as a floor-session dependency with explicit lifecycle hooks; no second input controller, scheduler or movement loop was introduced.
- [x] **Step 4: Run** engine, navigation, graph and coverage tests. The full Android unit-test suite passed on test commit `0f30c4a5c3c269d075c8f830dceba3e8c20fcb7f` in push CI [#49478501102](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49478501102) and PR CI [#49478507487](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49478507487).
- [x] **Step 5: Commit** — integration and safety corrections are in `328d43975732f36a9f876d9a378e85b3cbf250bb` through `45cf4f91c2e3600f35f2d0c5961dd4c4015d2cf6`; the combined map-revision regression is in `0f30c4a5c3c269d075c8f830dceba3e8c20fcb7f`.

### Task 5: Add evidence-backed room and passage discovery

**Files:**
- Modify: existing local screen-recognition pipeline after locating its current ROI/template analyzer; do not create a duplicate global screen classifier.
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/GameModel.kt` only for the typed semantic observation handoff.
- Test: the matching existing recognition test suite; create a focused `RoomPassageRecognitionTest.kt` only if no suitable suite exists.

**Interfaces:**
- A detector result must be one of candidate, confirmed, absent or ambiguous, with detector ID, frame ID, quality and normalized bounding region.
- A confirmed room/passage observation may create/update graph nodes and grid associations; candidate/ambiguous observations cannot become objectives or tap targets.

- [x] **Step 1: Inspect the exact recognition pipeline and committed gameplay references.** The repository now contains six no-key door views (one frame shows two side doors), one key-required door, three world-chest views and three treasure dialogs. The top-3 door frame also contains one candidate open archway hard negative; keep it provisional until its geometry is re-reviewed. The minimap detector has a separate real-frame test suite.
- [ ] **Step 2: If evidence is sufficient, write tests** for stable room association across two independent frames, ambiguous title/doorway rejection, occlusion, different room instances sharing a title, and graph association to the confirmed player region.
- [ ] **Step 3: Implement one bounded-ROI local room/passage detector** using existing pixel/template/OCR infrastructure only. OCR is corroboration; target coordinates come from visual geometry.
- [x] **Step 4: Evidence boundary.** The screenshots are sufficient to begin static door-candidate classification across top/bottom/side placements and distinguish the separate key-lock symbol. The open archway is only a candidate negative. There is no before/after door-open pair, so a single frame cannot prove that interaction opened a door or that a frontier is blocked; those outcomes still require fresh typed two-frame evidence.
- [ ] **Step 5: Run focused recognition and graph integration tests.** Expected: positives and hard negatives are both covered; no detector output can authorize a tap from an ambiguous frame.
- [ ] **Step 6: Commit** as `feat: recognize stable room and passage evidence` only if the detector is genuinely backed by repository evidence; otherwise commit the bounded interface/documentation separately.

### Task 6: Add chest discovery and verified interaction

**Files:**
- Modify: existing local recognition/target pipeline and `GameAutomationEngine.kt`.
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/GameModel.kt` for chest lifecycle evidence if needed.
- Test: existing engine/policy tests or a focused `ChestObjectiveWorkflowTest.kt`.

**Interfaces:**
- Chest lifecycle: `CANDIDATE → DISCOVERED → APPROACHING → INTERACTION_PENDING → OPENED | EMPTY | LOCKED | UNCERTAIN`.
- A chest target is actionable only from current-frame confirmed geometry and a reachable route; opening requires a fresh visual postcondition.

- [x] **Step 1: Search repository assets and recognition code.** Three real world-chest views and three treasure reward dialogs (one/two/three item rows) are available. No opened/empty/locked chest world-state, same-chest before/after pair, or post-Continue map frame exists.
- [ ] **Step 2: Write tests** for stable discovery, safe approach, one interaction dispatch, opened/reward postcondition, locked/empty outcome, occlusion and timeout.
- [ ] **Step 3: Implement the state workflow** using the existing single-action/postcondition engine. Never mark a chest complete because it disappeared or because a tap was dispatched.
- [x] **Step 4: Evidence boundary.** The current images support chest-candidate localization and reward-dialog layout only. They do not prove OPENED/EMPTY/LOCKED world outcomes or the post-Continue transition. Chest detection and interaction remain unwired; do not fabricate those states.
- [ ] **Step 5: Run focused tests** and existing combat/reward regression tests.
- [ ] **Step 6: Commit** as `feat: verify chest objective interactions` only when positive/negative evidence supports the detector.

### Task 7: Add stairs reachability, strict descent and floor transition

**Files:**
- Modify: existing local recognition/target pipeline, `FloorCoverageTracker.kt`, `GameAutomationEngine.kt`, `GameModel.kt`.
- Test: `FloorCoverageTrackerTest.kt`, `GameAutomationEngineTest.kt`, and focused stairs recognition tests if supported by assets.

**Interfaces:**
- Stairs recognition produces a confirmed semantic node; descent is gated by Task 1 and current reachable player route.
- A new floor session starts only after a fresh floor identity/map transition is confirmed.

- [ ] **Step 1: Write tests** for stairs candidate vs confirmed, unreachable stairs, unresolved objective, strict full clear, FAST_EXIT distinction, failed descent postcondition and exactly-once floor reset.
- [ ] **Step 2: Implement the stairs workflow** with the same single-action/postcondition mechanism as entry; OCR may corroborate floor identity but never supply tap coordinates.
- [ ] **Step 3: Verify the next floor** from stable screen/HUD/minimap evidence before clearing prior floor graph/ledger.
- [x] **Step 4: No stairs references exist.** Stairs detection remains unwired and descent stays gated; no guessed target is created.**
- [ ] **Step 5: Run all floor, graph, engine and screen-recognition tests.**
- [ ] **Step 6: Commit** as `feat: gate floor descent on verified full clear`.

### Task 8: End-to-end verification and supervised floor run

**Files:**
- Modify: `docs/PROJECT_ROADMAP.md`
- Modify: `docs/navigation-validation.md` only when recording actual device evidence.
- Modify: relevant spec/ADR only when implementation changes a decision.

- [ ] **Step 1: Run the full Windows-compatible test/build checks** using the repository's documented commands and `.\gradlew.bat`; inspect the exact CI commit.
- [ ] **Step 2: Review the complete diff** for stale-frame input, unknown-cell taps, accidental reset, unbounded retries, privacy regressions and changes outside scope.
- [ ] **Step 3: Require CI PASS for the exact app-code commit** before any APK publication.
- [ ] **Step 4: Build/publish an APK only through the repository's existing CI release path after CI passes.** Record exact asset URL and SHA-256.
- [ ] **Step 5: Supervised phone test:** verify both movement modes separately — a short frontier move via the main game field and a long route tap on a visibly open minimap cell. Confirm player position changes after each. Then verify combat wait/resume, one room association, one chest lifecycle, stairs and strict floor descent as those detectors become available.
- [ ] **Step 6: Do not claim a complete floor until logs show all reachable frontiers exhausted, all required objectives completed, stairs confirmed/reached and the next-floor transition postcondition confirmed.**
- [ ] **Step 7: Update roadmap** with app-code commit, PR, CI run, APK/hash if built, device/game results, remaining blockers and the next concrete action. Keep PR #10 OPEN/DRAFT; do not merge or close it.

## Execution notes

- Work only on `fix/dungeon-entry-loading-and-overlay-safety`; verify the live branch and PR #10 head before every write.
- **Latest verified app-code commit:** `b0056bf2d9c9b108d0732bdd64ecac6ad297669a` (frame-bound game-field tap correction). **Latest real-minimap test commit before this documentation checkpoint:** `e95294b4742cf278a8cef118cb28c9a8db82e4f0`.
- **PR state:** PR #9 and PR #10 remain OPEN/DRAFT; do not merge or close.
- **CI:** push #832 and PR #833 both PASS for `e95294b4742cf278a8cef118cb28c9a8db82e4f0`, including Kotlin core checks and the full Android unit-test suite. The test commit is `[no-apk]`; it did not create a new APK.
- **Latest published APK:** [`ci-build-824-1`](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-824-1), source `c11d5b8621b1e69af62284399be39695e681f9bf`, [direct download](https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-824-1/app-debug.apk), 33,384,603 bytes, SHA-256 `91bc71b5d1e0587819ca26ac3fc8fc96e61ae6f9242e2c1788ecb7153fe48bdd`. Not installed or game-tested.
- **Minimap result:** 10 real gameplay frames passed manual gold-player-glyph cell checks, WALKABLE-cell count and reachable-route assertions; 3 reward-modal negatives did not become FLOOR_MAP/navigation. This is screenshot-based CI evidence only, not a physical-device/game result.
- **Movement contract remains normative:** game-field taps approach/reveal frontiers; minimap taps target only confirmed open/revealed cells, with every cell in the current route validated.
- **FULL_CLEAR remains normative:** not 100% map coverage; a confirmed inaccessible FRONTIER may be excluded only with typed two-frame obstruction evidence. Unknown space behind a blocked passage is not explored; no-progress and timeouts are not obstruction proof.
- **Current semantic boundary:** no live producer yet emits room/door/passage/chest/stairs observations or frontier-exhaustion proof. Door references now exist: six no-key views, one key-required view, and one provisional open-archway negative. No before/after door-open pair exists. Chest references show three world views and three reward-dialog variants, but no opened/empty/locked world state or post-Continue frame. Stairs references are still absent.
- **Next:** execute Task 5 Step 2 — create focused tests for ordinary closed doors, the separate key-lock symbol, the provisional open archway, multiple door placements and ambiguous stone openings. Keep outcomes candidate/ambiguous until a fresh post-interaction frame supports confirmation. Do not start chest interaction until the door/passage classifier has a bounded, evidence-backed result.
