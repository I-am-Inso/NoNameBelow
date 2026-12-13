# Navigation validation status

Date: 2026-12-13

## Available real frames

1. `Screenshot_2026-12-13-12-59-48-813_com.elsegate.nonamebelow.jpg`
   - Dungeon floor screen, 691×1536.
   - Shows the dungeon header, playable room, player sprite, minimap at bottom-left, and HUD.
   - The player candidate is visually near normalized position (0.50, 0.60).
2. `Screenshot_2026-12-13-12-49-16-124_com.elsegate.nonamebelow.jpg`
   - Home / Great Hall screen, 691×1536.
   - Useful for validating the home-screen entry button, but it is not a second dungeon/minimap frame.

## What is validated

- Region conversion is resolution-independent and covered by synthetic tests at 691×1536 and 1220×2712.
- RGBA region access uses the full-frame stride and does not copy the source pixels.
- The segmenter correctly classifies explicitly configured synthetic colors, keeps ambiguous/unmatched pixels UNKNOWN, and can exclude overlay regions.
- Grid search, unknown-cell blocking, shortest paths, frontier selection, directed blocked-edge memory, and no-progress pausing are covered by unit tests.
- Navigation proposals are diagnostic-only. The policy returns WAIT or PAUSE; it does not convert a route proposal into a movement tap.

## What is not validated yet

- Only one real dungeon frame is available. The second supplied frame is a home screen, so it cannot establish minimap segmentation stability across dungeon moments.
- No real-game RGB palette has been committed. Synthetic color ranges are test fixtures only and must not be treated as No Name Below terrain colors.
- No real minimap mask, occupancy grid, or route has been accepted against gameplay evidence.
- No navigation tap or automatic movement is enabled.

## Required before movement can be enabled

1. Capture at least one additional dungeon frame at a different moment or room, with the minimap visible.
2. Calibrate minimap color classes against both dungeon frames; leave uncertain pixels UNKNOWN.
3. Compare the resulting mask and player estimate with the visible game screen.
4. Review a proposed route visually.
5. Only then prepare a separate change for one-step movement with immediate visual postcondition verification.

Until these checks are complete, the safe result is to keep navigation in diagnostic-only mode.
