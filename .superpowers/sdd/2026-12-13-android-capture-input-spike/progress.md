# SDD ledger — plan: docs/superpowers/plans/2026-12-13-android-capture-input-spike.md

Pre-flight: Task 1 produces the Android application shell and package namespace consumed by Tasks 2–5; Task 2's platform contracts are consumed by Tasks 3–4 and its ScreenFrame by Task 5. No interface conflict found. Task 3 lifecycle policy is pure Kotlin and independently testable.

Ruling: The supplied workspace contained design and plan documents but no Git repository. Initialized a local repository on `work/android-capture-input-spike` and committed the approved documents as the baseline — avoids modifying unrelated repositories and keeps work off `main`.

Ruling: No subagent dispatcher is exposed in the available tools. Use inline execution with test-first tasks and one final self-review — cost if wrong: no fresh independent reviewer context; mitigated by explicit contract tests and reporting the limitation.

Ruling: Normalized input coordinates are mapped against the full physical display. The initial device test must choose whole-screen capture, not Android 14+ single-app capture — cost if wrong: a window-only capture could have a different coordinate origin/size and test taps may miss their intended target.

Ruling: Capture frame publication is throttled to 10 FPS and preview rendering to 4 FPS with a 1280-pixel maximum preview edge — reduces memory/CPU load while preserving full-resolution frame data; cost if too low for later visual recognition: raise the configurable processing cadence in a later phase.

Ruling: Test coordinates start blank rather than defaulting to screen center — prevents an accidental tap on a potentially interactive game control; cost: the tester must enter both coordinates explicitly.

Ruling: The implementation environment has JDK 21 and Kotlin compiler but no Gradle, Android SDK, ADB, PowerShell, or outbound DNS/network. Android Gradle compilation and physical-device validation cannot be run here. Pure Kotlin contract checks are executed with `kotlinc`; Android build/device verification remains pending and is not claimed as passing.

Task 1: implementation authored; executable baseline check passed (3/3). Gradle `testDebugUnitTest` and `assembleDebug` not run, so the plan's completion contract is still pending.
Task 2: implementation authored; executable platform contract checks passed (13/13). Gradle test task not run, so the plan's completion contract is still pending.
Task 3: lifecycle policy and MediaProjection foreground-service adapter authored; lifecycle policy checks passed (12/12). Android compilation/device lifecycle test pending.
Task 4: normalized coordinate mapper and AccessibilityService adapter authored; coordinate checks passed (14/14), and manifest/accessibility XML static checks passed. Android compilation and actual gesture dispatch pending.
Task 5: supervised validation UI and state reducer authored; state checks passed (11/11). Android compilation and live-frame UI test pending.
Task 6: NOT RUN. Device report template created; all device checks remain pending.

Verification evidence: `tools/run-core-tests.sh` exit 0 — 53 pure Kotlin checks passed. Python XML/TOML/manifest static validation — 10 checks passed. `git diff --check` — exit 0. Android Gradle build, JUnit Gradle task, APK generation, and phone tests were not run.

Final review: self-review (no subagent tool). Strengths: capture and input are replaceable adapters; Android consent/foreground-service ordering and callback cleanup are explicit; frame stride is normalized into packed RGBA; coordinates are validated and mapped to current display bounds; the input path is a single confirmed tap with an emergency stop; game automation remains disabled. No source-level Critical defect was identified in this pass. Important verification gap remains: Android sources have not been compiled with AGP/SDK and the app has not been installed or exercised on the phone. The branch is not ready to call device-validated or merge-ready until those checks are completed.

Final: minor (deferred): whole-screen capture is required for current normalized-coordinate mapping; single-app capture/window-relative coordinates are not supported in this spike. The README tells the tester to choose whole-screen capture when Android offers the choice.
Final: minor (deferred): the supervised tap is initiated from the bot app and is not yet a game-foreground notification/overlay action. Therefore it verifies the AccessibilityService on a harmless visible screen, not game compatibility; game acceptance remains explicitly unknown.
