# Persistent run logs, GitHub upload and reusable overlay Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give every bot run its own durable JSONL log, upload it safely to GitHub after Stop, display red/green upload status, and keep the floating controls reusable.

**Architecture:** A per-run logger writes a bounded, sanitized JSONL file. A Keystore-backed token store and GitHub Contents API uploader run through WorkManager with network constraints and retry. The overlay owns run lifecycle; Stop finalizes and queues the run but does not stop capture or the overlay.

**Tech Stack:** Kotlin, Android SDK 35 / minSdk 26, Android Keystore AES-GCM, AndroidX WorkManager 2.12.0, HttpURLConnection, GitHub REST Contents API, JUnit.

**Build policy:** every commit in this implementation must include `[no-apk]`; do not create or publish an APK.

**Spec:** `docs/superpowers/specs/2026-12-17-persistent-run-logs-github-upload-design.md`

## Global Constraints
- Package: `com.nonamebelow.bot`; Kotlin / Android.
- Main game processing remains local; no screenshots, video, raw OCR or frames leave the device.
- Public destination: `I-am-Inso/NoNameBelow`, branch `bot-diagnostics`, path `diagnostics/runs/<runId>.jsonl`.
- No token in source, plain preferences, logs, chat or uploaded files.
- Local logs survive failed upload and successful upload.
- Normal Stop leaves overlay and MediaProjection active; emergency stop remains authoritative.
- No APK build or publication under the current `[no-apk]` constraint.

## Review Focus
- A queued old run completes after a newer run starts: it must not turn the newer run's indicator green.
- An invalid/expired token or missing repository permission: retain local log and keep indicator red.
- A timeout after GitHub accepted a file: retries must not overwrite a different log or lose the local copy.
- A process death between Stop and enqueue: pending log must be rediscovered and queued on next app/service start.
- Untrusted event detail contains token-like strings, emails, identifiers or paths: sanitize before writing/uploading.

---

### Task 1: Per-run durable journal and sanitization

**Files:**
- Modify: `app/src/main/java/com/nonamebelow/bot/platform/RunEventLogger.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/platform/RunEventLogExporter.kt`
- Modify: `app/src/test/java/com/nonamebelow/bot/platform/RunEventLoggerTest.kt`

**Interfaces:**
- `RunEventLogger(directory: File, runId: String = UUID, maximumBytes: Long = 512 KiB)`
- Expose `runId` and a run-specific active file; JSONL rows include `runId`.
- Preserve chronological export of the logger's rotated segments.
- Redact token-like values, email addresses, long opaque identifiers and absolute paths in event detail.

- [ ] Add tests for unique run files, run ID in each row, bounded rotation, chronological export and redaction.
- [ ] Verify the test-only commit fails for the missing per-run behavior.
- [ ] Implement the per-run logger and exporter.
- [ ] Verify the focused and full Android unit suites.

### Task 2: Secure credential, upload API and persistent queue

**Files:**
- Create: `app/src/main/java/com/nonamebelow/bot/platform/GitHubTokenStore.kt`
- Create: `app/src/main/java/com/nonamebelow/bot/platform/GitHubDiagnosticsUploader.kt`
- Create: `app/src/main/java/com/nonamebelow/bot/platform/GitHubDiagnosticsUploadWorker.kt`
- Create: `app/src/main/java/com/nonamebelow/bot/platform/GitHubUploadStatusStore.kt`
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`
- Modify: `app/src/main/AndroidManifest.xml`
- Create tests under `app/src/test/java/com/nonamebelow/bot/platform/`.

**Interfaces:**
- Token store uses Android Keystore AES/GCM and private SharedPreferences only for IV+ciphertext.
- Uploader PUTs one unique JSONL file to `diagnostics/runs/<runId>.jsonl` on `bot-diagnostics`.
- Worker input is run ID plus a canonical path inside app-private pending logs; never accepts arbitrary external paths.
- WorkManager uses CONNECTED network constraint, unique work per run and exponential backoff.
- Status store updates green only when the completed run ID is still the current run ID.

- [ ] Add failing tests for request path/body, response classification, idempotent unique run names and status isolation between old/new runs.
- [ ] Implement secure token storage, GitHub Contents API request, worker, scheduler and status persistence.
- [ ] Add INTERNET and ACCESS_NETWORK_STATE permissions and WorkManager dependency.
- [ ] Verify focused and full Android unit suites.

### Task 3: Overlay stop/start lifecycle and indicator

**Files:**
- Modify: `app/src/main/java/com/nonamebelow/bot/platform/FloatingBotOverlayService.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/MainActivity.kt`
- Add focused tests for pure run/indicator state where feasible.

- [ ] Add a failing test for latest-run-only upload status and a distinct run ID after Stop→Start.
- [ ] Create a new logger before every engine start from STOPPED; keep it through pause/resume.
- [ ] On Stop, stop engine once, flush/finalize the run and enqueue upload; do not stop MediaProjection or call stopSelf.
- [ ] Add a red/green status dot to the floating controls; refresh it from persisted status.
- [ ] Add an in-app token setup/removal dialog; saving a token enqueues all pending local logs.
- [ ] Keep manual export available and make it export the per-run journals.
- [ ] Verify focused and full Android unit suites.

### Task 4: Provision diagnostics branch, documentation and final verification

**Files:**
- Create: `docs/superpowers/specs/2026-12-17-persistent-run-logs-github-upload-design.md`
- Create: `docs/superpowers/plans/2026-12-17-persistent-run-logs-github-upload.md`
- Modify: `docs/PROJECT_ROADMAP.md`
- Create: `diagnostics/README.md` on `bot-diagnostics`.

- [ ] Provision `bot-diagnostics` from the active feature branch after CI path filtering is in place.
- [ ] Document fine-grained token permissions and the public visibility of uploaded logs.
- [ ] Run exact-HEAD push and PR CI; require Kotlin Core Checks and Android Unit Tests PASS.
- [ ] Confirm no APK/release was created.
- [ ] Record that physical-device/game verification is still pending.

