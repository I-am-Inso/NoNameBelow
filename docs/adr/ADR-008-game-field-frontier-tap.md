# ADR-008: Use a discrete game-field tap for frontier movement

- Date: 2026-12-15
- Status: Accepted
- Scope: Android input dispatch for `MAP_FRONTIER`
- Parent decision: [ADR-001 — Hybrid minimap and game-field movement](ADR-001-hybrid-minimap-game-field-navigation.md)

## Context

ADR-001 and the accepted hybrid-exploration specification define two movement surfaces: a tap on the main game field to direct the character toward/reveal a frontier, and a tap on a confirmed open minimap destination for travel through known terrain.

The first implementation diverged from that contract. `GameAutomationEngine` routed `MAP_FRONTIER` to `InputController.holdFramePixel(..., 650 ms)`. The Android implementation created a `Path` containing only `moveTo(x, y)`; it did not move the pointer. Android's `GestureDescription.StrokeDescription` reference explicitly states that a zero-length path is a touch that does not move. Increasing the stroke duration changes the touch into a long press, not a directional drag.

Reference: [Android AccessibilityService / GestureDescription.StrokeDescription](https://developer.android.com/reference/android/accessibilityservice/GestureDescription.StrokeDescription).

## Decision

- Dispatch `MAP_FRONTIER` through the existing frame-bound `tapFramePixel` path, using the fresh detector-derived game-field direction point.
- Keep `MINIMAP_DESTINATION` on the same frame-bound tap primitive, but only after the existing policy validates the full route as confirmed WALKABLE in the current map revision and the destination lies inside the minimap ROI.
- Remove the unused stationary-hold API and its Android implementation. Do not replace it with joystick dragging; no evidence establishes a joystick control model.
- Preserve one action at a time, the existing visual postcondition, 15-second movement verification window, failed-edge replanning and safe pause policy.
- Record the input mode explicitly as `GAME_FIELD_TAP`, `MINIMAP_TAP` or generic `TAP`.

## Consequences

- A dispatched tap remains only an input event, not proof of movement. The engine must still observe the expected player-cell transition on fresh frames.
- A failed movement or timeout remains a failed attempt, never proof of a wall or closed door.
- Physical-device verification is still required to establish that the game's main-field tap semantics match the accepted project contract.
