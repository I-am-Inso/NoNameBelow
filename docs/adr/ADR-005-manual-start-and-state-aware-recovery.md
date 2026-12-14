# ADR-005 — Manual start and state-aware recovery

- **Status:** Accepted
- **Date:** 2026-12-14

## Context

The previous startup flow coupled MediaProjection permission to starting the automation engine. It also assumed the game was at HOME and treated an unconfirmed UI transition as a terminal failure. This made startup unsafe when the user granted capture permission while already in a dungeon, loading screen or combat, and made a single missed tap stop the run.

## Decision

1. MediaProjection permission prepares screen capture only. The bot remains STOPPED until the user presses Start in the floating overlay.
2. The overlay Start control is enabled only while capture is active and Accessibility input is enabled. ACTION_SHOW is presentation-only and must never start the engine.
3. GameAutomationEngine remains the single observe-decide-act loop. It classifies the current screen and selects behavior from the latest observation; it does not assume HOME.
4. Before the first HOME/entry-menu tap, require a consistent follow-up frame. Existing minimap/player stability checks remain responsible for navigation taps.
5. After a UI transition tap, wait for its visual postcondition. If it times out and the original source screen is still recognized, clear the pending action and let a fresh observation and policy decision decide whether to retry. Permit at most two retries. If another known screen appears, discard the old transition and use the new state. UNKNOWN, loading and combat remain safe wait/interrupt states.
6. If input dispatch itself fails, confidence is low, or retry budget is exhausted, pause rather than issuing blind taps.

## Consequences

- The user controls exactly when automation begins.
- Starting in combat/loading/a dungeon is supported by the existing recognizers and policies, subject to their current coverage and confidence limits.
- Repeated taps are bounded and always preceded by a new observation.
- No new cloud dependency, model, network transfer, device-specific coordinate table or parallel state machine is introduced.
- Physical-device validation is still required; CI success alone does not establish in-game correctness.

## Alternatives considered

- Keep automatic start and add retries: rejected because it violates explicit user control.
- Add a new orchestration framework: rejected because GameAutomationEngine already owns the state/decision loop.
