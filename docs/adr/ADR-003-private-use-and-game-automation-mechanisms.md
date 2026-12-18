# ADR-003: Private-use scope and Android game automation mechanisms

- Date: 2026-12-14
- Status: Accepted
- Scope: Product distribution assumptions, Android capture/input, and visual recognition strategy

## Context

The project is a private, personal-use Android bot for No Name Below. The user explicitly confirmed that the application will not be published in Google Play or distributed to other users. Google Play Developer Program policies are therefore not a product acceptance criterion and must not drive technical choices for this private project.

A comparison of established open-source automation projects was performed on 2026-12-14. The strongest references show that screen-based game automation commonly separates frame capture, visual recognition, state/policy logic, touch dispatch, and post-action verification.

## Decision

### 1. Distribution and policy scope

- Treat No Name Below Bot as a private-use project; do not plan Google Play publication or third-party distribution.
- Do not reject an otherwise useful Android API or automation technique solely because Google Play would restrict an app using it.
- This decision changes only the Google Play distribution constraint. It does not remove Android runtime permissions/technical limits, applicable law, game-side terms, or the project's explicit engineering boundaries.
- Existing project boundaries remain: no root requirement, anti-cheat bypass, stealth/concealment, or game network-protocol manipulation; processing and decisions remain local unless the user separately approves a change.

### 2. Keep the current Android capture and input architecture

- Keep native Kotlin Android as the product platform.
- Keep MediaProjection as the primary source of full-screen frames. It is already integrated and supports local pixel-level analysis of custom-rendered game content.
- Keep AccessibilityService.dispatchGesture() as the primary no-root tap/gesture transport. It is a good fit for the on-device, no-PC product and is independently demonstrated by other Android game automation applications.
- Do not make the Android accessibility node tree the primary game-world recognizer. A game rendered through a custom Canvas/OpenGL/Unity-style surface may expose little or no semantic hierarchy for rooms, enemies, map cells, chests, or game controls. Use the tree opportunistically only when the game actually exposes useful native nodes.
- Keep capture, recognition, decision policy, and input behind separate interfaces so alternative capture/input backends can be evaluated without rewriting game logic.

### 3. Visual recognition strategy

Use a layered, local-first vision pipeline rather than one universal recognition method:

1. Stable screen/state anchors: multiple independent visual anchors and bounded regions of interest (ROI), with temporal confirmation.
2. Image matching: game-specific templates and OpenCV matching for known buttons, panels, icons, chest/exit symbols, and result screens.
3. Pixel/color and geometry analysis: color masks, connected components, contour/shape analysis, minimap segmentation, grid/occupancy representation, and pathfinding. Unknown pixels/cells remain unknown rather than being promoted to walkable.
4. OCR: only where text adds information that pixels/templates cannot safely provide, such as floor labels or explicit locked-door/reward messages. OCR output must be validated and may not independently authorize a risky action.
5. Object detection (e.g. a compact YOLO/ONNX model): optional future technique only after a representative local screenshot dataset exists and CPU/RAM/latency measurements show that templates and geometry are insufficient. Do not add a model or large runtime dependency speculatively.

Every meaningful action continues to follow capture -> recognize -> decide -> guard -> act -> capture -> verify postcondition. A dispatched gesture is not proof that the game accepted it. Unknown, stale, ambiguous, or no-progress states remain wait/pause/stop conditions.

### 4. Coordinate and action reliability

- Bind every action target to the exact frame from which it was detected.
- Retain the frame-pixel mapping introduced in ADR-002, including fail-closed behavior when frame/display geometry cannot be mapped safely.
- Expand mapping only when reliable viewport/crop/inset metadata is available; do not guess offsets for letterboxing or cropped windows.
- Keep actions bounded and verify one movement at a time until actual gameplay demonstrates repeatability. Do not copy another game's timing, coordinates, colors, or action sequences.

## Comparative research

Popularity figures below are approximate GitHub star counts observed on 2026-12-14; they are not quality scores.

| Project | Approx. stars | Mechanisms and relevance |
|---|---:|---|
| [AzurLaneAutoScript (ALAS)](https://github.com/LmeSzinc/AzurLaneAutoScript) | 9.8k | Mature game bot; screenshot -> recognition -> action loop; OpenCV template matching, OCR and minimap/grid logic; multiple screenshot and input backends including ADB, uiautomator2, minitouch/MaaTouch. Strong reference for state machines, recovery and game-specific visual automation. Primarily PC/emulator/ADB architecture, not a drop-in on-device Kotlin library. |
| [AutoJs6](https://github.com/SuperMonster003/AutoJs6) | 6.8k | General Android automation rather than a dedicated game bot. AccessibilityService selectors/actions, screenshots, image/color search and OCR-related plugins. Confirms Accessibility-based interaction is a widely used Android automation mechanism. Project announced end of maintenance in December 2026; use as a reference, not a dependency. |
| [Tencent GAutomator](https://github.com/Tencent/GAutomator) | 1.4k | Game UI testing through Unity/UE game-engine GameObjects, names, bounds and semantic actions. It requires the game to integrate the GAutomator SDK. Not applicable to an unmodified third-party game such as No Name Below, but illustrates the advantage of semantic game objects when the developer cooperates. |
| [NIKKEAutoScript](https://github.com/megumiss/NIKKEAutoScript) | 1.1k | Mature game-specific automation for PC/emulators and physical Android devices; uses a host/ADB-oriented execution model and visual automation patterns. Useful as a reference for long-running task orchestration, not as the target app architecture. |
| [Uma Musume Android Automation](https://github.com/steve1316/uma-android-automation) | 145 | Especially relevant native Android example: MediaProjection screenshots + AccessibilityService gestures, OpenCV template matching, Tesseract OCR/fuzzy text matching, and optional YOLOv8/ONNX object/stat detection with template fallback. It validates the same capture/input pair selected here. Its README also describes fixed 1080x1920/240-DPI setup for its own game, which must not be copied into this universal-device project. |
| [OpenAutoJS](https://github.com/openautojs/openautojs) | — | Android Accessibility-based automation, floating controls, selector API, screenshots and image/color search. Useful as an API/UX reference, but it is a general scripting runtime, not the architecture to transplant into this Kotlin app. |

## Assessment of the current No Name Below Bot implementation

The foundational choice is correct, but the visual recognizer is still an early, game-calibrated implementation rather than a mature CV stack:

- `ScreenFrame` carries a full RGBA frame and timestamp.
- `BotAccessibilityService` sends taps through `dispatchGesture()`; it does not depend on root or a PC/ADB host.
- `DisplayCoordinateMapper` carries source-frame pixel geometry to the display and rejects unsafe aspect-ratio mismatches.
- `DungeonScreenRecognizer` and `CombatScreenAnalyzer` currently use multiple normalized ROIs and sampled RGB/color ratios as structural anchors.
- `MinimapFrameAnalyzer` samples minimap pixels into a 60x65 walkability/unknown grid and locates a bright player marker; the current implementation is not yet an OpenCV template-matching or learned object-detection pipeline.
- Floor HUD and entry-menu text OCR now use the same local Tesseract4Android 4.9.0 / Tesseract 5.5.1 reader with the pinned Russian fast model. OCR is limited to bounded HUD/button ROIs and remains supporting evidence; geometry and engine postconditions stay authoritative.
- Existing unit tests cover synthetic frames and algorithm contracts. They do not establish recognition accuracy on varied real gameplay frames or across devices.
- Real room, chest, enemy, door/key and stair classification remains incomplete. Full floor clearing is therefore not established.

## Consequences

- The current MediaProjection + AccessibilityService architecture is retained; no platform rewrite is justified by this research.
- The next vision improvement should be evidence-led: use real local gameplay frames to validate and expand the existing ROI/color/minimap recognizers, then add OpenCV template matching for stable UI/object anchors where it materially improves accuracy.
- OCR remains a narrow supporting channel. YOLO/ONNX remains optional until a labeled local dataset and device performance benchmark justify it.
- No third-party source code is copied by this ADR. Any later code reuse requires a separate license and compatibility review, preserving required notices/attribution.

## References

- [ALAS screenshot backend](https://github.com/LmeSzinc/AzurLaneAutoScript/blob/master/module/device/screenshot.py)
- [ALAS architecture overview](https://doc.azurpilot.com/en/guide/what-is-azurpilot)
- [GAutomator Android documentation](https://github.com/Tencent/GAutomator/blob/master/GAutomatorAndroid/doc/GAutomatorAndroid%20documentation_en.md)
- [Uma Musume Android Automation README](https://github.com/steve1316/uma-android-automation)
- [OpenAutoJS README](https://github.com/openautojs/openautojs)
- [AutoJs6 README and maintenance notice](https://github.com/SuperMonster003/AutoJs6)
