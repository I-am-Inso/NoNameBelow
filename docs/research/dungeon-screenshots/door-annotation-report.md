# Door annotation and detector evaluation report — v1

Date: 2026-12-17  
Branch: `fix/dungeon-entry-loading-and-overlay-safety`  
Dataset: `door-annotations-v1.tsv`

## Dataset inventory

All source images remain original, full-screen JPEGs under `docs/research/dungeon-screenshots/`. They are 1220×2712 and are never packaged into the APK.

| Measure | Count |
|---|---:|
| Original reference frames | 14 |
| Ordinary closed-door instances | 8 |
| Key-locked door instances | 1 |
| Open-passage instances | 1 |
| Hard-negative regions | 15 |
| Lock-emblem subregions | 1 |
| Total annotation rows | 26 |

The 8 ordinary instances cover north/south placements, two independent side doors, and the bright side-door appearance. The negative regions include a player, floor, wall, crate, three torch/warm-wall regions, three world chests and three reward-modal screens.

## Annotation provenance

- `high`: existing template ROI selected in the original build-time generator, or the existing chest template ROI.
- `medium`: screen-level reward-modal/UI region. This is a broad exclusion region, not a pixel-perfect segmentation.
- `coarse`: manually estimated scenery region (player/floor/wall/crate/torch). These are useful first hard negatives, but require more precise review before model training.

Positive boxes are template crops, not exact object masks. They provide a bounded localization tolerance; they must not be interpreted as precise object contours or tap coordinates.

## Automated checks

`DoorAnnotationManifestTest` checks:
- all 14 source frames are represented once;
- all dimensions and source indices are valid;
- every box is inside the source image and has positive area;
- expected class counts are present;
- generated `DoorPassageTemplateBank` IDs are derived from the manifest.

`DoorPassageAnalyzerTest` checks:
- each annotated positive is detected in its own region by semantic class;
- hard-negative and lock-emblem regions do not contain ordinary closed-door targets;
- open-passage regions do not become ordinary closed-door targets.

The test intentionally matches by class and annotated geometry, not by template ID. A detector may correctly localize a door using another visually similar template; template identity is not ground truth.

## First evaluation result

CI on commit `ebf7cc5`:
- Kotlin core checks: PASS.
- Android unit tests: 222 total, 2 failed.
- Existing unresolved regression: `ordinaryDoorTemplatesRemainRecognizableUnderLocalizedWarmSpotlights`; door-reference-2 returns no detections.
- New localization test initially failed because it required the exact template ID `closed-north-b`; the analyzer detected the door at the correct annotated coordinates using `closed-north-a`. This is a test-oracle defect, not a localization failure, and the test is corrected to use semantic class plus annotated geometry.
- Runtime: 7m54s. APK steps skipped.

The corrected exact-HEAD CI is the next verification gate. No detector improvement is claimed from this report alone.

## Limitations and next work

1. The negative set is an initial hard-negative sample, not exhaustive coverage of all walls, lighting, furniture and camera positions.
2. The current source set contains no paired before/after frame of the same door opening.
3. The 9 coarse scenery regions need a second annotation review before being treated as high-confidence training labels.
4. The current positive-only sliding-window detector remains in production; a candidate-first classifier has not yet been implemented.
5. No phone or in-game verification has been performed.

Next: run the corrected annotation tests, inspect any false-positive region reports, then implement a bounded doorway candidate generator and evaluate it against this manifest before changing tap authorization.
