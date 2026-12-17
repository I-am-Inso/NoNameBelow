# Plan: dungeon entry and loading recovery

- [x] Inspect the supplied MP4 locally and record the entry/loading/map sequence.
- [x] Re-read repository instructions, roadmap, navigation ADR/spec/plan, source, tests, PRs, CI and releases.
- [x] Add regression tests for entry-menu detection, loading detection, descent target, unknown-state grace period and non-latching combat cancellation.
- [x] Add a distinct dungeon-entry-menu state and conservative structural recognizer.
- [x] Dispatch the detected `СПУСТИТЬСЯ` action and wait for the floor-map postcondition.
- [x] Wait without input during transient unknown frames; pause after a bounded timeout.
- [x] Use non-latching cancellation for combat/floor interruptions.
- [x] Make the overlay transparent and non-touchable during automated taps, restoring its original state in `finally`.
- [x] Replace separate startup permission buttons with one orchestrated Start action and preserve mandatory Android prompts.
- [x] Run CI unit tests and APK build on the pull request (push #441 and PR #442 PASS; APK ci-build-441-1 published).
- [x] Review CI failures and correct any regressions (frame-pixel input adapter regression reproduced test-first and fixed).
- [x] Update the roadmap with exact commit, PR, CI and APK status.
- [ ] Install and verify on an available Android phone; confirm menu tap, loading recovery and at least one autonomous movement in-game.
## Follow-up audit — 2026-12-14

- [x] Re-check the entire HOME → entry-menu → loading → floor-map action/postcondition chain.
- [x] Add an engine-level regression test proving the entry-menu state leads to the second tap and loading remains wait-only.
- [x] Change the HOME action postcondition from FLOOR_MAP to DUNGEON_ENTRY_MENU; keep DESCEND_DUNGEON postcondition at FLOOR_MAP.
- [ ] Confirm CI unit tests and debug APK build for the final branch head.
- [ ] Verify the exact APK on an Android phone and confirm the full entry sequence in-game.

## Follow-up audit — frame-pixel input path — 2026-12-14

- [x] Reproduced the overlay adapter regression with a test-first commit: frame-pixel taps fell back to normalized coordinates.
- [x] Added GuardedInputController and connected it to FloatingBotOverlayService; frame-pixel metadata is preserved through the overlay guard.
- [x] Re-check RUNNING immediately before delegate dispatch; always restore overlay flags/alpha in finally.
- [x] Added tests for exact frame-pixel forwarding, normalized diagnostic compatibility and pause-before-dispatch cancellation.
- [x] Push CI #441 and PR CI #442 PASS; APK ci-build-441-1 published from code commit bb3fe42.
- [ ] Install ci-build-441-1 and verify input mapping/entry sequence on a physical Android device.
- [ ] Verify one real movement with before/after player GridPoint and record the reason for any pause.
- [ ] Continue with POI recognition only after this controlled device check.
