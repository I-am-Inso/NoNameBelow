# ADR-001: Hybrid minimap and game-field movement

- Date: 2026-12-13
- Status: Accepted
- Scope: Navigation input selection

## Context

No Name Below supports two useful movement inputs:

1. Tapping an already revealed point on the minimap sends the character toward that point. This is useful for long-distance travel across known terrain, including destinations beyond the immediate main game viewport.
2. Tapping the main game field directs the character toward a passage or area that has not yet been revealed on the minimap.

Treating the minimap only as a perception source wastes a useful long-distance control. Treating every frontier as a minimap tap is also wrong because unknown minimap cells cannot be selected reliably.

## Decision

Use a hybrid planner that chooses the input surface for each movement action:

- **MINIMAP_DESTINATION:** tap a confirmed, already revealed, walkable and reachable minimap point for long-distance travel over known terrain.
- **GAME_FIELD_DIRECTION:** tap a conservative directional point on the main game field to approach/reveal an unknown passage or frontier.
- **MIXED_ROUTE:** use one or more minimap destinations through known territory, then switch to game-field direction when the route reaches an unexplored boundary.

Unknown/unrevealed minimap cells are never tap targets. Both input types require visual postcondition checks. A dispatched gesture is not evidence of movement.

## Consequences

- The route proposal must distinguish the map destination from the next frontier step.
- The selected input mode and normalized tap point must be explicit in the action command and diagnostic events.
- The controller must verify progress appropriate to the action: movement toward a minimap destination, or one adjacent player-cell transition after a game-field directional tap.
- Tests must cover both modes, unknown-cell rejection, long-distance minimap travel, and switching from known-area travel to exploration.
- No long multi-tap bursts until single actions in both modes are verified on the device.

## Supersedes

This decision refines the earlier navigation design statement that only described game-field taps for frontier exploration. It does not remove that behavior; it adds minimap travel as a first-class action.