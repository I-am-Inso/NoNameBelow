# Navigation validation status

Date: 2026-12-13

## Device feedback

- Device: Redmi Note 10 Pro, native display 1220×2712.
- The floating control panel is confirmed working.
- The bot has dispatched a tap and the character moved once.
- Movement is not reliable yet: sometimes the character appears to move in the wrong direction or does not move.
- This is a partial device validation only. Autonomous exploration is not accepted.

## Root cause found in the previous implementation

The previous policy converted the selected frontier cell into a coordinate on the minimap and tapped that coordinate. The game uses the minimap to select already revealed points; unexplored territory must be opened by tapping the main game field. Therefore a minimap frontier is a planning target, not a valid input coordinate.

The previous analyzer also used a fixed 4-pixel cell size. That changed the logical map geometry between 691×1536 preview frames and 1220×2712 device frames.

## New navigation design in feature/navigation-rework-diagnostics

1. Analyze the minimap and build a fixed 60×65 normalized grid.
2. Locate the player and choose a reachable frontier adjacent to unknown space.
3. Convert only the first path step into a direction vector.
4. Tap a conservative point in the main game field in that direction; never tap an unexplored minimap cell.
5. Verify the next player cell on the minimap before issuing another action.
6. Remember visited cells for the current map fingerprint to reduce repeated frontier choices.
7. If the expected next cell is not observed within the bounded timeout, pause instead of guessing.

The game-field tap point currently uses the screen centre as a player-centred reference and a conservative 0.18 normalized offset. This mapping is a testable calibration hypothesis, not yet proven on the real device. It must not be described as validated until a new APK is tested.

## Diagnostics

Automation events are appended to private app storage:
- files/diagnostics/run-events.jsonl
- files/diagnostics/run-events.previous.jsonl (one rotated backup)

The journal is bounded to approximately 512 KiB per active file, written asynchronously on the IO dispatcher, and contains timestamps, event names and compact details. It does not store screenshots or video and does not upload anything to GitHub.

## Available source observations

1. Screenshot_2026-12-13-12-59-48-813_com.elsegate.nonamebelow.jpg — dungeon frame, 691×1536.
2. 1000054099.mp4 — 82.9 seconds, 1220×2712; minimap/player observations around 00:38, 00:46 and 00:54.
3. Screenshot_2026-12-13-12-49-16-124_com.elsegate.nonamebelow.jpg — Great Hall / home screen, 691×1536.

The original media files were not available for fresh pixel-level inspection in this development session. Historical player-marker measurements are preliminary and are not an acceptance test.

## Automated checks planned for this revision

- Fixed grid dimensions at 691×1536 and 1220×2712.
- Player localization remains within one logical cell across those resolutions.
- Frontier policy emits a game-field directional point and expects only the adjacent next step.
- Repeated same-direction movement is allowed only after the player source cell changes; same-cell duplicate actions remain blocked.
- Unknown states and unconfirmed movement continue to fail safe.

## Acceptance gate

Do not mark M2/M3 complete until the new APK produces at least one clearly verified movement in the intended direction on the real device, followed by a second successful step without repeating the same frontier.