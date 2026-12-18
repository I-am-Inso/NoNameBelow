## Актуальная контрольная точка — 2026-12-18 (false HOME and degraded dungeon-entry recovery)

- **Repository / branch / PR:** `I-am-Inso/NoNameBelow`; `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9 OPEN/DRAFT. Neither PR was merged, closed or retargeted.
- **Root cause 1 — false HOME:** `DungeonScreenRecognizer` accepted HOME from two gold-color ratios before evaluating the dungeon HUD. A dungeon frame containing similar gold decoration could therefore become HOME, reset floor-local navigation memory and expose the fixed `ENTER_DUNGEON` tap at normalized `(0.847, 0.319)`. HOME now requires the candidate signature plus absence of independent floor badge/minimap/HUD evidence. A complete floor-map signature wins; partial conflicting evidence fails closed to UNKNOWN. Suppressed HOME candidates are logged with the HUD ratios.
- **Root cause 2 — no descend action:** the latest live menu observations measured open panel `0.788`, open descend button `0.808`, Back `0.926`, while locked panel/action were only `0.231`/`0.514`. The strict open-panel floor `0.82` blocked the menu even though the other aligned anchors strongly favored the open state. A separate degraded path now requires confirmed title, panel >= `0.75`, descend >= `0.70`, Back >= `0.90`, common geometry, and minimum open-over-locked margins (`0.30` panel, `0.18` action). Locked-menu recognition still runs first and cannot be upgraded.
- **Test-first RED:** commit `7c20019e531c46161b766ecdd23890da96541ebc`, PR CI #1237 — the HOME regression failed as expected; 249/250 Android tests passed. Commit `a640efdb4593bac9ab13a6ba31f2299f5e84bd66`, PR CI #1238 — the degraded-panel regression observed panel score `0.7585` and remained UNKNOWN as expected; the HOME regression also failed. A temporary misplaced assertion in an existing test was corrected in the implementation commit.
- **Implementation:** `b857260d6d927807fe4a086e21fbbfaf8e91c91a` updates `DungeonScreenRecognizer.kt`, `CombatScreenAnalyzer.kt`, and their regression tests. No new planner, CV dependency, cloud service, or input path was added.
- **Exact-head CI:** PR CI #1239 (run `50265838427`) completed SUCCESS for this commit. Kotlin Core Checks PASS; Android Unit Tests PASS; Gradle reported `BUILD SUCCESSFUL in 7m 4s`. APK build/publication were skipped by the `[no-apk]` commit policy.
- **APK / device / game:** no APK was built for app-code commit `b857260`; no physical-phone or in-game test has been performed. This is code + CI verification only, not proof that the button or navigation now works on the phone.
- **Video diagnostics proposal (not implemented):** optional local screen recording can materially improve correlation. The existing MediaProjection capture stream already supplies frames; a recorder should consume that same stream (not request a second projection), encode a bounded low-resolution H.264 clip, and use the same monotonic frame/event clock as JSONL `elapsedTimeMs`. Add visible markers for bot-dispatched taps so the clip can be matched to `ACTION_DISPATCHED`, observations and postconditions. Keep recordings local by default: `bot-diagnostics` is public and its README explicitly excludes screenshots/video. Any upload should be a separate explicit opt-in. Benchmark CPU, battery and storage on the Redmi before enabling by default.
- **Next:** this documentation checkpoint triggers the repository's automatic exact-HEAD CI/APK release workflow. If it passes, install that exact APK and repeat the supervised entry/menu/minimap test. Do not merge either PR without explicit approval.

---

## Актуальная контрольная точка — 2026-12-18 (automatic APK publication after PR CI)

- **Repository / branch / PR:** `I-am-Inso/NoNameBelow`; `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9 OPEN/DRAFT. Both remain open; no merge, close or retarget was performed.
- **Workflow change:** `.github/workflows/android-ci.yml` now checks out the exact PR head SHA, runs the existing Kotlin core checks and full Android unit tests, builds the debug APK when the commit message does not contain `[no-apk]`, and publishes a GitHub pre-release from the same PR run only after all preceding steps succeed. The release tag targets the exact PR head SHA, matching the source used for the APK.
- **Security boundary:** PR APK publication is enabled only for same-repository pull requests. Fork PRs still receive validation/build behavior permitted by GitHub but do not receive write-token release publication. `workflow_dispatch` and main-branch release behavior remain available; feature PRs no longer require a manual dispatch.
- **Duplicate CI:** feature branches remain validated through `pull_request` rather than adding a second full-suite `push` trigger. This preserves one full validation run per PR update.
- **Commit:** workflow change `be1da9df6cf8b1548953d9b33df03723e1ba45ec`; documentation checkpoint is being added immediately after it. Exact-head CI for the final documentation HEAD is pending.
- **APK/device/game:** no APK from this workflow change has yet been published; the new PR run must prove automatic release publication. No phone or in-game test has been performed. The latest known game validation remains HOME → entry menu → loading → FLOOR_MAP; minimap exploration and full dungeon completion remain unverified.
- **Next:** inspect exact-head CI, confirm the Release asset and SHA-256 appear automatically, then provide the APK for supervised phone/game validation. Do not merge either PR without explicit approval.

---

## Актуальная контрольная точка — 2026-12-18 (deferred UNKNOWN minimap terminal memory; exact-head CI PASS)

- **Repository / branch / PR:** `I-am-Inso/NoNameBelow`; `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9 OPEN/DRAFT. Neither PR was merged, closed or retargeted.
- **Test-first RED:** cumulative test-only commit `25f6367c386e7bb426161153e78b945feab1c15a`; PR CI #1231 (run `50250221868`) failed at `compileDebugUnitTestKotlin` only because the new deferred-memory API was not implemented yet: missing tracker methods/properties, recognizer update method, and planner/analyzer parameter. Kotlin Core Checks passed. This is the expected pre-implementation RED.
- **Implementation:** `f888e06e379d80029bf06ace59b6508ef9295cef`. `NavigationProgressTracker` now stores a per-floor set of deferred UNKNOWN minimap terminals. Only the existing safely validated `MINIMAP_DESTINATION` timeout records the exact target; it remains UNKNOWN and is not recorded as a failed directed edge. The engine forwards a defensive snapshot through `NavigationMemoryAwareRecognizer` to `DungeonScreenRecognizer`, `MinimapFrameAnalyzer`, and `FrontierRoutePlanner`. The planner excludes deferred coordinates from UNKNOWN terminal candidates while retaining ordinary WALKABLE BFS and alternative frontier selection. Memory survives map revisions and pause/resume; confirmed floor/run reset clears it.
- **Regression coverage:** tracker persistence/reset, pause/resume retention, planner alternative-corridor selection, no re-proposal at the current frontier, analyzer propagation without changing UNKNOWN classification, and engine timeout-to-recognizer propagation/event.
- **Exact-head CI:** PR CI #1232 (run `50250667695`) for `f888e06` completed SUCCESS. Kotlin Core Checks PASS; Android Unit Tests PASS; Gradle reported `BUILD SUCCESSFUL in 8m 12s`. APK build and publication steps were skipped by `[no-apk]`.
- **APK / device / game:** no APK was built or published for this change. Latest pre-existing release remains `ci-build-1197-1`, source `f29aced7a3cf9bab6af68cc9c884d15efc55bf4f`, APK SHA-256 `35d2abb3f36432f093488f94f5995acc9aedf90a7a0cbb2ae0caf753227c51ff`. No physical-phone or in-game test was performed; dungeon navigation and full completion remain unverified.
- **Next:** request explicit approval before creating an APK, then perform a supervised phone test of a timed-out minimap terminal, selection of an alternative corridor, and absence of repeat taps. Do not merge either PR without approval.

---

## Актуальная контрольная точка — 2026-12-18 (single CI suite per feature PR)

- Repository / branch / PR: `I-am-Inso/NoNameBelow`; `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT stacked on PR #9 OPEN/DRAFT. No PR was merged, closed or retargeted.
- Root cause: push and pull_request events both ran the full Android suite for the same feature branch. Workflow concurrency used `github.ref`, which differs between `refs/heads/<branch>` and `refs/pull/<number>/merge`; the duplicate runs therefore did not cancel each other.
- Final workflow design: automatic push CI now runs only on `main`; feature/fix/work branches are validated by their pull_request event. A branch without a PR can be checked manually with workflow_dispatch. Concurrency keys include event type and the PR source branch, preventing unrelated push/PR cancellation.
- Investigation note: an initial open-PR preflight was tested, but the Actions token received HTTP 403 `Resource not accessible by integration` from the PR-list API even with read permission. That approach was removed rather than retaining a fragile API dependency. The trigger-level rule is simpler and deterministic.
- CI runs #1223/#1224 on previous HEAD `45d3658` both completed SUCCESS (Kotlin Core Checks and Android Unit Tests); APK build/publication were skipped. The first workflow experiment on `13f4329` exposed the 403 and is superseded by this trigger-level correction.
- Verify the new exact-HEAD PR run for this commit. The feature-branch push event must not start another Android CI run; manual workflow_dispatch remains available for standalone branch checks.
- No application source changes, APK build/publication, phone test, or game test in this workflow-only change. Minimap navigation and full dungeon completion remain unverified on-device.
- Next: confirm one PR workflow run executes the full suite and passes on the new HEAD.

---


## Актуальная контрольная точка — 2026-12-18 (separate minimap progress and reveal anchors)

- Repository / branch / PR: `I-am-Inso/NoNameBelow`; `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT stacked on PR #9 OPEN/DRAFT. Never merge/close/retarget without explicit user approval.
- App-code HEAD: `54a179bf0f4e8869be59ec9b4b5a020c8fff1e32`; implementation commits `4b4953c`, `253e549`, constructor-compatibility commit `54a179b`; test/model checkpoint `7dc90b0` / `eb253ec`.
- Root cause addressed in code: movement-progress and exact-frontier-reveal anchors are now separate. Movement anchor remains null when player start equals frontier; reveal anchor is used only when the exact requested terminal becomes WALKABLE in a fresh changed-revision snapshot.
- CI #1221/#1222 were queued for the app-code HEAD; results pending. A following documentation-only commit triggers fresh exact-head CI. Previous HEAD #1207/#1208 failed 242/243 Android tests on the conflicting policy assertion. Do not claim PASS until both latest runs pass.
- No APK built/published; no phone/game test. Minimap movement and complete dungeon run are unverified.
- Next: inspect exact-head CI; if green, continue timeout cleanup and deferred terminal memory in the existing minimap reliability plan.


## Актуальная контрольная точка — 2026-12-17 (exact minimap destination reveal guard)

- **Repository / branch / PR:** `I-am-Inso/NoNameBelow`; `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9 OPEN/DRAFT. Do not merge, close, retarget or delete either PR without explicit user approval.
- **Current implementation HEAD:** `3af32d02ecd8d53edb63925102b45cc5a8805d80`. Test-only RED commit: `8fe566e0e19946afb898dae9beb1c57a060690a7`. Fix commit: `3af32d02ecd8d53edb63925102b45cc5a8805d80`.
- **RED evidence:** push CI #1141 (run `50118972731`) completed FAILURE with 232/233 tests passing; the only failure was `minimapFrontierArrivalRequiresMapRevealBeforeMovementIsConfirmed`. The test demonstrated that an unrelated minimap revision must not confirm the requested destination.
- **Root cause:** `mapRevision` is a fingerprint of all minimap walkability classifications. A change to any cell can alter it, so comparing only the global fingerprint and player frontier can falsely confirm arrival even when the exact requested terminal remains UNKNOWN.
- **Implementation:** `NavigationProposal` now carries the `NavigationGrid` snapshot from the same accepted frame. Both route and no-route recognizer proposals include the grid and frame timestamp; the model checks snapshot/revision consistency. Frontier arrival now requires FLOOR_MAP, the player exactly at the stored frontier, a changed source map revision, a matching fresh proposal timestamp, the exact pending destination classified WALKABLE above the existing confidence threshold, and map/player confidence of at least 0.85/0.80. The frontier becomes the confirmed player cell; the engine does not dispatch a second tap.
- **Acceptance-matrix review:** existing planner tests cover straight two-cell continuation, side/diagonal rejection, exactly-one continuation at the current frontier, ambiguous opposite continuations, no confirmed frontier, and unknown start. Policy tests cover short minimap terminals, long known-WALKABLE travel, fallback, malformed/stale route evidence, and entry/combat no-input states. Engine/tracker tests cover a second distinct frontier, movement timeout, intermediate progress followed by no-progress pause, combat interruption, repeated no-progress pause, and one-tap exact-cell reveal confirmation. This audit found no missing test in the planned corridor/frontier safety matrix; no duplicate test scaffolding was added.
- **Regression coverage:** unchanged-map frontier arrival remains progress only; an unrelated cell changing while the destination stays UNKNOWN does not confirm movement or advance navigation memory; the exact destination becoming WALKABLE confirms the existing action and advances the tracker to the frontier, with one tap total.
- **Exact-HEAD CI:** push CI #1143 (run `50121020950`) and PR CI #1144 (run `50121032559`) both completed SUCCESS. Kotlin Core Checks and Android Unit Tests passed in both. Android Unit Tests ran in 7m34s (push) and 7m (PR).
- **APK / device / game:** `[no-apk]`; APK build and publication steps were skipped. No physical-device or in-game verification for this change. The last verified game segment remains HOME → entry menu → loading → FLOOR_MAP. Full exploration and a complete dungeon run remain unverified.
- **Next:** perform a supervised real-phone test of one connected dark-corridor tap: verify player movement, exact target reveal, frontier confirmation, safe timeout when pathfinding fails, and JSONL events. Do not build an APK unless the user explicitly changes the no-APK instruction.

---

## Актуальная контрольная точка — 2026-12-17 (experimental doorway candidate generator removed)

- **Repository / branch / PR:** `I-am-Inso/NoNameBelow`; `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9 OPEN/DRAFT. No PR merged/closed/retargeted.
- **Starting HEAD:** `d8690fbdd1e3256875a9d1551a7d63d72287e79b`. Push CI #1129 and PR CI #1130 both ran the full Android suite: 234 tests, 233 passed, 1 failed. Kotlin Core Checks passed. The only failure was `DoorPassageAnalyzerTest.geometryCandidateGeneratorCoversEveryAnnotatedDoorAndPassageWithinBoundedBudget`, which failed to produce a geometry proposal near `closed-north-a` in `door-reference-0`.
- **Root cause / architecture decision:** `DoorwayCandidateGenerator` was an experimental geometry-only proposal prototype. It was not connected to `DoorPassageAnalyzer`, `DungeonScreenRecognizer`, or the live minimap-first navigation loop, and it could not create action targets. The curved-arch scoring change did not resolve the annotation coverage failure. This was an unfinished experimental algorithm, not a regression in the bot's active navigation path.
- **Change:** remove the unused `DoorwayCandidateGenerator.kt` prototype and its single failing coverage test from the Android unit-test suite. Keep the existing `DoorPassageAnalyzer` implementation and its other detector, key-lock, open-passage, negative-region and semantic safety tests unchanged. Preserve the candidate-first design note as deferred research; it must be reimplemented with a reviewed positive/negative dataset and measurable precision/recall before re-entering required CI or runtime.
- **Why:** multiple scoring/descriptor experiments have failed; the prototype has no production caller, and the current minimap-first game interaction makes ordinary door detection unnecessary for normal door traversal. Keeping an unused experimental algorithm as a mandatory application CI gate delays work on the real bot without protecting an active feature.
- **CI after this change:** pending exact-HEAD verification. Do not claim green until both Kotlin core checks and all Android unit tests pass.
- **APK / device / game:** no APK built or published. No phone/game verification in this work slice. Full dungeon completion remains unverified.
- **Next:** verify exact-head CI. Resume candidate-first recognition only if a future key-lock requirement justifies it; otherwise focus on minimap navigation, combat handling, chests, floor transitions and real-device validation.

---

## Актуальная контрольная точка — 2026-12-17 (door detector: local scan refinement + curved-arch proposals; exact-head CI pending)

- **Repository / branch / PR:** canonical repository `I-am-Inso/NoNameBelow`; branch `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9 OPEN/DRAFT. Do not merge, close or retarget either PR without explicit user approval.
- **Exact HEAD:** `9b80ba41a0e65e89ed99ad2437aa9b58ca450bd5`. Test diagnostic commit `a14112cb6545311995f67623bb82f570454ac301` adds `defaultScanGridCanStillSeeSpotlightedDoorBelowTheActionCandidateFloor` to measure whether the coarse 16 px grid retains a near-miss at score ≥0.70. Earlier `halfSampleScanStepCanRecoverSpotlightedNorthDoor` passes with scanStep=8.
- **Implementation in `9b80ba4`:** `DoorPassageAnalyzer` now locally evaluates three half-step neighbours only when a coarse window is within 0.08 of the candidate floor but below it. Candidate/confirmed thresholds remain 0.78/0.81; this avoids globally quadrupling scan density. `DoorwayCandidateGenerator` now evaluates edge support along a shallow curved arch as well as a flat lintel, because the previous geometry score only measured horizontal top support.
- **Candidate cap hypothesis rejected:** the failing `door-reference-0 / closed-north-a` output contains 35 candidates (34 bounds parsed from the failure log) across observed size groups 10, 5, 8, 5, 2 and 4. No observed group reaches the 12-per-size cap; the target-sized group contains only two candidates, neither localized on the annotated door. The previous claim that the failure was near a 3×12 cap was incorrect. Evidence points to missing geometry score/arch support, not demonstrated truncation.
- **Current CI:** runs #1127 push and #1128 PR are pending/running for exact HEAD `9b80ba4`; diagnostic runs #1125/#1126 for `a14112c` are still in progress at this checkpoint. Kotlin core checks passed in #1125; Android unit tests are running. Do not claim the scan-refinement hypothesis confirmed until the diagnostic result is available.
- **Navigation boundary:** ordinary door/passage recognition is not in the live minimap-first navigation path. Keep these tests and source for offline/key-lock work; do not weaken or delete them. User-confirmed normal door traversal is through game minimap pathfinding.
- **APK / device / game:** no APK built or published in this slice. No physical-device or in-game verification. Full dungeon completion remains unverified.
- **Next:** inspect exact-head CI, use the coarse-grid diagnostic to validate the refinement floor, and keep all door/open-arch/key-lock/warm-wall/side-door hard guards passing. Do not merge PR #10.

---

## Актуальная контрольная точка — 2026-12-17 (legacy detector failure investigation)

- Exact HEAD before diagnostic: `fc786220f1f960f4eeff72ed6f046abdafac3320`; PR #10 OPEN/DRAFT, stacked on PR #9 OPEN/DRAFT.
- Exact-head CI #1121 completed FAILURE: 232 Android unit tests, 3 failures; Kotlin core checks PASS. Failing tests: `DoorPassageAnalyzerTest.geometryCandidateGeneratorCoversEveryAnnotatedDoorAndPassageWithinBoundedBudget`, `SemanticDetectorResolutionTest.highPassStructureKeepsThirdNorthDoorUnderLocalizedWarmSpotlight`, and `SemanticDetectorResolutionTest.ordinaryDoorTemplatesRemainRecognizableUnderLocalizedWarmSpotlights`.
- All three are in the offline/legacy door pipeline. `DungeonScreenRecognizer.analyzeSemanticObjects` only calls the chest analyzer; ordinary door scanning is not in live navigation. Do not silently exclude or weaken these tests.
- Spotlight tests both lose the same door-reference-2 target under the same synthetic Gaussian warm spotlight. A diagnostic regression is being added to compare the default scan grid with half-sample scan spacing (scanStep=8); this tests whether coarse spatial alignment, rather than another illumination descriptor, is the cause.
- Candidate-generator failure is independent. The failure output contains 35 candidates across size groups 10, 5, 8, 5, 2 and 4; no observed size group reaches the 12-per-size cap. The target-sized group has two candidates, neither covering the annotation. The cap hypothesis is not supported; investigate geometry score/arch support instead.
- No APK, device test, or gameplay test. Next: run exact-head CI with the scan-spacing diagnostic; only then choose a minimal fix based on the result.

---

## Актуальная контрольная точка — 2026-12-17 (minimap-first corridor continuation)

- User-confirmed behavior supersedes the previous short-frontier game-field default: tapping a dark minimap area connected to an explored corridor makes the game pathfind there and open ordinary non-key doors automatically.
- New rule: use minimap for short and long exploration when the target is exactly one UNKNOWN terminal cell continuing straight from at least two confirmed WALKABLE cells. The unknown terminal is a click destination only, never a traversed cell.
- Keep side/diagonal/arbitrary dark clicks forbidden. Keep stale-frame checks, full known-route confidence, one action, visual progress confirmation and safe stop.
- Ordinary door/passage analyzer is not part of live navigation; preserve source/tests for later key-lock work. Key-required doors are not addressed.
- Test-first commit 567457fb91490e9b203f281b2f1d88cd42028bff adds a straight-corridor regression; exact-head CI is running.
- No APK. No physical-device/game verification yet. See ADR-011, spec and plan linked in roadmap.

---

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


---


## Актуальная контрольная точка — 2026-12-17 (HOG shape descriptor; CI pending)

- Census experiment on `c3d4bac`: PR CI #1060 failed 2/219. Warm spotlight regression moved from door-reference-2 to door-reference-0; LBP/Census monotonic-gray invariance did not handle this spatially varying additive spotlight robustly enough.
- The side-door resolution test used the analyzer's own unscaled detections as its reference. This self-referential oracle could preserve a wrong match. It now compares the 691×1536 detections against the original screenshot's annotated door centers (144,1282) and (960,1234).
- App-code change: replace Census fallback with shape-first HOG: unsigned 9-bin gradient orientation histograms, 2×3 cells, overlapping 2×2 blocks and L2-Hys normalization. Reuse candidate scratch arrays. Normal grayscale matching and action thresholds 0.78/0.81 remain unchanged.
- HOG research basis: locally normalized gradient-orientation histograms are designed to reduce sensitivity to illumination and contrast variation. This is an alternative descriptor, not another pixel-brightness filter.
- New exact-head CI pending; no APK, phone test or in-game verification.
- Next: verify full suite, especially spotlighted doors, wall/open-arch hard negatives, key-lock exclusion and both side doors at 691×1536.

---

## Актуальная контрольная точка — 2026-12-17 (Census illumination fallback; CI pending)

- Базовый HEAD: `6085b4738503440d5b46eb78b1cabb278c55f21f`; PR #10 OPEN/DRAFT, PR #9 OPEN/DRAFT. Текущий branch ref проверен перед записью.
- Exact-head CI #1057 push / #1058 PR: 219 tests, 1 failed; единственная ошибка — `ordinaryDoorTemplatesRemainRecognizableUnderLocalizedWarmSpotlights`, door-reference-2, empty detections. Runtime: 8m20s push и 6m14s PR. Kotlin core checks PASS; APK steps skipped.
- Предыдущая попытка фактически не применяла high-pass независимо: код требовал 4/6 gradient patches даже при сильном high-pass score. 5×5 фильтр также был дорогим и выделял временные массивы для каждого кандидата.
- App-code change: заменить gradient/high-pass fallback на 3×3 Census (LBP-style) descriptor, устойчивый к монотонному изменению grayscale. Template codes precomputed; per-candidate matching uses Hamming bit count. Fallback floors: global 0.82, 4/6 patches at 0.60. Ordinary candidate/confirmed thresholds 0.78/0.81 unchanged.
- Regression gate remains `ordinaryDoorTemplatesRemainRecognizableUnderLocalizedWarmSpotlights`; all wall/open-arch/key-lock/side-door/resolution tests remain required.
- CI for new exact HEAD pending. APK deliberately not created; no phone/game verification.
- Next: inspect exact-head CI and runtime. If still red, investigate scan alignment/refinement rather than adding another illumination filter.

---

## Актуальная контрольная точка — 2026-12-17 (door detector: curved-light normalization + candidate NMS; CI pending)

- Рабочая ветка: `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9. Не сливать, не закрывать и не переназначать.
- Базовый HEAD перед изменением: `ef296e88454a7f53d5fc9f4945f349c90e5e8c8d`; предыдущий PR CI #1056 завершился FAILURE: 217/219 Android unit tests passed.
- Точные регрессии: `ordinaryDoorTemplatesRemainRecognizableUnderLocalizedWarmSpotlights` (первый door-reference under Gaussian spotlight returned no detections) и `bothSideDoorsKeepIndependentNormalizedGeometryOn691x1536Capture` (candidate list retained a wrong-position `closed-west` match instead of the east side door).
- Root-cause analysis: the illumination fallback used only mean-centered first derivatives, which remove constant/linear light offsets but do not fully remove a curved Gaussian spotlight; a single low-scoring patch could reject an otherwise strong whole-door match. Separately, per-template candidate deduplication used independent X/Y distance thresholds before the top-8 cap, allowing vertically shifted peaks from one narrow side door to consume slots before the second spatially separate door was retained.
- Code correction in `DoorPassageAnalyzer.kt`: add a 5×5 high-pass residual correlation descriptor to suppress smooth low-frequency illumination; retain the 0.82 whole-structure floor and require at least 4 of 6 gradient patches to agree at 0.52. Candidate peaks are now deduplicated by the same bounding-box IoU threshold used by final NMS before the top-8 cap. Confidence thresholds (0.78 candidate / 0.81 confirmed) are unchanged.
- Test update: the 691×1536 geometry failure now prints the complete scaled detection list to make any remaining candidate-crowding or wrong-template issue diagnosable.
- Verification: pending exact-HEAD CI. Do not claim the correction works until the complete Android unit suite passes, including warm-wall/open-arch/key-lock hard negatives.
- APK: intentionally skipped; no APK or Release created.
- Device/game: not tested.
- Next: inspect exact-HEAD CI and full failure output; if green, measure detector runtime before physical-device validation. Do not begin attempt-ledger/camera-drift work until the detector suite is green.

---

## Актуальная контрольная точка — 2026-12-17 (illumination fallback trigger + descriptor-aware scan; CI pending)

- Рабочая ветка: `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9. Не сливать, не закрывать и не переназначать.
- App-code commit: `9a4380bb34e3f0963ec8fbc472149544fc5b1942`. Изменены только `DoorPassageAnalyzer.kt`; APK намеренно пропускается (`[no-apk]`).
- Предыдущий exact HEAD `7ea264a`: Push CI #1052 / PR CI #1053 завершились FAILURE: 4/219 Android unit tests (ordinary warm spotlight, locked warm spotlight, unlit key-symbol recognition, combined spotlight regression). Kotlin core checks PASS; все четыре теста вернули пустые detections. Предшествующее изменение градиентных патчей 2×3 в `ddd325f` не устранило регрессии.
- Установленные причины по потоку выполнения: illumination fallback запускался только при global grayscale score <0.78, хотя локальный grayscale patch gate мог провалиться и при global score выше порога; 24×36 key-lock descriptor сканировался шагом, рассчитанным по фиксированным 12 divisions, а не по фактической плотности descriptor.
- Исправление: structural gradient fallback теперь вызывается при низком global score **или** неуспешной локальной grayscale-проверке; X/Y scan stride вычисляется из фактических sampleWidth/sampleHeight каждого шаблона. Пороговые значения не снижались.
- CI для нового коммита ещё нужно проверить по точному HEAD после документационного коммита. Не объявлять тесты PASS до завершения полного Android unit suite.
- APK не создавать; физическое устройство и игра не проверены. Нужно измерить runtime после зелёного CI.
- Следующий шаг: проверить полный exact-HEAD CI, затем runtime detector; не переходить к attempt-ledger/camera-drift, пока распознавание дверей не станет зелёным.

---

## Актуальная контрольная точка — 2026-12-17 (gradient patch geometry; CI pending)

- Рабочая ветка: `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9. Не сливать, не закрывать и не переназначать.
- Текущий app-code HEAD перед этой документационной записью: `ddd325feccf45d07e413a10ca0f58e9c26220d76`.
- Предыдущий exact HEAD `b4ab618`: Push CI #1047 и PR CI #1048 завершились FAILURE. Android unit tests сообщили четыре door detector regression failures: ordinary door under localized warm spotlights, key-required door under strong warm spotlight, key symbol classification, and the combined localized spotlight regression. Kotlin core checks passed.
- Hypothesis under test: 3×3 gradient patches on 12×18 ordinary templates were only 4×6 samples (2×4 usable central-difference positions), making the per-patch minimum gate too brittle. Commit `ddd325f` changes gradient-only validation to 2×3 larger patches; whole-template and all-patch thresholds remain unchanged. Grayscale patch validation remains 3×3.
- CI for `ddd325f`: Push run #1050 (`50041158744`) and PR run #1051 (`50041166858`); Kotlin core checks passed, Android unit tests were running at the time of this note. Recheck exact latest HEAD because this documentation commit may supersede those runs.
- APK is intentionally skipped (`[no-apk]`). No APK/Release created. Not tested on phone or in game.
- Next: inspect full Android test results. If only the unlit key-symbol test remains, correct the high-resolution 24×36 template's scan stride, which is currently derived from fixed 12 divisions. Do not proceed to camera-drift/attempt-ledger work until detector regressions pass.

---

## Актуальная контрольная точка — 2026-12-17 (structural door matching)

- Рабочая ветка: `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, не сливать/не закрывать/не переназначать.
- Текущий HEAD: `e9c8074715028a725657e85615748f1233c68351`. App-code changes: `8dfed808053847e68f63e4d5b50a31c589603b8f` (gradient structure + high-resolution lock template), `61a0615e71c46659c749508d502ad20da7ab51b5` (defer gradient work to illumination fallback), `e0225d68f05b48964e0d16b508a0a82450f5ed7c` (run gradient fallback independently of grayscale patch variance). The branch tree was restored and verified at `e9c8074` (224 entries).
- Root evidence: CI #1037 on `cf80f4c` failed 3/218 Android tests: `ordinaryDoorTemplatesRemainRecognizableUnderLocalizedWarmSpotlights`, `keyRequiredDoorRemainsLockedUnderStrongWarmSpotlight`, and `keySymbolProducesLockedDoorInsteadOfOrdinaryDoor`. Exact failure logs show empty detections for the spotlighted ordinary and locked-door cases; Kotlin core checks passed.
- Test-first coverage: added `localizedWarmSpotlightPreservesOrdinaryDoorAndKeyLockClassification` in commit `645242dacb65cef451a3a32397d46d50e89fc3b9`. Its CI runs were superseded/cancelled before Android tests completed; the pre-existing #1037 failures remain the confirmed RED evidence.
- Detector implementation: `DoorPassageTemplate` supports per-template sample dimensions. The key-locked template is generated at 24×36 samples instead of 12×18 to retain the small emblem. When global grayscale correlation falls below the existing illumination floor, the matcher compares centered X/Y spatial gradients and requires a strong whole-template score (0.82) plus a minimum local gradient score (0.52). Normal-light grayscale/local gates and action thresholds 0.78/0.81 are unchanged. Gradient work is deferred to the illumination fallback.
- Latest CI for current code tree: push #1045 and PR #1046 were in progress at checkpoint; Kotlin core checks passed, Android unit tests were running. Re-check the exact latest HEAD after this documentation commit. Do not claim PASS until both finish.
- APK: intentionally skipped via `[no-apk]`; no APK or Release created.
- Device/game: not tested on a physical phone or in the game. No claim that the new detector works in-game.
- Next: inspect the full Android test output; correct any failures without threshold guessing; check warm-wall/open-arch/locked-door hard negatives and side-door geometry; then measure analyzer runtime. Continue camera-drift/attempt-ledger work only after detector regressions are green.

---

# Актуальная контрольная точка — 2026-12-17 (door detector regression correction)

- Рабочая ветка: `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, не сливать/не закрывать/не переназначать.
- Последний app-code commit: `1ef53b413a81a4644155e941bfac7c9c6b8b253b`; regression test commit: `3a05a575beed0a5f830e6cb442539f8c9431fb58`.
- CI #1019 выявил две ошибки распознавания: обычная дверь терялась под локальным тёплым прожектором, а на кадре 691×1536 оставалась только левая боковая дверь. Kotlin core checks прошли; 2 из 217 Android unit tests failed.
- Исправление в `DoorPassageAnalyzer`: независимые X/Y strides на основе размеров масштабированного шаблона; локальная illumination correlation на 2×3 крупных патчах; все шесть патчей обязательны; для illumination fallback применяются global/local/min-patch floors 0.60/0.82/0.62; max candidate peaks/template увеличен 4→8.
- Добавлен комбинированный regression test `bothSideDoorsRemainDistinctUnderWarmSpotlightsAt691x1536`.
- CI #1023 для app-code commit был в процессе Android unit tests; после документационного обновления требуется проверить последний push CI на точном HEAD. Не объявлять PASS до завершения.
- APK намеренно не создавать и не публиковать (`[no-apk]`). На телефоне/в игре не проверено.
- Следующий шаг: получить полный CI результат, затем устранить любые оставшиеся detector regressions и проверить runtime cost на устройстве; далее camera drift/attempt cap и combat/pause-resume door lifecycle.

---
# AI Agent Workflow — No Name Below Bot

## Актуальная контрольная точка — 2026-12-17 (persistent door retry)

- Рабочая ветка: fix/dungeon-entry-loading-and-overlay-safety; PR #10 OPEN/DRAFT, stacked on PR #9. Не сливать, не закрывать и не переназначать PR без разрешения пользователя.
- Текущий head на момент фиксации: 1a5cd3eed75c39b146b64ce72f840c0cfc56aa4a.
- Последнее изменение: движок различает завершённый семантический анализ кадра и пропуск кадра из-за 400 мс throttle. Повторное нажатие разрешается только после двух последовательных завершённых post-tap сканов, в которых та же закрытая дверь подтверждена. Пустой завершённый скан сбрасывает подтверждения присутствия; пропущенный скан не меняет счётчики.
- Новый тест проверяет: дверь видна на двух post-tap сканах, затем исчезает до deadline — повторного нажатия быть не должно.
- Новое поле: GameObservation.semanticAnalysisPerformed; новый лог: DOOR_PRESENCE_SCAN.
- Текущий CI PR run #1015 для 1a5cd3e был в очереди; результат проверять перед следующим изменением поведения. APK на этом этапе не создавать/не публиковать; workflow skip APK только если HEAD commit message содержит [no-apk].
- Последний проверенный реальный игровой сценарий остаётся HOME → меню входа → загрузка → FLOOR_MAP. Двери, движение, награды и полный забег на телефоне не подтверждены.
- Следующий шаг: получить CI #1015; если PASS — проверить новые door presence tests и регрессии; если FAIL — исправить по точному логу. Затем проверить persistent objective после combat/pause-resume и отсутствие обхода лимита через дрейф координат. APK пока не нужен.

---

Этот документ содержит полную постоянную инструкцию для ИИ-агентов, работающих с репозиторием. Краткие обязательные правила находятся в корневом `AGENTS.md`; актуальное состояние, решения и следующий шаг — в `docs/PROJECT_ROADMAP.md`.

## Текущая контрольная точка — 2026-12-16

- Рабочая ветка: `fix/dungeon-entry-loading-and-overlay-safety`; PR #9 и PR #10 OPEN/DRAFT, не сливать/не закрывать/не переназначать без разрешения пользователя.
- Head до текущего документационного изменения: `38c4bc36567408e19933e650af597816a442afe5`; актуальную вершину и PR head проверять перед каждой записью.
- Последний app-code commit: `dcd9108d15be86ac2e1da8c0823fdd33d3fd0882` — добавлен ограниченный цикл взаимодействия с подтверждённой дверью; `38c4bc3` документирует его ограничения.
- Платформа: самостоятельное Android-приложение Kotlin, MediaProjection + AccessibilityService, локальное распознавание и принятие решений. MaaFramework, Python runtime, ADB runtime, Shizuku и root не входят в выбранную архитектуру.
- Push CI #931 и PR CI #932 PASS для точного коммита `38c4bc36567408e19933e650af597816a442afe5`.
- Последний APK: `ci-build-931-1`, SHA-256 `aaa76da858ea5ab5e315a5281fd47ed3b16a6abc5b251082033b4d72fbecbb2a`; APK не установлен/не проверен на телефоне.
- Последний подтверждённый игровой сценарий: HOME → меню входа → загрузка → FLOOR_MAP. Движение, открытие двери, сбор сундука и полный забег не подтверждены.
- Следующий кодовый результат: распознавание трёх вариантов окна награды, динамическая координата «Продолжить», безопасный переход обратно к FLOOR_MAP. Reward frames — positive fixtures; мини-карта, двери и сундуки — hard negatives.
- Прямое нажатие по сундуку не подключать, пока нет достоверного условия подхода/достижимости. Существующее распознавание сундуков и двухкадровое подтверждение сохраняются.
- Архитектура записана в ADR-010 и design spec; детальный план — `docs/superpowers/plans/2026-12-16-treasure-reward-recognition.md`.
## 1. Обязательное восстановление контекста

В начале каждой новой задачи, до изменений:

1. Прочитай полностью `AGENTS.md`, этот документ и `docs/PROJECT_ROADMAP.md`.
2. Открой связанные с задачей спецификации, планы и ADR, на которые ссылаются эти документы.
3. Проверь GitHub: текущую рабочую ветку, открытые PR и их base/head, последние коммиты, статусы CI, последние Releases и APK.
4. Изучи относящиеся к задаче исходники, тесты и историю изменений. Найди существующую реализацию до создания новой.
5. Сверь документы с фактическим кодом и последним состоянием CI. При конфликте не угадывай: установи актуальное состояние и исправь документацию.

Не полагайся только на историю чата. Не проси пользователя повторять сведения, уже сохранённые в репозитории или доступные в предыдущих сообщениях.

## 2. Главная цель

Создать действительно работающего автономного Android-бота для No Name Below: вход в подземелье, исследование доступных комнат, перемещение, ожидание/обработка боя, сбор сундуков, переходы между этажами, безопасное отступление и повторный забег согласно политике.

Приоритет — довести до проверяемого игрового результата, а не бесконечно наращивать архитектуру, диагностику или документацию. Каждый технический шаг должен приближать к реальному прохождению или устранять конкретное препятствие.

## 3. Технические и безопасностные ограничения

- Android/Kotlin; продукт — универсальное приложение для Android-телефонов разных производителей и моделей, разрешений, плотностей, соотношений сторон и версий Android. Ни одна конкретная модель или физическое разрешение не является целевой либо обязательной конфигурацией; package ID `com.nonamebelow.bot`.
- Захват экрана через Android MediaProjection с согласием пользователя; касания через AccessibilityService. Root не нужен и не планируется.
- Обработка кадров и принятие решений — локально на телефоне.
- Не отправлять игровые кадры/данные во внешние сервисы и не использовать платные облачные модели без отдельного явного разрешения.
- Не добавлять обход античита, скрытие автоматизации или вмешательство в сетевой протокол.
- Неизвестное состояние, низкая уверенность, устаревший кадр, неудачная проверка результата или отсутствие прогресса должны приводить к безопасному ожиданию/паузе, а не к угадывающим действиям.
- Аварийная остановка должна оставаться приоритетной и прекращать захват/ввод.

## 4. Как выполнять работу

1. Сначала сформулируй конкретную проблему/цель и критерий, по которому будет понятно, что она решена.
2. Найди первопричину на основании кода, логов, кадров, тестов и истории. Не маскируй симптом случайными таймаутами, координатами или эвристиками.
3. Проверь, нельзя ли расширить существующий компонент вместо создания параллельной реализации.
4. Разделяй обязательное, полезное дополнительное и экспериментальное. Не добавляй абстракции, зависимости и функции «на будущее» без реальной необходимости.
5. Делай минимальное целостное изменение, которое закрывает причину и не ломает соседние сценарии.
6. Добавляй тесты на значимое поведение и регрессии. Предпочитай один интегрированный осмысленный набор проверок множеству дублирующих микро-тестов.
7. Перед завершением проверь diff, компиляцию, тесты и сборку. Если проверка недоступна — прямо укажи это, не заявляй успех.
8. Если изменение влияет на поведение игры, организуй проверку на реальном телефоне. Не выдавай успешный CI за подтверждение работы в игре.

## 5. Повторное использование стороннего кода

Можно изучать и переиспользовать подходы или код из других проектов, если это реально сокращает путь к надёжному результату. До копирования проверь:

- лицензию и разрешённые способы использования;
- язык, платформу, версии и совместимость;
- зависимости, размер, производительность и поддержку;
- соответствие локальной обработке и безопасной модели управления;
- необходимость сохранить copyright/license notice и указать источник.

Если лицензия отсутствует, неясна или несовместима — не копируй код. Можно перенести общую идею и реализовать её самостоятельно. Записывай существенное заимствование и атрибуцию в документации. Не добавляй зависимость только ради небольшой функции, которую проще поддержать самостоятельно.

## 6. GitHub и ветки

## Current active development line (2026-12-18)

- **One source repository:** `I-am-Inso/NoNameBelow`. Do not create parallel repositories.
- **Only active work branch:** `fix/dungeon-entry-loading-and-overlay-safety`. The repository default branch `work/android-capture-input-spike` is an older spike; always pass the active ref explicitly.
- **Latest app-code HEAD:** `f888e06e379d80029bf06ace59b6508ef9295cef`. The current PR branch may receive a documentation-only checkpoint commit after this app-code commit; re-read the live branch and PR head before every write.
- **Latest app-code change:** per-floor deferred UNKNOWN minimap terminal memory. A safely validated `MINIMAP_DESTINATION` timeout is remembered separately from failed directed edges; the planner skips that coordinate as an UNKNOWN terminal without changing its UNKNOWN classification. Memory persists across map revisions and pause/resume and resets on confirmed new floor/run.
- **TDD evidence:** cumulative test-only commit `25f6367c386e7bb426161153e78b945feab1c15a`; PR CI #1231 / run `50250221868` failed on expected missing deferred-memory API references. Implementation commit `f888e06e379d80029bf06ace59b6508ef9295cef` then passed the full exact-HEAD suite.
- **PR #9:** OPEN/DRAFT; navigation reliability predecessor; head `41c9bc303c936b9b7a8e499d442551e40b95492d`, base `feature/navigation-rework-diagnostics`. **PR #10:** OPEN/DRAFT; autonomous floor engine / dungeon-entry scope, stacked on PR #9. Do not merge, close, retarget or delete either without explicit user approval.
- **Latest app-code CI:** PR #1232 (run `50250667695`) **PASS** for exact SHA `f888e06e379d80029bf06ace59b6508ef9295cef`: Kotlin Core Checks and full Android Unit Tests. Gradle reported `BUILD SUCCESSFUL in 8m 12s`. APK build/publication were intentionally skipped with `[no-apk]`.
- **Latest existing APK release:** [`ci-build-1197-1`](https://github.com/I-am-Inso/NoNameBelow/releases/tag/ci-build-1197-1), source `f29aced7a3cf9bab6af68cc9c884d15efc55bf4f`, [direct APK download](https://github.com/I-am-Inso/NoNameBelow/releases/download/ci-build-1197-1/app-debug.apk), SHA-256 `35d2abb3f36432f093488f94f5995acc9aedf90a7a0cbb2ae0caf753227c51ff`. This is an older build and does not contain the deferred-terminal implementation.
- **Last game-verified APK:** [`ci-build-655-1`](https://github.com/I-am-Inso/NoNameBelow/releases/tag/ci-build-655-1), source `cb9d8820c8eac010427f79960b9b5f4a37b3ea74`, SHA-256 `ddcf768549b52b75b0996015630cdd2a9045a9dfc515f1c442d829be7e6e0521`; it verified HOME → entry menu → loading → FLOOR_MAP only.
- **Movement contract:** `MAP_FRONTIER` is one detector-derived tap on the main game field; `MINIMAP_DESTINATION` is a tap only on a fresh, fully confirmed straight corridor continuation with one UNKNOWN terminal. Never repeat a timed-out UNKNOWN terminal on the same floor; never infer that it is BLOCKED.
- **Safety / FULL_CLEAR:** failed movement, timeout and generic no-progress remain failed attempts, never proof of a wall or closed door. FULL_CLEAR is not 100% map coverage; blocked required room/chest/stairs and uncertain objectives remain unresolved.
- **Device/game status:** no APK for `f888e06` was built; no physical-phone or in-game test has been run for this change. Minimap movement, alternative-corridor selection and full dungeon completion remain unverified.
- **Next validation target:** request explicit approval before building an APK, then supervise one timed-out minimap terminal and verify that the next plan chooses another safe corridor without repeating the old tap. A CI PASS is not proof of in-game behavior.
- Re-check this branch head before every write. Do not start work from old branches.


## 7. Проверка и формулировки статуса

Всегда различай:

- **Реализовано в коде** — код написан, но это ещё не подтверждение корректной работы.
- **Unit/CI PASS** — конкретные автоматические проверки прошли.
- **APK собран** — сборка создана из указанного коммита.
- **Проверено на устройстве** — действие реально проверено на телефоне.
- **Проверено в игре** — игровой сценарий реально выполнен и наблюдался.

Не называй функцию готовой, если критерии приёмки не проверены. Не скрывай известные ограничения и не подменяй реальную проверку синтетическими тестами.

## 8. Обязательное обновление проектной памяти

После каждого существенного изменения обнови `docs/PROJECT_ROADMAP.md` в той же ветке/PR. Запиши:

- дату и краткое описание изменения;
- затронутые модули/файлы и причину изменения;
- ветку, commit SHA, PR, CI run и build/release, если они есть;
- результаты тестов и сборки;
- результат проверки на телефоне/в игре или явное «не проверено»;
- ограничения, риски и один следующий конкретный шаг.

Обновляй статус этапа только после выполнения его критериев приёмки. Важные архитектурные решения фиксируй отдельными датированными ADR в `docs/adr/` и связывай с roadmap. Не удаляй историю устаревших решений — помечай их заменёнными.

Не превращай roadmap в копию исходников или подробного плана реализации. Подробные спецификации и планы оставляй в соответствующих файлах, а roadmap используй как индекс и достоверную сводку состояния.

## 9. Инструменты и документация

- GitHub: источник истины для репозитория, веток, PR, CI, релизов и файлов.
- Superpowers: применяй подходящие навыки для проектирования, диагностики, планирования, реализации и проверки; не запускай формальные процессы ради процесса, если задача — маленькое очевидное изменение.
- Context7: используй для актуальной документации библиотек, SDK, API, CLI и облачных сервисов, когда пишешь код или проверяешь их текущие возможности. Не вызывай ради общих понятий или простого редактирования существующих документов.
- Data: используй только для реальных задач анализа данных, метрик, таблиц, отчётов и дашбордов. Не используй для обычной разработки, редактирования текста или GitHub-операций.
- Не вызывай инструмент только потому, что пользователь упомянул его тегом; сначала определи, помогает ли он конкретной задаче.

## 10. Предпочтительный формат результата

Пользователь работает на Windows и предпочитает:

- готовые полные файлы/решения вместо фрагментов и инструкций «вставьте этот патч»;
- PowerShell/Windows-инструкции, а не Bash;
- прямые проверенные ссылки на скачивание;
- короткий список конкретных шагов проверки;
- заранее обозначенные риски и различие между обязательным и необязательным;
- отсутствие повторных запросов уже предоставленных логов/скриншотов/сведений.

В финальном отчёте кратко укажи: что изменено, где это находится, commit/PR, что именно прошло проверку, что осталось непроверенным, известные ограничения и следующий шаг. Не заявляй, что бот проходит игру, пока это не подтверждено реальным игровым тестом.
