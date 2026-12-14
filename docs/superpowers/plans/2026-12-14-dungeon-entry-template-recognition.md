# Plan: dungeon-entry screenshot templates

- [x] Find and inspect all three Library screenshots.
- [x] Identify stable panel/button regions and variable title/background/portrait regions.
- [x] Confirm the old back-button color threshold rejects a valid open screenshot.
- [x] Add compact grayscale templates from both open examples and the locked example.
- [x] Implement local normalized-correlation matching with a small offset search.
- [x] Add a separate locked-menu state with no actionable target.
- [x] Add regression tests for both open examples, locked example and gold-only false positives.
- [ ] Run focused/full Android unit tests in CI for the exact commit.
- [ ] Verify the open and locked menu behavior on the phone after APK generation is approved.

Constraints: Kotlin-only; no new dependency; normalized frame coordinates; local processing; no APK in this code-review phase; keep PR #10 OPEN/DRAFT.
