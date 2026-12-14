# Manual start and state-driven recovery

Date: 2026-12-14
Status: Implementation in progress

## Intent

The user must explicitly start automation from the floating overlay. Granting MediaProjection permission prepares screen capture only; it must never start the game bot. Once the user presses Start, the bot must classify the current game screen and choose behavior from that observation rather than assuming the game is at HOME.

## Goals

- Keep BotControlRuntime STOPPED after MediaProjection permission is granted.
- Show the floating controls in a ready-but-idle state after capture starts.
- Enable the overlay Start button only when capture and Accessibility input are ready.
- On the first manual start, record the first recognized screen before any automated tap; require a second consistent frame before the first tap.
- Route known states through existing policy: HOME -> enter dungeon; DUNGEON_ENTRY_MENU -> descend; DUNGEON_ENTRY -> wait; COMBAT/COMBAT_RESULT -> wait; FLOOR_MAP -> existing navigation policy.
- On a failed screen-transition postcondition, re-evaluate the current frame. Retry only if the same source screen is still confidently recognized and the required target remains detectable through the policy. Allow at most two retries after the initial tap, then pause.
- If a different known screen appears, discard the stale transition and use the current screen's policy.
- Unknown, stale, low-confidence and prolonged no-progress states remain fail-safe.

## Non-goals

- No new computer-vision model, OCR engine, cloud service, network access or external game-frame transfer.
- No hard-coded device resolution, model or density.
- No blind repeated taps, long tap bursts, anti-cheat bypass or network-protocol interaction.
- No claim of successful in-game operation without a physical-device test.

## Approaches

1. Keep automatic startup and add more retries: rejected because it violates explicit user control and retains the wrong starting assumption.
2. Make permission grant prepare capture only, then use the existing floating Start control; keep recognition/policy in the existing engine and add a bounded state-aware retry: selected because it is the smallest change that preserves the current architecture.
3. Add a separate workflow/state-machine framework: rejected as unnecessary duplication of GameAutomationEngine and GameAutomationPolicy.

## Design

MainActivity handles permissions and capture preparation only. It leaves BotControlRuntime STOPPED and shows FloatingBotOverlayService with ACTION_SHOW. The overlay Start button is disabled until CaptureServiceRuntime is CAPTURING and Accessibility is enabled; a user click is the only action that changes the run state to RUNNING.

GameAutomationEngine remains the single observe-decide-act loop. At the first known observation after start it emits INITIAL_SCREEN_CLASSIFIED. If the first policy decision is a tap, it waits for one more frame with the same state before dispatching. Existing recognizers and policy continue to select the action from the actual observed state.

For screen-transition taps, the engine records the source state and expected state. If the postcondition times out while the source state is still present, it clears the pending action, emits POSTCONDITION_RETRY and lets the next fresh observation run through recognizer and policy again. Maximum retries: 2. A different recognized state supersedes the old pending transition. Loading, combat and UNKNOWN keep their existing safe wait/interrupt behavior.

## Constraints

Kotlin/Android, package com.nonamebelow.bot; MediaProjection + AccessibilityService; on-device processing; universal Android device support; user-authorized capture; emergency stop remains authoritative.
