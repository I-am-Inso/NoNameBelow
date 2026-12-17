# Reuse of Open-Source Game Automation Algorithms — Design

Date: 2026-12-13
Project: NoNameBelowBot

## Intent

Accelerate the autonomous No Name Below bot by reusing proven visual-automation and navigation techniques from existing projects, while retaining the working Android capture and touch infrastructure already in this repository.

Success means the bot can reliably identify the game screen and player, construct a conservative representation of navigable space, choose a reachable target, issue a bounded action, and verify progress. Unknown visual evidence must never authorize movement.

## Findings from source inspection

### DigiWorldExplorer_Android_Bot

Repository: https://github.com/RobinTh0r/DigiWorldExplorer_Android_Bot

This is a mature native Kotlin Android automation app using MediaProjection and AccessibilityService. Its useful implementation patterns include:
- per-cell color-feature scoring and lightweight sampling in `CellClassifier.kt`;
- player identity selection using previous/expected positions and suppression of recently detected item cells in `PlayerSelector.kt`;
- movement planning with shortest-path search, dead-end checks, obstacle avoidance, resource reserves, anti-oscillation and bounded multi-step bursts in `MovementPlanner.kt`;
- a frame-driven controller that waits for settled frames, checks progress, times out missing input feedback, and stops after repeated no-progress actions in `AutoMoveController.kt`.

Important limitation: its game is a 5×5 forward-scrolling grid game. Its cell model, directional assumptions, sprite color thresholds, resource rules, and movement planner cannot be copied as-is for No Name Below. Reuse its safety and tracking patterns, not its game-specific navigation logic.

### Granblue Automation Android

Repository: https://github.com/steve1316/granblue-automation-android

This is a Kotlin Android project using MediaProjection, AccessibilityService, OpenCV template matching, and ML Kit text recognition. It demonstrates:
- screen/header classification through templates;
- bounded template search in selected regions with configurable confidence;
- screen-specific action sequences and logs;
- Android infrastructure close to this project's existing architecture.

Important limitation: the application has a larger React Native UI and shared automation library. Importing the whole app/library would add unnecessary complexity. Port small isolated utilities or use the OpenCV APIs directly.

### Dungeon AI

Repository: https://github.com/YamatoMatsumura/dungeon-ai

This is a Python desktop agent for Realm of the Mad God. Its relevant techniques:
- extracting a minimap region and converting it to binary masks;
- combining masks and using morphology / distance transforms to distinguish room-like regions;
- connected-component labeling to identify regions and points of interest;
- aligning successive minimap images with template matching to maintain a larger map and visited locations;
- shortest-path search over a downsampled walkability mask.

Important limitation: it uses fixed desktop capture coordinates, keyboard input, and game-specific minimap colors/templates. Those constants and input code are not reusable. Its map-building concepts are the strongest reference for our navigation subsystem.

## Approaches considered

1. **Copy DigiWorldExplorer's movement planner directly.** Rejected: its 5×5 grid and forward-scrolling mechanics do not match this game's dungeon layout.
2. **Port Dungeon AI wholesale or run a Python sidecar.** Rejected: it assumes Windows desktop capture and keyboard control, while our Android MediaProjection and AccessibilityService already work.
3. **Port the transferable algorithms into our Kotlin architecture.** Selected: retain the current Android platform layer; adapt Dungeon AI's minimap masks, connected components, map alignment, POIs and path search; adapt DigiWorldExplorer's temporal player selection, settled-frame checks, no-progress detection, anti-loop guard and bounded actions; use Granblue's template matching / OCR patterns for UI state recognition.

## Design

### Existing foundation to retain

- Kotlin Android application and current package.
- MediaProjection frame capture and RGBA `ScreenFrame`.
- AccessibilityService input controller and normalized coordinates.
- Emergency stop and delayed single-tap diagnostic.
- `GameAutomationEngine`, explicit game states, confidence thresholds, action throttling and postcondition verification.
- GitHub PR #4 as the active implementation branch.

### New navigation pipeline

1. **Frame normalization and regions:** work only with the game viewport and minimap regions; exclude app overlays and fixed HUD areas.
2. **Minimap segmentation:** produce separate candidate masks for traversable terrain, walls/obstacles, player marker, exits/doors, and unknown pixels. Thresholds must be calibrated from actual No Name Below frames, not copied from another game.
3. **Map representation:** convert the minimap mask to a bounded occupancy grid. Unknown cells are blocked for planning. Retain confidence per cell.
4. **Player localization:** combine visual candidate detection with temporal continuity and expected-position checks. A single color match is not proof of player identity.
5. **Route planning:** use connected components to reject disconnected targets and A* or Dijkstra over traversable cells. Avoid revisiting failed/blocked targets; maintain a short visited history and detect loops.
6. **Target selection:** prioritize only positively recognized exits, doors, chests, or frontier points. Do not infer that decorative glows are interactable objects.
7. **Hybrid movement and verification:** both the minimap and main game field are valid input surfaces. For long-distance travel over already revealed, connected, high-confidence terrain, tap a known open destination on the minimap. For revealing unexplored passages/frontiers, tap a conservative direction on the main game field. A mixed route may use minimap waypoints first and switch to game-field exploration at the frontier. Never tap unknown minimap cells. Initially issue one movement action at a time, re-analyze after each action, verify player displacement/progress, and stop on missing progress, stale frames, low confidence, or unexpected UI.
8. **Diagnostics:** record compact state/confidence/target/action/progress events to a bounded local JSONL journal; no continuous video recording or cloud upload by default.

### OpenCV decision

The current app does not depend on OpenCV. The Granblue project bundles an OpenCV Android SDK locally. Before adding a dependency, implement and benchmark the first segmentation and pathfinding prototype against supplied screenshots using the existing RGBA frame type. Add OpenCV Android only if native operations materially improve reliability or performance and the dependency can be integrated cleanly into CI.

## Goals

- Reuse mature techniques without importing unrelated application frameworks.
- Keep all processing local on the phone.
- Preserve the working Android capture/input path.
- Ensure uncertain observations never trigger taps.
- Make progress measurable and diagnosable.

## Non-goals

- Replacing the Android app with Python/ADB.
- Copying another game's coordinates, thresholds, or game rules.
- Unbounded tap bursts or blind movement.
- Automatic combat skills in this iteration.
- Cloud vision or paid model APIs.

## Risks and mitigations

- **Minimap may not expose reliable walkability.** First validate masks on multiple actual frames; keep automation paused if segmentation is ambiguous.
- **Camera/zoom/animation changes map appearance.** Normalize geometry and require stable frames before planning.
- **Player marker may overlap terrain or effects.** Use temporal tracking and expected movement, not color alone.
- **A route may be geometrically open but game-blocked.** Verify each movement and mark failed transitions blocked for the current map revision.
- **OpenCV integration may complicate CI/APK size.** Prototype with existing frame processing first; add OpenCV only with demonstrated benefit.

## Acceptance criteria

- Unit tests cover segmentation boundaries, unknown-cell blocking, disconnected targets, shortest path, blocked-transition avoidance, anti-loop behavior, stale frames and no-progress stop.
- At least two real screenshots from different in-game moments produce a plausible minimap mask and player estimate before movement is enabled.
- A single-step movement is verified visually before any multi-step action is considered.
- The bot pauses safely when the map, player, target, or postcondition cannot be confirmed.


## Decision record — hybrid movement inputs (2026-12-13)

The minimap is both a map and an input surface. It supports selecting already revealed reachable destinations, which is useful for long-distance travel beyond the immediate game-field screen. The main game field is used to move toward unopened passages and reveal new areas. The planner must select the input surface per action and expose that choice in logs. This supersedes any wording that implies minimap taps are forbidden in general; only taps into unknown/unrevealed minimap cells are forbidden.
