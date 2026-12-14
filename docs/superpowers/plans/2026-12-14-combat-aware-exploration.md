# Combat-aware dungeon exploration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax.

**Goal:** Keep the existing bot exploring minimap frontiers while correctly waiting through automatic combat and resuming only when the dungeon map returns.

**Architecture:** Add a pure Kotlin visual-state analyzer over the existing RGBA ScreenFrame, integrate it into DungeonScreenRecognizer, and make policy/engine treat entry and combat as wait-only states. Preserve MediaProjection, AccessibilityService, navigation planner, and local logging.

**Tech Stack:** Kotlin/JVM, existing ScreenFrame, JUnit/kotlin.test, existing Android app and GitHub Actions CI. No new dependency.

**Spec:** `docs/superpowers/specs/2026-12-14-combat-aware-exploration-design.md`

## Global Constraints

- All frame processing remains local on the phone.
- Use normalized regions tied to each captured frame; no model-specific resolution/density constants.
- Unknown or low-confidence states never authorize taps.
- COMBAT and COMBAT_RESULT never dispatch movement input.
- Combat itself remains automatic; no skill or consumable input.
- Emergency stop remains authoritative.
- Do not claim full-floor completion or device verification without evidence.

## Review Focus

- **Room-title false positive:** a map frame may display “БОЕВАЯ КОМНАТА” while the player is still exploring; require battle-layout cues and preserve minimap-first classification.
- **Health-bar color variation:** missing/altered red or green bars must result in UNKNOWN/WAIT, not movement.
- **Victory overlay:** do not confuse a bright room background with a result banner; require the battle panel transition too.
- **Transient entry screen:** wait through the “Бой / Слой N” loading frame rather than timing out an expected FLOOR_MAP transition.
- **Combat during a pending movement:** cancel the pending action and tracker edge without counting the interruption as a failed corridor.

---

### Task 1: Visual state analyzer and recognizer integration

**Files:**
- Create: `app/src/main/java/com/nonamebelow/bot/automation/CombatScreenAnalyzer.kt`
- Create: `app/src/test/java/com/nonamebelow/bot/automation/CombatScreenAnalyzerTest.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/DungeonScreenRecognizer.kt`
- Modify: `app/src/test/java/com/nonamebelow/bot/automation/DungeonScreenRecognizerTest.kt`

**Interfaces:**
- `CombatScreenAnalyzer.classify(frame: ScreenFrame): CombatVisualState`
- `CombatVisualState`: NONE, DUNGEON_ENTRY, COMBAT, COMBAT_RESULT.
- `DungeonScreenRecognizer` returns corresponding GameState before applying the existing FLOOR_MAP-only anchor requirement, but after HOME recognition.

- [ ] **Step 1: Write failing tests** for active battle cues, victory overlay, entry/loading title, and a normal minimap room whose title contains “БОЕВАЯ КОМНАТА”.
- [ ] **Step 2: Run the focused JVM tests** and confirm they fail because the analyzer/state recognition is missing.
- [ ] **Step 3: Implement normalized, bounded pixel sampling** with multiple independent cues; unmatched frames return NONE.
- [ ] **Step 4: Integrate classification** into DungeonScreenRecognizer without changing the existing HOME and FLOOR_MAP paths.
- [ ] **Step 5: Run focused tests and all Android unit tests.**

### Task 2: Wait-only combat policy and interruption of pending movement

**Files:**
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/GameAutomationPolicy.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/automation/GameAutomationEngine.kt`
- Modify: `app/src/test/java/com/nonamebelow/bot/automation/GameAutomationPolicyTest.kt`
- Modify: `app/src/test/java/com/nonamebelow/bot/automation/GameAutomationEngineTest.kt`

**Interfaces:**
- DUNGEON_ENTRY, COMBAT, and COMBAT_RESULT return BotCommand.Wait.
- Confirmed COMBAT/COMBAT_RESULT interrupts pending movement: cancel the expected directed edge, clear pending movement/expected-state timers, stop input, record `COMBAT_INTERRUPTED_ACTION`, and return Wait.
- Navigation memory for the current floor is preserved.

- [ ] **Step 1: Write failing tests** proving wait-only policy and immediate cancellation of an in-flight movement when combat is recognized.
- [ ] **Step 2: Run focused tests** and confirm failure.
- [ ] **Step 3: Implement the wait-only policy and early engine interruption branch.**
- [ ] **Step 4: Run focused tests, the full Android unit suite, Kotlin core checks, and assembleDebug.**
- [ ] **Step 5: Inspect the diff for accidental input paths during combat and commit the implementation.**

### Task 3: Roadmap and delivery verification

**Files:**
- Modify: `docs/PROJECT_ROADMAP.md`
- Modify: `docs/navigation-validation.md`

- [ ] **Step 1:** Record the design, code paths, exact commit, CI run, APK release/hash, device-test status, limitations, and next step.
- [ ] **Step 2:** Verify CI for the exact final documentation commit and use only its published APK.
- [ ] **Step 3:** Keep PR #9 open and Draft; do not merge or change its base.

---

## Self-review

- Spec coverage: entry, active combat, result, no-input behavior, pending-action cancellation, and device acceptance each have a task.
- Existing navigation planner is reused; no duplicate map or input implementation is introduced.
- Raw gameplay captures are not committed or uploaded.
- The plan deliberately does not claim chest/stairs/retreat or full-floor completion.
- Device acceptance is separate from CI and synthetic tests.
