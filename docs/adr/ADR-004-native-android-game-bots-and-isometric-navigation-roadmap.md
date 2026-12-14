# ADR-004: Native Android game bots and isometric dungeon vision roadmap

- Date: 2026-12-14
- Status: Accepted
- Scope: Strict Android-native prior-art review and the next visual-navigation improvements for No Name Below Bot

## Context

The previous comparison in ADR-003 mixed several categories: native Android apps, desktop/ADB bots, general automation frameworks, and game-engine test SDKs. The follow-up review deliberately narrowed the selection to projects whose automation actually runs as an Android application and captures the device screen / dispatches actions on Android. A PC-hosted script that controls a phone over ADB does not qualify as an Android-native bot.

The goal is not to copy another game's coordinates or rules. It is to identify proven Android implementation patterns that can improve our on-device Kotlin bot, especially its recognition and navigation of an isometric dungeon.

## Strict Android-native comparison

Popularity values are approximate GitHub stars observed on 2026-12-14. Stars indicate community visibility, not correctness or suitability.

| Project | Approx. stars | Native Android implementation | What is useful to this project | Important limitation |
|---|---:|---|---|---|
| [Fate/Grand Automata (FGA)](https://github.com/Fate-Grand-Automata/FGA) | ~2.4k | Kotlin Android app; MediaProjection capture, AccessibilityService gestures, OpenCV-based image recognition, floating controls and state/script selection | Strongest popularity and architecture reference for an on-device bot: screen state -> select allowed automation -> act -> observe again. Good example of keeping automation inside an Android app without root. | Automates Fate/Grand Order farming and turn-based battles. It does not solve free movement, room discovery or isometric pathfinding. Use its app/state architecture, not its game logic. |
| [Uma Musume Android Automation](https://github.com/steve1316/uma-android-automation) | ~143 | Android app with a Kotlin automation engine and React Native/Expo UI; MediaProjection, AccessibilityService, OpenCV template matching, Tesseract OCR/fuzzy text matching and optional YOLOv8/ONNX detection | Useful example of a layered recognizer: templates for stable UI, OCR for text, and a model only for selected tasks. Its template fallback is important: the bot can retain a simpler path if the optional model is unavailable. | Automates a structured career workflow, not an isometric dungeon. Its 1080p/240-DPI recommendation is game-specific and must not be copied; our app remains resolution/density independent. |
| [Granblue Automation Android](https://github.com/steve1316/granblue-automation-android) | ~74 | Kotlin Android automation app with React Native UI; MediaProjection, AccessibilityService, OpenCV template matching and ML Kit text recognition | Confirms that the same Android capture/input pair works in a substantial game-specific automation app. Useful for screen-specific workflows, logs and small reusable vision ideas. | Primarily menu/turn-based farming. Its resolution assumptions and broad app framework are not requirements for our project. |
| [Backpacker](https://github.com/joeyparrish/backpacker) | Very low public traction; not a popularity leader | Native Kotlin Android app; MediaProjection, AccessibilityService gestures/overlay, OpenCV and a coroutine-driven state machine | Best concrete algorithm reference found for lightweight on-device CV: HSV/color masks, contours and connected components, geometry-specific masks, Canny edge/template matching, debug overlays, and checking the screen after each action. It also documents aspect-ratio-preserving frame normalization and coordinate remapping. | Automates a narrow Pokémon GO interaction, not dungeon exploration. Treat it as a technical CV example, not a proven isometric-navigation solution. |

### Projects deliberately excluded from the native Android list

- WAI2K and other PC/emulator automation suites: useful general automation ideas, but their controller runs on a host computer.
- ADB/Appium/Docker/Python projects: external-host control, not a self-contained Android app.
- GAutomator: requires integration into the game's own Unity/Unreal project; it cannot inspect an unmodified third-party game as a drop-in tool.
- General Android clicker/scripting frameworks: can demonstrate Android APIs, but are not mature autonomous dungeon bots.

### Isometric-game research result

No popular, mature, open-source native Android app was found that autonomously explores an unmodified isometric RPG/dungeon with room discovery, object interaction, and floor transitions comparable to No Name Below.

This is a result of the search, not proof that no such project exists. The available native apps validate the Android capture/input and layered-vision approach; they do not provide a ready-made isometric dungeon navigator. Therefore the game-specific map model and exploration policy remain our own engineering work.

## Assessment of our current implementation

The Android foundation should be retained; a platform rewrite is not justified.

- `ScreenFrame` carries tightly packed RGBA pixels, captured dimensions and timestamp.
- `DungeonScreenRecognizer` recognizes HOME, entry/loading/combat states and the floor map using multiple normalized regions and sampled pixel/color features.
- `MinimapFrameAnalyzer` creates a 60x65 grid, conservatively marks walkability, keeps unknown cells non-traversable, finds a bright player-marker component and proposes a reachable frontier.
- `GameAutomationEngine` runs a bounded observe-decide-act pass, rejects stale frames, records observations, verifies movement postconditions and interrupts pending movement when combat is recognized.
- `DisplayCoordinateMapper` maps a target from the exact captured frame to Android display coordinates and fails closed on unsafe aspect-ratio mismatch.
- Existing tests cover synthetic frames, grid/path contracts, player-marker variants, state policy and action dispatch. They do not establish recognition quality on varied real gameplay captures.
- The current minimap grid is not yet a semantic room graph. Room boundaries, visible game-field passages, chests, doors/keys, enemies, stairs and floor transitions are not sufficiently classified for a complete run.
- The current frame-to-display mapping does not yet support arbitrary cropped/letterboxed viewport offsets; it safely rejects geometry it cannot map.

## Decisions and modernization steps

### Keep as-is

1. Keep the native Kotlin Android app.
2. Keep MediaProjection as the primary local frame source and AccessibilityService as the primary no-root input transport.
3. Keep the existing capture, recognizer, policy/engine and input separation.
4. Keep normalized/viewport-relative perception and frame-bound input coordinates. No phone model, fixed physical resolution or fixed DPI may become a game-logic requirement.
5. Keep the closed loop: capture -> recognize -> decide -> safety guard -> one bounded action -> capture -> verify the postcondition.
6. Keep unknown, stale, low-confidence and no-progress states fail-safe. A successful dispatch is not proof that the game moved.

### Priority 1 — validate perception on real local game frames

Before introducing a new CV dependency, build a small, representative set of real No Name Below frames from different moments: HOME, dungeon entry/loading, ordinary room, minimap with player, newly revealed passage, combat, chest/interaction candidate, door/key candidate, stairs/exit and floor transition.

- Keep source captures local/private; do not upload game frames to external services.
- Record frame dimensions, orientation, viewport bounds/insets where known, and the expected label/region for each sample.
- Test current ROI/color/minimap logic against these samples and document false positives/false negatives.
- Include more than one viewport size/aspect ratio when available. Synthetic tests remain useful for algorithm contracts but must not substitute for real-frame validation.

### Priority 2 — complete the game-specific object and room recognizers

Extend existing recognition components instead of creating a parallel pipeline.

- Add conservative detectors for chests, doors/keys, stairs/exits and other actionable POIs using stable templates or icon geometry plus independent contextual anchors.
- Use bounded ROI/template matching for stable UI symbols. Use color masks, connected components, contours and geometric constraints for objects whose shape/color is more reliable than text.
- Require temporal confirmation across fresh frames and retain confidence/source-region metadata. A single glow, sprite or color match must not authorize interaction.
- Distinguish visible object detection from interaction success: after one bounded interaction, confirm the expected UI/state/reward change.
- Add room/passages/door connectivity to the floor representation. If the game reveals a discrete isometric tile lattice, estimate its diamond-grid basis from observed geometry; otherwise use a room/portal graph rather than forcing a false tile grid.
- Keep unknown and occluded areas unknown. Do not mark them walkable because nearby cells are open.
- For player position in the isometric game field, investigate the sprite's feet/shadow anchor rather than its visual center, which can overlap neighboring depth layers. Reconcile field position with the minimap marker when both are available.

### Priority 3 — make exploration and transitions evidence-driven

- Maintain floor-scoped visited rooms/areas, discovered connections, confirmed POIs and failed transitions.
- Plan only through confirmed reachable space; select an unexplored frontier/door/exit as the next goal.
- After movement, verify the player anchor or minimap cell changed in the expected direction. On failure, mark the directed transition as failed for the current map revision, replan once, then wait/pause if progress remains absent.
- Detect combat and wait for a confirmed result before resuming exploration.
- Open a chest or use a door only after the target is confidently recognized; confirm the result before marking it completed.
- Treat stairs/floor transitions as a separate state transition: confirm the new floor identity and fresh map before resetting floor memory.
- Keep full-floor completion fail-closed until every required region/exit condition has explicit evidence.

### Priority 4 — add OpenCV only where measurement justifies it

Backpacker, FGA, Uma and Granblue demonstrate that OpenCV is practical in Android automation, but this does not mean we should add it speculatively.

- First benchmark the existing Kotlin pixel loops and ROI analysis on representative real frames.
- If a specific detector is unreliable or too slow, prototype the smallest OpenCV operation that addresses it: template matching, color conversion/masks, contours or edge matching.
- Measure CPU time, memory, APK size and frame-to-decision latency on Android; preserve an implementation without OpenCV if it is simpler and sufficiently accurate.
- Add an Android-compatible dependency only after a demonstrated improvement and a clean CI/build integration.
- Keep YOLO/ONNX experimental and deferred until templates/geometry are proven insufficient, a local labeled dataset exists, and on-device CPU/RAM/latency measurements support it.

### Priority 5 — improve text recognition only where needed

- OCR is auxiliary, not the primary map recognizer.
- The implementation now uses Tesseract4Android with the pinned Russian fast model for Cyrillic floor descriptors and entry-button labels. Validate real-frame accuracy and latency on-device; keep OCR auxiliary and never let it independently authorize a risky tap.
- OCR results must be cross-checked with visual state/context and must never independently authorize a risky tap.

## Explicit non-goals

- No Python/ADB host controller or PC dependency.
- No rewrite into React Native/Expo; those are UI choices in reference projects, not a reason to replace our Kotlin engine.
- No blanket YOLO/LLM adoption, cloud vision, paid API or external frame upload.
- No fixed 1080p/720p capture requirement, fixed DPI, model-specific coordinates or copied game thresholds.
- No blind multi-tap bursts, unbounded retries, or treating uncertain/occluded terrain as open.
- No copying third-party source code without a license and compatibility review. This ADR records patterns and independent implementation decisions; it does not authorize code copying.

## Acceptance criteria for the next navigation milestone

The next milestone is not “OpenCV integrated”. It is a verified improvement in game understanding:

1. A small real-frame validation set covers the relevant game states and at least two viewport geometries when available.
2. Existing screen/minimap/player recognition is measured against those frames; false-positive cases are documented.
3. At least one high-value POI class (preferably chest or exit/stairs) is recognized with contextual and temporal confirmation, with tests for negative/ambiguous frames.
4. The engine performs one bounded approach/interaction and verifies the expected postcondition; no blind follow-up action occurs on failure.
5. CI tests/build pass for the exact commit.
6. Device/game verification is recorded separately. Synthetic tests or CI do not count as a completed in-game interaction.

## References

- [FGA repository](https://github.com/Fate-Grand-Automata/FGA)
- [Uma Musume Android Automation repository](https://github.com/steve1316/uma-android-automation)
- [Granblue Automation Android repository](https://github.com/steve1316/granblue-automation-android)
- [Backpacker repository](https://github.com/joeyparrish/backpacker)
- [ADR-001 — hybrid minimap/game-field movement](ADR-001-hybrid-minimap-game-field-navigation.md)
- [ADR-002 — captured-frame pixel coordinate mapping](ADR-002-frame-pixel-coordinate-mapping.md)
- [ADR-003 — private-use scope and initial automation mechanisms review](ADR-003-private-use-and-game-automation-mechanisms.md)
- [Existing vision/navigation design](../superpowers/specs/2026-12-13-reuse-game-bot-vision-navigation-design.md)
