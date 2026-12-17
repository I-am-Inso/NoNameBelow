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

- [x] Add tests for unique run files, run ID in each row, bounded rotation, chronological export and redaction.
- [x] Verify the test-only commit fails for the missing per-run behavior.
- [x] Implement the per-run logger and exporter.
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

- [x] Add failing tests for request path/body, response classification, idempotent unique run names and status isolation between old/new runs.
- [x] Implement secure token storage, GitHub Contents API request, worker, scheduler and status persistence.
- [x] Add INTERNET and ACCESS_NETWORK_STATE permissions and WorkManager dependency.
- [ ] Verify focused and full Android unit suites.

### Task 3: Overlay stop/start lifecycle and indicator

**Files:**
- Modify: `app/src/main/java/com/nonamebelow/bot/platform/FloatingBotOverlayService.kt`
- Modify: `app/src/main/java/com/nonamebelow/bot/MainActivity.kt`
- Add focused tests for pure run/indicator state where feasible.

- [x] Add a failing test for latest-run-only upload status and a distinct run ID after Stop→Start.
- [ ] Create a new logger before every engine start from STOPPED; keep it through pause/resume.
- [x] On Stop, stop engine once, flush/finalize the run and enqueue upload; do not stop MediaProjection or call stopSelf.
- [x] Add a red/green status dot to the floating controls; refresh it from persisted status.
- [x] Add an in-app token setup/removal dialog; saving a token enqueues all pending local logs.
- [x] Keep manual export available and make it export the per-run journals.
- [ ] Verify focused and full Android unit suites.

### Task 4: Provision diagnostics branch, documentation and final verification

**Files:**
- Create: `docs/superpowers/specs/2026-12-17-persistent-run-logs-github-upload-design.md`
- Create: `docs/superpowers/plans/2026-12-17-persistent-run-logs-github-upload.md`
- Modify: `docs/PROJECT_ROADMAP.md`
- Create: `diagnostics/README.md` on `bot-diagnostics`.

- [x] Provision `bot-diagnostics` from the active feature branch after CI path filtering is in place.
- [x] Document fine-grained token permissions and the public visibility of uploaded logs.
- [ ] Run exact-HEAD push and PR CI; require Kotlin Core Checks and Android Unit Tests PASS.
- [x] Confirm no APK/release was created for this feature branch change.
- [x] Record that physical-device/game verification is still pending.

## CI finding — 2026-12-17

- Exact HEAD `558433bda9b87aec1de5ea1fc482fa6250a07fe`: push CI #1168 and PR CI #1169 both failed in `RunEventLogExporterTest.exportsRotatedLogBeforeActiveLog`; Kotlin Core Checks passed. Each run executed 242 tests with 1 failure.
- Root cause: the all-runs exporter sorted by `lastModified()` then raw filename. When the active and rotated files had equal filesystem timestamps, lexical ordering put `<runId>.jsonl` before `<runId>.previous.jsonl`, reversing the intended chronological segment order.
- Fix commit: `4434459e8cd3ee589348f12155c60f3f36524d2c` — after timestamp and run base name, explicitly order `.previous.jsonl` before the active `.jsonl`. The focused regression test remains unchanged and directly checks the intended export order.
- Exact-HEAD CI for the fix is pending. Do not claim this implementation is CI-green until both push and PR runs pass.
- APK remains intentionally skipped; no phone or in-game validation has been performed.


### Task 5: Replace expanded panel with the user's narrower always-visible layout

**Files:**
- Modify: \`app/src/main/java/com/nonamebelow/bot/platform/FloatingBotOverlayService.kt\`
- Modify: \`app/src/main/java/com/nonamebelow/bot/platform/OverlayPanelState.kt\`
- Modify: \`app/src/test/java/com/nonamebelow/bot/platform/OverlayPanelStateTest.kt\`
- Modify: \`docs/superpowers/specs/2026-12-15-compact-floating-overlay-design.md\`
- Modify: \`docs/PROJECT_ROADMAP.md\`

- [x] Add focused tests for 32 dp controls, 17 dp button bodies, 8 dp upload dot, and 94×36 dp panel geometry.
- [x] Remove screen/status text, the collapse control and collapsed/expanded presentation states.
- [x] Keep Start/Pause and Stop as the only action buttons.
- [x] Keep the red/green upload dot without status words; preserve current-run-only upload status.
- [x] Keep a draggable handle and existing guarded touch pass-through.
- [ ] Verify focused and full Android unit suites on the exact final commit.
- [ ] Verify push and PR CI on the exact final commit; no APK build under [no-apk].
- [ ] Verify compact overlay touch usability and upload dot on a physical Android phone.
