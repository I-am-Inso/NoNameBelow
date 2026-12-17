# Android capture/input feasibility report

**Status:** NOT RUN — requires installation and testing on the first Android device.

This report must be completed from direct device observations. A successful JVM test or Android build is not evidence that the game accepts AccessibilityService gestures.

## Device and build

- Device model:
- Android version / API level:
- Screen resolution and density:
- App version / APK SHA-256:
- Test date:

## Capture checks

| Check | Result | Evidence / notes |
|---|---|---|
| Android consent dialog shown | Pending | |
| Live frame appears | Pending | |
| Reported dimensions match the device | Pending | |
| Capture stable for at least 10 minutes | Pending | |
| App background/foreground | Pending | |
| User stops capture from system UI | Pending | |
| Screen lock / unlock behavior | Pending | |
| Rotation / resize behavior, if supported | Pending | |

## Input checks

| Check | Result | Evidence / notes |
|---|---|---|
| Service is absent before user enables it | Pending | |
| App reports NotEnabled when service is disabled | Pending | |
| Exactly one confirmed test tap is dispatched | Pending | |
| Tap location matches selected normalized point | Pending | |
| Invalid coordinates are rejected | Covered by JVM test | |
| Emergency stop prevents further taps | Covered by JVM state test; verify on device | |
| Game accepts a supervised tap | Not yet tested | Do not infer from app-screen test |

## Outcome

- Capture feasibility: Pending
- Accessibility input feasibility: Pending
- Game compatibility: Unknown
- Known failures:
- Follow-up actions:

No result may be marked Pass without direct observation and supporting notes or screenshots. Do not include private game account information in evidence.
