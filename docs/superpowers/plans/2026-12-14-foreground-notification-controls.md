# Foreground notification controls — implementation plan

**Goal:** Add safe Pause / Resume / Stop all actions to the existing MediaProjection foreground notification.

**Implementation:** Keep the existing capture service and BotControlRuntime. A pure notification presentation policy decides which actions are visible; the service re-checks Resume prerequisites when the action is invoked. Bot state and focus flows refresh the notification.

## Tasks

- [x] Inspect the existing foreground notification and bot/focus state lifecycle.
- [x] Add pure notification presentation policy.
- [x] Add tests for RUNNING, PAUSED with focus, PAUSED without focus, and unavailable Accessibility.
- [x] Add notification PendingIntents for Pause, guarded Resume, and Stop all.
- [x] Refresh notification on bot-state/focus changes and after capture startup.
- [ ] Run Android unit tests and debug APK build on the exact commit.
- [ ] Test notification actions on a physical Android device.
- [ ] Record exact commit, CI, APK and remaining limitations in the roadmap.

## Verification

CI/build does not prove that Android/OEM notification action presentation or execution works on the device. Physical validation remains separate.
