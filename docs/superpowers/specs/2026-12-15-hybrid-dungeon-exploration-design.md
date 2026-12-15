# Hybrid dungeon exploration and full-floor clearing — Design

- Date: 2026-12-15
- Project: NoNameBelowBot
- Status: Accepted — implementation in progress
- Selected approach: B — hybrid minimap grid + semantic room/object graph
- Target branch: `fix/dungeon-entry-loading-and-overlay-safety`
- Parent decisions: [ADR-001 — hybrid minimap/game-field movement](../../adr/ADR-001-hybrid-minimap-game-field-navigation.md), [ADR-006 — local dungeon-entry template matching](../../adr/ADR-006-local-dungeon-entry-template-matching.md)

## 1. Intent

Extend the existing working entry and navigation foundation into a repeatable floor-clearing loop. The bot must explore all reachable passages and rooms, detect and resolve required objects (especially chests), wait through automatic combat, positively identify stairs/exit, and descend only when the configured floor-clear policy is satisfied.

The first useful milestone is not a theoretical 100% map. It is a supervised, repeatable single-floor loop that can prove where the player is, what has been explored, what objectives remain, and why it is or is not safe to descend.

## 2. Verified starting point and current gaps

The active branch already contains:
- fresh-frame validation, screen classification, bounded tap dispatch and visual postcondition checks;
- a locally running Russian Tesseract OCR reader, currently used for entry corroboration and available for floor-HUD reading;
- a 60×65 conservative minimap analyzer, player-marker candidate detection and frontier route planner;
- hybrid movement: long routes through confirmed revealed cells use a minimap destination; short frontier approaches use a game-field direction;
- visited-cell and failed-directed-edge memory connected to the live engine;
- combat/result wait states and cancellation of a pending movement when combat is confirmed;
- a floor-objective ledger skeleton and floor identity debounce.

Important gaps:
- minimap cells currently resolve mainly to WALKABLE or UNKNOWN; unknown is not proof of a wall, door or unexplored passage;
- the current frontier tracker tracks only selected frontier targets; it does not prove that all frontiers or rooms were examined;
- no live room, chest, door/key or stairs detector currently feeds the floor ledger;
- no persistent semantic graph connects room identities, entrances, corridors and interactable objects;
- the floor-clear gate currently treats every BLOCKED required objective as unresolved, including a confirmed inaccessible passage;
- the current `FrontierObjectiveTracker` marks a previously selected frontier UNCERTAIN whenever the planner selects another target, even though replanning alone proves neither blockage nor ambiguity;
- floor HUD identity and movement have not yet been confirmed on the user's phone; the last supervised run verified entry through FLOOR_MAP only.

A tap being dispatched, an object candidate being seen, or a route being exhausted is never by itself proof of completion.

## 3. Goals

1. Build and update a floor-local topological/semantic graph alongside the existing minimap grid.
2. Associate confirmed player cells and traversable routes with rooms, passages, doors and points of interest.
3. Discover room/chest/stairs candidates from local screen evidence and confirm them across fresh observations or verified state transitions.
4. Maintain an explicit objective ledger with evidence, status, retry history and a reason for every unresolved item.
5. Explore every reachable frontier and every discovered required room/objective before declaring a strict full clear.
6. Interact with a chest only through a positively detected target; verify approach, interaction and reward/empty/locked outcome before marking it complete.
7. Wait safely during combat and resume only after the map is positively recognized again.
8. Descend only after stairs are positively identified and reached, and the selected clear policy allows it.
9. Keep all perception and decisions on-device; retain compact local event logs without uploading game frames.
10. Make the first live milestone measurable on the actual phone, with one bounded action and one visual postcondition at a time.

## 4. Non-goals

- Replacing the existing minimap planner or creating a second movement/input stack.
- Full-frame neural object detection, cloud vision, paid models, online OCR or external frame transfer.
- Guessing hidden map geometry, inferring walls from missing pixels, or claiming unexplored rooms are cleared.
- Automating combat skills, attacks, potions or other battle controls; the game continues to resolve combat.
- Bypassing anti-cheat, hiding automation, root access or game network-protocol manipulation.
- Multi-tap bursts, blind retries, or descending through unresolved objectives under the FULL_CLEAR label.
- Claiming universal Android compatibility or full-game completion from synthetic tests or one successful entry.

## 5. Approaches considered

### A. Extend grid-only frontier exploration

Continue using the current occupancy grid and frontier planner, adding only chest/stairs target points.

- Advantage: smallest code change and reuses existing planner.
- Disadvantage: a cell frontier does not express room identity, multiple objects inside one room, doors/keys, a chest that remains unresolved after entering a room, or a room that is visited but not cleared. Floor completion remains ambiguous.
- Decision: rejected as the complete solution; retain the grid as the geometric navigation layer.

### B. Hybrid grid + semantic graph (selected)

Keep the grid for local geometry, reachability and input selection. Add a floor-local graph for semantic entities and relationships: room regions, passage/door connections, chest/other POIs, stairs and verified player/room association. A single evidence pipeline updates both representations; the objective ledger consumes only confirmed graph observations and verified interaction outcomes.

- Advantage: separates “where can I walk?” from “what have I cleared?”, supports multiple objectives per room, and makes the descent gate explainable.
- Cost: requires stable room/object identities and careful evidence lifecycle; must be introduced incrementally.
- Decision: selected because it directly closes the gap between successful navigation and provable floor completion without replacing working components.

### C. Full game-field computer vision

Detect all geometry and objects from the full screen with a general detector or neural model.

- Advantage: potentially richer scene understanding.
- Disadvantage: substantially larger data/calibration/runtime cost, weak evidence base, and unnecessary duplication of the minimap geometry. It also risks violating local-performance constraints if a cloud model is used.
- Decision: rejected for now. Reconsider only if a concrete object cannot be reliably detected with local structural templates, bounded ROIs and temporal evidence.

## 6. Proposed architecture

### 6.1 Two complementary representations

**Geometric layer — existing minimap grid**
- Reuse `MinimapFrameAnalyzer`, `NavigationGrid`, `FrontierRoutePlanner`, `NavigationProgressTracker` and `GameAutomationPolicy`.
- Keep cell classes conservative: confirmed WALKABLE, confirmed BLOCKED only when supported by explicit evidence, otherwise UNKNOWN.
- Never convert UNKNOWN into traversable terrain by morphology or by assuming that a room boundary is a wall.
- Preserve visited cells and failed directed edges across incremental map reveals. Reset only after a positively confirmed floor/run transition or a positively detected coordinate-frame discontinuity.

**Semantic layer — new floor graph**
- A node represents a stable semantic entity: ROOM, PASSAGE/DOOR, CHEST, STAIRS or another explicitly required point of interest.
- An edge represents a confirmed relationship such as CONNECTS_TO, LOCATED_IN, APPROACHES or LEADS_TO.
- Every node has a floor-session identity, stable local ID, optional associated grid cell/region, current status, confidence/evidence references and last-seen time.
- IDs must not be derived from a single frame's pixel coordinates alone. Use stable association with known room/POI observations; if identity cannot be maintained confidently, create an UNCERTAIN candidate rather than silently merging two entities.
- The graph is local to one floor and is cleared only after floor transition is confirmed. It is not a persistent cross-run map in this iteration.

The grid answers: “Can the player reach this known cell safely?”
The graph answers: “Which room/object is this, how is it connected, and has its objective been resolved?”

### 6.1.1 Movement input contract — two legal click surfaces

The bot may direct the player using either of two distinct input surfaces:
- **Main game field:** a fresh detector-derived point is used for a local direction/frontier action, especially when revealing or approaching unknown territory. The click is not a claim that the clicked map cell is already open.
- **Minimap:** a destination tap is allowed only inside the currently visible/revealed open region. The destination cell and every route cell leading to it must be confirmed WALKABLE at the current map revision and meet the existing confidence threshold; unknown/fogged cells, blocked directed edges, stale map proposals and coordinates outside the minimap ROI are never tappable.

The existing policy distinguishes `MAP_FRONTIER` from `MINIMAP_DESTINATION`: short frontier approaches use a detector-derived game-field point, while known routes use a minimap tap. The first input experiment dispatches a stationary 650 ms AccessibilityService hold for `MAP_FRONTIER` (bounded 150–900 ms); `MINIMAP_DESTINATION` remains a tap. The hold is not yet confirmed to match the game's movement semantics and is not a joystick drag. Verify one frontier action in-game before changing the gesture model. A minimap tap remains legal only when its destination and every route cell are confirmed WALKABLE in the current map revision. If proof is missing, wait/pause.

### 6.2 Evidence pipeline

For each fresh accepted frame:
1. Validate frame age and classify the global game state using the existing recognizer.
2. If the state is UNKNOWN, loading, entry or combat/result, wait; do not update semantic completion from an ambiguous frame.
3. On a stable FLOOR_MAP observation, analyze the minimap and player marker with the existing pipeline.
4. Analyze only bounded normalized game-field ROIs for semantic cues. Prefer deterministic geometry, local color/shape features and template matching against representative game references. Use the existing local Russian OCR reader only as corroboration for labels or counters; OCR text never supplies tap coordinates.
5. Debounce candidate entities across independent fresh frames. A candidate may become DISCOVERED only after its required evidence rules pass. Contradictory/partial evidence stays UNCERTAIN.
6. Associate the stable player cell with a room/region only when the mapping is supported by consistent observations. Do not infer room completion from merely crossing a corridor.
7. Merge evidence into the floor graph and objective ledger without allowing a weaker later frame to erase confirmed completion.
8. Let the policy select exactly one action; store the expected postcondition and verify it before planning another action.

A detector must expose a typed result (candidate/confirmed/absent/ambiguous), evidence source and confidence/quality diagnostics. Similarity scores are evidence measurements, not calibrated probabilities. Thresholds must be calibrated against representative positive and negative game frames, not chosen to make a demo pass.

### 6.3 Room and passage discovery

- Use stable room-boundary/room-title/doorway cues from the main game field, correlated with minimap reveal and player movement.
- A room becomes a graph node only when its identity/region can be associated consistently. A title alone is not enough if the same title can appear in multiple rooms.
- A passage/door connection becomes traversable only after observed player movement or explicit open-state evidence. A visually dark/unknown cell is not automatically a wall or closed door.
- Each frontier remains a geometric exploration objective until it is approached and the resulting map/room observation is evaluated.
- Selecting another target during replanning does not change the previous frontier to UNCERTAIN or BLOCKED. It remains IN_PROGRESS and can be selected/rechecked later.
- A frontier is exhausted only after a bounded, verified attempt and a fresh observation establishes no new reachable area or semantic entity. Merely changing targets or failing to move is not proof that the area is empty.

### 6.4 Chest lifecycle

A chest candidate must be recognized in a bounded game-field region with independent visual evidence and stable association. Its lifecycle is:

`CANDIDATE → DISCOVERED → APPROACHING → INTERACTION_PENDING → OPENED/EMPTY/LOCKED/UNCERTAIN`

- Approach only while the game is in a recognized non-combat map state and a safe route exists.
- Use one bounded movement/interaction action at a time. The tap target must come from current-frame detector geometry, never OCR text or a remembered screen coordinate.
- After approach, confirm proximity/interaction availability before tapping.
- After interaction, confirm a reward screen, changed chest appearance, explicit empty/open state, or another documented game postcondition.
- OPENED/EMPTY can satisfy the chest objective. LOCKED remains unresolved/blocked and must not count as cleared. Missing/contradictory evidence becomes UNCERTAIN.
- If the chest disappears because of occlusion or a camera transition, do not mark it complete without a postcondition.

### 6.5 Combat lifecycle

Reuse the existing combat recognizer and wait-only policy. When combat is confirmed:
- cancel pending movement/interaction expectations without recording a failed corridor;
- send no navigation or chest taps;
- preserve current floor graph, visited cells and objective ledger;
- resume only after a fresh, positively recognized FLOOR_MAP state and stable player localization.

Do not automate battle controls in this iteration.

### 6.6 Stairs and descent gate

Stairs require positive recognition, stable association with the current floor and evidence that the player can reach/activate them. The bot must not equate “stairs icon candidate” with “stairs reached”.

For `FULL_CLEAR`:
- all currently reachable frontiers must be explicitly exhausted; unexplored/unknown space beyond a confirmed inaccessible passage is not automatically treated as explored;
- every discovered required room and required POI must be COMPLETED;
- a `BLOCKED` FRONTIER may resolve only that traversal opportunity when it carries typed `ConfirmedObstructionEvidence` from the same local detector across two distinct source frames, with a nonblank reason; a movement timeout, failed route, generic no-progress signal or free-form detail is not proof. This does not complete a room, chest or hidden region beyond the obstruction;
- a `BLOCKED` ROOM/CHEST/STAIRS objective remains unresolved;
- every required `UNCERTAIN`, `DISCOVERED`, or `IN_PROGRESS` objective remains unresolved and requires rechecking/resolution;
- stairs must be positively confirmed and reachable/activated;
- the resulting floor transition must be verified from fresh HUD/map evidence before resetting the previous floor session.

A confirmed blocked passage does not require a separate PARTIAL_EXIT policy, because it is an inaccessible route rather than a discovered room/loot objective. A blocked object or uncertain objective still prevents FULL_CLEAR. FAST_EXIT remains a separately named policy and must not be reported as a full clear. FULL_CLEAR is about resolving discovered required work and exhausting reachable frontiers, not reaching 100% map coverage.

### 6.7 Failure and safety policy

- One action pending at a time.
- Fresh frame and recognized state required before every action.
- Unknown, low-confidence, stale, contradictory or coordinate-frame-uncertain evidence results in WAIT/PAUSE.
- Bounded timeout and retry policy; no immediate repeat of the same target after a failed postcondition.
- Repeated no-progress leads to safe pause.
- Pause preserves current floor memory; confirmed floor transition resets it.
- Emergency Stop remains authoritative and cancels input/capture.
- Logs contain compact scalar IDs, state transitions, confidence/quality, action and postcondition outcome; no raw frame upload or automatic cloud diagnostics.

## 7. Implementation boundaries and sequence

The implementation is deliberately staged so each stage produces a testable result:

1. **Correct the floor-clear contract.** Define required versus optional objectives; allow only a positively confirmed BLOCKED FRONTIER to resolve that inaccessible route, while BLOCKED object objectives and every UNCERTAIN/IN_PROGRESS/DISCOVERED objective remain unresolved. Ensure replanning preserves prior frontier objectives for recheck.
2. **Introduce semantic graph data model.** Floor-local typed nodes/edges, stable IDs, evidence metadata, merge rules and lifecycle reset. No detectors or actions in this stage.
3. **Build one room/passage detector from real reference evidence.** Use only representative frames that exist in the repository or are explicitly supplied/approved by the user. Validate positives and negatives; connect confirmed room/doorway observations to graph nodes and minimap cells.
4. **Connect room graph to frontier exploration.** A frontier arrival updates the graph; the planner chooses the next unresolved reachable frontier/room without duplicating the existing movement stack.
5. **Add chest detection and verified interaction.** Candidate → confirmed → approach → interaction → postcondition; unknown outcomes never count as opened.
6. **Add stairs detection and descent.** Reachability/activation gate, strict FULL_CLEAR policy, floor identity transition confirmation and new-floor reset.
7. **Run a supervised multi-room / one-floor test.** Collect local event logs, verify actual movement and object outcomes, correct only evidence-backed issues.
8. **Expand to multi-floor runs** only after one-floor completion is reliable; then add retreat/retry policy as a separate design decision.

No neural model or new runtime dependency is approved by this design. If a stage cannot meet acceptance criteria with current local methods, stop and present measured evidence and alternatives before adding a heavier detector/dependency.

## 8. Acceptance criteria

### Automated
- Incremental minimap reveals do not erase visits, failed edges or semantic graph entities.
- A floor transition resets the grid-associated graph and objective ledger exactly once; pause/resume preserves them.
- A semantic node is not created/merged from a single ambiguous frame.
- A room is not marked cleared solely because the player passed through its entrance.
- An unrecognized/unknown cell or object never becomes a tap target.
- Chest completion requires a positive interaction postcondition; disappearance/occlusion alone is insufficient.
- Combat cancels pending navigation safely and does not erase floor progress.
- FULL_CLEAR refuses descent for unresolved required rooms/POIs, any UNCERTAIN/DISCOVERED/IN_PROGRESS objective, or a BLOCKED room/chest/stairs; a confirmed BLOCKED FRONTIER may resolve only that inaccessible route after all reachable frontiers are exhausted and stairs evidence is present.
- A planner target change does not convert a prior frontier into UNCERTAIN; the prior target remains available for later recheck.
- FULL_CLEAR does not require 100% map coverage and does not infer that unknown space beyond a blocked door has been explored.
- FAST_EXIT is distinct and cannot be labeled FULL_CLEAR.
- Existing entry/navigation/combat tests continue to pass.

### Device/game
- Confirm one movement action on the current installed build before changing movement thresholds.
- Confirm stable player localization and floor HUD identity on the phone.
- Observe at least one real combat interruption and safe resume.
- Confirm one real room association and one chest lifecycle end-to-end.
- Confirm stairs reachability and descent only after all strict full-clear conditions pass.
- Complete one supervised floor with logs showing discovery, movement confirmation, objective resolution, frontier exhaustion and descent postcondition.

No automated acceptance criterion substitutes for the device/game criteria.

## 9. Open implementation choices left to the builder

- Exact graph storage structure and stable-ID association algorithm, following existing Kotlin conventions.
- Which existing screen ROIs and templates can support the first room/passage detector without new source images.
- Minimal evidence debounce counts and thresholds, calibrated from positive/negative references and temporal stability.
- Whether the first chest detector can be built from existing repository assets; if not, pause that detector until representative user-approved references exist.
- How to represent optional/non-required objects without weakening the strict required-objective gate.

These choices may be resolved during the implementation plan, but may not weaken the safety or acceptance rules above.
