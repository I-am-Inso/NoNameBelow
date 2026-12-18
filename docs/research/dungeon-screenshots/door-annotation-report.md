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

