# Door candidate-first detector design

Status: proposed next implementation after rejecting descriptor-only fallbacks. No production code is changed by this design note.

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
