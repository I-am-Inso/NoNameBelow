# Navigation validation status

Date: 2026-12-13

## Device feedback

- Device: Redmi Note 10 Pro, native display 1220×2712.
- The floating control panel is confirmed working.
- The bot has dispatched a tap and the character moved once.
- Movement is not reliable yet: sometimes the character appears to move in the wrong direction or does not move.
- This is a partial device validation only. Autonomous exploration is not accepted.

## Correct control model: hybrid minimap + game-field navigation

Both input surfaces are valid and useful; neither should be disabled globally.

- **Minimap tap:** use a confirmed, already revealed, reachable point for long-distance travel across the known map. This is the preferred option when the destination is visible and connected on the minimap.
- **Main game-field tap:** use a direction toward an unexplored frontier, a newly revealed passage, or a place that cannot yet be selected on the minimap.
- **Hybrid route:** travel over known territory with one or more minimap waypoints, then switch to game-field directional taps when the next objective is unexplored.

Never tap an unknown/unrevealed minimap cell. A minimap destination must be classified as walkable, reachable from the player, and sufficiently confident. After either type of tap, verify the player's actual movement on subsequent frames. The input surface is part of each planned action and must be recorded in diagnostics.

The previous analyzer also used a fixed 4-pixel cell size. That changed the logical map geometry between 691×1536 preview frames and 1220×2712 device frames.

## Navigation implementation in feature/navigation-rework-diagnostics

Hybrid input selection is wired into the live policy (Build 127 CI passed; device verification pending):
- Route length of 4 or more grid steps selects a confirmed open minimap destination.
- Shorter approaches select a directional point on the main game field.
- The minimap tap coordinate is the normalized center of the selected walkable goal cell.
- Minimap travel waits for the destination cell; game-field exploration waits for the adjacent next step.
- The 4-step threshold is provisional and will be tuned only from device evidence.

1. Analyze the minimap and build a fixed 60×65 normalized grid.
2. Locate the player and build a reachable known-area graph plus frontier candidates.
3. Select an action mode for each route segment: a known minimap destination for long runs, or a main-game-field directional tap to reveal unexplored space.
4. For minimap travel, tap only a confirmed walkable destination inside the minimap ROI; the destination may be several logical cells away.
5. For exploration, convert the first frontier path step into a conservative directional point on the main game field.
6. Verify movement on the minimap after either input mode; never treat dispatch alone as success.
7. Remember visited cells and failed edges for the current map fingerprint to reduce loops.
8. If the expected movement is not observed within the bounded timeout, pause instead of guessing.

The game-field directional mapping and minimap destination coordinates both require real-device calibration. Neither is considered validated until tested.

## Diagnostics

Automation events are appended to private app storage:
- files/diagnostics/run-events.jsonl
- files/diagnostics/run-events.previous.jsonl (one rotated backup)

The journal is bounded to approximately 512 KiB per active file, written asynchronously on the IO dispatcher, and contains timestamps, event names and compact details. It does not store screenshots or video and does not upload anything to GitHub. There is currently no in-app export/share control, so the journal is not yet conveniently accessible to the user.

## Available source observations

1. Screenshot_2026-12-13-12-59-48-813_com.elsegate.nonamebelow.jpg — dungeon frame, 691×1536.
2. 1000054099.mp4 — 82.9 seconds, 1220×2712; minimap/player observations around 00:38, 00:46 and 00:54.
3. Screenshot_2026-12-13-12-49-16-124_com.elsegate.nonamebelow.jpg — Great Hall / home screen, 691×1536.

The original media files were not available for fresh pixel-level inspection in this development session. Historical player-marker measurements are preliminary and are not an acceptance test.

## Latest automated verification

- Source commit: `ad2aafa2dce6e60c3e92211b3a4ae3fc0af10598`.
- Build 127 push CI: PASS — Kotlin core checks, Android unit tests, assembleDebug, APK release publication.
- Build 128 pull-request CI: PASS.
- APK release: [ci-build-127-1](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-127-1).
- SHA-256: `4e067b7d34fb953d85355ac9ac6c1f611a701df740bfd935bfce94ee2763f1e8`.
- Device verification: not yet performed.

## Known implementation risk found during review

`DungeonScreenRecognizer` clears `visitedCells` whenever the minimap fingerprint changes. Opening new map cells changes that fingerprint, so the visit history may be lost during exploration and loop avoidance is not yet reliable. This needs a separate fix before longer autonomous runs. `NavigationProgressTracker` exists and has tests, but must be verified as integrated into the live decision path before claiming failed-edge avoidance.

## Automated checks planned for this revision

- Fixed grid dimensions at 691×1536 and 1220×2712.
- Player localization remains within one logical cell across those resolutions.
- Long-distance known-area route emits a minimap destination tap, and verifies progress toward that destination.
- Frontier exploration emits a game-field directional point and expects only the adjacent next step.
- Unknown minimap cells never become minimap tap targets.
- Both tap modes record their source, destination, coordinates and movement outcome.
- Repeated same-direction movement is allowed only after the player source cell changes; same-cell duplicate actions remain blocked.
- Unknown states and unconfirmed movement continue to fail safe.

## Acceptance gate

Do not mark M2/M3 complete until the new APK demonstrates both: (1) a successful long-distance tap to an already open minimap destination and (2) a successful game-field tap that reveals/approaches unexplored space. Each action must be visually verified.