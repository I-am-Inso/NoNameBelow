# ADR-002: Captured-frame pixel coordinates for Android input

- Date: 2026-12-14
- Status: Accepted
- Scope: Mapping detected game targets to Android Accessibility gestures

## Context

The vision pipeline receives a `ScreenFrame` with the actual captured width and height. The recognizer and policy currently express target locations as normalized points. The Android input adapter previously received only those normalized values and converted them against the current display size, losing the dimensions of the frame in which the target was detected.

A tap must refer to the same captured image that produced the target. A fixed phone model or physical resolution must never be assumed.

## Decision

- Keep normalized geometry for image recognition and policy calculations where it is useful and resolution-independent.
- At the automation/input boundary, convert each normalized target to a `FramePixelPoint` containing `x`, `y`, `frameWidth` and `frameHeight`.
- Carry that frame-bound pixel point through `InputController.tapFramePixel`.
- In `BotAccessibilityService`, map the captured-frame pixel to the current Android display dimensions at dispatch time.
- Accept scaling only when captured-frame and display aspect ratios differ by no more than 1%. If the ratios differ more, reject the tap and fail safely rather than guessing an offset/crop transform.
- Keep the legacy normalized tap method for diagnostic compatibility; autonomous automation uses the frame-pixel method.

## Consequences

- Tap coordinates are expressed in pixels of the exact source capture frame and remain independent of device model, resolution and density.
- The current implementation handles full-display captures and same-aspect-ratio scaling.
- Cropped app-window captures, letterboxing, non-fullscreen app bounds and viewport offsets are not yet transformed. They are safely rejected when they cause an aspect-ratio mismatch; a future implementation must obtain reliable crop/bounds metadata before supporting them.
- This ADR does not claim multi-device compatibility has been physically validated. Real-device checks across different aspect ratios and Android versions remain required.
