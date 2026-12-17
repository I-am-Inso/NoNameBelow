# Public bot run diagnostics

This branch is reserved for JSONL run logs uploaded by the No Name Below Android bot.

## Visibility and contents

The repository is public. Every file committed here is publicly readable.

Each run is stored as an immutable file at:

`diagnostics/runs/<runId>.jsonl`

Logs contain event names, timestamps, state/decision metadata, minimap cell coordinates, confidence values, and action/postcondition results. The app does not upload screenshots, screen recordings, raw OCR text, credentials, or game frames.

The Android app keeps a local copy under its private app storage. Upload failures do not delete the local log; the app retries when network access and a valid GitHub token are available.

## Credential requirements

The app uses a user-supplied fine-grained GitHub Personal Access Token stored encrypted with Android Keystore. The token should be scoped only to this repository and granted **Contents: Read and write**. Never commit or share the token.

## Retention

Run files are uniquely named by UUID and are not overwritten by subsequent runs. Avoid placing personal information in diagnostic event details.
