# Local run-log export

Date: 2026-12-14
Status: Implemented in code; CI verification pending; device test pending

## Intent

Let the user retrieve the existing bounded JSONL diagnostics without ADB, root, or direct access to the app's private files.

## Required behavior

- Add a visible main-screen action to export the local run journal.
- Use Android's Storage Access Framework document picker so the user chooses the destination.
- Export the rotated previous journal first, then the active journal, preserving chronological order.
- Do not export screenshots, game assets, account data, or anything outside the diagnostics directory.
- Do not add storage permissions or network transfer.

## Safety and constraints

- Export remains user-initiated.
- The event logger's existing size bound/rotation remains unchanged.
- Empty logs produce a clear status instead of an empty file.
- Exported content remains plain JSONL text for easy inspection and support.

## Acceptance criteria

- Unit tests verify previous+active ordering and the empty-directory case.
- CI passes for the exact branch commit.
- Physical-device test saves a journal through the Android document picker and opens the resulting text file.
