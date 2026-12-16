# Native Android product direction — design

**Date:** 2026-12-16  
**Status:** Accepted by the user's explicit instruction to choose the technical approach and begin development.  
**Related decision:** [ADR-010](../../adr/ADR-010-native-android-product-architecture.md)

## Intent

Deliver one installable Android application that autonomously plays No Name Below on the phone. The user should not need to choose frameworks, run a PC-side controller, install root tools or understand the implementation stack.

## Goals

- A standalone Android APK with package ID `com.nonamebelow.bot`.
- Screen capture through Android MediaProjection with the standard user-consent flow.
- Bounded input through AccessibilityService.
- Local on-device image processing, OCR, navigation and decision-making.
- Reuse the existing Kotlin app, minimap navigation, semantic graph, door/chest analyzers, policy and automation engine.
- Safe waiting/pausing on unknown screens, stale frames, weak evidence, failed postconditions or lack of progress.
- Eventually complete dungeon entry, room exploration, movement, combat waits, doors, chests, stairs, retreat/retry and a full run.
- Device-independent geometry using captured frame dimensions and normalized coordinates. Redmi Note 10 Pro is the first physical validation target only.

## Non-goals

- A PC-hosted Python/ADB bot as the delivered product.
- MaaFramework/MaaFwApp/Shizuku as mandatory runtime components.
- Root, stealth automation, anti-cheat bypass or game network-protocol manipulation.
- Sending frames to external services or using paid cloud models.
- Rewriting working Kotlin components merely to adopt a framework.
- Claiming game functionality from CI or screenshot fixtures alone.

## Approaches considered

1. **MaaFramework + MaaFwApp + Shizuku:** offers a mature recognition pipeline, but adds Android integration and privileged setup; it does not supply game-specific No Name Below logic.
2. **Python + OpenCV + ADB:** useful for optional desktop experiments, but the normal controller depends on a PC; a phone-only Python runtime adds packaging and control complexity.
3. **Existing Kotlin Android app + local CV:** reuses MediaProjection, AccessibilityService and the current game-specific engine; directly meets the product requirement with the least migration risk. **Selected.**

## Architecture decisions

- Kotlin remains the app and automation runtime.
- MediaProjection is the capture source; AccessibilityService is the input source.
- Pixel/template/color analysis and existing local Tesseract OCR remain on-device.
- OpenCV may be introduced only for a named recognition problem after a measured comparison against the current implementation.
- Extend the single existing observe-decide-act loop and semantic floor graph. No parallel movement/input controller.
- Use fresh current-frame geometry for taps; do not reuse stale screen coordinates.
- A tap is not success. Every interaction requires a visual postcondition.
- Do not tap a chest solely because a chest-shaped object was detected. The current implementation lacks a trustworthy player-to-chest approach/reachability mapping.

## First implementation milestone

Implement recognition of the three supplied treasure-reward modal variants and their dynamic Continue button:
- detect the modal from independent visual anchors, not a single color or OCR string;
- calculate the Continue point from the current frame's detected button geometry;
- recognize the modal as `GameState.CHEST_REWARD` and expose `GameTarget.REWARD_CONTINUE`;
- use the existing policy/engine to tap once and require a fresh `FLOOR_MAP` postcondition;
- fail closed when anchors disagree or confidence is insufficient.

### Evidence and acceptance criteria

- All three original reward-modal screenshots are positive test fixtures.
- Ten minimap screenshots, seven door screenshots and three world-chest screenshots are hard negatives.
- The Continue target must be inside the detected button and its vertical coordinate must vary across one-, two- and three-item layouts.
- The recognizer must not classify a reward modal as `FLOOR_MAP` or issue a navigation proposal.
- The existing `CHEST_REWARD` policy path must produce only a bounded `REWARD_CONTINUE` tap from the current frame.
- Returning to `FLOOR_MAP` must be confirmed from a fresh observation before exploration resumes.
- Unit tests and CI are necessary but not sufficient; physical phone/game validation remains a separate acceptance gate.

## Remaining work after this milestone

- Reliable approach/reachability for a discovered world chest, followed by one interaction and reward-modal postcondition.
- Door approach validation on device; current direct tap-to-door center is not yet verified.
- Room association, reliable frontier exhaustion, stairs recognition and verified floor transitions.
- Combat and retreat/retry validation in a complete supervised run.
- A complete full-dungeon run on a real phone.
