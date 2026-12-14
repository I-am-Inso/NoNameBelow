# Navigation validation status

Date: 2026-12-14

## Device feedback

- Device: Redmi Note 10 Pro, native display 1220×2712.
- The floating control panel is confirmed working.
- The bot has dispatched a tap and the character moved once.
- Movement is not reliable yet: sometimes the character appears to move in the wrong direction or does not move.
- This is a partial device validation only. Autonomous exploration is not accepted.

## First supervised device run — release ci-build-655-1 (2026-12-14)

The user installed and launched the current debug APK. The log proves the complete entry interaction through the dungeon map, but not the first navigation movement.

- HOME was observed and the ENTER_DUNGEON gesture was dispatched at frame pixel (1032,865), normalized (0.847,0.319).
- Seven COMBAT observations occurred before HOME was detected again. A further COMBAT observation about 144 ms after ENTER_DUNGEON caused `COMBAT_INTERRUPTED_ACTION`, cancelling the pending first transition check. No extra tap was dispatched during the COMBAT state. The log alone cannot establish whether these were false positives or real short-lived transitional visuals.
- The open entry menu was recognized on two successive frames by generated geometry templates. Open panel/action/back scores were about 0.996/0.966/0.997 and then 1.000/1.000/1.000; locked variants scored much lower. Diagnostics contain `entry-menu=open`, not `open-ocr`, so the menu was confirmed geometrically; Russian entry-button OCR was not demonstrated by this run.
- DESCEND_DUNGEON was dispatched at frame pixel (612,2522), normalized (0.502,0.930). Six UNKNOWN observations during loading were followed by DUNGEON_ENTRY, FLOOR_MAP and `POSTCONDITION_CONFIRMED FLOOR_MAP`. The entry sequence is verified in the real game.
- No `FLOOR_IDENTITY_INITIALIZED` event was recorded. The HUD OCR/tracker did not establish two independent consistent readings above its confidence threshold during this run. The compact JSONL does not reveal whether OCR returned null, malformed text or low confidence.
- One `MAP_FRONTIER` action was dispatched at frame pixel (390,1166), normalized (0.32,0.43). No `MOVEMENT_PROGRESS` or `MOVEMENT_CONFIRMED` followed. The user stopped 7.774 seconds after dispatch, before the engine's 15-second movement timeout. This is an incomplete observation window, not proof of failed movement.

**Verified:** real-game HOME → entry menu → descend → loading → FLOOR_MAP postcondition.

**Still unverified:** Russian OCR accuracy, floor identity initialization, stable player localization, frontier direction, a completed movement postcondition and long-distance minimap navigation. Keep current code unchanged until one supervised movement result is collected. On the next run, check for `MOVEMENT_CONFIRMED`, `MOVEMENT_PROGRESS`, `NAVIGATION_EDGE_FAILED` or `MOVEMENT_TIMEOUT`; stop after a clear outcome rather than permitting a long unattended run.

APK: [ci-build-655-1](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-655-1), built from `cb9d8820c8eac010427f79960b9b5f4a37b3ea74`; SHA-256 `ddcf768549b52b75b0996015630cdd2a9045a9dfc515f1c442d829be7e6e0521`.

## Correct control model: hybrid minimap + game-field navigation

Both input surfaces are valid and useful; neither should be disabled globally.

- **Minimap tap:** use a confirmed, already revealed, reachable point for long-distance travel across the known map. This is the preferred option when the destination is visible and connected on the minimap.
- **Main game-field tap:** use a direction toward an unexplored frontier, a newly revealed passage, or a place that cannot yet be selected on the minimap.
- **Hybrid route:** travel over known territory with one or more minimap waypoints, then switch to game-field directional taps when the next objective is unexplored.

Never tap an unknown/unrevealed minimap cell. A minimap destination must be classified as walkable, reachable from the player, and sufficiently confident. After either type of tap, verify the player's actual movement on subsequent frames. The input surface is part of each planned action and must be recorded in diagnostics.

The previous analyzer also used a fixed 4-pixel cell size. That changed the logical map geometry between 691×1536 preview frames and 1220×2712 device frames.

## Navigation implementation in feature/navigation-rework-diagnostics

Hybrid input selection is wired into the live policy (code commit `ae9d13684dd368c1d3a0101c77e8d833036b11f8`; push CI #378 and PR CI #379 passed; device verification pending):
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

## Source observations and local media review

The following user-provided media were available in the Library and inspected locally on 2026-12-14:
1. `Screenshot_2026-12-13-12-59-48-813_com.elsegate.nonamebelow.jpg` — dungeon exploration frame, 691×1536.
2. `1000054099.mp4` — 82.9 seconds, 1220×2712. Relevant local frames: around 00:25/00:50 (active battle), 00:35 (map in a room titled “БОЕВАЯ КОМНАТА”), 00:42 (victory/result overlay), and 00:70 (entry/loading title “Бой” and layer label).
3. `Screenshot_2026-12-13-12-49-16-124_com.elsegate.nonamebelow.jpg` — Great Hall / home screen, 691×1536.

The media were examined in the local analysis environment only. No raw screenshot/video, crops, or frame data were committed to GitHub or uploaded to an external vision service. Pixel measurements are observations from these specific captures, not a device acceptance test.

## Latest automated verification

- Implementation commit: `ae9d13684dd368c1d3a0101c77e8d833036b11f8`.
- Push CI #378: PASS — Kotlin core checks, Android unit tests, assembleDebug and APK release publication.
- PR CI #379: PASS — Kotlin core checks, Android unit tests and assembleDebug.
- APK release: [ci-build-378-1](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-378-1).
- Direct APK: [app-debug.apk](https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-378-1/app-debug.apk).
- SHA-256: `df7221485c845ebd14bc72943eeb8a8f41ef83702107e4ee74bd52f216a508c1`.
- Device/game verification: not yet performed.

## Navigation-memory integration status

Resolved in the current code:
- `DungeonScreenRecognizer` no longer clears visited cells when an incremental minimap reveal changes `mapRevision`.
- `NavigationProgressTracker` is connected to the live `GameAutomationEngine`; visited cells and failed directed edges are passed to the recognizer before frame analysis.
- A failed frontier action is tracked directionally and excluded from the next route proposal; an interruption caused by combat is cancelled, not recorded as a failed corridor.
- Floor memory is preserved through combat and pause/resume, and reset only on an explicit new run/home boundary or confirmed HUD layer transition.

Automated coverage is present, but this behavior still requires live-device confirmation.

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

## 2026-12-14 — Automatic combat wait loop

- The supplied local media show distinct exploration, active combat, victory/result, and entry/loading screens. The room title “БОЕВАЯ КОМНАТА” can appear while the minimap is still visible; it is not sufficient evidence of active combat.
- Current detector uses normalized ROIs: enemy health area `(0.55,0.455)-(0.89,0.555)`; battle log panel `(0.02,0.82)-(0.98,0.995)`; two battle controls near the upper-right; floor badge upper-left. Active combat requires the dark battle panel, both controls and floor badge, plus red/green enemy bars or an even stronger dark-panel signature during a short bar transition.
- Victory/result requires a bright centered banner, a lightened battle panel, both battle controls and floor badge.
- Entry/loading requires the centered title and gold layer label, with no recognized floor badge. The minimap-gold absence check was deliberately removed because the bright environment in the transition frame triggered it.
- These thresholds are tuned against the available local capture only. They must be verified on the live device and revalidated for different aspect ratios, game viewport sizes and cutouts.
- Code commit `ae9d13684dd368c1d3a0101c77e8d833036b11f8`: push CI #378 and PR CI #379 PASS; APK release [ci-build-378-1](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-378-1); SHA-256 `df7221485c845ebd14bc72943eeb8a8f41ef83702107e4ee74bd52f216a508c1`.
- Device/game verification: not performed. Next test is HOME → DUNGEON_ENTRY → FLOOR_MAP → automatic COMBAT/COMBAT_RESULT wait → return to FLOOR_MAP → one visually verified frontier move.
