# Compact Floating Overlay Implementation Plan

> For agentic workers: REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox syntax for tracking.

**Goal:** Replace the large always-visible floating controls with a 48 dp launcher and a compact expandable control panel with two square icon controls.

**Architecture:** Keep the existing single FloatingBotOverlayService WindowManager overlay and existing control callbacks. Add a small immutable presentation-state model for collapsed/details-expanded state; the service renders that state without changing bot lifecycle.

**Tech Stack:** Kotlin, Android Views, WindowManager, JUnit/Kotlin test.

**Spec:** docs/superpowers/specs/2026-12-15-compact-floating-overlay-design.md

## Global Constraints

- minSdk 26; no new dependency or permission.
- Keep one TYPE_APPLICATION_OVERLAY window.
- Keep the existing guarded withTapAccess input pass-through unchanged.
- Touch targets are at least 48×48 dp.
- Do not hard-code physical display resolution or device model.
- Collapse/expand must not alter BotControlRuntime, capture, or engine state.

## Review Focus

- Rapid collapse/expand while the bot is RUNNING must not pause or restart it.
- Stop remains explicit and immediately available in expanded mode.
- Log export remains user-initiated and unchanged.
- Dragging must work from the collapsed launcher and expanded header.
- Details text must not force the panel wide or tall unless the user explicitly opens it.

---

### Task 1: Add and test overlay presentation state

**Files:**
- Create: app/src/main/java/com/nonamebelow/bot/platform/OverlayPanelState.kt
- Create: app/src/test/java/com/nonamebelow/bot/platform/OverlayPanelStateTest.kt

**Interfaces:**
- Produces OverlayPanelState(isCollapsed: Boolean = true, areDetailsExpanded: Boolean = false).
- toggleCollapsed(): OverlayPanelState changes only collapsed state.
- toggleDetails(): OverlayPanelState changes only details visibility.

- [ ] Step 1: Write tests for default collapsed/hidden details, collapse toggle, and details toggle.
- [ ] Step 2: Run focused test with gradle --no-daemon testDebugUnitTest --tests com.nonamebelow.bot.platform.OverlayPanelStateTest; verify it fails because the model does not exist.
- [ ] Step 3: Implement the immutable state model with the exact interface above.
- [ ] Step 4: Re-run the focused test and verify all cases pass.

### Task 2: Render the compact single-window overlay

**Files:**
- Modify: app/src/main/java/com/nonamebelow/bot/platform/FloatingBotOverlayService.kt

**Interfaces:**
- The service owns one OverlayPanelState and a single renderOverlayPresentation() method.
- Reuse refreshControls, DragTouchListener and guarded input wrapper. Replace manual log sharing with automatic timestamped export on Stop.

- [ ] Step 1: Keep the panel collapsed by default and add a 48×48 dp launcher that expands it.
- [ ] Step 2: Render compact expanded panel with recognized-screen status and two square 48×48 dp icon actions.
- [ ] Step 3: Use one toggle: ▶ starts/resumes and Ⅱ pauses; Stop is a separate ■ action.
- [ ] Step 4: Hide detailed diagnostics by default and toggle them from the screen/details row.
- [ ] Step 5: Collapse/expand must never call BotControlRuntime; dragging uses the same window.
- [ ] Step 6: On Stop, flush pending event writes, save a timestamped JSONL file in app-private persistent storage, then open the share chooser. No separate Log button remains.
- [ ] Step 7: Run full Android unit tests and inspect input handoff/emergency-stop behavior.

### Task 3: Update project status and verify the build

**Files:**
- Modify: docs/PROJECT_ROADMAP.md

- [ ] Step 1: Record implementation and verification status without claiming device/game validation.
- [ ] Step 2: Run gradle --no-daemon testDebugUnitTest.
- [ ] Step 3: Run gradle --no-daemon assembleDebug.
- [ ] Step 4: Commit the overlay implementation and roadmap update on fix/dungeon-entry-loading-and-overlay-safety; do not merge PR #9 or #10.
- [ ] Step 5: Confirm push and PR CI PASS for the exact commit before using the produced APK; report SHA-256 if the APK is published.

## Execution

Native implementation in this session is recommended: the change is isolated to one service plus a tiny presentation model, and the primary risk is regression in existing controls rather than a complex multi-module interface.