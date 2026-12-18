# Minimap navigation reliability hardening — Design

- Date: 2026-12-18
- Project: No Name Below Android bot
- Status: Accepted for implementation
- Target branch: `fix/dungeon-entry-loading-and-overlay-safety`
- Parent decision: `docs/adr/ADR-011-minimap-frontier-continuation.md`

## Intent

Harden the existing minimap-first navigation loop so one failed pathfinding request cannot leave the engine waiting forever on stale pending state or cause the same unknown minimap terminal to be selected repeatedly. Also make player-position evidence conservative enough that a plausible but ambiguous colored icon cannot authorize movement.

## Evidence from the current implementation

1. `GameAutomationPolicy.navigationDecision` sets `progressAnchorPlayerCell` only when `frontierCell != start`. When the player is already standing on a frontier, the anchor becomes null even though the frontier itself is the valid alternate arrival point.
2. `GameAutomationEngine` has a timeout recovery branch only for `MAP_FRONTIER`. A timed-out `MINIMAP_DESTINATION` falls into the generic pause branch without clearing `pendingPlayerCell`, `pendingProgressAnchorCell`, `pendingSourcePlayerCell`, map revision, or timers. `resume()` therefore restarts the timeout for the same old action rather than returning to route planning.
3. `NavigationProgressTracker` remembers failed cardinal edges for game-field movement, but it has no separate memory for an unconfirmed minimap terminal. The planner's `blockedEdges` only affect WALKABLE-to-WALKABLE BFS edges and are not a semantically correct place to store an unconfirmed terminal attempt.
4. `MinimapFrameAnalyzer.locateBrightPlayerMarker` selects the largest connected gold/violet component in the allowed area/box range. Its confidence is derived only from component area, and the detected center is snapped to the nearest WALKABLE cell within a radius of two. The recognizer's two-frame stability check cannot reject a consistently misidentified static icon.

## Decisions

### Movement action lifecycle

- Keep one action at a time and retain exact-terminal reveal validation.
- Keep movement-progress and frontier-reveal evidence separate. `progressAnchorPlayerCell` is the last confirmed frontier only when it differs from the player's current start; it must be null when start already equals frontier so the current cell is never counted as movement progress. A separate `frontierRevealPlayerCell` carries the validated frontier for the exact-terminal reveal postcondition, including when it equals start.
- An unconfirmed minimap destination is stored separately from a physically failed WALKABLE edge. It is a deferred directed terminal attempt, not proof that the cell is a wall.
- A deferred terminal is excluded from future UNKNOWN-terminal selection, but does not block BFS traversal through WALKABLE cells. It remains deferred across unrelated map revisions and pause/resume.
- If fresh minimap evidence later classifies the exact destination as WALKABLE, the deferred attempt is cleared and the now-known route can be planned normally. A confirmed new floor/run clears all floor-local attempt memory.
- On timeout, clear the pending action exactly once. If a fresh same-frame proposal confirms the player at the last accepted progress cell (`pendingSourcePlayerCell`) and the current grid confirms that cell WALKABLE, defer the exact UNKNOWN terminal and replan from that cell. This includes a confirmed intermediate position after partial movement; it need not equal the original frontier. If player/map evidence is missing, stale, contradictory or non-WALKABLE, pause safely. Never resend the same tap as a retry.
- Existing `MAP_FRONTIER` failed-edge semantics, combat interruption, stale-frame checks, focus guard, pause/stop and emergency stop remain unchanged.

### Player localization

- Preserve the existing local-only pixel pipeline, 60×65 grid, normalized ROI, and two-consecutive-frame stability gate.
- Component-level diagnostics were collected across all ten real minimap fixtures: bounds, area, aspect, fill ratio, gold-pixel ratio, candidate ranking and marker-to-grid snap.
- Reject the top-center compass component using a scale-relative minimap-ROI exclusion; do not reject all border-adjacent markers.
- A large, diffuse player glow may be accepted despite moderate elongation only when the measured evidence matches the real `door-top-2` component (area >= 250, short edge >= 20 px, aspect <= 2.8, fill ratio 0.10–0.20). Compact, dense short gold bars remain rejected; existing real-fixture and synthetic passage-bar negatives cover this distinction.
- If multiple candidates remain plausible, or no unique plausible component exists, return no player cell and emit no navigation proposal. Keep the two-frame stability gate and existing confidence floor.
- Limitation: the final confidence value remains area-derived after the geometry/uniqueness gates; full independent confidence calibration and tied nearest-WALKABLE snap rejection remain future work. Do not claim those are solved.

### Fog and walls

- Keep `UNKNOWN` as an honest unknown class; do not relabel it as a wall from a failed tap.
- A single straight UNKNOWN terminal remains a bounded request to the game's pathfinder. Side, diagonal, arbitrary dark and multi-cell unknown routes remain forbidden.
- Failed attempts suppress the attempted direction without claiming physical wall occupancy.

## Non-goals

- No cloud vision, external frame transfer, new image-processing dependency, root, anti-cheat bypass, stealth, or network-protocol manipulation.
- No parallel navigation planner or second input loop.
- No key-required door handling, chest automation, stairs/descent policy, or claim of full dungeon completion.
- Build/publish an APK only after exact-head Kotlin Core Checks and Android Unit Tests pass and the user has authorized the build. CI PASS is not device/game verification.

## Acceptance criteria

1. If the player is already at the frontier, `progressAnchorPlayerCell` remains null while `frontierRevealPlayerCell` identifies that frontier; if the exact requested UNKNOWN terminal becomes WALKABLE while the player remains there, the existing minimap action is confirmed exactly once without a second tap.
2. A minimap destination timeout clears all pending-action fields; resume never waits on an expired action.
3. A timed-out UNKNOWN terminal is remembered as a deferred directed attempt, not a physical wall edge, and is not selected again while still UNKNOWN.
4. Deferred attempts survive unrelated map revisions and pause/resume; they clear only when that exact cell becomes WALKABLE or the floor/run resets.
5. A failed minimap attempt does not suppress other reachable frontiers or alter WALKABLE BFS traversal.
6. Missing/ambiguous player evidence never authorizes a minimap or game-field tap.
7. Ten real minimap fixtures remain correctly localized; hard negatives cover the top-center compass and short solid gold passage bars. `door-top-2` is accepted through the narrow large-diffuse-glow exception. Tied nearest-WALKABLE snap rejection remains an explicit limitation.
8. Existing side/diagonal rejection, exact-cell reveal, combat, timeout, pause/stop, stale-frame and policy tests remain green.
9. Full Android unit tests and Kotlin Core checks pass on exact HEAD.
10. Phone/game verification remains separate: one supervised corridor tap must confirm player movement/reveal and timeout recovery before claiming live navigation works.
