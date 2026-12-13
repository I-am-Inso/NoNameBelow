# No Name Below Bot — Android platform spike

This is the first technical prototype for the approved No Name Below Bot design. It currently focuses on **user-authorized screen capture and one supervised test tap**. It does not recognize the game, navigate dungeons, automate combat, or run unattended actions.

## Current project baseline

- Native Android app, Kotlin.
- Application ID: `com.nonamebelow.bot`.
- `minSdk 26`, `targetSdk 35`, `compileSdk 35`.
- Android Gradle Plugin `8.9.2`, Gradle `8.11.1`, Kotlin `2.0.21`.
- MediaProjection foreground service with explicit Android consent and stop handling.
- AccessibilityService gesture adapter; the user must enable it in Android Settings.
- Capture and input are separate interfaces and can be replaced later.
- Game automation feature flags default to disabled.

## Build on Windows 10

1. Install the current stable Android Studio from the official Android developer site.
2. In Android Studio > SDK Manager, install **Android SDK Platform 35** and **Android SDK Build-Tools 35.0.0**.
3. In Android Studio > Settings > Build, Execution, Deployment > Build Tools > Gradle, use the embedded JDK (JDK 17 or newer; JDK 17 is the minimum for this Gradle/AGP combination).
4. If Gradle wrapper files are not present yet, open PowerShell in the project root and run:

   ```powershell
   powershell -ExecutionPolicy Bypass -File .\tools\bootstrap-gradle-wrapper.ps1
   ```

   The script downloads Gradle 8.11.1 from the official Gradle distribution host, checks its SHA-256 against the published checksum, and generates the standard Gradle Wrapper files.
5. Open the project folder containing this `README.md` in Android Studio and allow Gradle sync to finish.
6. Run the tests and build the debug APK:

   ```powershell
   .\gradlew.bat testDebugUnitTest assembleDebug
   ```

7. The APK will be at `app\build\outputs\apk\debug\app-debug.apk`.

## First device test

1. Install the debug APK on the first test phone.
2. Open the app and choose **Разрешить захват экрана**. Approve the Android system dialog and, if Android offers a choice, select the entire screen rather than a single app window so normalized tap coordinates map to the full display.
3. Choose **Включить службу касаний** and enable the service for this app in Android Accessibility settings. It requests gesture dispatch only; it does not request access to window contents.
4. Return to the app and confirm that the preview shows the live screen and reports its actual dimensions.
5. For the first input test, choose a harmless point on the currently visible screen. Coordinates are normalized: `0.0` is the left/top edge and `1.0` is the right/bottom edge. Confirm the dialog to send exactly one tap.
6. Use **АВАРИЙНАЯ ОСТАНОВКА** to stop input and screen capture.

The app intentionally does not infer that a tap succeeded merely because Android accepted the gesture; the result shown is the AccessibilityService gesture callback. Game-level behavior must be checked separately.

## Verification notes

The implementation environment used to prepare this source archive did not contain Gradle, Android SDK, or ADB and had no outbound network access. Pure Kotlin contract checks were run with `kotlinc`; Android Gradle compilation and physical-device validation are therefore still pending. Do not treat the app as validated on the game until the device test report is completed.

## Project structure

- `app/src/main/java/.../platform/` — platform-independent contracts and lifecycle/coordinate policies.
- `app/src/main/java/.../platform/android/` — Android capture and accessibility adapters.
- `app/src/main/java/.../validation/` — supervised validation state.
- `docs/superpowers/specs/` — approved product specification.
- `docs/superpowers/plans/` — implementation plan.
- `docs/testing/` — device validation procedure and report template.

## Automated builds and self-update

The workflow at `.github/workflows/android-ci.yml` runs Kotlin checks, Android unit tests and builds the debug APK. When the permanent signing key is configured in GitHub Actions Secrets, CI signs the APK with that key and publishes a GitHub pre-release containing the APK and SHA-256 file. Without the signing secrets, CI still verifies/builds the app but deliberately does **not** publish an update release.

The app's built-in updater uses the private GitHub Releases API, a fine-grained read-only token stored encrypted with Android Keystore, and WorkManager for background checks. It verifies the APK digest, package ID, version and signing certificate before handing installation to Android. It can attempt a background self-install when the app is in the background and the bot/capture are stopped; Android may still require user confirmation.

One-time Windows setup, including the permanent signing key and private-repository token, is documented in **[Self-update setup](docs/SELF_UPDATE_SETUP.md)**. The local keystore must be backed up and must never be committed to Git.

## Project roadmap and AI-agent instructions

- **[Self-update setup](docs/SELF_UPDATE_SETUP.md)** — one-time permanent signing key, private GitHub token and Android install permissions.\n- **[Project roadmap & development log](docs/PROJECT_ROADMAP.md)** — canonical project goal, milestones, implementation status, next step, known limitations, and documentation index. Read this before continuing development.
- **[AGENTS.md](AGENTS.md)** — mandatory instructions for AI agents: read the roadmap first, inspect existing code/PRs/CI, avoid duplicate work, and update the roadmap after material changes.
