# Minimap closed-passage marker exploration — Design

- Date: 2026-12-18
- Project: No Name Below Android bot
- Status: Proposed; offline recognition only until dataset validation
- Target branch: `fix/dungeon-entry-loading-and-overlay-safety`
- Parent decisions: `docs/adr/ADR-001-hybrid-minimap-game-field-navigation.md`, `docs/adr/ADR-011-minimap-frontier-continuation.md`

## User observation

The user supplied an enlarged minimap screenshot and marked two short gold bars: one horizontal at the entrance of an upper room and one vertical above the room containing the player. They appear to indicate closed exits/passages leading into unexplored territory.

The supplied image is a zoomed/cropped view (691x1536 file dimensions, with the minimap enlarged in the crop); its pixel coordinates and apparent marker dimensions MUST NOT be copied into production screen coordinates or treated as native-resolution thresholds.

## Visual observations from the supplied image

- Both marked objects have a short, solid, warm-gold rectangular core with a darker rounded/capsule-like outline.
- One is horizontal and one vertical; the detector must be orientation-independent.
- In this enlarged image their bright cores are approximately 3:1 in aspect ratio. This is a descriptive observation only, not a calibrated production threshold.
- The two bars sit at corridor/room boundaries, rather than in the middle of a room.
- Nearby confounders include a large glowing circular player marker, a room-shaped gold outline, thin diagonal hatch marks around explored geometry, and narrow wall/corridor outlines.
- The player marker is substantially larger and more compact/round than the bars; the room outline is much larger and hollow. These distinctions are useful but require validation on the original references.

## Current implementation and gap

- `MinimapFrameAnalyzer` currently classifies cells only as WALKABLE or UNKNOWN and finds the largest gold/violet connected component as the player.
- The existing 60x65 grid, minimap ROI, BFS planner, one-action engine, exact-destination reveal postcondition, and per-floor deferred UNKNOWN-terminal memory must remain the source of truth.
- The planner currently permits one UNKNOWN terminal only when it is a straight continuation of a confirmed corridor. The observed bars provide a more explicit semantic frontier anchor than an arbitrary UNKNOWN grid cell.
- The repository's 10 real minimap fixtures are generated from original full-screen screenshots by `app/build.gradle.kts`, but no manually reviewed closed-marker annotation manifest exists yet.

## Proposed model

Add an offline, read-only detector that returns marker candidates in frame-local pixel coordinates and normalized minimap coordinates. A candidate contains:
- bounding box and center;
- horizontal/vertical orientation;
- measured aspect ratio, area, fill ratio and gold-color statistics;
- local map context: nearby confirmed WALKABLE corridor cells and whether the marker is adjacent to a room/corridor endpoint;
- confidence and rejection reasons.

Candidate states:
- `CLOSED_PASSAGE_CANDIDATE`: marker-like shape detected, not yet proven to be a traversable non-key door;
- `AMBIGUOUS`: conflicting shape/context or multiple equally plausible candidates;
- `REJECTED`: known confounder / invalid geometry.

Do not call a candidate an ordinary unlocked door solely from its color or shape. The minimap marker does not currently encode a proven key-lock classification.

## Navigation behavior (future integration gate)

1. Detect markers only inside the existing minimap ROI.
2. Associate each marker with a confirmed room/corridor endpoint using current-frame grid geometry.
3. Require at least one connected, confirmed WALKABLE route from the player to the marker's approach side. Never use the marker itself as a traversed cell.
4. Choose one marker at a time; prefer shortest confirmed route, then deterministic tie-break. If two candidates are ambiguous, wait rather than guess.
5. Tap the center of the detected marker only after candidate geometry and coordinate transform are validated against the same fresh frame.
6. Keep the existing one-action-at-a-time engine. After the tap, verify a fresh map revision and a visible revealed continuation / changed marker state. Player movement alone is not sufficient to mark the passage open.
7. If no reveal occurs, do not infer a wall or key lock from timeout. Defer that exact directed attempt using the existing floor-local memory and consider other independently confirmed markers.
8. Key-required passages remain out of scope until a separate reliable minimap lock indicator is identified.

## Dataset and validation

Before runtime integration:
- Inspect all ten original minimap references (six ordinary-door scenes, one key-lock scene, three chest scenes) at native 1220x2712.
- Create a manually reviewed marker annotation manifest with positive boxes for every visible marker and explicit negatives for player marker, room outlines, hatch marks, corridor edges, chest/object glyphs, and unrelated gold UI.
- Add test-only ROI fixtures generated from the original JPEGs; never package original images or fixture data in the APK.
- Evaluate candidate precision/recall and localization error by orientation and screenshot scale. Do not tune thresholds on the supplied zoomed crop alone.
- Add synthetic hard negatives and scale/brightness perturbations, but do not let synthetic tests replace real screenshot validation.
- Require no false marker candidates in annotated hard-negative regions and correct localization within a small, documented tolerance for every positive annotation.
- Keep detector output diagnostic-only until all real-image gates pass.

## Safety constraints

- No tap is authorized by this design alone.
- UNKNOWN remains UNKNOWN; marker absence is not proof of a wall.
- No arbitrary dark-area taps, multi-tap bursts, blind retries, or relaxed stale-frame/confidence checks.
- Keep all processing local on the phone. No cloud vision or external frame upload.
- Preserve combat interruption, pause, Stop and emergency stop.
- No APK publication until implementation and exact-head CI pass; no claim of game verification without a supervised phone test.

## Acceptance criteria

1. All ten native-resolution minimap references are inventoried and manually annotated for positive/negative marker instances.
2. The detector handles both horizontal and vertical markers without using absolute screen coordinates.
3. Player glyph, room outline, hatching, corridor edges, chest glyphs and unrelated gold UI do not become passage candidates.
4. Candidate geometry is associated with a confirmed reachable corridor endpoint in the same frame.
5. Ambiguous/multiple candidates fail closed.
6. Candidate center maps to the correct minimap frame coordinate at both 1220x2712 and 691x1536 capture sizes.
7. Offline detector tests and full Android unit suite pass on exact HEAD.
8. Runtime integration is a separate change after dataset acceptance; device/game verification remains separate.
