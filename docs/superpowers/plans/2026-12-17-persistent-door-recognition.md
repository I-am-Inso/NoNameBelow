# Plan: persistent door recognition and bounded retry

Spec: `docs/superpowers/specs/2026-12-17-persistent-door-recognition-design.md`

## Global constraints

- Work only on `fix/dungeon-entry-loading-and-overlay-safety`, PR #10 stays OPEN/DRAFT, do not merge/close/retarget.
- Preserve Kotlin/Android, CPU-only on-device processing, MediaProjection and AccessibilityService.
- Do not lower global thresholds blindly or use brightness/color as a door identity signal.
- Preserve two-frame authorization, current-frame coordinates, key-lock exclusion, combat cancellation, fresh passage postcondition, floor-local memory and emergency Stop.
- Original screenshots remain under docs research/test fixtures and must not enter APK assets.
- User requirement: every new frame is analyzed; an attempted door remains an unresolved objective until resolved, safely retried, or explicitly paused.

## Task 1 — detector failure root cause and regression
1. Read the exact failing CI output for commit `35d910c`; reproduce the failure in the existing test `ordinaryDoorTemplatesRemainRecognizableUnderLocalizedWarmSpotlights`.
2. Inspect all seven door fixtures, template bounds/IDs, scan geometry, and false-positive detections under the failing spotlight.
3. Add focused negative assertions for the wrong-region candidate and ensure open arch, key lock, minimap and warm background do not become ordinary doors.
4. Run the focused test and record the expected RED before production changes.

Expected: the test demonstrates the exact illumination false negative and any false-positive collision, not merely a threshold miss.

## Task 2 — robust local door matching
1. Do not add another descriptor-only fallback. First create an annotated candidate dataset and implement a two-stage detector: geometry-based door-opening candidates, followed by a positive-vs-hard-negative classifier. Lock-symbol recognition remains an independent veto.
2. Ensure a local warm spotlight cannot shift the accepted detection to another region or promote unrelated warm scenery.
3. Preserve template IDs and normalized geometry for side/bright doors and the key-lock priority.
4. Add/extend synthetic transformations for spotlight offsets, warm/cool tint, exposure/gamma and partial shadow only where they model the observed game lighting.
5. Run all detector/resolution tests.

Expected: all positive door fixtures remain in their annotated regions at native and half resolution; locked/open/hard-negative fixtures remain non-actionable.

## Task 3 — persistent door lifecycle tests (RED first)
1. Extend `GameAutomationEngineTest` with a scenario where the door remains closed after the first tap.
2. Assert no immediate duplicate tap, two distinct post-tap closed-door frames are required, and a retry occurs only after the deadline/cooldown.
3. Assert the retry uses the latest frame's point, not the first tap's point.
4. Assert no more than three total attempts; after the limit, the engine pauses and emits a reasoned event.
5. Keep the existing successful passage, pre-tap passage rejection, side-door sequencing, combat interruption and new-floor reset tests green.
6. Add cases where the door becomes ambiguous/disappears or a lock is recognized: no retry; safe wait/pause.
7. Distinguish a completed empty semantic scan from a frame skipped by the 400 ms throttle; only completed scans can confirm presence or absence.

Expected: tests fail against the current one-shot/halt behavior before the engine is changed.

## Task 4 — implement persistent bounded lifecycle
1. Replace the permanent "attempted means forgotten" behavior with floor-local per-door attempt state.
2. Keep pending door state active while the engine observes every fresh FLOOR_MAP frame.
3. Resolve only from a new nearby passage with two independent post-tap frames.
4. On timeout, retry only when the same ordinary closed door is reconfirmed on two consecutive distinct completed semantic scans after the tap; a completed scan without the door resets the positive count, while a throttled frame changes neither count. Otherwise halt safely.
5. Enforce cooldown and three-attempt ceiling, preserve latest frame coordinates, and clear retry state only on confirmed resolution/new floor.
6. Combat cancels the in-flight attempt but does not mark the door resolved; after combat, require fresh map/door evidence before retry.
7. Keep door priority over frontier movement and ensure Stop cancels pending input.

Expected: all lifecycle tests pass; no unbounded taps, stale coordinate use, retry from retained graph evidence, or automatic continuation after uncertainty.

## Task 5 — verification and repository record
1. Run Kotlin core checks, focused detector/engine tests, full Android unit tests and debug APK build through CI.
2. Inspect full diff and workflow logs. Fix any failure with test-first changes.
3. Update ADR-009 to document retry policy and revised postcondition lifecycle.
4. Update `docs/PROJECT_ROADMAP.md` and `docs/AI_AGENT_WORKFLOW.md` to correct stale checkpoints and record exact commit, PR, CI, APK/hash, device/game status, limitations and next step.
5. Publish APK only after CI PASS for the exact source commit. Do not merge PR #10.

Expected: CI PASS on exact head; APK artifact/release and SHA-256 recorded if CI publishes; phone/game status explicitly remains untested until user verifies it.

## Review focus

- Can an ordinary door be retried if it remains closed without causing rapid repeated taps?
- Can old pre-tap evidence accidentally confirm a passage or authorize a retry?
- Are lock/open/ambiguous states guaranteed not to be tapped?
- Does every retry use a fresh frame and current target geometry?
- Can a small coordinate shift create a second door identity and evade the attempt cap?
- Does combat, pause/resume, floor change and emergency Stop preserve safe semantics?
- Do illumination invariance changes create false positives on warm scenery or the open arch?

## Detector correction checkpoint — 2026-12-17

The first CI run on the persistent-door branch exposed two detector regressions (2/217 tests): localized warm spotlight false negative and loss of the east side door at 691×1536. The correction currently committed is:

- Independent horizontal and vertical scan strides derived from scaled template width/height using 12 divisions (minimum 2 px).
- Local illumination matching uses a 2×3 grid of larger patches to retain spatial structure after downscaling and reduce sensitivity to smooth light gradients.
- The illumination fallback still requires every local patch; current floors are global 0.60, local mean 0.82 and minimum patch 0.62. The normal candidate/confirmed action thresholds remain 0.78/0.81.
- Candidate peak retention increased from 4 to 8 per template so multiple spatially distinct peaks are not prematurely discarded.
- Added a combined regression test for both side doors under warm spotlights at 691×1536. Existing wall, lock, open-arch and bright-door negatives/positives remain in the suite.

Commits: test `3a05a575beed0a5f830e6cb442539f8c9431fb58`; implementation `1ef53b413a81a4644155e941bfac7c9c6b8b253b`. CI #1023 was still executing Android unit tests at the time of the implementation checkpoint; check the latest HEAD run after documentation commits. No APK is to be created.


## Structural illumination matcher checkpoint — 2026-12-17

CI #1037 on `cf80f4c` confirmed three failures (218 tests): localized warm spotlight ordinary-door recognition, strong-warm-light key-lock recognition, and normal key-symbol recognition. Failure logs showed empty detection lists. The previous threshold/grid adjustments did not resolve the root issue.

The current implementation changes the feature representation rather than lowering the action thresholds:

- Each generated door template carries its own sample width/height. Ordinary doors/passages remain 12×18; the key-locked door uses 24×36 so the small gold emblem is not averaged away.
- For windows whose global grayscale correlation is below the existing illumination floor, compare centered X/Y gradients. Subtracting each region's mean gradient discounts smooth illumination slopes while retaining local edge layout.
- Require a strong whole-template gradient score (0.82) and a minimum local gradient score (0.52). The normal-light grayscale/local-correlation gate and action thresholds (0.78 candidate / 0.81 confirmed) remain unchanged.
- Gradient scoring runs only in the illumination fallback, not on the normal-light path.
- Added `localizedWarmSpotlightPreservesOrdinaryDoorAndKeyLockClassification` as additional regression coverage. Existing tests still cover plain warm wall, two side doors, open arch, lock classification and half-resolution geometry.

Implementation commits: `8dfed80`, `61a0615`, `e0225d6`; complete current branch tree verified at `e9c8074`. Push CI #1045 / PR CI #1046 were still executing at the time of this checkpoint. No APK was created or published, and no phone/game test was performed.

**Acceptance still pending:** all detector and full Android tests pass on the exact latest HEAD; no warm-wall/open-arch false positives; locked doors never expose ordinary tap points; both side doors remain distinct at 691×1536; runtime cost measured before physical test.


## Illumination fallback redesign — 2026-12-17

The exact-HEAD CI on `6085b473` still failed only `ordinaryDoorTemplatesRemainRecognizableUnderLocalizedWarmSpotlights` (door-reference-2; empty detections). The previous implementation calculated a 5×5 high-pass score but still required four gradient patches to pass. Thus the new descriptor could not independently rescue the curved-light case, while its per-candidate 5×5 loops and temporary arrays increased runtime.

The replacement uses a compact 3×3 Census descriptor:
- each sampled pixel is encoded by the ordering of its eight neighbours;
- template codes are precomputed once;
- candidate matching uses bit-count similarity, with no per-candidate residual arrays or 5×5 neighbourhood loops;
- the illumination path requires global Census similarity ≥0.82 and at least four of six spatial patches ≥0.60;
- normal-light grayscale matching, candidate/confirmed thresholds (0.78/0.81), locked-door priority, and NMS remain unchanged.

Research basis: LBP descriptors are invariant to monotonic grayscale transformations; Census matching is described as robust to brightness/contrast changes. CLAHE was not selected because adaptive equalization can amplify noise and distort already mixed bright/dark regions.

RED evidence: exact-head CI #1058 failed 1/219 tests on door-reference-2. The existing spotlight test remains the regression gate; the illuminated-wall, key-lock, open-arch, side-door and resolution tests remain hard guards.

Implementation is committed in the app-code parent of the documentation checkpoint. CI for the new exact HEAD is pending. No APK, phone test or in-game verification is included.


## Shape-first illumination fallback — 2026-12-17

The Census experiment on `c3d4bac` still failed two tests: door-reference-0 under a warm spotlight, and a side-door scaling test whose oracle compared the analyzer against its own possibly incorrect unscaled detections. The Census result demonstrates that monotonic-intensity invariance alone is insufficient for the spatially varying additive spotlight used by the fixture.

The next descriptor is HOG:
- unsigned 9-bin gradient-orientation histograms over a 2×3 cell grid;
- two overlapping 2×2-cell blocks with L2-Hys normalization;
- template descriptors precomputed once and candidate scratch buffers reused per template scan;
- local block similarity prevents a single bright region from dominating the whole window;
- the existing grayscale path, action thresholds, locked-door priority and overlap suppression remain in place.

The side-door resolution test now uses the known annotated centers (144,1282) and (960,1234) in the 1220×2712 source frame. It no longer treats the detector's own unscaled output as ground truth.

RED evidence: CI #1060 failed 2/219 tests on the Census experiment; the warm spotlight test failed on door-reference-0. HOG is a different shape descriptor, not another luminance filter. The full positive/hard-negative suite remains the acceptance gate.


## Architecture decision checkpoint — 2026-12-17

Experiments rejected:
- 5×5 high-pass + gradient: 1/219 regression remained and test runtime increased.
- Census/LBP: 2/219 failures; the spatially varying additive spotlight was not handled reliably.
- HOG-only fallback: 5/219 failures, including false ordinary doors on key-locked imagery and open-arch confusion.

Do not attempt a fourth pixel-descriptor swap or threshold relaxation. The positive-only sliding-window template matcher is the wrong boundary: it scans too much unrelated screen area and has no calibrated negative class. The next implementation must:
1. annotate all available screenshot positives and hard negatives;
2. generate geometrically plausible doorway candidates from wall/arch boundaries;
3. classify only those candidates with a discriminative positive/negative descriptor;
4. keep key-lock recognition as a mandatory separate veto;
5. measure per-frame precision/recall and false-positive count, including spotlight and 691×1536 variants.

The detector returns no actionable target when candidate class or lock state is uncertain. This plan change requires a fresh RED test on annotated fixtures before production code.


## Baseline verification and candidate-first redesign — 2026-12-17

Exact restored HEAD `489885456de51f8a84c7dfa395318d4552c4fce0`:
- Push CI #1063 and PR CI #1064 both completed with 218/219 Android tests; only `ordinaryDoorTemplatesRemainRecognizableUnderLocalizedWarmSpotlights` fails on door-reference-2. Kotlin core checks pass. PR runtime 5m18s, push 6m17s. APK build/publish skipped.
- The side-door 691×1536 test now compares against annotated source centers (144,1282) and (960,1234), and passes.
- The HOG experiment was reverted after 5/219 failures; the Census experiment was reverted after 2/219 failures.

Repository inspection:
- `app/build.gradle.kts` generates positive templates for ordinary doors, a locked door, an open arch and a bright side-door appearance. There is no hard-negative template/class for wall, floor, torch, crate, player or UI.
- `DoorPassageAnalyzer` scans almost the whole main-field ROI and applies NMS only to overlapping windows.
- `MinimapFrameAnalyzer` only labels minimap pixels WALKABLE/UNKNOWN and locates the player marker. It does not expose wall or door geometry in the main game field.
- `FloorSemanticGraph` already requires evidence from two independent frames; this protects timing but cannot correct a stable false visual classification.

Next implementation order:
1. Create a versioned annotation manifest for every available 1220×2712 screenshot: ordinary door boxes, key-locked door, open passage and hard-negative windows (wall, floor, torch, crate, player, HUD/minimap). Keep source-image coordinates and stable IDs.
2. Build a JVM test report that checks localization against annotations, not merely `any { CLOSED_DOOR }`; report per-frame precision/recall, false positives and missed objects at native and 691×1536 sizes.
3. Generate candidate windows only from plausible doorway geometry in the main game-field ROI. Do not assume the minimap segmentation is a wall map.
4. Classify candidates against both positive and hard-negative examples. Keep key-symbol recognition as a separate veto; if key/ordinary state is ambiguous, emit no ordinary tap point.
5. Mine new hard negatives from false-positive candidate windows and repeat the full suite. No threshold tuning without a labeled report.

Acceptance: all annotated ordinary doors localized; no ordinary-door result in locked/open/negative boxes; zero actionable tap points for uncertain lock state; performance measured before device test.


## Door annotation v1 and evaluation — 2026-12-17

- Added `docs/research/dungeon-screenshots/door-annotations-v1.tsv` as the source of positive door/passage template ROIs and initial hard negatives. It covers 14 full-screen source frames: 8 ordinary doors, one key-locked door, one open passage, 15 hard-negative regions and one lock-emblem subregion.
- Build-time generation now reads door template IDs/states/coordinates from the TSV and copies it only to generated JVM test resources. Original screenshots remain docs-only and are not added to APK assets.
- Added manifest validation and annotated geometry/negative-region tests. The first run (#1075/#1076) had 222 tests and 2 failures: the known localized warm spotlight false negative, plus an oracle that incorrectly required exact template ID despite correct geometric localization. The oracle is corrected to match semantic class and source-image region.
- See `docs/research/dungeon-screenshots/door-annotation-report.md` for the annotation inventory, first CI result and limitations.
- Nine scenery negatives are coarse; positive ROIs are template crops, not exact object masks. Do not use this v1 set as a fully reviewed training dataset.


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

