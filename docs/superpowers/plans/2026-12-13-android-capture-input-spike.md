# Android Capture and Input Feasibility Spike Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prove on the first Android test device that the app can obtain a user-authorized screen stream and dispatch a controlled test gesture through a replaceable Android input adapter, before building game automation.

**Architecture:** A minimal Kotlin Android application with a small UI, a MediaProjection foreground service, and an AccessibilityService input adapter. Capture and input are separate interfaces so either adapter can be replaced later. This plan deliberately excludes game recognition and game actions.

**Tech Stack:** Kotlin, Android SDK, AndroidX, Gradle, MediaProjection, foreground services, AccessibilityService, JUnit, Android instrumentation tests.

**Spec:** `docs/superpowers/specs/2026-12-13-no-name-below-bot-design.md`

## Global Constraints

- Android app must run on-device without a permanently connected PC.
- No root requirement.
- Screen capture requires explicit user consent and correct foreground-service lifecycle.
- Gesture dispatch requires explicit user enablement of the accessibility service.
- Never send game actions until capture and input feasibility are separately verified.
- Keep capture and input behind replaceable interfaces.
- Unknown states and failed operations must fail closed; no blind retries.
- Do not implement anti-cheat bypass, automation concealment, or network manipulation.
- Future functionality must be addable through modular interfaces, versioned settings, and feature flags rather than edits to one monolithic controller.

## Review Focus

- Android 14+ MediaProjection consent/token lifecycle and foreground-service ordering.
- User revokes screen-capture permission while the service is running.
- Accessibility service is not enabled or gesture dispatch returns false.
- Device rotates, app backgrounds, or screen dimensions change during capture.
- Captured frames are delayed, stale, or unexpectedly scaled; never assume fixed 1220×2712 coordinates.

---

### Task 1: Establish the Android project and build baseline

**Files:**
- Create: `settings.gradle.kts`
- Create: `build.gradle.kts`
- Create: `gradle/libs.versions.toml`
- Create: `app/build.gradle.kts`
- Create: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/java/.../MainActivity.kt`
- Create: `app/src/test/.../ProjectBaselineTest.kt`

**Interfaces:**
- Produces a buildable Android application shell and package namespace `com.nonamebelow.bot`.
- No game automation behavior is exposed in this task.

- [ ] **Step 1: Write the failing baseline test**
  - Add `ProjectBaselineTest` asserting the app package metadata/configuration contract is present through a small pure Kotlin `AppConfiguration` object.
- [ ] **Step 2: Run the test and verify it fails**
  - Run: `./gradlew testDebugUnitTest`
  - Expected: FAIL because `AppConfiguration` is not yet defined.
- [ ] **Step 3: Implement the minimal app shell**
  - Define `AppConfiguration` with application ID, minimum/target SDK policy, and feature flags defaulting to disabled.
  - Add a minimal activity showing capture status, input status, and an emergency stop/pause control placeholder.
- [ ] **Step 4: Run unit tests and build**
  - Run: `./gradlew testDebugUnitTest assembleDebug`
  - Expected: BUILD SUCCESSFUL; baseline test passes.
- [ ] **Step 5: Commit**
  - `git add . && git commit -m "build initial Android application shell"`

### Task 2: Define replaceable capture and input contracts

**Files:**
- Create: `app/src/main/java/com/nonamebelow/bot/platform/ScreenCapture.kt`
- Create: `app/src/main/java/com/nonamebelow/bot/platform/InputController.kt`
- Create: `app/src/main/java/com/nonamebelow/bot/platform/ScreenFrame.kt`
- Create: `app/src/test/java/com/nonamebelow/bot/platform/PlatformContractTest.kt`

**Interfaces:**
- `data class ScreenFrame(val width: Int, val height: Int, val capturedAtMillis: Long, val pixels: ByteArray)`
- `interface ScreenCapture { suspend fun start(): CaptureStartResult; suspend fun stop(); fun frames(): Flow<ScreenFrame> }`
- `sealed interface CaptureStartResult { data object Started; data object PermissionRequired; data class Failed(val reason: String) }`
- `interface InputController { suspend fun tap(normalizedX: Float, normalizedY: Float): InputResult; suspend fun stop() }`
- `sealed interface InputResult { data object Dispatched; data object NotEnabled; data class Failed(val reason: String) }`
- Coordinates are normalized to [0,1]; no screen-specific absolute coordinates in core interfaces.

- [ ] **Step 1: Write failing contract tests**
  - Test rejection of NaN/infinite/out-of-range normalized coordinates.
  - Test `ScreenFrame` rejects non-positive dimensions and invalid pixel-buffer lengths once pixel format is specified by implementation.
- [ ] **Step 2: Run tests and verify failure**
  - Run: `./gradlew testDebugUnitTest`
  - Expected: FAIL because contracts/validation are absent.
- [ ] **Step 3: Implement contracts and validation**
  - Keep Android framework types out of these interfaces so they can be unit-tested and replaced.
- [ ] **Step 4: Run tests**
  - Run: `./gradlew testDebugUnitTest`
  - Expected: PASS.
- [ ] **Step 5: Commit**
  - `git add app && git commit -m "define platform capture and input contracts"`

### Task 3: Implement MediaProjection capture lifecycle

**Files:**
- Create: `app/src/main/java/com/nonamebelow/bot/platform/android/MediaProjectionCaptureService.kt`
- Create: `app/src/main/java/com/nonamebelow/bot/platform/android/MediaProjectionScreenCapture.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Create: `app/src/test/java/com/nonamebelow/bot/platform/CaptureLifecyclePolicyTest.kt`

**Interfaces:**
- Implements `ScreenCapture` from Task 2.
- Capture lifecycle exposes explicit states: `STOPPED`, `AWAITING_PERMISSION`, `STARTING`, `CAPTURING`, `STOPPING`, `FAILED`.

- [ ] **Step 1: Write failing lifecycle-policy tests**
  - Cover start without permission, successful start, duplicate start, explicit stop, and permission revocation.
- [ ] **Step 2: Run tests and verify failure**
  - Run: `./gradlew testDebugUnitTest`
  - Expected: FAIL because lifecycle policy is absent.
- [ ] **Step 3: Implement lifecycle policy and Android adapter**
  - Request permission through the activity; start the foreground service only with the current user-approved projection result.
  - Declare the media-projection foreground service type and required foreground-service permissions for supported target SDKs.
  - Handle `MediaProjection.Callback.onStop`, release `VirtualDisplay`/`ImageReader`, and stop foreground service cleanly.
  - Do not reuse a projection token/session contrary to current Android lifecycle rules.
- [ ] **Step 4: Run unit tests and build**
  - Run: `./gradlew testDebugUnitTest assembleDebug`
  - Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 5: Commit**
  - `git add app && git commit -m "add lifecycle-safe MediaProjection capture"`

### Task 4: Implement the AccessibilityService input adapter

**Files:**
- Create: `app/src/main/java/com/nonamebelow/bot/platform/android/BotAccessibilityService.kt`
- Create: `app/src/main/res/xml/bot_accessibility_service.xml`
- Modify: `app/src/main/AndroidManifest.xml`
- Create: `app/src/test/java/com/nonamebelow/bot/platform/NormalizedCoordinatesTest.kt`

**Interfaces:**
- Implements `InputController` from Task 2.
- Accepts normalized coordinates and maps them to the current display bounds at dispatch time.

- [ ] **Step 1: Write failing coordinate-mapping tests**
  - Verify normalized center maps to display center and corners map to valid display bounds for multiple aspect ratios.
- [ ] **Step 2: Run tests and verify failure**
  - Run: `./gradlew testDebugUnitTest`
  - Expected: FAIL because mapping implementation is absent.
- [ ] **Step 3: Implement the adapter**
  - Declare `canPerformGestures=true` in accessibility metadata.
  - Require the user to enable the service in Android settings.
  - Return `NotEnabled` when service is unavailable; never silently report a dispatched gesture.
  - Use a bounded single tap gesture initially; do not add repeated taps or macros.
- [ ] **Step 4: Run unit tests and build**
  - Run: `./gradlew testDebugUnitTest assembleDebug`
  - Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 5: Commit**
  - `git add app && git commit -m "add user-enabled accessibility input adapter"`

### Task 5: Add a supervised platform validation screen

**Files:**
- Create: `app/src/main/java/com/nonamebelow/bot/validation/PlatformValidationViewModel.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/MainActivity.kt`
- Create: `app/src/test/java/com/nonamebelow/bot/validation/ValidationStateTest.kt`

**Interfaces:**
- View model exposes capture state, latest frame dimensions/timestamp, input readiness, last input result, and emergency stop.
- No automatic game-state detection or unattended action loop.

- [ ] **Step 1: Write failing view-model tests**
  - Verify capture permission required state, capture active state, input unavailable state, and emergency stop behavior.
- [ ] **Step 2: Run tests and verify failure**
  - Run: `./gradlew testDebugUnitTest`
  - Expected: FAIL because validation view model is absent.
- [ ] **Step 3: Implement supervised validation UI**
  - Show live captured frame, dimensions, timestamp freshness, capture status, accessibility status, and one user-triggered test tap with visible target confirmation.
  - Require a separate explicit user tap to dispatch the test gesture; no auto-run.
- [ ] **Step 4: Run unit tests and build**
  - Run: `./gradlew testDebugUnitTest assembleDebug`
  - Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 5: Commit**
  - `git add app && git commit -m "add supervised capture and input validation screen"`

### Task 6: Device validation and evidence report

**Files:**
- Create: `docs/testing/platform-validation.md`
- Create: `docs/testing/results/` (test screenshots and notes; do not commit private game account information)

**Interfaces:**
- Uses the installed debug APK from Task 5.
- Produces a pass/fail report for capture, input, lifecycle, and device adaptation.

- [ ] **Step 1: Install and test on the first Android device**
  - Confirm user consent, visible live frames, correct frame dimensions, and stable capture for at least 10 minutes.
- [ ] **Step 2: Validate input in a harmless, user-selected screen area**
  - Confirm exactly one user-triggered tap is delivered at the expected normalized location; verify no tap when the service is disabled.
- [ ] **Step 3: Validate lifecycle interruptions**
  - Test app background/foreground, capture permission revocation, screen rotation if supported, and service stop.
- [ ] **Step 4: Record evidence and limitations**
  - Document Android version, app build, screen geometry, test duration, observed failures, and whether the game accepts the gesture adapter. Do not claim game compatibility unless directly observed.
- [ ] **Step 5: Commit**
  - `git add docs/testing && git commit -m "document Android capture and input feasibility results"`

## Subsequent independent plans (not part of this spike)

1. UI state recognition and labeled screenshot corpus.
2. Minimap parsing, floor graph, and frontier navigation.
3. Combat observation, chest interactions, and floor transitions.
4. Retreat policy and automatic next-run selection.
5. Inventory analysis and guarded equipment/salvage workflows.
6. Long-duration reliability, performance profiles, and device compatibility.

These remain separate plans so each subsystem produces a testable deliverable and can evolve independently.
