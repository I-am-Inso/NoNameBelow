# ADR-011: Minimap frontier continuation as the primary exploration action

- Date: 2026-12-17
- Status: Accepted for implementation; device/game verification pending
- Scope: Ordinary unexplored passages and non-key doors on FLOOR_MAP
- Parent decisions: ADR-001, ADR-008, ADR-009

## Context

The user confirmed the game's actual interaction semantics: tapping a dark, unexplored minimap area that is visibly connected to an explored corridor causes the character to pathfind toward it and automatically open an ordinary door that does not require a key. The current implementation does the opposite for many cases: it sends short frontier moves to the game field, only taps the minimap for longer routes whose every cell is WALKABLE, and gives a confirmed ordinary door a separate interaction tap.

## Decision

1. The minimap becomes the primary input surface for exploration, including short frontier approaches.
2. The planner may choose exactly one UNKNOWN terminal cell only when it is a cardinal, straight continuation of at least two confirmed WALKABLE cells ending at a reachable frontier.
3. Every traversed route cell before that terminal must remain WALKABLE with the existing minimum confidence, in the same accepted frame/map snapshot. The terminal must be UNKNOWN with zero walkability confidence, inside the minimap ROI, and directly aligned with the final two known route cells.
4. The UNKNOWN terminal is a click destination, never a traversed path cell. It is not evidence that the cell is walkable or that a door is open.
5. Movement confirmation accepts either the terminal cell after the map reveals it or the last confirmed frontier cell if the game stops there while revealing the area. Intermediate movement must reduce distance to one of these two accepted endpoints.
6. If no straight corridor continuation can be proven, retain the existing conservative game-field frontier tap. Do not choose a side, diagonal, arbitrary dark point, or blocked cell.
7. Ordinary door/passage template analysis is removed from the live navigation loop. The implementation and offline tests remain available for future key-lock-specific work. No ordinary door tap is emitted by the live recognizer.
8. Key-required doors are explicitly out of scope for this change. Combat wait/resume, one-action-at-a-time dispatch, stale-frame checks, progress timeouts, pause/stop and emergency stop remain unchanged.

## Consequences

- A minimap click may be used even when the confirmed route is short.
- The final unknown cell is a bounded pathfinding request, not an occupancy assertion.
- The engine must accept the two legitimate arrival positions and still halt on timeout/no progress.
- Existing known-WALKABLE minimap travel remains supported.
- Synthetic tests can prove geometry and policy contracts, but only a real-phone test can establish how the game resolves the destination and door opening.

## Verification boundary

- Required automated coverage: straight continuation, side/diagonal rejection, walls/unknown cells inside the known route, stale frame, short minimap route selection, both acceptable arrival cells, and preservation of known-route behavior.
- Required device check: one short minimap frontier tap into a visibly connected dark corridor; observe player movement, door opening if present, map reveal and JSONL progress events.
- No APK is to be published in this development slice.

## Deferred UNKNOWN terminal memory — 2026-12-18

9. When a `MINIMAP_DESTINATION` action times out, defer the exact destination only when a fresh same-frame FLOOR_MAP proposal proves that the player remains at the last accepted progress cell (`pendingSourcePlayerCell`) and the current grid classifies that cell as WALKABLE with the existing confidence gate. The confirmed cell may be the original frontier or an intermediate WALKABLE cell reached along the attempted route; the player does not need to return to the original frontier. The exact destination must still be UNKNOWN. If player/map evidence is missing, stale, contradictory or non-WALKABLE, pause safely. Remember the coordinate in a separate per-floor deferred-terminal set. Do not classify the cell as BLOCKED and do not add a failed directed edge. Exclude the coordinate only from future UNKNOWN terminal candidates; preserve other frontiers. Retain the memory across map revisions and pause/resume, and clear it only on a confirmed new floor or run reset.

Additional consequences:
- The same timed-out UNKNOWN coordinate is not proposed again on the same floor.
- After partial movement, a fresh confirmed intermediate WALKABLE player cell is a safe replanning origin; the original frontier is not required.
- The UNKNOWN classification and zero walkability confidence remain unchanged.
- If no alternative frontier is available, the planner returns no new minimap terminal and the existing conservative wait/pause behavior remains authoritative.
- The set is naturally bounded by valid coordinates in the fixed 60×65 minimap grid.

Additional verification:
- Automated coverage verifies per-floor persistence/reset, pause/resume retention, alternative-corridor selection, analyzer propagation, and engine event/memory propagation.
- A supervised physical-phone test is still required to establish the game's real pathfinding response. CI PASS does not establish in-game behavior.
