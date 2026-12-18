# Persistent run logs, GitHub upload and reusable overlay — Design

Date: 2026-12-17
Status: implementation authorized by the user's request

## Intent
Each explicit bot start creates a new durable diagnostic log. Stop finalizes that run, queues its log for upload to the public canonical repository, and leaves the floating controls and screen capture available for another run. A small status light is red until GitHub confirms the upload and green only after confirmed success.

## Existing behavior and cause
- `RunEventLogger` currently appends every run to the same two rolling files, so sessions are not independent.
- `FloatingBotOverlayService.stopBot()` currently saves a timestamped export, opens Android's share chooser, stops MediaProjection, and calls `stopSelf()`; this removes the overlay and prevents in-place restart.
- The overlay already owns the engine lifecycle and can start a new engine session after `BotControlRuntime` returns to STOPPED.
- No GitHub credential or upload client exists. The Android app cannot use ChatGPT's linked GitHub connection.

## Chosen approach
Use a user-created fine-grained GitHub Personal Access Token entered inside the app (never in chat or source), encrypted with an AES-GCM key held by Android Keystore. Upload one immutable JSONL file per run through GitHub's Contents API to the existing public repository `I-am-Inso/NoNameBelow`, branch `bot-diagnostics`, path `diagnostics/runs/<runId>.jsonl`. WorkManager queues uploads with a connected-network constraint and exponential retry. The local copy remains available after upload.

## Goals
- One UUID run ID and one bounded JSONL journal per explicit Start after STOPPED.
- Stop flushes/finalizes the current run and schedules upload without closing the overlay or stopping MediaProjection.
- The floating panel shows a red dot until a confirmed GitHub upload, then green; starting a new run resets it to red.
- Offline, missing credentials, HTTP errors, process death and reboot never discard local logs.
- Provide in-app token setup/removal and retry pending local logs.
- Public uploads contain only sanitized event metadata; no screenshots, video, OCR text, credentials, device serials, account identifiers or absolute paths.

## Security and privacy
- The repository is public. Every uploaded JSONL file is publicly readable.
- Token is entered only in the app, encrypted with Android Keystore AES-GCM, never logged or written to a plain preference/file.
- Use a fine-grained token scoped to this repository with Contents: Read and write; recommend an expiry. Do not embed credentials in the APK.
- Upload only allowlisted event fields (run ID, timestamps, event name and sanitized detail). Redact token-like strings, email addresses, long account/device identifiers and absolute paths.
- The app must never upload screenshots, frames, video, raw OCR or unrelated files.
- The local log is retained if upload fails; successful upload does not delete the local copy.

## Lifecycle
- On Start from STOPPED: create a fresh UUID logger, set current upload status to NOT_SENT/red, then start the engine.
- Pause/resume retains the same logger and run ID.
- On Stop: cancel analysis, stop engine once, flush pending writes, finalize the unique JSONL file, enqueue upload if credentials exist, set state to STOPPED, but keep capture and overlay alive.
- A subsequent Start creates a new logger and file. Prior pending files remain queued and are never overwritten.
- Emergency stop and explicit service destruction remain separate full-stop paths.

## Upload contract
- Branch `bot-diagnostics` is provisioned in GitHub before app rollout; runtime upload does not create or mutate application branches.
- Use HTTPS GitHub Contents API with the token only in the Authorization header.
- 201/200 is success; transient network/5xx/429 errors retry; authorization/permission/validation errors remain locally pending and show red.
- Use a unique run ID path for idempotency. Verify successful response before marking green.
- WorkManager unique work per run prevents duplicate concurrent uploads; retry queue survives process death/reboot.
- Green applies only to the current/latest run ID; an older queued run completing must not turn a newer unsent run green.

## Non-goals
- No automatic upload of game imagery or cloud game recognition.
- No repository merge, PR merge/close, APK publication or release.
- No claim of phone/game verification from CI alone.

## Acceptance criteria
1. Two consecutive starts create different files and do not overwrite prior logs.
2. Pause/resume retains one run ID; Stop finalizes it.
3. Stop leaves overlay and MediaProjection alive; Start works again without reopening the overlay.
4. Red indicator persists while queued/offline/unauthorized; only confirmed upload turns current run green.
5. Upload retries after connectivity returns and after process restart; local file remains.
6. Token is encrypted at rest and never appears in logs, diagnostics or uploaded content.
7. Existing unit tests and Android CI pass. Real-device validation remains required for overlay/capture behavior and upload.
