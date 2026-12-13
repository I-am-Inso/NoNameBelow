# GitHub self-update Implementation Plan

> **For agentic workers:** Implement task-by-task and verify each task before moving on. Steps use checkbox syntax.

**Goal:** Add secure self-updating from the private GitHub Releases feed without Play services, preserving app data across updates.

**Architecture:** A token store encrypts a fine-grained GitHub PAT with Android Keystore. A repository fetches the latest eligible prerelease, downloads and verifies its APK, and exposes a private APK file for Android's package installer. WorkManager checks every 24 hours and posts a notification when a new APK is ready; the app also offers a manual check/install action.

**Tech Stack:** Kotlin, Android Keystore AES/GCM, HttpURLConnection, org.json, AndroidX WorkManager, FileProvider, Android Package Installer, JUnit.

**Spec:** `docs/superpowers/specs/2026-12-13-github-auto-updates-design.md`

## Global Constraints

- Package ID remains `com.nonamebelow.bot`; minSdk 26; targetSdk 35; compileSdk 35.
- Private repository: `I-am-Inso/NoNameBelowBot`; fine-grained PAT has Contents: read-only on this repository only.
- Do not embed credentials or commit keystore/private signing material.
- Do not send Authorization headers to redirected hosts.
- Do not upload screenshots, logs, or game frames.
- Preserve the existing bot, capture, input, and overlay behavior.
- Do not merge any PR.

## Review Focus

- Private repo returns 404/401 when token is absent, expired, or underscoped: show a clear message; do not loop/retry aggressively.
- GitHub redirects the APK download to a different host: never forward the PAT to that host.
- Release asset digest is absent or mismatched: reject and delete the APK.
- APK package ID/versionCode/signature is incompatible: do not launch installer; preserve installed app.
- Xiaomi/Android delays periodic work or requires install permission: report best-effort status and offer a direct settings/installer action.

---

### Task 1: Release selection and version safety

**Files:**
- Create: `app/src/main/java/com/nonamebelow/bot/update/ReleaseSelection.kt`
- Test: `app/src/test/java/com/nonamebelow/bot/update/ReleaseSelectionTest.kt`

**Interfaces:**
- `data class ReleaseAsset(val tagName: String, val prerelease: Boolean, val draft: Boolean, val apkAssetName: String?, val sha256: String?, val buildNumber: Long)`
- `fun selectNewestRelease(releases: List<ReleaseAsset>, installedVersionCode: Long): ReleaseAsset?`

- [ ] Write tests for choosing the newest eligible prerelease, ignoring drafts/stable releases/missing APK/digest, and rejecting a non-newer build.
- [ ] Run the focused test and confirm it fails because the selector is missing.
- [ ] Implement the pure selector.
- [ ] Run focused tests and full `gradle --no-daemon testDebugUnitTest`.
- [ ] Commit.

### Task 2: Secure credential storage and GitHub API

**Files:**
- Create: `app/src/main/java/com/nonamebelow/bot/update/GitHubTokenStore.kt`
- Create: `app/src/main/java/com/nonamebelow/bot/update/GitHubReleaseClient.kt`
- Test: `app/src/test/java/com/nonamebelow/bot/update/GitHubReleaseClientTest.kt` (pure parsing/redirect policy only)

**Interfaces:**
- `GitHubTokenStore.save(token: String)`, `read(): String?`, `clear()`
- `GitHubReleaseClient.listReleases(token: String): List<ReleaseAsset>`
- HTTPS-only API calls; bounded response size and timeouts; bearer token only to api.github.com.

- [ ] Write parser/redirect-policy tests first and verify RED.
- [ ] Implement AES/GCM token encryption with an Android Keystore key.
- [ ] Implement release-list parsing and asset selection; require the SHA-256 digest field.
- [ ] Verify focused and full unit tests.
- [ ] Commit.

### Task 3: Download validation and installer handoff

**Files:**
- Create: `app/src/main/java/com/nonamebelow/bot/update/ApkUpdateInstaller.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/res/xml/update_file_paths.xml`
- Test: `app/src/test/java/com/nonamebelow/bot/update/ApkDigestValidatorTest.kt`

**Interfaces:**
- Download into app-private `filesDir/updates`.
- Verify SHA-256, maximum size 100 MiB, package ID `com.nonamebelow.bot`, and APK versionCode greater than the installed version.
- Installer opens the Android package installer through FileProvider; request unknown-app install permission through system settings when missing.

- [ ] Write digest/size acceptance tests and verify RED.
- [ ] Implement bounded download with safe HTTPS redirect handling; do not forward PAT across hosts.
- [ ] Implement APK metadata validation and FileProvider installer handoff.
- [ ] Verify tests and manifest/resource consistency.
- [ ] Commit.

### Task 4: Background checks and user interface

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`
- Create: `app/src/main/java/com/nonamebelow/bot/update/UpdateWorker.kt`
- Create: `app/src/main/java/com/nonamebelow/bot/update/UpdateScheduler.kt`
- Create: `app/src/main/java/com/nonamebelow/bot/update/UpdateNotifications.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/MainActivity.kt`

- [ ] Add WorkManager dependency and a unique 24-hour periodic connected-network task.
- [ ] Add a notification when a newer APK is downloaded; notification opens the app's install action.
- [ ] Add token setup, manual check/download, status, and install buttons to the existing programmatic UI.
- [ ] Trigger a check on app launch when a token exists; never interrupt an active bot run.
- [ ] Verify focused and full unit tests and assembleDebug.

### Task 5: Stable CI signing and monotonic versions

**Files:**
- Modify: `app/build.gradle.kts`
- Modify: `.github/workflows/android-ci.yml`
- Create: `tools/setup-signing.ps1`
- Modify: `.gitignore`

- [ ] Configure CI signing from Actions secrets only; no signing key in Git.
- [ ] Generate versionCode from `GITHUB_RUN_NUMBER * 100 + GITHUB_RUN_ATTEMPT`.
- [ ] Publish a release APK only when stable signing secrets are configured; publish APK digest in the release asset metadata / checksum file.
- [ ] Add a PowerShell setup script using a locally generated keystore and GitHub CLI; ensure keystore is ignored by Git.
- [ ] Verify workflow syntax and CI. If secrets are absent, report that tests/build passed but no update-capable release was published.

### Task 6: Documentation and final verification

**Files:**
- Modify: `docs/PROJECT_ROADMAP.md`
- Modify: `docs/navigation-validation.md`
- Create: `docs/superpowers/specs/2026-12-13-github-auto-updates-design.md`
- Create: this plan.

- [ ] Document the one-time signing-key migration and private-repository PAT setup.
- [ ] Record CI and real-device status separately.
- [ ] Verify PR diff, tests, APK asset digest, package ID, versionCode, and signing setup.
- [ ] Leave PR draft/open; do not merge.
