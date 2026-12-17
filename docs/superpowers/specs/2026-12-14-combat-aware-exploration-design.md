# Combat-aware dungeon exploration — Design

Date: 2026-12-14
Project: NoNameBelowBot
Status: implementation authorized by the user's request

## Intent

Make the existing observe-decide-act loop continue exploring the dungeon while respecting the game's automatic combat: recognize the entry transition, recognize the active battle and its result, wait without sending movement input during either battle state, and resume exploration only after the dungeon map is visible again.

The user's intended first playable loop is deliberately simple: enter the dungeon, confirm the dungeon/map, reveal the level by moving between minimap frontiers, and let the game resolve battles automatically.

## Findings

- The app already has MediaProjection capture, AccessibilityService taps, HOME recognition, a dungeon HUD recognizer, minimap segmentation, a frontier planner, movement postcondition checks, visited-cell/failed-edge memory, pause/stop controls, and local event logging.
- The minimap planner can repeatedly choose a reachable explored/unknown boundary. It uses one action at a time and waits for visual confirmation.
- The recognizer currently distinguishes HOME and FLOOR_MAP only. A battle screen has a different layout: enemy health bars and a large dark battle-log panel replace the minimap. The victory frame has a bright centered result banner and a lightened battle panel. A short entry/loading frame displays a centered “Бой” title and a layer label.
- The current policy routes COMBAT and COMBAT_RESULT through navigationDecision, which is unsafe. The engine also needs to cancel an outstanding movement expectation as soon as combat is confirmed rather than waiting for its normal movement timeout.
- Supplied frames were inspected locally to choose normalized visual regions and conservative thresholds. Raw screenshots/video are not copied into the repository or uploaded by this change.

## Approaches

1. **On-device structural pixel features (selected).** Detect the battle layout from the dark battle-log panel, two separate upper-right battle controls, and the floor badge, corroborated by red/green enemy health bars. During a short health-bar transition, allow the stronger dark-panel signature only when the other battle anchors agree. Detect victory from a centered bright banner, a lightened battle panel, the two battle controls and floor badge. Detect entry from the centered title/layer label and absence of the floor badge; do not require the lower-left minimap region to be dark because the environment can create gold-colored pixels there. This uses existing RGBA frames, has no new dependency, is local, and is cheap enough for the existing one-second analysis loop.
2. **OCR for every battle frame.** Rejected for this iteration: current bundled ML Kit setup uses Latin text recognition, while key battle labels are Cyrillic; running OCR over large regions each frame adds cost without dependable Russian text evidence.
3. **Cloud vision or external model.** Rejected: conflicts with the project's local-only processing rule and is unnecessary for the observed screen structure.

## Design

- Add a pure Kotlin CombatScreenAnalyzer that returns NONE, DUNGEON_ENTRY, COMBAT, or COMBAT_RESULT with confidence.
- Use normalized ROIs tied to the captured frame dimensions; do not use phone model, physical resolution, or density constants.
- Check HOME first, then combat/entry state, then the existing dungeon HUD/minimap recognizer.
- Active combat requires multiple independent visual cues, not one red pixel or one title. A temporary missing health bar is accepted only with a stronger dark battle-panel signature plus the two battle controls and floor badge. Unknown/ambiguous frames remain UNKNOWN and never authorize movement.
- The policy returns WAIT for DUNGEON_ENTRY, COMBAT, and COMBAT_RESULT. It never taps or moves during combat.
- The engine cancels any pending movement/expected state when COMBAT or COMBAT_RESULT is confirmed, clears the pending edge expectation, calls input.stop(), emits a compact event, and returns WAIT. It resumes ordinary frontier navigation only after a later frame is again recognized as FLOOR_MAP.
- No auto-skill, potion, attack, or other battle input is sent. The game remains responsible for automatic combat.

## Goals

- Avoid navigation taps on the battle screen.
- Wait through the active fight and victory/result transition.
- Resume frontier exploration after the map returns.
- Preserve existing floor navigation memory across combat.
- Keep uncertain screens fail-safe.

## Non-goals

- Chest detection/interaction, locked doors/keys, stairs/descent, retreat, run-again policy, or a claim of full floor completion.
- Any automation of combat skills or consumables.
- Any cloud inference, external frame transfer, root, anti-cheat bypass, or protocol manipulation.
- Claiming device/game reliability from synthetic tests alone.

## Acceptance criteria

Automated:
- Active battle frames are classified as COMBAT only when battle-specific visual cues agree.
- A victory/result overlay is classified as COMBAT_RESULT.
- The entry/loading transition is classified as DUNGEON_ENTRY and does not issue input.
- A normal dungeon room with the “БОЕВАЯ КОМНАТА” room title but a visible minimap is not misclassified as active combat.
- Policy never produces a Tap for DUNGEON_ENTRY, COMBAT, or COMBAT_RESULT.
- If combat begins while a movement action is pending, the engine cancels it immediately, emits a combat interruption event, and sends no further movement taps until FLOOR_MAP returns.
- Existing tests and Android debug APK build pass.

Device:
- On the first test phone, confirm HOME → dungeon entry → map.
- Observe a real automatic battle; confirm overlay says it is waiting, no movement tap is sent, and after victory/map restoration it resumes with one verified frontier step.
- Do not mark the dungeon loop as game-verified until this supervised test passes.

## Known limitations

- Minimap palette/marker and directional tap mapping remain provisional until verified on live device frames.
- The planner reveals minimap frontiers, but room/chest/locked-door/stairs recognition is not yet implemented. It cannot prove 100% floor completion or safely descend in FULL_CLEAR mode.
- Thresholds were calibrated from one locally inspected gameplay video and screenshots; real gameplay and cross-device aspect-ratio/viewport validation remain outstanding.
