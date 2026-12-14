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
- [ ] Run CI unit tests and APK build on the pull request.
- [ ] Review CI failures and correct any regressions.
- [ ] Update the roadmap with exact commit, PR, CI and APK status.
- [ ] Install and verify on the Redmi Note 10 Pro; confirm menu tap, loading recovery and at least one autonomous movement in-game.
