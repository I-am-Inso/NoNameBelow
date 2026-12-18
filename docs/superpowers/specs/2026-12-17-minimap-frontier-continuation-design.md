# Minimap-first exploration through confirmed corridor continuations

- Date: 2026-12-17
- Project: NoNameBelow Bot
- Status: Accepted for implementation
- Target branch: fix/dungeon-entry-loading-and-overlay-safety
- Decision: ADR-011

## Intent

Make exploration use the game's own minimap pathfinding. When a dark unexplored area visibly continues an explored corridor, the bot should tap that dark destination on the minimap and let the game navigate and open ordinary non-key doors automatically.

## Current failure

The live planner returns a reachable WALKABLE frontier cell. The policy only uses the minimap for routes at least four steps long and requires every route cell to be WALKABLE. Short approaches therefore fall back to the game field. A separate confirmed-door target can preempt navigation and cause a tap on the ordinary door itself.

## Design

- Keep the existing 60×65 minimap grid, BFS route planner, navigation memory, single action engine and current-frame coordinate mapping.
- BFS traverses only confirmed WALKABLE cells. At a reachable frontier, inspect the last two route cells. If the next cardinal cell in the same direction is UNKNOWN, append that one cell as the minimap terminal destination.
- Require at least two known corridor steps before creating this terminal destination. Do not select side/diagonal unknown neighbors.
- Prefer a candidate with a valid straight minimap continuation over a frontier that can only be approached from the game field; among candidates of the same kind, retain shortest-route ordering.
- Include both the known route and terminal cell classes/confidences in the proposal. The policy validates frame freshness, minimap ROI, route adjacency, all known cells WALKABLE/confident, and exactly one UNKNOWN terminal aligned with the corridor.
- For a frontier minimap action, expected arrival is the unknown destination; the immediately preceding known frontier is an alternative accepted arrival. The engine confirms either endpoint and uses the nearer of the two for intermediate-progress checks.
- Keep long known-WALKABLE minimap travel behavior. If no safe minimap target exists, use the existing game-field direction only when its fresh target is available; otherwise pause/wait.
- Stop running the ordinary door/passage analyzer in the live navigation loop. Keep the analyzer source and its tests for future key-lock work. Chest analysis remains unchanged.


## Deferred UNKNOWN terminal memory

A timed-out UNKNOWN minimap destination may be deferred only after the engine's safe-timeout evidence gates prove a fresh FLOOR_MAP frame, the player remains at the last accepted progress cell, and the same-frame proposal is fresh and sufficiently confident. The cell may be the original frontier or a confirmed intermediate WALKABLE cell; it must match the proposal start and remain WALKABLE in the current grid. The exact destination must remain UNKNOWN. Store the coordinate separately from visited cells and failed directed edges. The planner excludes deferred coordinates from UNKNOWN terminal candidates without mutating their cell class or walkability confidence. The memory persists through map revisions and pause/resume, and clears only on a confirmed new floor or run reset. Other safe frontier candidates remain eligible; when none exist, the existing conservative wait/pause path remains in force.

## Goals

- Minimap is the default exploration input surface, even for short connected corridors.
- The game performs ordinary door opening through its own pathfinding.
- Unknown cells can only be selected as one terminal cell supported by a straight known corridor.
- No stale, arbitrary, diagonal, side, or blocked minimap click is authorized.
- The engine verifies movement/reveal and does not repeat blindly.

## Non-goals

- Key-required doors and keys.
- New image-processing dependencies or cloud vision.
- Multi-tap bursts, blind retries, or removing existing safety gates.
- Claiming door opening or dungeon completion from a dispatched tap alone.

## Acceptance

1. Planner emits an UNKNOWN terminal one cell beyond a straight confirmed corridor and retains the preceding WALKABLE frontier.
2. Planner does not emit a minimap terminal for side/diagonal unknowns or blocked continuation.
3. Policy selects a short minimap frontier when the terminal and full known route evidence are valid.
4. Policy rejects stale frames, unknown cells within the known route, invalid geometry, out-of-minimap points and malformed terminal evidence.
5. Engine confirms arrival on either the newly revealed terminal cell or the preceding frontier cell; no second tap is issued while pending.
6. Existing known-WALKABLE minimap travel, game-field fallback, combat interruption, pause/stop and no-progress protections remain green.
7. Full Android unit-test suite and Kotlin core checks pass on the exact implementation HEAD.
8. Phone/game behavior remains explicitly unverified until the supervised test is run.
9. A safely timed-out UNKNOWN terminal is remembered per floor, excluded from later terminal proposals without changing UNKNOWN classification or failed-edge memory; alternative frontiers remain selectable, pause/resume preserves the set, and a confirmed floor/run reset clears it.