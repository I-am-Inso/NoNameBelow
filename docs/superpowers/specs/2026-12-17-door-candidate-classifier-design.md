# Door candidate-first detector design

Status: deferred research; experimental geometry generator removed from active source/CI on 2026-12-17. No production code is changed by this design note.

## Evidence and current failure

The restored detector is the least-regressive known version, but exact-head CI remains 218/219. The sole failure is the ordinary-door spotlight regression on door-reference-2.

Two alternative descriptor-only experiments were rejected:
- Census/LBP: 217/219, including the spotlight regression moving to door-reference-0.
- HOG-only fallback: 214/219, with false closed-door detections on a key-lock scene, open-arch confusion and lost semantic tap-point coverage.

The code generator currently produces positive examples only: ordinary closed doors, one key-locked door, one open arch and one bright side-door variant. It does not provide a calibrated negative class for walls, floor, torches, crates, player or UI.

The sliding-window detector searches nearly the entire game field. NMS only suppresses overlapping windows; it cannot distinguish a door from a visually similar non-door patch at another location. Temporal confirmation over two frames cannot fix a stable visual false positive.

## Existing components and boundaries

- `DoorPassageAnalyzer`: main-field visual detector and normalized bounds.
- `FloorSemanticGraph`: two-independent-frame confirmation and floor-local association; retain this safety boundary.
- `DungeonScreenRecognizer`: throttles semantic scans and publishes observations.
- `MinimapFrameAnalyzer`: classifies minimap cells WALKABLE/UNKNOWN and locates the player marker. It is not a main-field wall/door geometry detector and must not be reused as if it were one.

## Proposed pipeline

1. **Frame and region validation**
   - Keep the current main-field ROI and overlay exclusions.
   - Reject stale/invalid frames and preserve the existing 1220×2712 to 691×1536 scale contract.

2. **Doorway candidate generation**
   - Work on the main game-field pixels, not the minimap.
   - Generate a bounded set of plausible doorway boxes from arch/frame edges, paired vertical boundaries and panel/opening geometry.
   - Apply conservative size/aspect-ratio and scene-region constraints derived from the annotation set.
   - Do not run a full-frame positive-template search as the final decision stage.

3. **Discriminative candidate classification**
   - Use the annotated positive and hard-negative windows.
   - Evaluate a descriptor/classifier only inside candidate boxes.
   - A candidate must beat the negative class by a calibrated margin; a positive similarity score alone is insufficient.
   - Feature choice (HOG, normalized gradients, local texture, or a compact CPU model) is selected by measured validation, not by preference or literature alone.

4. **Independent lock veto**
   - Detect the key emblem inside a confirmed doorway candidate.
   - If a key emblem is present or lock state is uncertain, never emit an ordinary closed-door target point.
   - Preserve `KEY_LOCKED_DOOR` semantics with no ordinary tap point.

5. **Temporal confirmation**
   - Keep the existing requirement for two distinct captured frames in `FloorSemanticGraph`.
   - A stable candidate must still pass the visual negative-class check on each frame.

## Annotation manifest

Use source-image pixel coordinates and stable image IDs. For each screenshot record:
- ordinary closed-door boxes (one or more);
- key-locked-door box and optional key-emblem sub-box;
- open-passage boxes;
- hard-negative windows: wall, floor, torch, crate, player, HUD/minimap and other recurring lookalikes.

Negative windows must be similar in size and aspect ratio to positive windows. Start with manually reviewed examples, then add hard negatives mined from actual false-positive candidate windows. Do not silently label unreviewed crops as negative.

Synthetic augmentations (localized warm/cool spotlights, gamma/exposure, shadows) are applied only after source annotations are reviewed, and must preserve the same class labels.

## Evaluation and acceptance

Tests must report per-frame:
- annotated-object recall and localization error/IoU;
- false closed-door detections outside positive boxes;
- false ordinary-door detections in key-locked, open-passage and hard-negative boxes;
- missed ordinary doors under localized spotlights;
- runtime per frame.

Run at both 1220×2712 and 691×1536. Do not accept a detector because it finds at least one door somewhere in the frame. Freeze localization and false-positive criteria before tuning.

Safety acceptance:
- no ordinary tap point for a key-locked or uncertain candidate;
- no ordinary tap point for open passages or hard negatives;
- no automatic tap on a candidate that fails two-frame confirmation.

## Next concrete task

Create the annotation manifest and a JVM test report from the existing repository screenshots. Only after the report exposes the full positive/negative error profile should the candidate generator and classifier be implemented.


## Dataset checkpoint — 2026-12-17

The first annotation manifest is `docs/research/dungeon-screenshots/door-annotations-v1.tsv`. It contains 14 source frames, 10 positive instances, 15 hard-negative regions and one lock-emblem subregion. The build-time template bank now derives its positive IDs and source ROIs from this manifest; test resources receive the TSV, while original JPEGs remain outside APK assets.

The JVM tests verify schema/bounds/template parity, positive localization by semantic class and annotated geometry, and absence of ordinary-door targets in hard-negative/lock regions. Template IDs are intentionally not used as localization ground truth.

First CI #1075/#1076: 222 tests, 2 failures. One is the known door-reference-2 localized warm spotlight false negative. The other was a test oracle requiring the exact `closed-north-b` template ID even though `closed-north-a` detected the object at the correct location; that oracle is corrected.

See `docs/research/dungeon-screenshots/door-annotation-report.md`. The 9 coarse scenery negatives need review; positive boxes are crop ROIs, not exact segmentation masks. Candidate-first detector implementation remains pending.


## Актуальная контрольная точка — 2026-12-17 (high-pass spotlight gate correction; CI startup blocked)

- **Branch / PR:** `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, PR #9 OPEN/DRAFT. No merge/close/retarget.
- **Exact app/test HEAD:** `25c7b88c460bfec0c7479f2c772df6d83a7cb628`. Test-first commit `5aee514608d67d90d3db7f369002ed154812a728` adds a focused regression for door-reference-2 under localized warm spotlight; implementation commit `25c7b88c460bfec0c7479f2c772df6d83a7cb628`.
- **Root cause in current matcher:** the 5×5 high-pass correlation was calculated but could not independently validate a candidate. The acceptance branch took `max(gradientScore, highPassScore)` and then unconditionally required at least 4/6 gradient patches. A spotlight can damage those gradients while the high-pass residual structure still matches, so the high-pass score was vetoed by an unrelated second condition.
- **Code correction:** high-pass correlation (existing descriptor, not a new fallback) now independently passes the same 0.82 whole-structure floor. Gradient correlation still requires both the same 0.82 floor and 4/6 local patches. If neither route qualifies, the candidate is rejected. Candidate/confirmed thresholds 0.78/0.81 are unchanged; key-lock, open-passage, hard-negative, NMS and two-frame graph rules were not changed.
- **Regression test:** `highPassStructureKeepsThirdNorthDoorUnderLocalizedWarmSpotlight` targets door-reference-2 at the annotated source center; the broader five-door spotlight test and warm-wall/key-lock/open-arch/negative tests remain in the suite.
- **CI status:** latest workflow runs #1085/#1086 (test-only HEAD) and #1087/#1088 (implementation HEAD) were marked FAILURE within 3–4 seconds. Their workflow jobs returned `steps=null` and `logs_url=null`; rerunning the PR job twice reproduced the same pre-step failure. This is a runner/job-startup failure, not evidence that the Android tests passed or failed. The last actual Android test execution remains CI #1084: 222 tests, one failure on the old coupled high-pass/gradient gate, runtime 6m29s; Kotlin core checks PASS. Exact-head verification of the correction is therefore **pending**.
- **Candidate-first status:** `DoorwayCandidateGenerator` exists and its geometry coverage test is present, but it is not yet connected to `DoorPassageAnalyzer`. This correction is a minimal fix to the known blocker, not completion of the proposed candidate-first pipeline.
- **APK:** skipped by `[no-apk]`; no APK/Release created. Phone/game not tested.
- **Next:** obtain a real Android unit-test run on exact HEAD `25c7b88`; verify door-reference-2 plus wall/key/open/hard-negative/side-door guards. If runner startup remains broken, diagnose CI infrastructure separately rather than interpreting it as detector evidence. Then measure detector runtime and continue candidate-first integration.

---



## Decision — 2026-12-17: defer candidate-first pipeline

The prototype `DoorwayCandidateGenerator` failed its annotated coverage test for `closed-north-a` in `door-reference-0` after the curved-arch scoring experiment. Exact CI #1129/#1130 reported 233/234 Android tests passing; the only failure was this geometry-only proposal test. Repository inspection confirms the generator was not connected to the active `DoorPassageAnalyzer`, `DungeonScreenRecognizer`, or minimap-first navigation path. The game's ordinary-door pathfinding is invoked by tapping a safe connected dark minimap frontier.

Decision: remove the unused prototype and its single failing test from the required application suite rather than continue tuning an unintegrated proposal heuristic. Retain this document as research context. Do not reintroduce the algorithm into runtime or required CI until a real requirement (for example, key-locked door recognition) exists, a reviewed positive/hard-negative dataset is available, and candidate recall/false-positive/runtime criteria are measured. This is a scope reduction, not a claim that the candidate generator was fixed.
