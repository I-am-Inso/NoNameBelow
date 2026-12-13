# Minimap navigation reliability — design

- Date: 2026-12-13
- Status: Proposed for implementation
- Parent decision: [ADR-001 — hybrid minimap and game-field movement](../../adr/ADR-001-hybrid-minimap-game-field-navigation.md)
- Scope: reliable exploration of one dungeon floor using the minimap as both a map and a long-distance movement control.

## 1. Goals

1. Use the minimap for long-distance movement through confirmed revealed terrain.
2. Use the main game field only when the next objective is an unknown passage/frontier that cannot be selected on the minimap.
3. Avoid repeating failed movements and revisiting already exhausted frontiers.
4. Detect real progress from fresh frames; a dispatched touch is never proof of movement.
5. Keep all perception and decisions on-device. Never store or upload gameplay frames.
6. Prefer a safe pause over guessing when player position, map geometry, or game state is uncertain.

Non-goals for this iteration: combat automation, chest handling, route selection between floors, OCR-heavy general scene understanding, and learning from cloud services.

## 2. Important findings in current implementation

The current code already has the core hybrid input selection:
- `DungeonScreenRecognizer` builds a 60×65 minimap grid and proposes a frontier.
- `GameAutomationPolicy` uses a minimap destination for routes of at least four cells and a game-field directional tap for shorter frontier approaches.
- `GameAutomationEngine` verifies the expected player cell and checks intermediate progress during long minimap travel.

Two reliability gaps need to be addressed before long autonomous runs:

1. `DungeonScreenRecognizer` clears `visitedCells` whenever `mapRevision` changes. The revision is a fingerprint of currently detected walkable cells; opening a new area changes it naturally. Therefore exploration can erase its own visit history.
2. `NavigationProgressTracker` records failed directed edges and visited cells, but the current live `GameAutomationEngine` does not consult it. The tracker is not yet an effective loop-prevention mechanism.

There is also a model limitation: the current analyzer labels every non-walkable cell UNKNOWN. It cannot yet distinguish a confirmed wall/obstacle from genuinely unexplored terrain. The planner must therefore remain conservative and treat uncertain cells as non-traversable.

## 3. Navigation model

Each floor maintains a session-local state:

- `currentPlayerCell`: last stable player cell, confirmed from at least two fresh frames.
- `knownWalkableCells`: cells classified as walkable with sufficient confidence.
- `visitedCells`: cells occupied by the player after confirmed movement.
- `frontierAttempts`: frontier targets already approached, with outcome and timestamp.
- `failedDirectedEdges`: confirmed failed one-cell game-field transitions (A→B is distinct from B→A).
- `pendingAction`: one active action, its source, target, input mode, start time and verification policy.
- `floorSessionId`: local identity for the current floor; it is not the map fingerprint/revision.

### Map revision versus floor identity

A map revision means the visible map pixels/cell classifications changed. It must NOT reset visit history by itself. New reveal should update the known-cell set while preserving visited cells and prior frontier outcomes.

Reset the floor session only after a positively recognized floor transition, a confirmed new run, or a clear loss of map-coordinate continuity. If the minimap appears to scroll/recenter and stable landmarks cannot be aligned, pause and recalibrate instead of carrying coordinates into a potentially different coordinate frame.

## 4. Decision loop

Every iteration follows this order:

1. **Observe:** capture a fresh frame; reject stale frames.
2. **Recognize state:** confirm dungeon/map is visible, minimap is open, player marker is localized, and no blocking dialog/result state is active.
3. **Stabilize:** require the player cell to agree across two consecutive frames before planning or confirming a movement outcome.
4. **Update map:** classify cells; merge newly confirmed walkable cells into the current floor map. Preserve visit history when only map revision changes.
5. **Resolve pending action:** compare the stable player location with the action's source and target.
6. **Select a frontier:** find walkable cells adjacent to unknown cells that are reachable from the player without crossing unknown/low-confidence cells or failed directed edges.
7. **Select input mode:** use a minimap destination for a sufficiently long known-area route; otherwise use a game-field directional tap to reveal/approach the frontier.
8. **Dispatch exactly one action:** never issue a burst of navigation taps.
9. **Verify:** continue observing until expected progress, completion, or timeout. Do not plan another movement while an action is pending.
10. **Replan:** after confirmed movement or map reveal, rebuild the route from the new player cell.

## 5. Frontier scoring and selection

First filter candidates:
- Candidate is a confirmed walkable cell.
- At least one orthogonal neighbor is UNKNOWN or below the walkability confidence threshold.
- Candidate is reachable from the current player cell through confirmed walkable cells.
- Candidate is not currently pending.
- The corresponding directed approach edge is not marked failed.
- Candidate has not been exhausted without new map information.

Then rank candidates lexicographically or with a deterministic score:
1. Lowest path cost from current player cell.
2. Prefer a frontier that has not been attempted before.
3. Prefer a frontier adjacent to a larger number of unknown cells (more likely to reveal new territory).
4. Penalize recent no-progress attempts and repeated arrival at the same frontier.
5. Use deterministic coordinate tie-breaking so identical observations do not produce random route changes.

Visited cells remain valid transit nodes. They are excluded as fresh exploration goals only when their adjacent frontier has already been exhausted; do not make visited cells globally unwalkable.

## 6. Input-mode selection

### MINIMAP_DESTINATION

Use when:
- the destination cell is confirmed walkable and reachable;
- the entire route is inside the known walkable component;
- minimap ROI and player position confidence pass thresholds;
- the route is long enough to justify a direct minimap tap (the current four-cell threshold remains provisional).

Tap the center of the confirmed destination cell. For a long route, intermediate progress is valid if Manhattan distance to the destination decreases. If the player reaches the destination, complete the action. If progress stops, do not blindly tap the same point again; time out and replan/pause.

### GAME_FIELD_DIRECTION

Use when:
- the next useful action is to approach a frontier or reveal an unknown passage;
- the destination is not a confirmed selectable minimap cell, or only a short approach remains.

Tap one conservative directional point on the main game field. Expect only the next adjacent player-cell transition, not the whole route. After movement, wait for the minimap to reveal new cells before choosing another frontier.

### MIXED_ROUTE

A mixed route is a sequence, not a multi-touch gesture:
- one minimap destination action through known territory;
- observe and verify arrival;
- then one game-field directional action at the frontier;
- observe and verify reveal/progress;
- repeat.

Unknown minimap cells are never tap targets.

## 7. Postcondition and recovery rules

For every action retain:
- mode, source cell, target cell, tap point, map revision at dispatch, start timestamp;
- last confirmed player cell and last progress timestamp;
- expected outcome and timeout.

Outcomes:
- `PROGRESSED`: stable player cell moved closer to minimap destination, or reached expected adjacent cell for game-field action.
- `COMPLETED`: stable player cell reached the requested destination/next step.
- `NO_PROGRESS`: player remains at source after bounded timeout.
- `UNEXPECTED_MOVEMENT`: player appears at a cell inconsistent with the expected transition.
- `UNKNOWN`: player marker or minimap cannot be confidently read.

Recovery:
- On `PROGRESSED`, update last-progress time and continue observing; do not dispatch another tap.
- On `COMPLETED`, record the visit and replan from the new cell.
- On `NO_PROGRESS`, record the directed edge/frontier attempt as failed and replan once from a fresh stable observation. Never immediately repeat the same target.
- If the same frontier fails again, mark it exhausted until the map changes in a way that makes a new route plausible.
- On `UNEXPECTED_MOVEMENT` or `UNKNOWN`, pause immediately; do not infer a new route from uncertain coordinates.
- After three consecutive no-progress actions in one floor session, pause and request user review.

A map revision change during a pending action is not itself success. It is evidence to re-analyze; the player must still be localized.

## 8. Floor/session reset policy

Keep navigation memory across incremental map reveals. Reset only on:
- positively recognized new floor/route transition;
- confirmed new dungeon run;
- explicit return to shelter/home followed by a new run.

Do not reset because:
- one or more unknown cells became walkable;
- the map fingerprint changed;
- the player moved;
- a new frontier appeared.

If the minimap coordinate frame appears to shift, do not reset silently. Pause with a diagnostic event such as `MAP_COORDINATE_FRAME_UNCERTAIN`.

## 9. Diagnostics (compact, local only)

Record structured events:
- `PLAYER_CELL_CONFIRMED`
- `MAP_REVISION_CHANGED`
- `FRONTIER_SELECTED`
- `NAV_MODE_SELECTED`
- `ACTION_DISPATCHED`
- `MOVEMENT_PROGRESS`
- `MOVEMENT_CONFIRMED`
- `NAV_EDGE_FAILED`
- `FRONTIER_EXHAUSTED`
- `NAV_REPLANNED`
- `NAV_SAFE_PAUSE`

Each event should contain only small scalar data: floor session ID, grid coordinates, mode, target, revision, confidence, elapsed time. No screenshots, video, OCR dumps, account data, or network upload.

## 10. Implementation sequence

1. **Fix memory lifetime:** stop clearing visited cells on every map revision; add tests proving a newly revealed cell does not erase earlier visits. Define explicit floor-session reset.
2. **Integrate progress tracking:** make the live engine consult a tracker for confirmed movement, failed directed edges, and consecutive no-progress. Ensure the tracker is not reset by every incremental map revision.
3. **Track frontier attempts:** distinguish not-tried, pending, reached-but-not-revealed, revealed-new-area, failed, and exhausted. Reopen an exhausted frontier only when relevant map evidence changes.
4. **Make action lifecycle explicit:** one pending action at a time, stable-frame confirmation, bounded timeout, no blind repeated taps.
5. **Improve route ranking:** nearest reachable frontier first, then novelty/reveal potential, with deterministic tie-breaking.
6. **Add synthetic regression tests:** incremental reveal, repeated failed edge, reverse edge remains independently available, long minimap route, mixed route, player displacement, missing marker, stale frame, floor reset.
7. **Run CI.** Only after CI passes should a single integrated device test be requested.

## 11. Acceptance criteria

Automated:
- A map revision caused by revealing new cells preserves prior visited cells.
- A floor transition resets visits/failed edges exactly once.
- The tracker is used by the live engine, not only unit-tested in isolation.
- A failed A→B movement does not block B→A.
- The planner never chooses UNKNOWN as a minimap tap target.
- Long known routes choose minimap input; frontier reveal chooses game-field input.
- The engine never sends a second navigation tap while the first is pending.
- Missing/stale/unstable player position pauses safely.
- Repeated no-progress cannot create an infinite loop.

Device:
- One minimap tap moves the character to a distant revealed point and the bot confirms progress/arrival.
- One game-field tap approaches/reveals an unknown passage and the bot confirms the map update.
- The bot can continue from a newly revealed map without forgetting prior visited cells.
- A blocked/failed direction is not hammered repeatedly.
- Stop/pause remains immediately authoritative.

No milestone is marked device-verified until these observations are recorded on the target phone.


## 12. Floor coverage objectives: fast exit versus full clear

The navigation planner must support an explicit floor objective; reaching the down-stairs is not always the completion condition.

### FAST_EXIT
- Optimize for reaching the known stairs/exit with low travel cost.
- Explore only what is required to establish a safe reachable route to the exit.
- Do not claim that the floor is fully cleared.

### FULL_CLEAR
- The goal is to clear the floor before descending: visit every discovered/reachable room and corridor branch, investigate all reachable exploration frontiers, and process recognized optional loot objectives (such as chests) according to the game-action policy.
- The planner must allow and deliberately plan return trips through already visited rooms/corridors. Visited cells are valid transit nodes and must never be treated as blocked or globally excluded from routes.
- Separate three concepts: (1) visited/transit cells, (2) unresolved exploration targets/frontiers, and (3) optional room objectives such as unopened chests. Completing one does not automatically complete the others.
- Maintain a floor coverage ledger with discovered regions/frontiers and objective states (unvisited, pending, completed, blocked/uncertain). A room is not considered cleared merely because its corridor/cell was crossed; its recognized local objectives must be resolved or explicitly marked blocked/uncertain.
- The stairs may be recorded as a destination, but FULL_CLEAR must not descend while any reachable frontier or required floor objective remains unresolved.
- If a frontier/objective is inaccessible, key-locked, repeatedly fails, or cannot be classified confidently, record the reason and do not loop forever. Report the floor as partially cleared/uncertain rather than falsely reporting 100%.
- Only declare 100% when all discovered reachable frontiers have been exhausted and all recognized required floor objectives are completed; if the vision system cannot prove that no unseen branch remains, label completion as “explored as far as currently detectable”, not absolute 100%.

### Routing implications
- Use the known walkable graph to route between objectives, even when the route crosses many previously visited cells.
- Choose the next unresolved objective/frontier using reachability first, then travel cost and exploration value. After finishing a branch, route back through known corridors to the next unresolved branch or stairs.
- A map revision may add new objectives and reopen coverage work, but it must not erase the floor ledger.
- FULL_CLEAR is a floor-level policy; FAST_EXIT and FULL_CLEAR share the same safe hybrid movement primitives and progress verification.

This is a required planning capability, not a claim that room/objective recognition or chest handling is already implemented.


## 13. Floor identity from the dungeon HUD

A supplied in-dungeon screenshot (Screenshot_2026-12-13-12-59-48-813_com.elsegate.nonamebelow.jpg, 691×1536; same aspect ratio as the 1220×2712 capture device) shows a persistent vertical badge in the upper-left corner:
- top label: T2;
- large Roman numeral: I;
- text: СЛОЙ;
- denominator: /10.

The HUD is an additional, independent source of floor identity and should be preferred over inferring a floor transition from minimap changes. The Roman numeral is the current layer; /10 is the displayed total. The exact semantics of T2 are not yet established, so preserve it as a dungeon/run descriptor rather than assigning an assumed meaning.

Implementation requirements:
1. Add a local-only HUD recognizer for the upper-left badge. Restrict processing to a small normalized ROI around the badge; do not send frames or OCR data outside the device.
2. Extract the descriptor (T2), current layer (Roman numeral I–X), and displayed total (10) separately. A red badge alone is not sufficient evidence of a layer number.
3. Require stable repeated recognition (at least two consecutive valid frames) before accepting a layer identity or transition. Low-confidence/unknown OCR must not reset navigation or coverage memory.
4. Initialize the floor session from the first stable identity. Reset NavigationProgressTracker and FloorCoverageTracker only after a stable, positively recognized layer change (or a positively recognized new run/home boundary).
5. Treat minimap mapRevision changes as map updates only. They must never be interpreted as a floor transition.
6. If the HUD layer changes while an action is pending, first resolve/stop the pending action safely, then begin the new floor session. Record a compact local diagnostic event containing old/new descriptor and confidence, but no screenshot.
7. Keep the HUD recognizer independent from route planning. The layer badge identifies the floor; minimap/game-field perception still determines walkability, frontier coverage, and stairs reachability.

Acceptance tests must cover: stable I→II transition resets per-floor ledgers; a single noisy OCR frame does not reset; a map reveal with unchanged HUD does not reset; unknown layer text pauses/retains memory; and a descriptor change is handled without mixing objectives between floors.

Status: requirement and visual ROI evidence confirmed from the supplied screenshot; OCR/recognizer implementation and device verification are not yet complete.


## 14. Live navigation-memory integration

The first live integration pass now connects the tracker to the observe-decide-act loop:
- A memory-aware recognizer contract receives immutable snapshots of visited cells and failed directed edges before each frame is analyzed.
- DungeonScreenRecognizer merges tracker visits with its local visit set and passes failed directed edges into MinimapFrameAnalyzer / FrontierRoutePlanner.
- A game-field frontier action registers one expected directed cell transition. A confirmed arrival resolves it as progress.
- If the player remains at the source through the bounded timeout, the directed edge is marked failed; the engine waits for a fresh frame before replanning so the just-produced stale proposal cannot immediately repeat the same tap.
- The failed edge is directional; A→B does not block B→A. Minimap long-distance destinations do not create a false single-edge record.
- Input dispatch failure cancels the pending transition rather than recording a false navigation failure.
- Three consecutive no-progress transitions still cause a safe pause through NavigationProgressTracker.

Regression coverage includes a live-engine scenario where a failed game-field edge is passed back to the recognizer and the next frame selects an alternate frontier.

Known boundary: this does not yet integrate FloorCoverageTracker with actual room/chest/stairs recognition. It also does not yet implement the HUD OCR recognizer; the floor identity source and acceptance rules are documented in section 13. The navigation engine integration remains subject to CI and real-device verification.


## 15. HUD identity debounce model and engine boundary

A pure FloorHudIdentityTracker now accepts a parsed local HUD reading (descriptor, numeric layer, total layers, confidence). It initializes after two consecutive high-confidence readings and confirms a floor transition only after two consecutive readings of a different identity. Missing, low-confidence, or interrupted readings reset the candidate streak but never replace the current identity.

GameObservation has an optional floorHudReading field. GameAutomationEngine consumes it and resets NavigationProgressTracker and FloorCoverageTracker only after TRANSITION_CONFIRMED. A positively recognized HOME boundary also clears the identity and per-run ledgers. If a stable layer change is detected while an input action is pending, the engine stops that input and clears its pending postcondition before starting the new floor session.

The OCR/template adapter that populates floorHudReading is not implemented yet. Until then, the engine safely retains its current memory because absent readings are UNKNOWN. The pure debounce behavior is covered by unit tests.


## 12. Variable upper-left floor HUD

The upper-left badge is a source of floor identity, but its displayed dungeon descriptor, layer numeral, and total-layer count are data, not constants. Never hard-code the observed sample `T2 / I /10`.

- Parse the descriptor as normalized variable text (letters, digits, spaces and conservative separators); do not require a `T<number>` prefix.
- Accept the current layer as Arabic numerals or canonical Roman numerals from I through C.
- Accept a variable total-layer count from 1 through 100; validate that the current layer does not exceed it.
- Reject malformed OCR, non-canonical Roman numerals, impossible ranges, empty descriptors, and low-confidence readings.
- Floor identity is the complete tuple (normalized descriptor, current layer, total layers). A change to any part is only a candidate until the configured consecutive high-confidence readings confirm it.
- A changed descriptor or total count can represent a different dungeon/run context even when the layer number is unchanged; do not compare only the layer field.
- The parser is a pure text-validation layer. It does not itself recognize pixels or perform OCR. The on-device HUD text/pixel adapter remains a separate implementation task; until connected, automatic floor identification is not available.


## 16. Local HUD OCR adapter and minimap marker variants

A local OCR adapter has now been added as a separate, injectable implementation:

- `LocalFloorHudOcrReader` uses the bundled ML Kit Latin text recognizer on-device. It copies only the small upper-left badge ROI into a temporary bitmap, enlarges it, recognizes text locally, and releases the bitmap. No frame, crop, or OCR result is transmitted.
- `FloorHudOcrInterpreter` uses vertical layout to distinguish the top descriptor, central layer token, and bottom total token. It then calls the existing strict parser; malformed, incomplete, or impossible readings return null.
- `DungeonScreenRecognizer` accepts an optional `FloorHudFrameReader` and places its reading into `GameObservation.floorHudReading`. The two-consecutive-reading debounce remains the only route to a confirmed floor identity transition.
- OCR is deliberately optional in the recognizer constructor so JVM unit tests and non-Android recognition tests do not initialize Android/ML Kit. The app's active overlay/runtime has not yet been wired to instantiate this reader; the app feature flags for game recognition and autonomous actions remain disabled.
- The bundled ML Kit recognizer is Latin-script. The sample badge descriptor `T2` and Roman/Arabic layer tokens are within scope. Cyrillic-only descriptor text may not be recognized; in that case no floor identity is emitted. Do not relax validation or infer a floor change from the minimap.
- The minimap player-marker detector now accepts both the existing bright-gold marker and a violet marker variant. This is a candidate detector only; synthetic tests do not establish which marker is used in every live game frame.

Not yet implemented: reliable classification of rooms, enemies, chests, locked doors/keys, and stairs. These require representative frames and temporal transitions. Until those are implemented and verified, `FloorCoverageEvidence` must not claim room/objective completion or stair reachability.


## 17. Floor-session lifecycle hardening

- A confirmed `FloorHudIdentityTracker.TRANSITION_CONFIRMED` now clears engine navigation/coverage state and recognizer-local visited/frontier state. The same frame is not used for a new movement decision; the engine returns WAIT until a fresh minimap observation arrives.
- A confirmed HOME boundary and an explicit new run reset all per-floor/per-run recognition memory.
- Pause and resume are distinct from new-run start. Resume preserves current visited cells, failed directed edges, floor identity and objective ledger; pending action timeouts restart from resume time rather than counting the paused interval.
- Regression tests cover both resume preservation and floor-transition reset ordering.


## 18. CI verification and build artifact

- Verification completed for head `72edfa95ba04f0717a944055f3de4b182e227cce`: push CI #323 and pull-request CI #324 both passed (Kotlin core checks, Android unit tests, debug APK build).
- Published debug APK: [ci-build-323-1](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-323-1); direct asset: [app-debug.apk](https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-323-1/app-debug.apk). GitHub asset SHA-256: `e954286b70826fdedb39f04fa32c055b4c5c1360e0ec808d9f70c7b2fb9e36e2`.
- This APK is a CI debug build. No on-device gameplay verification has yet been performed; keep the installed app's data/logs before replacing an existing installation.
