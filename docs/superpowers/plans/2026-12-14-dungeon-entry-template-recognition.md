# Plan: dungeon-entry screenshot templates

- [x] Find and inspect all three original Library screenshots.
- [x] Upload and visually inspect all three 1220×2712 repository references (two open, one locked).
- [ ] Compare stable normalized regions in the high-resolution references against the existing compact template bank; retain existing templates until regression coverage is updated.
- [x] Identify stable panel/button regions and variable title/background/portrait regions.
- [x] Confirm the old back-button color threshold rejects a valid open screenshot.
- [x] Add compact grayscale templates from both open examples and the locked example.
- [x] Implement local normalized-correlation matching with a small offset search.
- [x] Add a separate locked-menu state with no actionable target.
- [x] Add regression tests for both open examples, locked example and gold-only false positives.
- [ ] Run focused/full Android unit tests in CI for exact implementation commit `69deec48193a2a70039d2d9ed8109615ade12259` (push run `49325738566`, PR run `49325757343` in progress).
- [ ] Verify the open and locked menu behavior on the phone after APK generation is approved.

Constraints: Kotlin-only; no new dependency; normalized frame coordinates; local processing; no APK in this code-review phase; keep PR #10 OPEN/DRAFT.
