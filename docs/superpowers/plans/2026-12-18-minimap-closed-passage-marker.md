# Minimap closed-passage marker exploration — Implementation Plan

> Work test-first on the existing feature branch. This plan deliberately separates offline detection from live tap authorization.

**Goal:** Replace arbitrary UNKNOWN-cell frontier guesses with a future, evidence-backed candidate based on the short gold bars visible at closed minimap exits.

**Architecture:** Extend the existing `MinimapFrameAnalyzer` and current minimap ROI/grid. Do not add a second planner, navigation loop, input path, or CV dependency.

**Spec:** `docs/superpowers/specs/2026-12-18-minimap-closed-passage-marker-design.md`

## Constraints

- No live tap integration in the first detector slice.
- No absolute pixel coordinates from the user's enlarged crop.
- UNKNOWN remains UNKNOWN; marker detection does not classify a cell as WALKABLE/BLOCKED.
- Local-only processing, one action at a time, current freshness and postcondition gates retained.
- Do not publish APK or claim device/game verification from CI.

## Task 1 — Build a reviewed real-image marker dataset

- [ ] Inspect all ten native 1220x2712 minimap references, not only the supplied zoomed crop.
- [ ] Create `docs/research/dungeon-screenshots/minimap-passage-marker-annotations-v1.tsv`.
- [ ] Annotate horizontal and vertical gold bars, if present, with bounding boxes and confidence/provenance.
- [ ] Annotate hard negatives: player glyph, room outline, hatch marks, corridor edges, chest glyphs, torch/warm wall and unrelated gold UI.
- [ ] Record absent/occluded/ambiguous markers explicitly; never infer absence as a negative if the reference does not show the relevant frontier.
- [ ] Generate compact test-only minimap ROI fixtures from the existing original JPEGs through the current Gradle fixture task.

## Task 2 — RED: detector contract and hard negatives

Files:
- Add `MinimapPassageMarkerDetector.kt`.
- Add `MinimapPassageMarkerDetectorTest.kt`.
- Extend generated test resources only as needed.

Tests:
- horizontal positive;
- vertical positive;
- two independent markers in one map;
- player marker rejected;
- hollow room outline rejected;
- hatch stripes/corridor borders rejected;
- chest/object glyph rejected;
- marker adjacent to a reachable corridor accepted as a candidate;
- marker without confirmed corridor context is ambiguous/rejected;
- multiple equally plausible candidates are returned separately, never collapsed to the largest gold component;
- native/scaled coordinate mapping is invariant.

Run the focused tests and confirm expected RED before production implementation.

## Task 3 — GREEN: offline candidate detector

- [ ] Implement bounded connected-component/shape analysis over the minimap ROI.
- [ ] Use scale-relative geometry, color consistency, fill ratio and orientation; avoid fixed native pixel sizes.
- [ ] Keep candidate score explainable (shape, color, component geometry and map context).
- [ ] Return diagnostic candidates only; do not connect them to navigation decisions or taps.
- [ ] Fail closed on ambiguity and preserve the existing player/grid outputs.
- [ ] Validate all positive and negative annotations against real screenshot fixtures.

## Task 4 — Review integration policy separately

- [ ] Compare marker candidates with current straight-UNKNOWN-terminal planner on all references.
- [ ] Prove marker-center transform maps to the correct point inside the minimap.
- [ ] Specify approach side and reachability using confirmed WALKABLE cells only.
- [ ] Add same-frame route/candidate evidence to the existing navigation proposal only after detector acceptance.
- [ ] Tap exactly one marker, then verify fresh map reveal/marker change before marking it opened.
- [ ] Timeout does not infer wall/key lock; use existing deferred directed-terminal memory.
- [ ] Add policy/engine tests before enabling live marker taps.

## Task 5 — Verification and reporting

- [ ] Kotlin Core Checks and full Android unit tests pass on exact HEAD.
- [ ] Confirm CI result and APK policy before any build.
- [ ] Supervised phone test: one marked passage, tap center, observe movement, map reveal, marker change, JSONL events, and safe timeout.
- [ ] Keep PR #9/#10 open; no merge/close without explicit approval.

## Progress ledger

- 2026-12-18: inspected the supplied zoomed image. It shows two short gold bars (one horizontal, one vertical) at room/corridor boundaries. Their bright cores look approximately 3:1 in aspect ratio in this enlarged crop; this is descriptive, not a calibrated detector threshold.
- 2026-12-18: inspected repository source, existing minimap tests, 10-frame fixture-generation task, and the prior minimap-first ADR/spec. Existing live analyzer has no passage-marker semantic output. Runtime clicks remain unchanged pending native-reference annotation.
