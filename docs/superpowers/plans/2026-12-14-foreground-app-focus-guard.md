# Foreground app focus guard Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prevent automated taps whenever the foreground app is not the app explicitly pinned by the user's Start action.

**Architecture:** A small pure-Kotlin tracker records the latest external package from AccessibilityService window-state events and pins it for one run session. A process-wide runtime exposes focus state; the overlay pauses on focus loss and requires explicit Resume after focus returns. GuardedInputController checks focus both before and immediately before dispatch.

**Tech Stack:** Kotlin, Android AccessibilityService, StateFlow, existing BotControlRuntime and GuardedInputController.

**Spec:** `docs/superpowers/specs/2026-12-14-foreground-app-focus-guard-design.md`

## Global Constraints

- Use only `TYPE_WINDOW_STATE_CHANGED`; keep `canRetrieveWindowContent=false`.
- Do not add permissions, inspect accessibility nodes/text, hard-code the game package, or transmit package/frame data.
- Preserve the latest manual-start/loading-recovery implementation on `fix/dungeon-entry-loading-and-overlay-safety`.
- No auto-launch or auto-resume; Stop clears the pinned target.
- Emergency Stop remains authoritative; unknown focus fails closed.
- Do not merge PR #10.

## Review Focus

- No external package observed: Start is refused.
- Own-package overlay event: must not replace the game package.
- Null/blank package event: must not erase a valid last observation or infer focus.
- Target app returns after focus loss: remain PAUSED until explicit Resume.
- Stop or service teardown: clear the target so a later run must pin again.

---

### Task 1: Pure foreground package tracker

**Files:**
- Create: `app/src/main/java/com/nonamebelow/bot/platform/ForegroundAppTracker.kt`
- Test: `app/src/test/java/com/nonamebelow/bot/platform/ForegroundAppTrackerTest.kt`

**Interfaces:**
- `ForegroundAppTracker(ownPackageName: String)`
- `onWindowPackageChanged(packageName: String?)`
- `pinCurrentAsTarget(): Boolean`
- `isTargetForeground(): Boolean`
- `clearSession()`
- Expose read-only `targetPackage` and `latestExternalPackage` for runtime integration.

- [x] Test unknown initial package, pin success/failure, another app, return to target, own package ignored, null/blank ignored, and clear.
- [ ] Run focused test and confirm it fails before implementation.
- [x] Implement tracker with synchronized state and no Android dependencies.
- [ ] Run focused test and confirm PASS.

### Task 2: Accessibility event bridge and last-moment input guard

**Files:**
- Create: `app/src/main/java/com/nonamebelow/bot/platform/ForegroundAppRuntime.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/platform/android/BotAccessibilityService.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/platform/FloatingBotOverlayService.kt`
- Test: `app/src/test/java/com/nonamebelow/bot/platform/GuardedInputControllerTest.kt`

**Interfaces:**
- Runtime exposes current target package, latest external package, and `isTargetForeground`; methods accept package events, pin target, and clear session.
- AccessibilityService forwards only `TYPE_WINDOW_STATE_CHANGED` package names, ignoring its own package.
- GuardedInputController's existing readiness predicate includes RUNNING and target-focus confirmation.

- [x] Add a test proving focus loss between overlay preparation and dispatch blocks the tap.
- [ ] Run focused test and confirm it fails before the predicate is wired.
- [x] Bridge AccessibilityService events to the tracker; keep service config and manifest permissions unchanged.
- [x] Add focus check to the existing GuardedInputController readiness lambda (do not create a second input controller).
- [ ] Run focused test and Android unit tests.

### Task 3: Explicit start/resume, pause, logging and lifecycle

**Files:**
- Modify: `app/src/main/java/com/nonamebelow/bot/platform/FloatingBotOverlayService.kt`
- Test: existing tracker and guarded-input tests.

- [x] On STOPPED→Start, refuse unknown package; otherwise pin current external package before BotControlRuntime.start().
- [x] On PAUSED→Resume, refuse unless pinned target is currently foreground.
- [x] Observe focus loss and pause only RUNNING; log a bounded event/diagnostic. Focus regain must not resume.
- [x] Clear focus session on Stop and service teardown.
- [ ] Run complete Android unit tests and debug APK build.

### Task 4: Project memory and exact-commit verification

**Files:**
- Modify: `docs/PROJECT_ROADMAP.md`
- Modify: this plan.

- [x] Record implementation commit, PR #10 head, CI runs, APK tag/download/SHA-256 only after CI succeeds for the exact code commit.
- [ ] Record phone/game verification as NOT TESTED until the user tests it.
- [x] Review final diff and ensure PR #10 remains OPEN/DRAFT.
- [x] Keep the prior APK clearly labeled as an older build; never claim it contains Focus Watch.

## Verification

- Focused tracker and guarded-input tests pass.
- Full Android unit-test suite and debug APK build pass on the exact implementation commit.
- Physical device test is separate: game → another app/notification shade pauses; return to game remains paused; explicit Resume works.
- CI/build success is not evidence of device or in-game behavior.


## Completion record — 2026-12-14

- Code commit: `c2cda2eb8f09dfbb5ff56b739a10f80f36ff3233`.
- PR #10 remains OPEN/DRAFT.
- Push CI #492 and PR CI #493 both PASS for the exact code commit.
- APK release `ci-build-492-1` was published from the exact code commit; SHA-256 `8f41d4e33bafc607224852089fbefa5cc21f3226161a6aa7e8660baeaa111f12`.
- Physical device and in-game focus transition checks remain NOT TESTED.
