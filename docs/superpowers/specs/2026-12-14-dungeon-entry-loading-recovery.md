# Dungeon entry and loading recovery

Date: 2026-12-14

## Evidence from the user recording

The supplied 38-second screen recording shows this sequence:

1. The home screen is recognized and the bot reports that it resumed.
2. The game displays the separate `ВХОД В СКЛЕП — СТУПЕНЬ 2` menu. Its `СПУСТИТЬСЯ` and `НАЗАД` controls are at the bottom of the display.
3. The capture briefly changes to the door/loading animation. The diagnostic panel reports `UNKNOWN` and the run changes to `ПАУЗА`.
4. The floor map appears only after the bot has already paused; the user has to press Start again.
5. On the floor map, the panel reports a calculated `MAP_FRONTIER` point around the upper-middle field, which can overlap the floating panel.

## Root causes

- `GameAutomationPolicy` treated every `UNKNOWN` frame as an immediate pause. The capture service publishes frames only while the bot is RUNNING, so the bot cannot observe its way out of a transient loading frame after that pause.
- `CombatScreenAnalyzer` only recognized the older loading layout and had no distinct state for the pre-dungeon menu containing the `СПУСТИТЬСЯ` button.
- Combat and floor-transition cleanup called `InputController.stop()`. The Android input controller uses this as a latched emergency stop, so using it for a temporary interruption can prevent later actions.
- The floating application overlay can cover a game-field tap. On Android 12+, setting only `FLAG_NOT_TOUCHABLE` is insufficient for an untrusted application overlay unless the window is transparent enough.

## Single-button startup

The main screen exposes one primary `ЗАПУСТИТЬ БОТА` action. It checks Accessibility and overlay grants in order, opens only the missing Android settings screen, resumes the flow when the user returns, and then requests MediaProjection consent. When capture is already active, the same button resumes/starts the bot and shows the floating controls. Android's system Accessibility, overlay and MediaProjection grants remain user-controlled; the app must not try to bypass them.

## Required behavior

- Recognize the pre-dungeon menu using multiple independent anchors: title, descend button, back button, and absence of minimap content.
- Tap only the confirmed `СПУСТИТЬСЯ` target, at the measured normalized location from the supplied recording.
- Recognize the loading animation using its top title/subtitle and absence of minimap content.
- Treat an unknown frame as a no-input observation during a bounded grace period (30 seconds by default); if the screen remains unknown beyond that, pause safely.
- Separate cancellation of a pending one-shot action from the emergency stop latch.
- Temporarily make the floating overlay fully transparent and non-touchable while dispatching an automated tap, then restore it even on failure.
- Replace separate startup permission buttons with one orchestrated Start action while retaining Android's mandatory system confirmations.

## Acceptance criteria

- Entry menu classification produces a `DESCEND_DUNGEON` target and no other tap target.
- Loading and unknown transition frames do not cause immediate pause or input.
- A prolonged unknown screen eventually pauses without issuing taps.
- Combat interruption cancels pending navigation without latching the emergency stop.
- The overlay is restored after each tap and the tap is rejected if pass-through setup fails.
- CI unit tests and debug APK build pass. Real-device/game verification remains a separate required step.
