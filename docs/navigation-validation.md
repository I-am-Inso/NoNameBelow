# Navigation validation status

Date: 2026-12-13

## Available real frames

1. `Screenshot_2026-12-13-12-59-48-813_com.elsegate.nonamebelow.jpg`
   - Dungeon floor screen, 691×1536.
   - Shows the dungeon header, playable room, player sprite, minimap at bottom-left, and HUD.
2. `1000054099.mp4` (82.9 seconds, 1220×2712, H.265 screen recording).
   - Extracted dungeon/minimap frames at 00:38, 00:46, and 00:54.
   - The same minimap layout is visible while the bright player marker changes position.
   - Preliminary offline player-color detector measurements on these frames:
     - 00:38: normalized center ≈ (0.449, 0.388), confidence ≈ 0.976.
     - 00:46: normalized center ≈ (0.437, 0.320), confidence ≈ 0.906.
     - 00:54: normalized center ≈ (0.447, 0.378), confidence ≈ 0.855.
   - These are preliminary measurements from an equivalent offline detector, not yet an on-device Kotlin acceptance test.
3. `Screenshot_2026-12-13-12-49-16-124_com.elsegate.nonamebelow.jpg`
   - Home / Great Hall screen, 691×1536.
   - Useful for validating the home-screen entry button, but it is not a dungeon/minimap frame.

## What is validated

- Region conversion is resolution-independent and covered by synthetic tests at 691×1536 and 1220×2712.
- RGBA region access uses the full-frame stride and does not copy the source pixels.
- The segmenter correctly classifies explicitly configured synthetic colors, keeps ambiguous/unmatched pixels UNKNOWN, and can exclude overlay regions.
- Grid search, unknown-cell blocking, shortest paths, frontier selection, directed blocked-edge memory, and no-progress pausing are covered by unit tests.
- Navigation proposals are diagnostic-only. The policy returns WAIT or PAUSE; it does not convert a route proposal into a movement tap.

## What is not validated yet

- Multiple real dungeon frames are now available from the video, and the player-color candidate detector has been preliminarily checked across three different moments.
- A Kotlin minimap mask/grid calibration has not yet been accepted against these frames. The offline RGB threshold prototype still needs to be ported and verified in the app.
- No route proposal has yet been accepted visually on-device.
- No navigation tap or automatic movement is enabled.

## Required before movement can be enabled

1. Port the offline minimap calibration prototype to Kotlin using the 00:38, 00:46, and 00:54 frames; leave uncertain pixels UNKNOWN.
2. Compare the generated occupancy grid and player marker with all three source frames.
3. Review the proposed frontier route against the minimap geometry.
4. Verify the actual game-field click mapping for one movement step.
5. Only then enable one-step movement with immediate visual postcondition verification.

Until these checks are complete, the safe result is to keep navigation in diagnostic-only mode.
