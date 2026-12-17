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
- Manual Log control is removed; Stop performs timestamped persistent export and opens the share chooser.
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

- [x] Step 1: Tests cover default collapsed/hidden details, collapse/details toggles and screen labels.
- [x] Step 2: Initial missing-model failure verified in CI.
- [x] Step 3: Immutable presentation model implemented.
- [x] Step 4: Full Android unit suite passes in CI for source commit 93f7d5d.

### Task 2: Render the compact single-window overlay

**Files:**
- Modify: app/src/main/java/com/nonamebelow/bot/platform/FloatingBotOverlayService.kt

**Interfaces:**
- The service owns one OverlayPanelState and a single renderOverlayPresentation() method.
- Reuse refreshControls, DragTouchListener and guarded input wrapper. Replace manual log sharing with automatic timestamped export on Stop.

- [x] Step 1: Collapsed 48×48 dp launcher implemented.
- [x] Step 2: Recognized-screen status and two square 48×48 dp controls implemented.
- [x] Step 3: ▶/Ⅱ Start/Pause toggle and ■ Stop implemented.
- [x] Step 4: Details hidden by default; status row supports tap and drag.
- [x] Step 5: Presentation changes do not call BotControlRuntime.
- [x] Step 6: Stop flushes pending writes, saves timestamped JSONL and opens share chooser.
- [x] Step 7: Full Android unit tests PASS for 93f7d5d; follow-up drag/label fixes PASS on ac0aa526. APK packaging for the follow-up is pending; physical-device verification is pending.

### Task 3: Update project status and verify the build

**Files:**
- Modify: docs/PROJECT_ROADMAP.md

- [x] Step 1: Record implementation and verification status without claiming device/game validation.
- [ ] Step 2: Run gradle --no-daemon testDebugUnitTest.
- [ ] Step 3: Run gradle --no-daemon assembleDebug.
- [x] Step 4: Overlay implementation and roadmap are committed on fix/dungeon-entry-loading-and-overlay-safety; PR #9 and #10 remain unmerged.
- [x] Step 5: Push and PR CI PASS for exact follow-up commit ac0aa526; the APK build was skipped by [no-apk]. A fresh APK build and SHA-256 verification remain pending.

## Execution

Native implementation in this session is recommended: the change is isolated to one service plus a tiny presentation model, and the primary risk is regression in existing controls rather than a complex multi-module interface.