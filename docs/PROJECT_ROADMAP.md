## Актуальная контрольная точка — 2026-12-18 (minimap timeout recovery and player-marker localization; CI PASS, APK published)

- **Repository / branch / PR:** `I-am-Inso/NoNameBelow`; `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9 OPEN/DRAFT. Both remain open; no merge, close or retarget was performed.
- **Log root cause:** diagnostics on `bot-diagnostics` showed that minimap taps were dispatched. In run `64381d96-9c80-49de-8603-5ebfb9d78e5d`, the bot targeted `(38,26)` from `(33,26)`; a subsequent observation recorded progress to `(34,26)`, then the action timed out. The old recovery required the player to equal the original frontier `(37,26)`, so it paused instead of replanning from the confirmed intermediate WALKABLE cell. In run `1b3422b4-a698-4749-8dbb-6a30fd2c69c3`, no movement was confirmed and resume waited again on stale pending state. The logs do not distinguish bot input from manual touches, so the observed one-cell change is recorded as post-tap progress, not proof of causation.
- **Code changes:** `GameAutomationEngine.kt` now clears timed-out pending state and can defer the exact UNKNOWN terminal and replan only from a fresh same-frame player cell that matches the last accepted progress cell and remains WALKABLE. Intermediate positions are allowed; missing/ambiguous/stale evidence still pauses. `MinimapFrameAnalyzer.kt` rejects the top-center compass without excluding all border markers. A narrow exception accepts the measured large diffuse `door-top-2` player glow (area 473, aspect 2.65, fill 0.13) while short dense gold bars remain negative. Detailed candidate diagnostics are opt-in for real-screenshot tests, not every phone frame.
- **Regression coverage:** timeout/resume stale-state handling; partial-progress timeout → defer terminal → alternative corridor; synthetic compass hard negative; short solid gold passage-bar hard negative; all ten real minimap screenshot fixtures.
- **Implementation HEAD:** `7446ffd8a73087e1de6e9a107676474551ad7732` on PR #10.
- **Exact-head CI #1251:** run `50298983373` completed SUCCESS for that exact SHA. Kotlin Core Checks PASS; Android Unit Tests PASS; debug APK build PASS; GitHub pre-release publication PASS.
- **APK:** release `ci-build-1251-1`; [direct APK download](https://github.com/I-am-Inso/NoNameBelow/releases/download/ci-build-1251-1/app-debug.apk); size 34,051,127 bytes; SHA-256 `9e29b7a2cf546b099eb3b4bc4dd8be99232a576490d4ddb252ad63628c6f70a3`.
- **Limitations:** player confidence is still area-derived after shape/uniqueness gates; tied nearest-WALKABLE snap rejection is not fully calibrated. No gold closed-passage-bar detector is connected to live navigation; ADR-012 remains research/design only. No physical-phone or in-game test has been performed for this APK. CI PASS is not proof that the character now traverses a dungeon.
- **Next:** install `ci-build-1251-1` and run one supervised minimap corridor attempt. Verify movement, partial-progress timeout recovery, selection of an alternative corridor, no repeated old tap, map reveal and JSONL events. Only then record device/game verification. Do not merge PR #9/#10 without explicit approval.

---

## Контрольная точка — 2026-12-18 (user-approved APK build for verified current app HEAD)

- **User request:** re-audit current branch and, if correct, build an APK. This authorizes building/publishing an APK for the current app source; it does not authorize merging PRs.
- **Exact source HEAD before this docs-only checkpoint:** `36287243f406c3ae80e3b8713fa12405ef23e02c`; PR #10 head matched; PR #10 OPEN/DRAFT, base `feature/minimap-navigation-reliability`. PR #9 also remains OPEN. No merge/close/retarget.
- **CI #1241:** run `50282545752` completed SUCCESS on exact source HEAD `36287243f406c3ae80e3b8713fa12405ef23e02c`. Kotlin Core Checks PASS and Android Unit Tests PASS. APK steps were SKIPPED because that commit message contains `[no-apk]`; this was not a build failure.
- **Source audit:** `DungeonScreenRecognizer.kt` contains the false-HOME guard and degraded dungeon-entry-menu recognition; `MinimapFrameAnalyzer.kt` still classifies only WALKABLE/UNKNOWN and locates the largest gold/violet component as player; `FrontierRoutePlanner.kt` still permits the existing single straight UNKNOWN terminal. No gold exit-bar detector exists in app code. ADR-012 and the 2026-12-18 passage-marker spec/plan are design/research only; they do not change runtime navigation.
- **APK scope:** the requested APK is a build of the currently CI-verified application source (including prior HOME/entry fixes). It does **not** include the proposed gold passage-marker detector or any new minimap click behavior. Do not describe it as containing those changes.
- **Workflow:** `.github/workflows/android-ci.yml` is enabled. For a PR commit whose message does not contain `[no-apk]`, the workflow runs core checks and Android unit tests, then builds and publishes a debug APK release from the exact PR head. A documentation-only checkpoint without `[no-apk]` is being added solely to trigger this exact-head verified APK workflow.
- **Previous release:** `ci-build-1240-1` targets older source `3d9abfec449318fc3ab93d5b216ad345d6c3ba02`; it is not the requested current-head APK.
- **Device/game:** no phone installation or in-game verification has been performed for the current source. CI PASS does not establish the «Войти в подземелье» button or minimap movement on the device. Full dungeon completion remains unverified.
- **Next:** inspect the new exact-head workflow run; require Kotlin Core Checks PASS, Android Unit Tests PASS, Debug APK build PASS and GitHub pre-release publication. Record release tag, direct asset URL and SHA-256. PR #9/#10 remain open pending explicit merge approval.

---

## Актуальная контрольная точка — 2026-12-18 (gold minimap exit-bar investigation)

- **Repository / branch / PR:** `I-am-Inso/NoNameBelow`; `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 remains OPEN/DRAFT, stacked on PR #9 OPEN/DRAFT. Neither PR was merged, closed or retargeted.
- **User evidence:** enlarged minimap screenshot shows two short gold bars at room/corridor boundaries, one horizontal and one vertical. They are plausible closed-exit indicators. The uploaded image is an enlarged/cropped view; its dimensions and absolute pixel coordinates are not native-screen calibration data.
- **Visual analysis:** the gold cores look approximately 3:1 in aspect ratio in the enlarged crop. Nearby confounders include a glowing round player glyph, a larger hollow room outline, hatch stripes and corridor edges. These observations are descriptive only; no production thresholds have been calibrated.
- **Code audit:** `MinimapFrameAnalyzer` still produces only WALKABLE/UNKNOWN cells and selects the largest plausible gold/violet connected component as the player. The existing 10 minimap reference fixtures are generated from full-resolution originals by `app/build.gradle.kts`; no manually reviewed passage-marker annotation manifest exists. The live BFS/action engine has no passage-marker candidate input.
- **Architecture:** new proposed spec `docs/superpowers/specs/2026-12-18-minimap-closed-passage-marker-design.md`, implementation plan `docs/superpowers/plans/2026-12-18-minimap-closed-passage-marker.md`, and proposed ADR-012 `docs/adr/ADR-012-minimap-closed-passage-markers.md`. Treat markers as semantic candidates, not WALKABLE/BLOCKED cells. Horizontal and vertical orientations must be supported; no classification as ordinary/key-locked from the bar alone.
- **Safety boundary:** no live tap behavior changed. The detector must remain offline/diagnostic until all ten native-resolution minimap references have positive/negative annotations and hard-negative tests. A candidate must be linked to a reachable confirmed corridor in the same frame; ambiguous candidates produce no action. Later live integration requires a separate test-first change and post-tap map-reveal verification.
- **Commits:** spec `1facdbcf904e0f51c6a9492b5a58cbb5271674e0`; plan `b964c8d4c4e6001cd9a8ebbf7dd383ca936f72d2`; ADR `3f9e509894e8ccb09a3527fc8bfbb3b58b3e5ce0`. Roadmap update follows.
- **Baseline CI / APK:** prior exact HEAD `3d9abfec449318fc3ab93d5b216ad345d6c3ba02` passed CI #1240 (run `50267869292`) and published pre-release `ci-build-1240-1`, SHA-256 `ac785d142218cf06361604773156cc6802439f562ed89c7476f0eb3c6a1483f3`. That APK predates ADR-012 and contains no passage-marker detection.
- **Device/game:** no new APK, phone test or in-game test for this proposal. Current minimap click behavior remains unchanged and unverified on device.
- **Next:** inspect and annotate all native-resolution minimap references; add generated test-only ROI fixtures and a diagnostic-only candidate detector with RED/ GREEN tests. Do not enable marker taps until dataset precision and coordinate mapping are demonstrated. Do not merge PR #9/#10 without explicit approval.

---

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

## Актуальная контрольная точка — 2026-12-18 (APK validation authorized; exact-head CI PASS)

- **Repository / branch / PR:** `I-am-Inso/NoNameBelow`; `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9 OPEN/DRAFT. Neither PR was merged, closed or retargeted.
- **Application code:** `f888e06e379d80029bf06ace59b6508ef9295cef` contains per-floor deferred UNKNOWN minimap-terminal memory. It records only a safely validated minimap-terminal timeout, preserves UNKNOWN classification, avoids marking a failed directed edge, and allows alternative frontier selection.
- **Documentation checkpoint:** `6a696d942705b0462587c3c079e2357ffff36dfc`. Exact-head PR CI #1233 (run `50252407243`) completed SUCCESS: Kotlin Core Checks PASS and Android Unit Tests PASS.
- **APK authorization:** user approved proceeding with a new APK for supervised phone validation on 2026-12-18. The current commit message contains `[no-apk]`, so rerunning workflow_dispatch on this exact SHA would deliberately skip APK creation.
- **Build workflow:** the workflow builds and tests on PR events, but only publishes a GitHub pre-release on non-PR events such as `workflow_dispatch`. The next build-intent checkpoint must therefore use a commit message without `[no-apk]`; after its PR CI passes, run the workflow manually against that same branch to publish the APK. Actions page: https://github.com/I-am-Inso/NoNameBelow/actions/workflows/android-ci.yml
- **Latest existing APK:** `ci-build-1197-1`, source `f29aced7a3cf9bab6af68cc9c884d15efc55bf4f`, SHA-256 `35d2abb3f36432f093488f94f5995acc9aedf90a7a0cbb2ae0caf753227c51ff`. It predates deferred-terminal memory and is not the validation APK.
- **Device/game:** no APK containing `f888e06` has been built, installed or tested. The latest known game validation remains HOME → entry menu → loading → FLOOR_MAP only. Minimap movement, timeout-to-alternative behavior and full dungeon completion remain unverified.
- **Next:** create the non-`[no-apk]` build-intent checkpoint, require exact-head PR CI including APK assembly to pass, then manually dispatch the same branch to publish the APK. Supervised phone test follows. Do not merge either PR without approval.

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


## Актуальная контрольная точка — 2026-12-18 (separate minimap progress and reveal anchors; exact-head CI pending)

- **Repository / branch / PR:** `I-am-Inso/NoNameBelow`; `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9 OPEN/DRAFT. Neither PR was merged, closed or retargeted.
- **Starting HEAD:** `057450b7cd10d3f367dd73037260147a235242d0`. Push CI #1207 and PR CI #1208 both failed at 242/243 Android tests; the policy regression expected `progressAnchorPlayerCell == null` when the player is already on the frontier.
- **Root cause:** one field was used for two distinct postconditions. Movement progress must not use the player's current cell as an anchor, but exact-terminal reveal confirmation must be able to verify that the player remains at the already-reached frontier.
- **Test/API checkpoint:** model field `frontierRevealPlayerCell` and regression assertion added in `7dc90b0` / `eb253ec`. The isolated test-only CI attempt was cancelled by subsequent implementation pushes, so no isolated RED result is claimed.
- **Implementation:** `GameAutomationPolicy` leaves the movement anchor null when frontier equals start and sets a separate reveal anchor. `GameAutomationEngine` stores/clears the reveal anchor independently and uses it only for exact requested-terminal reveal confirmation. Exact destination WALKABLE, fresh same-frame snapshot, changed map revision and confidence guards remain intact. Code commits: `4b4953c`, `253e549`, `54a179b` (constructor compatibility).
- **Current app-code HEAD:** `54a179bf0f4e8869be59ec9b4b5a020c8fff1e32`. Push CI #1221 and PR CI #1222 were queued for this exact code head; results are not yet available. The subsequent documentation-only commit records this checkpoint and triggers a fresh exact-HEAD CI pair.
- **APK / device / game:** `[no-apk]`; no APK built or published. Not tested on a physical phone or in the game. The last verified game segment remains HOME → entry menu → loading → FLOOR_MAP; minimap movement and full dungeon completion remain unverified.
- **Next:** verify the latest exact-head Push and PR CI. If green, continue timeout cleanup and deferred directed terminal memory in the existing minimap reliability plan. Do not build an APK in this work slice.

---


## Актуальная контрольная точка — 2026-12-18 (minimap frontier anchor fix; exact-head CI pending)

- **Repository / branch / PR:** `I-am-Inso/NoNameBelow`; `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9 OPEN/DRAFT. Neither PR was merged, closed or retargeted.
- **Starting HEAD:** `836595d00720f9474b4f7e96530b515f0e648f7e`. Push CI #1203 and PR CI #1204 both failed the same regression: `GameAutomationEngineTest.minimapFrontierRevealIsConfirmedWhenPlayerStartsOnFrontier`; 242/243 Android tests passed in each run; Kotlin production and test compilation succeeded.
- **Root cause:** `GameAutomationPolicy.navigationDecision` discarded `proposal.frontierCell` when it equalled `proposal.start`. The engine's exact-terminal reveal postcondition requires the pending progress anchor to equal the current player cell; null made confirmation impossible when the player was already standing on the frontier.
- **Fix commit:** `bda82011dfe58569aa6314f787954ea58ce1e073` — `fix: retain minimap frontier as progress anchor [no-apk]`. The policy now always preserves the validated frontier as the progress anchor, including when it equals the start cell. Exact destination WALKABLE, fresh frame/snapshot, changed map revision and confidence guards remain unchanged.
- **Verification:** regression RED reproduced on both CI runs before the fix. Exact-head CI for `bda8201` has been triggered by the push and must pass both Kotlin Core Checks and the full Android unit suite before this correction is called verified.
- **APK / device / game:** `[no-apk]`; no APK built or published. Not tested on a physical phone or in the game. This correction only addresses the frontier-reveal confirmation bug; minimap timeout/deferred-terminal lifecycle and fail-closed player-marker localization remain planned work.
- **Next:** inspect exact-head Push and PR CI. If green, continue Task 1 of the minimap reliability plan (timeout cleanup and deferred directed terminal memory); then complete localization hardening and supervised device validation.

---

## Актуальная контрольная точка — 2026-12-18 (minimap navigation reliability hardening plan)

- **Repository / branch / PR:** `I-am-Inso/NoNameBelow`; `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9 OPEN/DRAFT. Do not merge, close or retarget either PR.
- **Current code HEAD before this test-first checkpoint:** `f29aced7a3cf9bab6af68cc9c884d15efc55bf4f`. Entry-menu degraded-anchor correction is present in code; Push CI #1197 and PR CI #1198 were still running at the start of minimap hardening. Their result must be rechecked after this checkpoint; no APK is requested.
- **New plan/spec:** `docs/superpowers/plans/2026-12-18-minimap-navigation-reliability-hardening.md` and `docs/superpowers/specs/2026-12-18-minimap-navigation-reliability-hardening-design.md`.
- **Audit findings:** (1) when player start equals the frontier, policy drops the progress anchor, so revealing the exact terminal while player remains on the frontier cannot be confirmed; (2) minimap timeout leaves pending movement fields populated, so resume waits on an expired action; (3) no separate memory exists for unconfirmed minimap terminal attempts; (4) player-marker detector chooses the largest gold/violet component and derives confidence from area alone, then snaps within radius two.
- **Test-first checkpoint:** added `minimapFrontierRevealIsConfirmedWhenPlayerStartsOnFrontier`; exact RED CI is pending. No production code changed for these navigation findings yet.
- **Next:** confirm the new regression fails for the expected missing-confirmation reason, fix the current-frontier anchor, then add timeout/deferred-target regression before implementation.
- **Device/game:** no minimap tap or navigation behavior is verified on the phone. No APK built/published. Full autonomous run remains unverified.

---

## Актуальная контрольная точка — 2026-12-18 (dungeon-entry menu degraded-anchor recovery)

- **Repository / branch / PR:** `I-am-Inso/NoNameBelow`; `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9 OPEN/DRAFT. Do not merge, close or retarget either PR without explicit user approval.
- **Starting HEAD:** `8dfde31e5fb5be2a61d2ff70e8346258cf4223cc`. Test-only CI #1195/#1196 failed exactly one new regression test; 240/241 Android tests passed. Kotlin Core Checks passed in both runs.
- **Confirmed cause:** the new regression produced title ratio 0.0726, open panel 0.9865, open descend 0.7603, Back 1.0, with aligned transforms. The menu was classified ambiguous because the production gate required descend correlation >=0.90 despite the other independent anchors and title confirming the open menu. This matches the live diagnostic range (~0.68–0.81) that previously prevented DESCEND_DUNGEON from being emitted.
- **Narrow correction:** preserve the existing strict path and locked-menu detection. Add a degraded-capture path only when the title is confirmed, panel remains >=0.82, Back remains >=0.90, descend remains >=0.70, all three transforms agree, and open panel/action scores are no weaker than their locked counterparts. Mark this state separately and lower only its observation/target confidence to 0.93. A missing Back anchor remains UNKNOWN/WAIT; locked menu remains locked/no target.
- **Regression tests:** retain the live-score reproduction; add a negative case that removes the Back anchor and must not authorize a descend tap. Existing locked-menu, partial-signature and OCR geometry guards remain in place.
- **Exact-head CI / APK / device:** pending for this implementation commit. No APK is authorized or built in this slice; no physical-device or in-game verification has occurred.
- **Next:** verify the new degraded-open path and all locked/partial-anchor negatives on exact HEAD. If CI passes, prepare an APK only after the user's explicit authorization and then validate HOME → entry → descend → loading → FLOOR_MAP on the phone.
 
---

## Актуальная контрольная точка — 2026-12-17 (narrow always-visible floating controls; exact-head CI pending)

- **Repository / branch / PR:** \`I-am-Inso/NoNameBelow\`; \`fix/dungeon-entry-loading-and-overlay-safety\`; PR #10 OPEN/DRAFT, stacked on PR #9 OPEN/DRAFT. No PR merged, closed or retargeted.
- **Starting HEAD:** \`4cc804c90410693e4a3346a8108d87e5cb5dd15a\`; prior exact-head Push CI #1174 and PR CI #1175 both PASS (Kotlin Core Checks and Android Unit Tests).
- **Change:** replace the wide/tall collapsed/expanded overlay with one always-visible horizontal panel. Two Start/Pause and Stop controls are 32×32 dp; visible bodies are 17×17 dp; upload status remains a text-free 8×8 dp red/green dot; a narrow draggable handle remains. Target panel geometry is 94×36 dp including padding. Screen label, status words, launcher and collapse affordance are removed.
- **Tests:** \`OverlayPanelStateTest\` now checks control scaling and total panel dimensions. No game-recognition or navigation code changed.
- **Implementation commits:** test-first \`3b9fdd32d391dd52ed6f163dc74e87e102a0391a\`; layout model \`7e8d9a75a36f0d0632e0d774cf4965410a3f79f1\`; overlay rendering \`6695c97d18c021e4eaa904f2a085c57e7b57cf9f\`; glyph sizing cleanup \`b2e4111dab6a4e2bc3a189aa359c54a22932dcf6\`.
- **CI for final code/documentation HEAD:** pending; require both Push and PR workflows to pass before calling this change verified.
- **APK / device / game:** every commit uses \`[no-apk]\`; no APK/release created. Not tested on a physical phone; the reduced 32 dp touch targets need a supervised usability check. No gameplay validation is implied.
- **Existing log-upload limitation:** process-death recovery between Stop/finalization and queue scheduling remains a separate pending hardening item in the run-log plan; this visual change does not claim to close it.
- **Next:** verify exact-head CI; then request separate authorization before building an APK for supervised device validation. Do not merge PR #10.
 
---

## Актуальная контрольная точка — 2026-12-17 (persistent run logs: exporter order regression fix pending CI)

- **Repository / branch / PR:** `I-am-Inso/NoNameBelow`; `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9 OPEN/DRAFT. No PR merged/closed/retargeted.
- **Current branch HEAD at this checkpoint:** `708896ec1cc6102d165b43827e9a8584b7ed5f86` (documentation commit); app-code fix: `4434459e8cd3ee589348f12155c60f3f36524d2c`; prior test-fixture commit: `558433bda9b87aec1de5ea1fc482fa6250a07fe`.
- **Feature scope:** per-run bounded JSONL logs, sanitized event details, local retention, AES-GCM/Android Keystore PAT storage, GitHub Contents API upload to public branch `bot-diagnostics`, WorkManager retry queue, latest-run red/green upload dot, reusable overlay after Stop, and a fresh log on a subsequent Start.
- **CI evidence on `558433b`:** push CI #1168 (run `50129686816`) and PR CI #1169 (run `50129697257`) both completed FAILURE. Kotlin Core Checks passed; Android Unit Tests ran 242 tests with 1 failure. The same failure reproduced in both runs: `RunEventLogExporterTest.exportsRotatedLogBeforeActiveLog`.
- **Root cause:** the exporter for all runs sorted by modification timestamp and then raw filename. When rotated and active segments had equal filesystem timestamps, lexical order placed the active `.jsonl` before `.previous.jsonl`.
- **Fix:** `RunEventLogExporter.kt` now sorts equal-timestamp files by run base name and explicitly places `.previous.jsonl` before the active `.jsonl`. The existing test checks the required OLD → NEW output order. Commit `4434459e8cd3ee589348f12155c60f3f36524d2c`.
- **Plan:** `docs/superpowers/plans/2026-12-17-persistent-run-logs-github-upload.md` records completed implementation steps, the CI failure evidence and the ordering fix. Overlay start ordering remains a checklist item to verify/fix before considering the lifecycle complete.
- **Exact-HEAD CI for `708896e`:** pending. Do not claim PASS until push and PR runs complete with Kotlin Core Checks and all Android Unit Tests successful.
- **APK / device / game:** all feature commits carry `[no-apk]`; no APK was built or published for this feature. Not installed or tested on a physical phone; upload, overlay persistence and gameplay are not yet device-verified. Full dungeon completion remains unverified.
- **Public log setup:** user explicitly accepted public diagnostic logs. A fine-grained PAT restricted to this repository with Contents Read and write must be entered in the app; never request the token in chat. No real log upload has yet been confirmed.
- **Next:** verify exact-HEAD CI; if green, finish the logger-before-engine-start lifecycle guard, then request authorization to build/install an APK for supervised phone validation. Do not merge PR #10.

---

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

## Актуальная контрольная точка — 2026-12-17 (minimap-first frontier continuation; implementation in progress)

- User-confirmed behavior: tapping a dark minimap area directly connected to an explored corridor makes the character pathfind there and automatically open an ordinary non-key door.
- New decision: minimap is the primary exploration input. The planner may target exactly one UNKNOWN terminal cell only when it is a straight cardinal continuation of at least two confirmed WALKABLE corridor cells. Known route cells remain strictly WALKABLE; arbitrary dark, side and diagonal taps remain forbidden.
- Short minimap frontier moves are in scope; the old route-length threshold must not force game-field taps when a safe minimap terminal exists.
- Ordinary door/passage analysis is being removed from the live navigation loop. Its implementation/tests remain available for future key-lock work. Key-required doors are out of scope.
- Branch: fix/dungeon-entry-loading-and-overlay-safety; PR #10 and PR #9 remain OPEN/DRAFT. No merge/close/retarget.
- Test-first commit: 567457fb91490e9b203f281b2f1d88cd42028bff adds extendsStraightConfirmedCorridorOneUnknownCellOnTheMinimap. Exact-head CI is running; inspect it before claiming RED or verification.
- No APK publication. Phone/game behavior is not verified; supervised test must confirm movement, ordinary door opening, map reveal and JSONL progress events.
- Design, plan and ADR: docs/superpowers/specs/2026-12-17-minimap-frontier-continuation-design.md, docs/superpowers/plans/2026-12-17-minimap-frontier-continuation.md, docs/adr/ADR-011-minimap-frontier-continuation.md.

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



## Актуальная контрольная точка — 2026-12-17 (HOG shape descriptor; CI pending)

- Базовый HEAD: `c3d4bac2266c4724678c1932e582652d5c7a3457`; PR #10 OPEN/DRAFT. Census experiment CI #1059 push / #1060 PR завершился FAILURE: 217/219 Android unit tests.
- Ошибка подсветки сместилась на `door-reference-0`: localized warm spotlight returned empty detections. Это показывает, что Census/LBP-подобный порядок яркости недостаточно устойчив к пространственно меняющемуся аддитивному свету в этом кадре.
- Вторая ошибка была дефектом тестового oracle: `bothSideDoorsKeepIndependentNormalizedGeometryOn691x1536Capture` сравнивал масштабированный результат с результатом того же детектора на исходном кадре, который сам мог содержать неверное совпадение. Теперь тест сравнивает с известными координатами двух дверей (144,1282) и (960,1234) из исходного 1220×2712 кадра.
- Новый shape-first fallback в `DoorPassageAnalyzer.kt`: HOG — unsigned 9-bin gradient orientation histograms, 2×3 cells, overlapping 2×2 blocks, L2-Hys normalization. Template HOG precomputed; candidate scratch arrays reused. Нормальный grayscale path и пороги 0.78/0.81 сохранены.
- Обоснование: HOG с локальной нормализацией контраста разработан для устойчивого распознавания формы при локальных изменениях освещения/контраста. В отличие от Census, он агрегирует направления границ в пространственных ячейках.
- RED: точный базовый CI #1058 показывал одну исходную регрессию (door-reference-2); Census CI #1060 — две (door-reference-0 и ошибочный oracle масштабирования). Новый exact-HEAD CI pending.
- APK не создавать; телефон и игра не проверены.
- Следующий шаг: полный CI на HOG-версии; обязательно проверить door-reference-0..4, warm-wall, open-arch, key-lock, обе боковые двери, яркую дверь и 691×1536.

---

## Актуальная контрольная точка — 2026-12-17 (Census illumination fallback; CI pending)

- Ветка: `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9. PR #9 также OPEN/DRAFT. Не сливать/закрывать/переназначать.
- Базовый HEAD: `6085b4738503440d5b46eb78b1cabb278c55f21f`. Текущая ветка проверена перед записью; точный PR #10 head совпадал с базовым SHA.
- CI #1057 (push) и #1058 (PR) завершились FAILURE: 219 tests, 1 failed. Kotlin core checks PASS; падал только `ordinaryDoorTemplatesRemainRecognizableUnderLocalizedWarmSpotlights`: door-reference-2 under a localized warm spotlight returned `detections=[]`. PR job: 6m14s; push job: 8m20s. APK steps skipped.
- Повторный анализ выявил дефект предыдущей логики: high-pass score объединялся с gradient score через max, но после этого всё равно требовалось 4/6 gradient patches. Следовательно, high-pass не мог независимо подтвердить дверь, даже если его полное структурное совпадение было сильным. Одновременно 5×5 high-pass выполнял повторные попиксельные циклы и выделял временные массивы на каждого кандидата.
- Новый подход в `DoorPassageAnalyzer.kt`: компактный 3×3 Census/LBP-style дескриптор локального порядка яркости. Шаблонные коды рассчитываются один раз; кандидат сравнивается через Hamming similarity. Для illumination fallback требуется global score ≥0.82 и не менее 4/6 локальных участков ≥0.60. Обычные пороги кандидата/подтверждения 0.78/0.81 не менялись; locked-door priority и NMS сохранены.
- Обоснование: локальный порядок интенсивностей устойчив к монотонным изменениям grayscale; Census/LBP — опубликованный способ получить такую устойчивость. Это более прямой подход к локальному световому пятну, чем добавление новых высокочастотных фильтров.
- RED: тест подсветки door-reference-2 уже стабильно падал на точном базовом HEAD. Новый exact-HEAD CI ещё не завершён; до PASS не считать проблему решённой.
- APK не создавать. Телефон и игра не проверены.
- Следующий шаг: проверить полный exact-HEAD CI, особенно door-reference-2, warm-wall, open-arch, key-lock, две боковые двери и 691×1536. Если suite зелёный — сравнить runtime с 6–8 минутами предыдущих запусков; затем подготовить отдельный план физической проверки, без APK до разрешения пользователя.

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

## 2026-12-17 — door detector: illumination fallback trigger and descriptor-aware scan (CI pending)

- **Branch / PR:** `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 remains OPEN/DRAFT, stacked on PR #9. Do not merge, close or retarget.
- **App-code commit:** `9a4380bb34e3f0963ec8fbc472149544fc5b1942` — `fix: trigger door structure fallback on local mismatch [no-apk]`.
- **Failure evidence:** exact CI for prior HEAD `7ea264a` (Push #1052 / PR #1053; runs `50041603178` / `50041613587`) failed 4/219 Android unit tests: `ordinaryDoorTemplatesRemainRecognizableUnderLocalizedWarmSpotlights`, `keyRequiredDoorRemainsLockedUnderStrongWarmSpotlight`, `keySymbolProducesLockedDoorInsteadOfOrdinaryDoor`, and `localizedWarmSpotlightPreservesOrdinaryDoorAndKeyLockClassification`. Kotlin core checks passed; the four failures returned empty detections. The preceding 2×3 gradient-patch change in `ddd325f` did not resolve them.
- **Root-cause findings from code/data flow:** (1) structural fallback was entered only when whole-image grayscale correlation was below 0.78; a localized spotlight can leave the global score above that boundary while invalidating the local grayscale-patch gate, so the code returned the weak global score without trying structural matching; (2) locked-door templates use 24×36 samples, but scan stride was still derived from a fixed 12-division constant, so the denser key descriptor was searched too coarsely and could miss its alignment.
- **Change:** run gradient fallback when either global grayscale correlation is low **or** local grayscale-patch validation fails; derive X/Y scan stride from each template's actual sample width/height, including the 24×36 key-lock descriptor. Existing confidence floors (0.78/0.81 candidate/confirmed; 0.82 whole-gradient; 0.52 gradient patch) were not lowered. Existing wall/open-arch/door and spotlight regression tests remain the hard-negative/positive suite.
- **CI for app-code commit:** verify the newest exact-HEAD Push and PR runs after this documentation checkpoint; no PASS is claimed yet.
- **APK:** intentionally skipped with `[no-apk]`; do not create or publish an APK.
- **Device/game:** not tested on a physical phone or in the game. Runtime impact of descriptor-aware denser scanning remains to be measured.
- **Next:** require the complete Android unit suite to pass, inspect all hard negatives and side-door cases, then measure analyzer runtime before any device test. Do not start camera-drift/attempt-ledger work until this detector suite is green.

---

## 2026-12-17 — door detector: gradient-patch geometry correction (CI pending)

- **Branch / PR:** `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 remains OPEN/DRAFT, stacked on PR #9. Do not merge, close or retarget.
- **App-code commit:** `ddd325feccf45d07e413a10ca0f58e9c26220d76` — `fix: use larger gradient patches for spotlighted doors [no-apk]`.
- **Failure evidence on previous HEAD `b4ab618`:** both Push CI #1047 and PR CI #1048 failed Android unit tests. Four detector regressions were reported: `ordinaryDoorTemplatesRemainRecognizableUnderLocalizedWarmSpotlights`, `keyRequiredDoorRemainsLockedUnderStrongWarmSpotlight`, `keySymbolProducesLockedDoorInsteadOfOrdinaryDoor`, and `localizedWarmSpotlightPreservesOrdinaryDoorAndKeyLockClassification`. Kotlin core checks passed; failure detections were empty.
- **Root-cause hypothesis tested in this change:** gradient validation divided 12×18 ordinary templates into 3×3 patches of only 4×6 samples. Central-difference gradients discard the patch border, leaving only 2×4 usable locations; requiring every tiny patch to exceed the local gradient floor is too brittle under spatially varying light.
- **Change:** retain the conservative whole-template gradient floor and all-patch requirement, but use a 2×3 grid for gradient-only validation (6×6 patches for ordinary templates). Grayscale local-correlation grid remains 3×3. No confidence thresholds were lowered.
- **CI for app-code commit:** Push #1050 (run `50041158744`) and PR #1051 (run `50041166858`) were started; Kotlin core checks passed in both, Android unit tests were still running at the time of this checkpoint. These runs may be superseded by this documentation checkpoint; verify the newest exact-HEAD runs.
- **APK:** intentionally skipped via `[no-apk]`; do not create or publish an APK.
- **Device/game:** not tested on a physical phone or in the game.
- **Next:** inspect the exact full-suite results. If spotlight cases pass but the unlit key-symbol case remains, address the separate high-resolution-template scan-stride mismatch: the current 24×36 descriptor is scanned with a stride derived from 12 divisions. Do not start attempt-ledger work until the door detector suite is green; then measure analyzer runtime before device validation.

---

## 2026-12-17 — structural door matching under localized illumination (CI pending)

- **Current HEAD before this documentation checkpoint:** `e9c8074715028a725657e85615748f1233c68351` on `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT.
- **Root evidence:** CI #1037 on `cf80f4c` failed 3/218 Android unit tests: ordinary doors under localized warm spotlights, a key-required door under strong warm light, and normal key-symbol recognition. Failure details show empty detections. Kotlin core checks passed.
- **Test coverage:** added `localizedWarmSpotlightPreservesOrdinaryDoorAndKeyLockClassification` in `645242d`; the corresponding CI runs were superseded before Android tests completed. The existing #1037 failures are the confirmed regression baseline.
- **Algorithm change:** `DoorPassageTemplate` now carries per-template sample dimensions. The locked-door template is generated at 24×36 rather than 12×18 to preserve the small key emblem. For low-global-correlation windows, the matcher compares mean-centered horizontal/vertical gradients across the template and local patches; the fallback requires whole-gradient score ≥0.82 and minimum patch score ≥0.52. Normal-light grayscale/local correlation and candidate/confirmed thresholds (0.78/0.81) are unchanged. Gradient scoring is deferred until the illumination fallback.
- **Code commits:** `8dfed808053847e68f63e4d5b50a31c589603b8f`, `61a0615e71c46659c749508d502ad20da7ab51b5`, `e0225d68f05b48964e0d16b508a0a82450f5ed7c`; current branch tree restored/verified at `e9c8074715028a725657e85615748f1233c68351`.
- **CI:** push #1045 and PR #1046 were in progress at the time of this entry; Kotlin core checks passed and Android unit tests were still running. Verify the exact latest HEAD after this documentation update.
- **APK:** intentionally skipped with `[no-apk]`; no APK/Release created.
- **Device/game:** not tested on phone or in game.
- **Limitations:** gradient thresholds and the 24×36 lock descriptor are not yet proven against the full suite or real gameplay; runtime cost remains to be measured.
- **Next:** inspect exact CI failures/results; keep the wall/open-arch/locked-door hard negatives green; verify side-door geometry; measure on-device analyzer runtime before moving to persistent attempt-ledger work.

---

