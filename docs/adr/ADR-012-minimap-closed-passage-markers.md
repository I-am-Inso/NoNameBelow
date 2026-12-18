# ADR-012: Treat gold minimap exit bars as passage candidates, not walkable cells

- Date: 2026-12-18
- Status: Proposed; offline detector only
- Parent decisions: ADR-001, ADR-011

## Context

The user supplied an enlarged minimap image with two short gold bars at room/corridor boundaries: one horizontal and one vertical. These appear to mark closed exits into unexplored regions. The current minimap planner can choose an UNKNOWN terminal based only on straight corridor geometry, which may select a wall rather than an actual exit marker.

The enlarged crop is not a native-resolution calibration image. Its absolute pixel coordinates and apparent dimensions cannot be copied into production.

## Decision

1. Investigate the bars as explicit `CLOSED_PASSAGE_CANDIDATE` objects inside the existing minimap ROI.
2. Keep candidate detection separate from grid occupancy: a bar is not a WALKABLE cell and its absence is not proof of a wall.
3. Support horizontal and vertical orientation using scale-relative geometry.
4. Require association with a confirmed reachable corridor/room boundary in the same frame.
5. Treat ambiguous candidates as no-action states.
6. Do not classify ordinary versus key-required passage from the gold bar alone.
7. Keep detection offline/diagnostic until all native minimap references have positive and negative annotations and precision/localization tests pass.
8. Live integration, tap authorization and postcondition changes require a separate implementation and review after the offline detector is accepted.

## Consequences

- The current BFS and action engine remain unchanged during the detector research slice.
- Candidate markers can be logged and visualized without causing game input.
- The user-visible game behavior remains unchanged until a later, separately tested integration.
- A timeout or missing marker never proves a physical wall or locked door.

## Verification

- Annotate all ten existing native-resolution minimap references.
- Validate horizontal/vertical positives and player/room/hatch/corridor/chest/gold-UI hard negatives.
- Validate frame-coordinate mapping at both 1220x2712 and 691x1536.
- Require exact-head CI PASS and a supervised device test before claiming live passage navigation works.
