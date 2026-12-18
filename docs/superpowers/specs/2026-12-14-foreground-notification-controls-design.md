# Foreground notification controls

Date: 2026-12-14
Status: Implemented in code; CI verification pending; device test pending

## Intent

Make the existing MediaProjection foreground notification a usable remote control for the current bot session, following the reference template's notification controls while preserving the project's explicit-start and focus-safety rules.

## Required behavior

- While the bot is RUNNING, show a Pause action.
- While PAUSED, show Resume only when capture is active, Accessibility input is enabled, and the pinned target app is confirmed foreground.
- Returning to the target app may make Resume available, but must never resume automatically.
- Always show an explicit Stop all action while capture is active. It stops the bot, clears the pinned focus session, and stops MediaProjection.
- Update notification text/actions when bot state or foreground focus changes.
- Keep all processing local; do not add permissions or a second automation controller.

## Safety

- Notification Resume must use the same capture/input/focus preconditions as the floating overlay.
- The command handler must re-check those preconditions at execution time; a stale notification action cannot bypass Focus Watch.
- Pause blocks further frame processing through the existing BotControlRuntime state.
- Stop all changes the run state to STOPPED before capture shutdown, so the existing guarded input path rejects any racing tap.

## Non-goals

- No notification permission prompt or new permission.
- No automatic start from a notification.
- No direct game input from the capture service.
- No changes to game recognition, OCR, minimap navigation, or tap coordinates.

## Acceptance criteria

- Pure unit tests verify Pause/Resume presentation and that Resume is hidden unless capture, Accessibility, and target focus are all ready.
- CI passes on the exact source commit.
- Physical device test confirms notification Pause, focus-loss pause, focus-regain without auto-resume, guarded notification Resume, and Stop all.
