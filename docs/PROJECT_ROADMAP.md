## 2026-12-17 — door detector illumination and scaled side-door regression

- **CI finding:** Push CI #1019 on `5d62f3d` failed 2 of 217 Android tests: `ordinaryDoorTemplatesRemainRecognizableUnderLocalizedWarmSpotlights` and `bothSideDoorsKeepIndependentNormalizedGeometryOn691x1536Capture`. Kotlin core checks passed. No APK was built or published.
- **Evidence:** The failing scaled frame retained only `closed-west`; the east side-door template was not detected. The illumination test lost an ordinary door under a localized warm spotlight. The existing matcher used a 3×3 grid of very small local patches and one shared scan stride for both axes.
- **Regression coverage:** Added `bothSideDoorsRemainDistinctUnderWarmSpotlightsAt691x1536` to combine the two failure conditions in one test. Test commit: `3a05a575beed0a5f830e6cb442539f8c9431fb58`.
- **Implementation:** `DoorPassageAnalyzer.scanTemplate` now computes independent X/Y scan strides from scaled feature width/height (12 divisions), improving alignment coverage for narrow templates at reduced capture sizes. Local illumination scoring now uses a 2×3 grid of larger patches, with a conservative global floor of 0.60, local mean floor 0.82 and per-patch floor 0.62 for the illumination fallback. All six local patches remain required; no brightness/color-only signal authorizes a door. Candidate retention per template increased from 4 to 8 to avoid prematurely discarding spatially distinct matches.
- **Implementation commit:** `1ef53b413a81a4644155e941bfac7c9c6b8b253b` — https://github.com/I-am-Inso/NoNameBelowBot/commit/1ef53b413a81a4644155e941bfac7c9c6b8b253b.
- **CI:** Push run #1023 is running. Kotlin core checks passed; Android unit tests are still executing. Do not claim detector tests PASS until the run completes.
- **APK:** Intentionally skipped via `[no-apk]`. No APK or Release created.
- **Device/game:** Not tested on a physical phone or in the game.
- **PR:** #10 remains OPEN/DRAFT, branch `fix/dungeon-entry-loading-and-overlay-safety`; no merge, close or retarget.
- **Limitations:** This change improves template matching against the current regression fixtures; it does not prove general illumination invariance or real-game door interaction. Reduced-resolution scan cost must be checked from CI duration and later on-device profiling.
- **Next:** Inspect CI #1023, fix any remaining false negatives/false positives without weakening lock/negative-fixture safety, then continue camera-drift/attempt-cap lifecycle coverage. Keep APK creation deferred.

---
## 2026-12-17 — retry requires live door presence (implementation awaiting CI)

- **Root cause:** The earlier bounded-retry implementation counted historical SemanticNode.evidence. A door could be present in two post-tap frames, disappear in a later completed scan, and still qualify for retry because the semantic graph intentionally retained old evidence.
- **Recognizer contract:** Added GameObservation.semanticAnalysisPerformed. DungeonScreenRecognizer sets it true only when semantic door/chest analysis actually ran on that captured frame. Frames skipped by the 400 ms throttle or rejected as out-of-order report false; an empty completed scan reports true.
- **Engine behavior:** Pending door state now tracks the last completed semantic scan frame, consecutive positive closed-door scans, and completed scans where the same door is missing. Only distinct post-tap FLOOR_MAP scans count. A matching confirmed door increments the positive count; a completed scan without it resets the positive count. A skipped scan changes neither count.
- **Retry safety:** The engine no longer uses retained graph evidence to authorize retries. Two consecutive completed post-tap scans must positively show the same ordinary closed door. If it disappears or becomes unconfirmed before timeout, the bot pauses rather than tapping from stale evidence. Existing passage success, current-frame coordinates, three-attempt ceiling, combat cancellation and floor-local state remain.
- **Logging:** Added DOOR_PRESENCE_SCAN with frame timestamp, presence, positive count and missing count.
- **Regression:** doorDisappearingBeforeRetryDeadlineIsNotTappedAgain marks each fixture frame as a completed semantic scan; it keeps the door visible for two post-tap scans and then removes it. The expected result is one tap total and a safe pause.
- **Code commits:** 165e0e6 model contract; d0df006 recognizer; 5c913c3 engine scan tracking; aef9496 test fixture; df3bfa6 bookkeeping separation; 1a5cd3e branch correction.
- **PR:** #10 remains OPEN/DRAFT on fix/dungeon-entry-loading-and-overlay-safety; head 1a5cd3eed75c39b146b64ce72f840c0cfc56aa4a. No merge/close/retarget.
- **CI:** PR run #1015 was queued for this exact head; result pending. Kotlin core checks and Android unit tests are not yet claimed PASS for this change.
- **APK:** Not intentionally built or published in this phase. No new Release. The PR workflow can still execute its conditional build step; the current head's commit message controls that step.
- **Device/game:** Not tested on a physical phone or in the game.
- **Limitations:** The retry lifecycle is still driven by semantic door observations and a fixed analyzer cadence. It does not prove that a tap causes the game character to approach a distant door or that the door opens in the real game.
- **Next:** Confirm CI #1015; review retry tests and spotlight/side-door regressions; then extend tests for combat interruption, pause/resume and camera drift without allowing the attempt counter to reset.

---

## 2026-12-17 — side-door detection and sequential interaction

- **User-provided evidence:** Reviewed the new 691×1536 gameplay capture and compared the circled narrow, horizontally slatted side door with the repository reference `docs/research/dungeon-screenshots/в подземелье, закрытые двери (ключ не нужен) справа и слева.jpg`. The repository reference contains two independent side doors with no key symbol; the new capture shows the same side-door form, with no visible lock emblem.
- **Root cause:** Side-door templates are only 48 px wide at the 1220 px reference resolution. The detector used one fixed scan stride of 16 px (about 9 px on a 691 px-wide capture), which was too coarse relative to the scaled side-door feature and could skip useful alignments. Broad front-door and passage templates were not the issue.
- **Code change:** In `DoorPassageAnalyzer.scanTemplate`, the scan stride is now `min(baseStep, scaledWidth / 6)` (minimum 2 px). This refines sampling only for narrow templates; larger templates retain their previous stride. Candidate/confirmed correlation thresholds remain unchanged (0.78 / 0.81); no global confidence lowering or extra detector subsystem was added.
- **Regression tests:** `bothSideDoorsKeepIndependentNormalizedGeometryOn691x1536Capture` checks that both side doors remain distinct and keep normalized geometry at the user's capture dimensions. `independentlyConfirmedSideDoorsAreTappedSequentially` checks that the west door is tapped once, the engine waits for a fresh two-frame passage confirmation, and then the east door is tapped as a separate target.
- **Key-lock safety:** The dedicated `KEY_LOCKED_DOOR` classification remains unchanged. It has no ordinary tap point and is not promoted to `DOOR_INTERACT`; ambiguous detections also remain non-actionable.
- **Implementation commit:** `d7b3eaa4f2f23da9aaefb977f19062a5776003e4` — [commit](https://github.com/I-am-Inso/NoNameBelowBot/commit/d7b3eaa4f2f23da9aaefb977f19062a5776003e4).
- **CI:** Push run [#963](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49974996989) and PR run [#964](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49975002770) both PASS for this exact commit. Kotlin core checks and the full Android unit-test suite passed; both workflows completed debug APK assembly.
- **APK:** [`ci-build-963-1` release](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-963-1) — [direct APK download](https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-963-1/app-debug.apk), 33,433,755 bytes, SHA-256 `f3ede76ed0a395daf8f39e0b007cce0e1fb0b66f0d41426b6b30cc45566dc94d`. Release tag points to the implementation commit above.
- **Device/game verification:** Not yet installed or tested on a physical phone. No claim is made that the doors open successfully in-game. The interaction still taps the currently detected door center; a calculated screen-space approach path to a distant door is not implemented.
- **PR:** PR #10 remains OPEN/DRAFT; no merge, close or retarget action was performed.
- **Next:** Install this APK on the Redmi Note 10 Pro and supervise a room with two side doors. Verify each distinct no-key door gets one interaction in sequence, the locked door is ignored, and fresh `DOOR_OPEN_CONFIRMED` evidence is logged before the next interaction. Capture the log if a door is still missed.

---

## 2026-12-16 — treasure reward recognizer implementation in CI

- **Implementation commits:** `4caede4` generates local grayscale descriptors for the three original treasure-reward layouts; `5b34efe` adds `TreasureRewardAnalyzer`; `3906782` routes a positively matched reward modal to one current-frame `REWARD_CONTINUE` target and clears navigation state for that observation.
- **Detector design:** two independent anchors (the «Сокровище» title and the Continue button) are matched against layout-specific templates. The button point is returned from the current captured frame; the template bank is generated from the original JPEGs and the originals remain outside APK assets. Ambiguous or low-score matches return null.
- **Tests already committed:** three reward positive fixtures, 23 minimap/door/world-chest hard negatives, and a recognizer→policy contract asserting a single Continue tap expecting FLOOR_MAP. These tests were committed before the production analyzer and previously caused the expected RED CI failure.
- **Current exact head:** `39067823c1949087cfb4129c0a750d54767ee024`; PR #10 OPEN/DRAFT; PR #9 unchanged OPEN/DRAFT. No merge, close or retarget action.
- **CI:** push run [#941](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49856259869) is running; Kotlin core checks passed and Android unit tests are in progress. PR run [#942](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49856275841) is queued. No new APK has been published from this head.
- **Device/game:** not tested on a physical phone. No reward modal interaction, chest collection, movement or complete floor is claimed.
- **Next:** inspect the focused reward analyzer test results; correct any false-negative/false-positive or compilation issue; require push and PR CI PASS for the exact final head before preparing an APK for the first supervised phone test.

---

## 2026-12-16 — Android-native product direction and treasure reward recognition

### Product architecture decision

- User delegated technical choices and confirmed the product requirement: a standalone Android application; no PC-side runtime or framework selection is expected from the user.
- Chosen architecture: continue the existing Kotlin Android app, MediaProjection (with Android consent) for capture, AccessibilityService for bounded taps, and local on-device recognition/decision-making.
- Rejected as required runtime dependencies: MaaFramework/MaaFwApp + Shizuku, Python + ADB host, root and cloud vision. They add installation/runtime complexity without solving game-specific recognition and navigation.
- OpenCV remains optional only if a measured detector improvement justifies the dependency. No external frame transfer or paid cloud model.
- Product target remains universal Android phones; Redmi Note 10 Pro is the first validation device, not a hard-coded screen profile.
- Decision records: [ADR-010](adr/ADR-010-native-android-product-architecture.md) and [design spec](superpowers/specs/2026-12-16-native-android-product-direction-design.md).

### Current implementation checkpoint

- Active branch: `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9. Neither PR was merged, closed or retargeted.
- Branch head before this checkpoint: `38c4bc36567408e19933e650af597816a442afe5`.
- Door interaction is already implemented in code: two-frame graph confirmation, current-frame tap point, one bounded attempt and post-tap passage evidence. It has not been verified on the physical phone.
- Latest CI: push #931 and PR #932 PASS for `38c4bc36567408e19933e650af597816a442afe5`.
- Latest APK: [`ci-build-931-1`](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-931-1), [direct download](https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-931-1/app-debug.apk), SHA-256 `aaa76da858ea5ab5e315a5281fd47ed3b16a6abc5b251082033b4d72fbecbb2a`. CI-built, not installed or game-tested.
- Last confirmed in-game path remains HOME → dungeon-entry menu → loading → FLOOR_MAP. Movement, doors, chests, stairs, full clear and complete run are not confirmed.

### Next implementation slice — treasure reward modal

- Existing code detects world-chest candidates and carries target geometry into the floor semantic graph. Three reward screenshots already exist as full-frame test fixtures and are not packaged as APK assets.
- Add local recognition for the reward-modal structure and its dynamic Continue button. The button's vertical position changes with one, two or three item rows; derive its target from the current frame.
- Positive fixtures: three reward-reference frames. Hard negatives: 10 minimap frames, 7 door frames and 3 world-chest frames.
- Wire a confirmed reward modal to existing `CHEST_REWARD` / `REWARD_CONTINUE` policy path. After Continue, require a fresh `FLOOR_MAP` postcondition before resuming exploration.
- Do not tap a world chest merely because it was detected. There is no reliable screen-space player-to-chest approach/reachability mapping; arbitrary direct center taps are not accepted.
- Plan: [2026-12-16 treasure reward recognition](superpowers/plans/2026-12-16-treasure-reward-recognition.md).
- Device/game verification: pending. Do not claim chest collection or full dungeon completion from screenshot tests or CI.

---
## 2026-12-16 — First actionable door-interaction loop

- **Implementation commit:** `dcd9108d15be86ac2e1da8c0823fdd33d3fd0882` on `fix/dungeon-entry-loading-and-overlay-safety`.
- Added current-frame normalized target geometry to semantic observations and graph nodes. Ordinary closed doors and open-passage detections carry a tap point; a key-locked door deliberately carries no ordinary tap point.
- The engine now promotes a door to an actionable target only after the semantic graph confirms the same object on two independent frames. The policy prioritizes this confirmed door over another frontier movement and sends one tap to its current-frame center.
- After dispatch, the engine waits for a new nearby open-passage node. The evidence must contain at least two independent frames and **every evidence frame must be newer than the tap**; already-known passage nodes are excluded. A confirmed relation is recorded as `DOOR --LEADS_TO--> PASSAGE`.
- Door attempts are bounded per floor and screen region to prevent a small camera/object shift from causing repeated taps. If the postcondition is not observed before timeout, the bot pauses instead of blindly retrying. Combat cancels an interrupted attempt safely.
- **Tests added:** policy prioritizes a confirmed door; ordinary closed-door target geometry is preserved; locked doors have no ordinary tap point; one-frame detections cannot trigger taps; post-tap passage evidence confirms the graph relation; pre-tap passage evidence cannot confirm opening; shifted duplicate detections do not trigger another tap; unconfirmed interaction pauses without repeating.
- **CI:** push [#929](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49712504741) and PR [#930](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49712511392) both PASS, including Kotlin core checks and Android unit tests.
- **APK:** [`ci-build-929-1`](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-929-1), [direct download](https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-929-1/app-debug.apk), 33,417,371 bytes, SHA-256 `ffd5fab389abe665844067a692befd1c4ef9a9f9f705790348b2d5360625c127`. Built and published after CI PASS; **not installed or tested on a phone/game session**.
- **Important limitations:** this is a door-click and visual-postcondition slice, not yet a complete approach/pathfinding solution. There is no reliable screen-space player anchor to calculate the distance/direction to a door, so the action taps the detected door center directly; whether the game auto-approaches from that tap is unverified. The open-arch reference is not a same-door before/after pair, so the two-frame passage observation is a conservative visual postcondition, not proof of causal opening on a real device. Chest geometry is now carried in semantic observations, but `CHEST_INTERACT` and reward-modal recognition are still not wired. Existing frontier movement/direction calibration and full-floor exploration remain incomplete.
- **PR state:** PR #10 remains OPEN/DRAFT with this branch as its head; PR #9 remains OPEN/DRAFT. No PR was merged, closed or retargeted.
- **Next:** install this APK on the Redmi Note 10 Pro and run a bounded test with one ordinary closed door. Check for `DOOR_INTERACTION_DISPATCHED`, then either `DOOR_OPEN_CONFIRMED` or `DOOR_INTERACTION_UNCONFIRMED`. Export the JSONL log; use the observed behavior to implement the missing approach step and then wire chest/reward interaction.

See [ADR-009](adr/ADR-009-confirmed-door-interaction.md) for the interaction contract and its limits.

---

## 2026-12-15 — Real minimap validation on the 13 dungeon screenshots

- Added `MinimapRealScreenshotValidationTest.kt` and extended the Gradle test-fixture generator. It uses 10 real gameplay minimap crops plus all 3 full-screen treasure-reward frames as negative examples. Original JPEGs remain in `docs/research/dungeon-screenshots/`; generated RGBA fixtures live only under the build test-resource directory and are not packaged into the app APK.
- The 10 gameplay frames all produced a player-cell candidate matching the manually reviewed gold player glyph annotation within 4 grid cells, with **630–1664 WALKABLE cells** and a reachable route of **2–3 cells**. Detector confidence ranged **0.888–0.950**. The blue diamond remains a separate, not-yet-classified map symbol; it is not used as the player position.
- All 3 treasure reward dialogs were correctly rejected as `FLOOR_MAP` and produced no navigation proposal.
- **CI:** push [#832](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49601901055) and PR [#833](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49601916596) both PASS for test commit `e95294b4742cf278a8cef118cb28c9a8db82e4f0`, including Kotlin core checks and full Android unit tests.
- **Scope:** test/build configuration only; no production recognition logic, runtime dependencies or input behavior changed. The commit used `[no-apk]`; no APK was built or published from it.
- **APK:** latest published release remains [`ci-build-824-1`](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-824-1), source `c11d5b8621b1e69af62284399be39695e681f9bf`, SHA-256 `91bc71b5d1e0587819ca26ac3fc8fc96e61ae6f9242e2c1788ecb7153fe48bdd`. Not installed or game-tested.
- **Interpretation:** the existing minimap detector passes this bounded screenshot regression set; this does not establish correctness on every floor, prove live two-frame stability, or count as phone/game verification.
- **Next:** start Task 5 — static door/passage detection. Use the six no-key door views, one key-required door, and the open-archway candidate in the top-3 screenshot. Keep the open-archway example provisional until its negative geometry is reviewed; do not infer door opening or confirmed obstruction without a fresh postcondition.

---

## 2026-12-15 — 13 gameplay screenshots uploaded and analyzed

- User uploaded 13 original gameplay JPEGs to `docs/research/dungeon-screenshots/`; all 13 were verified as **1220×2712**. The full-screen originals remain research data and must not be packaged into the APK.
- Added the detailed inventory and visual/code analysis in [ANALYSIS-2026-12-15.md](research/dungeon-screenshots/ANALYSIS-2026-12-15.md), commit `b80418c7975e30b3ac67ae0095a2264c63d4c74d`.
- Evidence groups: six no-key door screenshot files (one includes two side-door instances), one key-locked door, three world-chest views, and three treasure reward dialogs with one/two/three item rows.
- Visual evidence: ordinary doors use a wooden leaf in a stone arch; the key-required example has a separate gold lock symbol; open archways are potential passage negatives; chests are shown at three different relative positions; the reward dialog has a stable structure but its Continue button moves with the variable item-row count.
- Minimap/environment evidence: multiple room/corridor layouts and frontier boundaries are visible. Unknown/dark regions are not proof of walls. The gold player glyph has now been manually annotated and checked against the detector on 10 real gameplay frames; the blue diamond and other symbols remain separate/unclassified.
- **Implementation audit:** `MinimapFrameAnalyzer` now has both synthetic tests and a real-screenshot regression suite. `DungeonScreenRecognizer` still does not emit semantic room/door/chest/stairs observations. `FloorSemanticGraph` is present but has no live producer. `FrontierObjectiveTracker` still reports `frontierScanComplete=false`. Chest reward state is supported by policy but not recognized; `CHEST_INTERACT` is not wired into the live workflow.
- Missing evidence: no same-door before/after-open pair, no opened/empty/locked chest world state, no post-Continue map frame, and no stairs/exit examples. Do not infer these outcomes or fabricate fixtures.
- GitHub at upload commit `2a20d44d10b6cc912718bbece66154a95c0e09dd`: PR #10 OPEN/DRAFT, PR #9 OPEN/DRAFT; push CI #820 and PR CI #821 PASS. CI published `ci-build-820-1` (33,384,603 bytes; SHA-256 `525fb802a21e4da1ef54b8048f3a3238cd545e4eb2c002f51d32bb4705912da3`). This was an upload-triggered build with no Kotlin feature changes; not installed or game-tested.
- No app code, tests, dependencies or runtime behavior changed during screenshot analysis.
- **Next:** begin the evidence-backed door/passage detector, followed by chest/reward lifecycle. Keep unknown evidence fail-closed; no PR merge/close.

---

## 2026-12-15 — Dungeon screenshot reference folder prepared

- Created `docs/research/dungeon-screenshots/README.md` in commit `cdd93ba525541c6f683b3120667f30b0dfc8fb1f`.
- This is the dedicated upload location for original full-screen gameplay screenshots used to study the minimap, player position, rooms/corridors, doors, chests and before/after interactions.
- The README defines filename examples, recommends preserving original resolution and the full screen, and asks for positive plus hard-negative examples. It explicitly keeps this dataset separate from Android assets/APK packaging.
- Existing dungeon-entry menu references remain in `docs/assets/reference/`; they are not substitutes for door/chest/minimap gameplay samples.
- No application code, tests, dependencies or APK changed. No device/game verification is applicable to this repository-preparation change.
- Branch: `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 remains OPEN/DRAFT, PR #9 remains OPEN/DRAFT. No PR was merged, closed or retargeted.
- Next: upload the original gameplay screenshots into the new folder; then inventory and analyze the set before implementing any door/chest/minimap detector.

---

## Development update — 2026-12-15: correct frontier movement input

- **Re-analysis correction:** the earlier suspected planner bug that could select the current player cell as its own frontier was not valid: `FrontierRoutePlanner` already excludes `start` with `current != start`. Unknown minimap cells are deliberately not route destinations. Frontier exploration is intended to approach the boundary with a game-field direction tap.
- **Confirmed implementation defect:** `GameAutomationEngine` routed `MAP_FRONTIER` through a 650 ms AccessibilityService stroke whose path contained only one `moveTo(x, y)`. Android documents a zero-length path as a touch that does not move; a longer duration makes it a stationary long press, not a directional drag. The code therefore diverged from accepted ADR-001 and the hybrid-exploration contract.
- **Decision:** recorded in [ADR-008](adr/ADR-008-game-field-frontier-tap.md). Use one frame-bound tap for `MAP_FRONTIER` at the fresh detector-derived game-field direction point. Keep `MINIMAP_DESTINATION` as a tap only for the already validated current-frame WALKABLE route. Do not introduce joystick dragging without evidence of that control model.
- **Implemented:** `GameAutomationEngine` now dispatches both movement surfaces through `tapFramePixel`; event logs distinguish `GAME_FIELD_TAP`, `MINIMAP_TAP` and generic `TAP`. Removed `holdFramePixel` from `InputController`, `GuardedInputController` and `BotAccessibilityService`. Updated the hybrid specification and implementation plan.
- **Regression test:** CI #808 first failed at the expected assertion because the old implementation still called the stationary-hold path. The test was corrected and the implementation then passed the full suite.
- **Commits:** test `101910b3edacf3b6a6365e8775744427c76ad1d2`; ADR `3e6922cabe0a8ae5d6a01631b7cb75a2a9142b79`; app-code + spec/plan correction `b0056bf2d9c9b108d0732bdd64ecac6ad297669a`.
- **CI:** push [#812](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49582759290) and PR [#813](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49582782859) both **PASS** for exact app-code SHA `b0056bf2d9c9b108d0732bdd64ecac6ad297669a`: Kotlin core checks, full Android unit tests, debug APK build and release publication.
- **APK:** [`ci-build-812-1`](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-812-1), [direct download](https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-812-1/app-debug.apk), 33,384,603 bytes, SHA-256 `87c367ef85e25702dded7d3c6efbd93bf6252d26d6225088751e1e6c1c4a503a`.
- **Device/game:** not installed or verified on a physical phone. The last game-verified APK remains `ci-build-655-1`, which confirmed entry through FLOOR_MAP only. No full-floor movement or clear is claimed.
- **Next:** install `ci-build-812-1`, perform one supervised frontier tap, wait the full 15-second postcondition and inspect the JSONL. If the tap does not move the character, investigate the actual game control semantics from observed evidence; do not infer a closed door or add a joystick drag by guesswork.
---

## Development update — 2026-12-15: reduce expanded overlay footprint

- **User feedback:** the expanded panel remained visually oversized after the button glyphs were reduced.
- **Root cause:** the header still reserved 112 dp for the screen label and 40 dp for collapse, while the two action controls occupied a separate 48 dp row; outer padding was also 4 dp on every side.
- **Implemented:** narrowed the one-line screen label to 68 dp, retained the 40 dp collapse target and 48 dp Start/Pause + Stop touch targets, and reduced outer padding to 2 dp. The expanded panel is now approximately **112×92 dp** before optional details, versus approximately 160×100 dp previously. Main visible button bodies remain 26×26 dp; details remain opt-in.
- **Accessibility/safety:** the primary action targets remain 48×48 dp. The panel stays a single draggable overlay; no changes to focus guard, emergency Stop, or game-input pass-through.
- **App commit:** `d19a034e9587d868296a7cf5542e44bfc74930b6`.
- **Verification:** source-level dimension review only at this point; fresh CI and APK build are required. Physical-device layout and touch usability are not yet verified.
- **Next:** inspect CI for this exact commit, then install the resulting APK and verify the compact panel on the phone. Continue supervised movement validation separately.
---

## Historical update — 2026-12-15: compact controls and superseded stationary-hold experiment

- **Overlay correction:** replaced font-dependent Unicode button labels with Canvas-drawn play, pause, stop and collapse glyphs. Visible control bodies are approximately 26×26 dp; clickable areas remain 48×48 dp.
- **Superseded movement experiment:** the first `MAP_FRONTIER` implementation used a stationary 650 ms hold. That implementation was removed by app-code commit `b0056bf2d9c9b108d0732bdd64ecac6ad297669a`; see the newer roadmap entry above and [ADR-008](adr/ADR-008-game-field-frontier-tap.md). Do not use `HOLD_650MS` as a current mode or implement joystick dragging without evidence.
- **Historical verification:** CI push #796 and PR #797 passed for the prior SHA `893a9aa9cd8864dcaece8d80cd79fdbd2535ca89`; APK `ci-build-796-1` is superseded for frontier-movement validation by `ci-build-812-1`.
- **Device/game:** the old APK was not verified on a physical phone; no in-game movement claim was made.

---

## Development update — 2026-12-15: compact screen-aware floating controls

- **User-approved behavior:** the panel shows the latest recognized game screen instead of the bot name. Labels derive from `GameObservation.state`; unknown observations display «Неизвестный экран».
- **Controls:** one square 48×48 dp toggle shows ▶ while stopped/paused and Ⅱ while running; tap starts/resumes or pauses. One square ■ button stops. Manual Log is removed. The collapsed launcher remains 48×48 dp; one overlay is draggable in both states.
- **Stop/export:** Stop waits for engine shutdown and pending event writes, appends a BOT_STOPPED event, exports JSONL to persistent app-private `filesDir/diagnostics/exports`, names it `NoNameBelow_yyyy-MM-dd_HH-mm-ss.jsonl` using phone local time, and opens Android's share chooser. FileProvider is scoped to that exports directory.
- **Safety:** presentation toggles do not change BotControlRuntime; focus guard, emergency stop and alpha-zero + FLAG_NOT_TOUCHABLE input handoff are preserved. Buttons keep 48 dp touch targets while showing compact square icons.
- **TDD RED evidence:** CI run #767 (job 152558710909) failed because `OverlayPanelState` was missing; Kotlin reported unresolved references in `OverlayPanelStateTest`. Model and screen-label tests are now included; GREEN awaits fresh CI.
- **Branch:** `fix/dungeon-entry-loading-and-overlay-safety`; PR #9 and #10 remain OPEN/DRAFT and stacked; neither was merged, closed or retargeted.
- **Verification:** no local Gradle execution in this session. Fresh CI must pass Kotlin checks, full Android unit tests and debug APK packaging. Not tested on phone or in game.
- **Next:** inspect CI for the implementation commits, fix failures, wait for PASS before sharing APK, then verify labels, toggle, stop-save/share, drag and game touch pass-through on device.

---

## Development update — 2026-12-15: current validation APK for supervised movement

- **Purpose:** the last published APK (`ci-build-715-1`) predates the latest floor-evidence, typed-obstruction and log-export changes. The exact current source needed a real device-test build before diagnosing movement or OCR.
- **Documentation sync:** refreshed `AGENTS.md`, `docs/AI_AGENT_WORKFLOW.md` and the hybrid exploration plan's execution notes to match the live branch, PR stack, code/test commits, CI and current blockers.
- **Build source commit:** `d92555f743a01ee2f6ac6644e4a7002c5de7b58a` (`docs: sync current project state and build validation APK`). This commit changes project documentation only; application code is the latest branch code, with latest app-code commit `c00e3db93ba6d9de908453ad1a0d0283bd06047d` and logger test fix `0b7e58060313314cce89207f1a7e52bf451b8b56`.
- **Branch / PR:** `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 remains OPEN/DRAFT, based on PR #9's `feature/minimap-navigation-reliability`; PR #9 remains OPEN/DRAFT. No merge, close or retarget.
- **CI:** push run [#759](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49539883915) and PR run [#760](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49539894083) both **PASS** for exact build source commit `d92555f743a01ee2f6ac6644e4a7002c5de7b58a`: Kotlin core checks and the full Android unit-test suite. Push CI completed `assembleDebug` and release publication; PR CI correctly skipped release publication.
- **APK / release:** [`ci-build-759-1`](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-759-1), [direct APK download](https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-759-1/app-debug.apk), source `d92555f743a01ee2f6ac6644e4a7002c5de7b58a`, 33,384,547 bytes, SHA-256 `0e2b61b93f7a4921d3f8d33c4d63f252654bc1c578dcf44b90c5bd12872f9ca9`.
- **Important status distinction:** APK is built and CI PASS, but this build has **not** been installed, tested on a phone, or validated in the game. The last real-game evidence is still the older `ci-build-655-1` entry test through FLOOR_MAP.
- **OCR wiring audit:** `FloatingBotOverlayService` constructs `LocalFloorHudOcrReader` and injects it into `DungeonScreenRecognizer`. No missing dependency wiring was found. The reader returns null on failed/low-confidence parse and currently does not log raw OCR output or failure reason; absence of `FLOOR_IDENTITY_INITIALIZED` remains unresolved until a fresh phone log/frame is examined.
- **Remaining functional gap:** the live recognizer emits no room, passage/door, chest or stairs semantic observations and has no trustworthy `frontierScanComplete` producer. `FrontierObjectiveTracker` currently reports this flag as false. Do not claim FULL_CLEAR is reachable in the game yet.
- **Door rule:** the previously uploaded arched-door screenshot/video are candidate references only, not accepted closed-door positives. The user plans to provide a representative closed-door screenshot; an open-passage negative is also required. No detector samples or synthetic fixtures were fabricated.
- **Next:** install this APK and run one supervised bounded frontier move without interrupting the full 15-second postcondition. Capture the JSONL through the overlay **Лог** button; inspect movement confirmation/failure and `FLOOR_IDENTITY_INITIALIZED`. Only after that evidence should we adjust the recognizer or implement the first passage/door detector.

---

## Development update — 2026-12-15: one-tap local diagnostics export

- **Root cause:** the app already wrote a bounded JSONL event journal and had a tested `RunEventLogExporter`, but the floating overlay had no user-facing way to retrieve the log. This made supervised device runs unnecessarily difficult to diagnose.
- **Implemented:** added a **Лог** button to the existing floating controls. It snapshots the current and rotated JSONL segments, writes the export only to the app cache, and opens the Android share chooser using a non-exported AndroidX `FileProvider` with a narrowly scoped cache path. Export is explicit and user-triggered; no screenshots, video, cloud upload, or new runtime dependency are involved.
- **Concurrency:** `RunEventLogger.exportTo()` shares the logger's synchronization lock with `record()`, so an export does not read a partially appended event line.
- **Regression coverage:** `RunEventLoggerTest.exportsTheJournalSnapshotThroughTheLogger` verifies the logger-level export path. The first CI attempt exposed incorrect escaping in the new test strings; the test was corrected in `0b7e580`.
- **App-code commit:** `c00e3db93ba6d9de908453ad1a0d0283bd06047d`.
- **Test-fix commit / current head:** `0b7e58060313314cce89207f1a7e52bf451b8b56`.
- **CI:** push [#49491572270](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49491572270) and PR [#49491579921](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49491579921) both **PASS**: Kotlin core checks and full Android unit-test suite. APK build/publication skipped via `[no-apk]`.
- **PR:** #10 remains OPEN/DRAFT, based on PR #9; PR #9 and #10 remain separate. No merge, close, or retarget.
- **APK:** no APK was built. Latest release remains `ci-build-715-1`, which predates the export button.
- **Device/game:** export button itself has not yet been exercised on a phone. No movement, room, door, chest, stairs, or full-clear claim is changed by this work.
- **Existing visual candidate:** previously uploaded Library media include `Screenshot_2026-12-13-12-59-48-813_com.elsegate.nonamebelow.jpg` and `Screenrecorder-2026-12-14-12-06-57-344.mp4`; both show an arched dark door-like object. These are candidate references only, not accepted detector fixtures; they have not been committed to the repository. User confirmation is needed before treating them as closed-door positives.
- **Next:** confirm whether the existing arched door examples represent the closed-door obstacle of interest. Then collect/approve an open-passage negative reference and implement a local detector with positive and hard-negative validation. In parallel, the next supervised APK should verify a bounded movement and confirm that the **Лог** button produces a shareable JSONL file.

---
## Development update — 2026-12-15: incremental map-revision integration proof

- **Added regression test:** `GameAutomationEngineTest.incrementalMapRevisionPreservesSemanticGraphCoverageAndNavigationMemory`.
- The test creates a semantic room node from two independent FLOOR_MAP frames, records the corresponding coverage objective, records a failed directed movement edge, then advances the minimap map revision. It verifies the semantic graph, objective ledger, visited player cell and failed directed edge all survive. A map revision is not a floor transition.
- **Test commit:** `0f30c4a5c3c269d075c8f830dceba3e8c20fcb7f`; no production code changed in this commit.
- **CI:** push [#49478501102](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49478501102) and PR [#49478507487](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49478507487) both **PASS** for the exact commit: Kotlin core checks and all Android unit tests. APK build/publication skipped via `[no-apk]`.
- **Branch/PR:** PR #10 remains OPEN/DRAFT and stacked on PR #9; both PRs remain separate. No merge or retarget.
- **Device/game:** not tested; no APK was produced. Latest release remains `ci-build-715-1`, which predates these changes.
- **Next:** obtain the first real closed-door gameplay reference and build a local positive/negative detector. Until then, the semantic graph remains a data model only and FULL_CLEAR remains gated.

---

## Development update — 2026-12-15: typed proof for blocked frontiers

- **Direction audit:** the accepted hybrid architecture remains the correct path. The existing minimap grid and route planner own geometry; the floor-local semantic graph owns room/door/POI identity; the existing engine remains the single observe-decide-act loop. No parallel controller, cloud vision, YOLO/ONNX runtime or new dependency was introduced.
- **Root cause:** `FloorCoverageTracker.isResolvedForFullClear()` treated any `BLOCKED FRONTIER` as resolved. `applyEvidence()` could therefore bypass `markBlocked()`'s nonblank-reason check; a free-form string or no-progress explanation could falsely satisfy FULL_CLEAR.
- **Test-first evidence:** commit `efa613f1db09de565fe06e0abd7fbc1ce946fab0` added `freeFormBlockedFrontierReasonCannotProveAnActualObstruction`. CI correctly went RED: 175 tests, one expected failure (`unresolvedCount` was 0 instead of 1).
- **Implemented:** `ConfirmedObstructionEvidence` now requires a nonblank detector ID, two distinct source frame IDs, observation timestamp and nonblank reason. `FloorObjective` carries this typed proof; `markBlocked()` accepts the proof rather than a string. FULL_CLEAR resolves a blocked frontier only when the proof is present. BLOCKED ROOM/CHEST/STAIRS remain unresolved.
- **Lifecycle:** explicit recheck to IN_PROGRESS or completion clears the old obstruction proof. Weaker repeated observations preserve an existing BLOCKED proof and preserve the objective's original detail text.
- **Specification:** ADR-007, the hybrid exploration spec and implementation plan now explicitly state that failed movement, timeout, generic no-progress or free-form detail is not obstruction evidence.
- **Final app-code commit:** `394b478569ae29ba89b2c0927a95f85dc5729e0b`.
- **CI:** push [#49476807745](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49476807745) and PR [#49476814696](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49476814696) both **PASS** on the exact app-code commit: Kotlin core checks and all Android unit tests. The first implementation attempt exposed an existing detail-preservation regression; it was corrected in `394b478` and both final workflows passed.
- **APK/release:** no APK was built or published for this `[no-apk]` change. Latest release remains `ci-build-715-1`, source `2ef49206ba64dfbfc35762a383ae5c8b0099c8be`, SHA-256 `8f2d89a9973905f8dd936978b0df8c7480ccb8393472f79d6ae7b280b0de6439`; it predates this change and is not a validation build.
- **Device/game:** not tested. The previously verified live milestone is still HOME → entry menu → loading → FLOOR_MAP. Current recognizer still emits only minimap/player/frontier evidence; it does not yet detect rooms, doors, chests, stairs or trustworthy frontier exhaustion. FULL_CLEAR therefore remains fail-closed.
- **Next:** continue with real gameplay evidence. Verify a bounded movement on a consolidated APK when the next substantial feature set is ready; then use the planned real closed-door reference to build the first local door detector. Do not infer blocked doors or frontier exhaustion from movement failures.

---

## Development update — 2026-12-15: floor evidence and transition safety

- **Active line:** `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT based on PR #9's `feature/minimap-navigation-reliability`. PR #9 remains OPEN/DRAFT for navigation reliability. Their scopes remain separate; no merge, close or retarget was performed.
- **Latest app-code commit:** `45cf4f91c2e3600f35f2d0c5961dd4c4015d2cf6`.
- **Root cause fixed:** `GameAutomationEngine` previously applied `floorCoverageEvidence` and `semanticObservations` before validating the classified screen. Regression tests reproduced that UNKNOWN and COMBAT frames could add completed objectives and semantic nodes. Full ledger/graph mutations are now accepted only from positively classified `FLOOR_MAP` observations.
- **Floor transition safety:** HUD floor identity is now observed only on `FLOOR_MAP`. Any intervening UNKNOWN/loading/combat/menu state clears a pending candidate without changing the current identity, so two non-consecutive map readings cannot confirm a transition.
- **Exit evidence boundary:** a recognized `FLOOR_EXIT` may contribute only `stairsConfirmedReachable` for the immediate descent decision. Its objective list and `frontierScanComplete` are ignored; the existing ledger must already be satisfied from map evidence. The engine emits `FLOOR_EXIT_STAIRS_EVIDENCE` for this limited input and rejects semantic updates from the exit overlay.
- **Regression tests:** added/updated tests for UNKNOWN and COMBAT evidence rejection, accepted FLOOR_MAP evidence, combat HUD readings not resetting the floor, consecutive map-frame transition debounce, and floor-exit stairs-only evidence. Existing semantic graph/combat/floor-transition and movement tests remain in the full suite.
- **CI:** push [#49472373632](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49472373632) and PR [#49472380399](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49472380399) both **PASS** on exact commit `45cf4f91c2e3600f35f2d0c5961dd4c4015d2cf6` (Kotlin core checks and Android unit tests). APK build/publication was intentionally skipped; no APK was produced for this change.
- **Latest published APK:** [`ci-build-715-1`](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-715-1), source `2ef49206ba64dfbfc35762a383ae5c8b0099c8be`, SHA-256 `8f2d89a9973905f8dd936978b0df8c7480ccb8393472f79d6ae7b280b0de6439`. It predates this safety fix; do not use it to verify the new behavior.
- **Device/game verification:** no new phone/game test. The only confirmed live segment remains HOME → dungeon-entry menu → loading → FLOOR_MAP on the older `ci-build-655-1`. Movement and full dungeon completion are still unverified.
- **Current blockers:** `DungeonScreenRecognizer` does not yet produce semantic room/door/chest/stairs observations, and it always reports `frontierScanComplete=false`. Repository references cover dungeon-entry menus only; there are no real positive/negative room, closed-door, chest or stairs frames. Do not invent detectors or mark unknown areas complete.
- **Next:** continue only with evidence-backed work that can be validated without fabricated game imagery. When the closed-door detector becomes the next real blocker, use the user's planned in-game reference screenshot; then implement and test the door/blocked-frontier producer without treating generic no-progress as proof of a closed door.

---

## Development update — 2026-12-15: FULL_CLEAR and frontier replanning corrected

- **User-defined completion semantics:** FULL_CLEAR is not 100% map coverage. A positively confirmed inaccessible passage may be excluded from reachable exploration, but this never marks unknown rooms or loot beyond it as completed.
- **Implemented:** `FloorCoverageTracker.isFullClearSatisfied` is now the explicit completion contract; deprecated `isPerfectClear` remains as a compatibility alias. Required objectives resolve only when COMPLETED, except a confirmed BLOCKED FRONTIER which resolves that traversal opportunity. BLOCKED ROOM/CHEST/STAIRS and all UNCERTAIN, DISCOVERED or IN_PROGRESS objectives remain unresolved. A non-empty required ledger, explicit reachable-frontier exhaustion and reachable stairs are still required. Coverage percentage is informational only.
- **Implemented:** `FrontierObjectiveTracker` no longer changes a previous target to UNCERTAIN when the planner chooses another. Previous targets remain IN_PROGRESS and may be selected/rechecked later. A fresh explicit IN_PROGRESS observation can reopen a previously BLOCKED or UNCERTAIN objective; weaker passive observations cannot.
- **Regression coverage:** tests now cover blocked frontier vs blocked room, uncertain frontier, FULL_CLEAR gating, replan/reselect/complete, and explicit recheck/reopening. Intermediate red commit `fac9fa796af08d88c0f0a48efdf7551bea12dace` failed as expected during test-first development; the compile issue in the first implementation attempt was corrected in subsequent commits.
- **Implementation commits:** `a80df045ee17ab5b3bbc5c956e48f020c4488412` (floor semantics + ADR-007), `12b2f32a0defcffb51a101850ef76394e5eea7b5` (explicit retry tests), `c4990e6245f273575d850f918db835f2ce79adc8` (reopen blocked/uncertain objectives). Current PR #10 head after the final documentation update is recorded in the branch history; latest app-code commit is `c4990e6245f273575d850f918db835f2ce79adc8`; PR #10 remains OPEN/DRAFT and based on PR #9. PR #9 and #10 have not been merged, closed or retargeted.
- **CI:** PR workflow [#49464260282](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49464260282) PASS for the app-code commit `c4990e6245f273575d850f918db835f2ce79adc8`, including Kotlin core checks, all Android unit tests and debug APK packaging. Later commits in this task are documentation-only. Push run #49464252509 was cancelled; the successful PR run is the verification result to use.
- **APK:** CI completed the debug APK packaging step, but no release was published and no APK is being requested for user installation at this stage. Continue the larger implementation before preparing one consolidated user-facing APK.
- **Device/game verification:** no new device or in-game test. Door detection and reachable-frontier exhaustion are still not produced by the live recognizer; it currently reports `frontierScanComplete=false`. Do not claim door handling or full floor completion.
- **Next:** continue the remaining hybrid exploration plan, especially evidence-backed semantic-object lifecycle and trustworthy frontier exhaustion; use real in-game reference images before implementing door/chest/stairs detectors.

## Development update — 2026-12-15: hybrid floor semantics and safe minimap routes

- **Implementation commit:** `328d43975732f36a9f876d9a378e85b3cbf250bb` on `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 remains OPEN/DRAFT and stacked on PR #9. Neither PR was merged, closed or retargeted.
- **Implemented in code:** `FloorCoverageTracker` now permits FULL_CLEAR descent only when the frontier scan is complete, at least one required objective exists, every required objective is COMPLETED, and stairs are confirmed reachable. BLOCKED and UNCERTAIN required objectives now block descent. Optional objectives are explicit and default to required.
- **Implemented in code:** new floor-local `FloorSemanticGraph` confirms a node only after matching CONFIRMED evidence from two distinct frame IDs; candidate/ambiguous evidence cannot create nodes, edges require confirmed endpoints, and floor transition clears the graph.
- **Implemented in code:** minimap destination proposals now carry the full route's cells, classes, confidence values, destination cell and source-frame timestamp. Policy rejects minimap taps unless the complete route is orthogonally connected, every cell is WALKABLE above the existing 0.85 map threshold, the destination is inside the minimap ROI, and the proposal belongs to the current observation frame. Short frontier exploration remains a separate game-field action.
- **Diagnostics:** observation events now include frame dimensions/age, detected targets, complete route evidence, floor objective states and HUD reading; policy decisions and action postconditions include target/source/destination/revision details. Existing bounded local JSONL rotation/export is retained; no screenshots or network upload are added.
- **Automated checks:** regression tests were added/updated for strict required objectives, optional objectives, semantic evidence debounce/lifecycle, and invalid/stale minimap routes. CI for this exact commit is pending; previous CI #683 (push) and #684 (PR) PASS only for parent `86de49d`, not this app-code change.
- **APK:** no APK from this commit is approved for user testing. Wait for the consolidated implementation and final CI before asking the user to install a build.
- **Device/game verification:** not tested. Existing entry path remains the only confirmed real-game milestone. Movement, room/chest/stairs detection and full floor completion remain unverified.
- **Reference evidence needed:** the repository currently contains only the three dungeon-entry menu images. Room/passage, chest, and stairs recognition must wait for representative in-game positive/negative frames; do not fabricate detectors or fixtures.
- **Next:** integrate the semantic graph and required-objective ledger into the existing engine lifecycle, then complete evidence-backed recognition/log review before the single user-facing APK test.

## Canonical project state — 2026-12-14 (verified against GitHub)

- **One repository:** [I-am-Inso/NoNameBelowBot](https://github.com/I-am-Inso/NoNameBelowBot). No parallel repository or duplicate project is needed.
- **Active implementation branch:** `fix/dungeon-entry-loading-and-overlay-safety`; always read the live branch/PR head before writes.
- **Latest app-code commit:** `fd7e515727a540f1a787260ef9a5cedd3686e9f2`. Code changes for this task are confined to `DungeonEntryTemplateMatcher.kt`, `CombatScreenAnalyzer.kt` and `CombatScreenAnalyzerTest.kt`.
- **Latest build/documentation commit:** `cb9d8820c8eac010427f79960b9b5f4a37b3ea74`; the application code is identical to the CI-verified app-code commit above.
- **PR stack:** PR #10 is OPEN/DRAFT and based on PR #9's `feature/minimap-navigation-reliability` branch. PR #9 is the predecessor navigation layer, not a competing project. Do not merge, close, retarget or delete either PR/branch without explicit user approval.
- **Other open draft PRs:** #4 (autonomous game-loop foundation) and #8 (private GitHub self-updater) are separate tracks; keep them out of this merge sequence until dependencies/relevance are reviewed.
- **Default branch caveat:** repository default remains `work/android-capture-input-spike`, an older spike. It is not the active line. Do not change repository settings or merge it blindly.
- **Hybrid local OCR stage C is implemented:** `LocalFloorHudOcrReader` uses Tesseract4Android 4.9.0 / Tesseract 5.5.1 with a pinned Apache-2.0 Russian `tessdata_fast/rus.traineddata` model. The same reusable sequential native reader serves floor-HUD badge and entry-menu button ROIs. Model retrieval is build-time and hash-verified; runtime processing is on-device, off the main thread and does not upload frames/text.
- **OCR safety contract:** OCR only corroborates an ambiguous entry-menu candidate. It cannot create a target without independent panel/action/back geometry, agreeing transforms and fresh evidence. Tap coordinates come only from `DungeonEntryTemplateMatcher`. A positively recognized locked menu is never upgraded to open.
- **Entry-matcher correction:** coarse normalized search is refined in quarter-pixel steps along each frame axis, avoiding integer-ROI rounding errors on tall frames. The title is contextual; strong independent anchors can confirm a menu without title contrast, while partial anchors still need title or OCR evidence. Similarity scores are not calibrated probabilities.
- **CI:** push [#655](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49367576789) and PR [#656](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49367593886) both **PASS**: Kotlin core checks, all 159 Android unit tests and debug APK packaging. Push #655 published the APK.
- **APK:** [download `app-debug.apk`](https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-655-1/app-debug.apk) · [release `ci-build-655-1`](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-655-1) · source `cb9d8820c8eac010427f79960b9b5f4a37b3ea74` · 33,367,644 bytes (33.4 MB) · SHA-256 `ddcf768549b52b75b0996015630cdd2a9045a9dfc515f1c442d829be7e6e0521`.
- **Canonical entry references:** three original JPEGs in `docs/assets/reference/`, all 1220×2712: two open menus and one locked menu. Gradle generates compact runtime templates; the full JPEGs are not APK assets.
- **Device/game verification (2026-12-15):** user confirms correct screen identification and transitions; the JSONL confirms HOME → open menu → loading → DUNGEON_ENTRY → FLOOR_MAP and `POSTCONDITION_CONFIRMED FLOOR_MAP`. The open menu was recognized by three structural template anchors, and the matcher-derived descend tap was accepted. This verifies the entry path on the tested device. The frontier move was stopped 7.774 seconds into its 15-second postcondition window; movement, HUD OCR/floor identity, combat wait/resume and full dungeon completion remain unverified.
- **Next step:** perform one supervised frontier-movement check on the installed APK; let the 15-second movement postcondition finish or stop immediately after a clear movement result. Then check why no `FLOOR_IDENTITY_INITIALIZED` event appeared. Do not merge PRs.

---


---

## 2026-12-14 — First supervised on-device dungeon entry verified

The user installed and launched release [ci-build-655-1](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-655-1). The supplied JSONL log confirms a real in-game transition from HOME through the dungeon-entry menu and loading screen to FLOOR_MAP on a 1220×2712 captured frame.

Observed sequence:
- Initial screen was classified HOME (0.96). Seven following frames were classified COMBAT before HOME was detected again. No input was sent during these COMBAT observations.
- ENTER_DUNGEON was dispatched at frame pixel (1032,865), normalized (0.847,0.319). One COMBAT observation about 144 ms later caused COMBAT_INTERRUPTED_ACTION and cleared the pending HOME→DUNGEON_ENTRY_MENU postcondition. The log alone cannot determine whether this was a transient real combat-like frame or a false-positive combat classification.
- A later open entry menu was recognized twice from structural templates. Open panel/action/back scores were approximately 0.996/0.966/0.997 and then 1.000/1.000/1.000; locked-template scores were substantially lower. Diagnostics say `entry-menu=open`, not `open-ocr`: this run verifies geometric template recognition, not Russian entry-button OCR.
- DESCEND_DUNGEON was dispatched at (612,2522), normalized (0.502,0.930). Six UNKNOWN frames during loading were followed by DUNGEON_ENTRY (0.93), FLOOR_MAP (0.91) and POSTCONDITION_CONFIRMED FLOOR_MAP. This directly confirms that the game accepted the entry sequence and reached the minimap screen.
- The log contains no `FLOOR_IDENTITY_INITIALIZED`. The HUD OCR/tracker therefore did not establish two independent consistent readings meeting its confidence threshold during this run; the exact OCR failure cause is not available from the compact event log.
- After stable FLOOR_MAP observations, the bot dispatched one MAP_FRONTIER action at (390,1166), normalized (0.32,0.43). There is no `MOVEMENT_PROGRESS` or `MOVEMENT_CONFIRMED` event. The user stopped the bot 7.774 seconds after dispatch, before the engine's 15-second movement postcondition timeout. No movement failure should be inferred from this truncated observation window.

Assessment:
- **Verified on device/in game:** HOME entry tap, open-menu template recognition, descend tap, loading wait, transition to FLOOR_MAP and floor-map postcondition.
- **Not verified:** Russian OCR accuracy on this device, floor identity initialization, player localization stability after the frontier tap, game-field direction correctness, minimap long-distance navigation or autonomous exploration.
- The transient COMBAT observations are a watch item, not a confirmed defect. They caused WAIT/cancellation rather than unsafe input, and the bot subsequently recovered to the correct menu. Do not change combat thresholds from this log alone.
- Keep the current APK/code unchanged for now. The next meaningful test is one supervised frontier movement, allowing the full 15-second verification window or stopping immediately after a clear movement outcome. Look for `MOVEMENT_CONFIRMED`, `MOVEMENT_PROGRESS`, `NAVIGATION_EDGE_FAILED` or `MOVEMENT_TIMEOUT`.

The installed APK is release `ci-build-655-1`, built from `cb9d8820c8eac010427f79960b9b5f4a37b3ea74`, SHA-256 `ddcf768549b52b75b0996015630cdd2a9045a9dfc515f1c442d829be7e6e0521`. This is a partial supervised device validation; M2/M3 and full-run acceptance remain open.

## 2026-12-14 — High-resolution dungeon-entry reference set verified

- Verified three uploaded files in docs/assets/reference/ on the active branch fix/dungeon-entry-loading-and-overlay-safety. All decode successfully as JPEGs and are 1220×2712 pixels.
- Вход в подземелье.jpg — 1,944,753 bytes; open menu, ВХОД В СКЛЕП — СТУПЕНЬ 2. Designated the canonical primary open-menu reference.
- Вход в подземелье 2.jpg — 2,183,918 bytes; open menu, КРЫСИНЫЕ ТУННЕЛИ — СТУПЕНЬ 1. Supporting open-menu example with different background and enemy/boss portraits.
- Вход в подземелье 3 (закрыто).jpg — 1,679,184 bytes; locked menu, ЗАТОПЛЕННЫЕ КАТАКОМБЫ. Supporting locked-state example; encounter panel is dimmed and primary control reads ЗАКРЫТО.
- The README, ADR-006, recognition spec and plan now distinguish these full-resolution documentation references from the compact 64×8 runtime template bank. No app code, matcher thresholds or runtime templates were changed; images are not Android app assets and must not ship in the APK.
- User-upload commits: c6de70287ab85e1344a9af8fc004bcea3b32abc2 and a0d8662ff36acabfa9e74c79838b7db16b4d477c. PR #10 remains OPEN/DRAFT. Push CI #585 and PR CI #586 were in progress at the time of this documentation update. No physical-device/game verification was performed.
- Next: compare stable normalized panel/button regions across the three high-resolution images and the existing runtime templates; add focused regression coverage before changing the matcher.

## Historical — Reference screenshot upload location (superseded by the verified originals above)

- Created `docs/assets/reference/` with an upload guide for the dungeon-entry reference images. Expected names: `dungeon-entry-reference.png` (primary open-menu reference), `dungeon-entry-open-2.png` (second open example), and `dungeon-entry-locked.png` (locked example).
- Preserve original image dimensions and quality; PNG/JPG/WEBP are accepted. These are documentation/test references, not Android app assets and must not be packaged into the APK.
- The three earlier private Library screenshots (691×1536) remain the existing matcher inputs; the new high-resolution reference has not yet been identified or uploaded. Do not replace current templates until the new images are inspected and compared.
- GitHub: branch `fix/dungeon-entry-loading-and-overlay-safety`; folder-guide commit `eea8b252acb0fb27c1ecb6f9f4a78302f8e3af73`; PR #10 remains OPEN/DRAFT. No code or matcher behavior changed. No APK generated. CI has not yet run for this documentation commit; device/game verification not performed.
- Next: user uploads the original screenshots to this directory; then inspect dimensions and stable UI regions before revising ADR-006, the recognition spec/plan, matcher fixtures and tests.
 
# CURRENT PROJECT STATE — 2026-12-14

## Historical — Initial screenshot-template recognition for dungeon entry (691×1536 source set)

- Located and inspected all three private Library screenshots (two open menus and one locked menu; each 691×1536).
- Added local Kotlin template matching using compact 64×8 grayscale samples from the shared encounter-panel header and bottom controls. The feature bank includes two open examples and one locked example; full screenshots are not copied into the repository.
- Removed bottom-button gold-pixel ratios as the sole gate. The second open screenshot's back-button ratio (~2.04%) was below the former 2.5% threshold.
- Added explicit `DUNGEON_ENTRY_LOCKED`: it has no tap targets and policy waits. Only a template-confirmed open state can expose `DESCEND_DUNGEON`.
- Specification, implementation plan and ADR-006 added. Implementation commit: `69deec48193a2a70039d2d9ed8109615ade12259`. CI push run `49325738566` and PR run `49325757343` are in progress; APK intentionally not generated; physical-device/game verification not performed.
- Next: validate CI, then after user approval to build an APK verify open-menu descent and locked-menu no-tap behavior on the phone.


## Historical snapshot — real-frame screen recognition, live diagnostics and compact overlay (commit 8422a402; superseded by the current state above)

- **Active branch:** `fix/dungeon-entry-loading-and-overlay-safety`.
- **Latest source-code commit:** `8422a402e7f8989e1984897d5eadbd33a2defdf8`.
- **PR:** [#10](https://github.com/I-am-Inso/NoNameBelowBot/pull/10), OPEN/DRAFT; base `feature/minimap-navigation-reliability`; not merged.
- **Root cause confirmed from the user's 691×1536 screenshot:** the descend-button warm-gold ratio was 3.926%, below the old 4.5% threshold. The title (7.598%), back button (3.365%) and absent minimap (0.0795%) independently matched the entry-menu structure. The HOME enter-icon ratio was only 0.0777%, below its 1.5% requirement, so the screenshot was not a valid HOME frame.
- **Recognition fix in code:** descend-button threshold lowered to 3.0% while retaining title/back/no-minimap anchors. Structural states (entry menu, loading, combat, combat result) are classified before the weaker HOME heuristic. A compact one-bit fixture in `app/src/test/resources/fixtures/dungeon-entry-menu-2026-12-14.samples.gz.b64` preserves the actual screenshot's sampled predicate results without copying the full screenshot.
- **Action regression:** `CombatScreenAnalyzerTest.realDungeonEntryMenuScreenshotIsRecognizedAndOnlyExposesDescendTarget` asserts DUNGEON_ENTRY_MENU, only DESCEND_DUNGEON at normalized (0.50, 0.928), and that GameAutomationPolicy chooses the corresponding tap.
- **Live frame diagnostics:** received and completed-analysis counters are separate; the overlay shows the last analyzed state and frame age. Null/stale results and analysis errors replace the prior state with UNKNOWN. Analysis interval is 250 ms; the existing single-in-flight guard remains. Capture flow uses a one-slot DROP_OLDEST buffer, preventing an old backlog.
- **Compact overlay:** status width is bounded to 210–220 dp; root padding 6×5 dp; header 9 sp; status 8.5 sp; buttons 40 dp (previously 48 dp). Pause/Resume/Stop remain present.
- **No new dependencies, cloud services, external frame transfer or paid models.** GameAutomationEngine was not rewritten: it already reclassifies each accepted fresh frame before checking pending transitions and supersedes a pending transition when a different known screen appears.
- **CI for exact source commit:** push [#557](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49313510604) and PR [#558](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49313522103) both **PASS**. Kotlin core checks and full Android unit tests passed. Both runs skipped debug APK build and release publication due to `[no-apk]`.
- **APK status:** no APK was generated or published for source commit `8422a402e7f8989e1984897d5eadbd33a2defdf8`. The last published release is [ci-build-547-1](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-547-1), from older source commit `503a20b0e6c8575b9982864c93663d204fad51d2`; it does not contain these changes. An earlier intermediate PR run #554 executed an internal assembleDebug before the PR-aware no-APK guard was corrected, but it did not publish or upload an APK asset; subsequent final runs #557/#558 skipped the build.
- **Device/game verification:** not tested. CI and screenshot-backed JVM tests do not prove that the updated overlay or tap works on the phone.
- **Next step:** review the changed code in PR #10. Only after the user approves APK generation, build/install the exact verified commit and test HOME → DUNGEON_ENTRY_MENU → DESCEND_DUNGEON → DUNGEON_ENTRY → FLOOR_MAP, then one confirmed movement.

## Previous verified features — notification controls and local log export

- Foreground notification controls provide Pause while RUNNING, guarded Resume only when capture + Accessibility + target-app focus are ready, and Stop all.
- Local log export uses Android's document picker to export the active and previous bounded JSONL journals. No screenshot or frame export is involved.
- These features are present in the branch ancestry; the last published release above is older than the current live-recognition changes.

# No Name Below Bot — Project Roadmap & Development Log

## 2026-12-14 — Real-frame screen recognition, live diagnostics and compact overlay

- Confirmed the menu false negative from the supplied screenshot: the descend button has 3.926% warm-gold pixels, while the former threshold was 4.5%. Other independent menu anchors pass.
- Lowered the descend threshold to 3.0% and moved structural screen classification ahead of HOME detection. The actual screen now resolves to DUNGEON_ENTRY_MENU with one actionable target, DESCEND_DUNGEON at (0.50, 0.928).
- Added a compact predicate-mask fixture derived from the real screenshot and tests for screen classification, the exact target, and GameAutomationPolicy's tap decision.
- Added received/analyzed frame counters, last-analysis age, explicit UNKNOWN replacement for null/stale/error results, and a 250 ms analysis throttle. The single in-flight job guard remains.
- Reduced the overlay footprint and typography; button height is 40 dp, status width is capped at 220 dp, and Pause/Resume/Stop remain.
- Push CI #557 and PR CI #558 PASS for `8422a402e7f8989e1984897d5eadbd33a2defdf8`. APK build/release intentionally skipped; no APK published for this change.
- No device/game test yet. Next: user code review; then, only with approval, create/install APK and test the entry sequence in the game.



## 2026-12-14 — Manual start and state-aware recovery

- **Implementation commit at that stage:** `c0be7d535827d81f844fb8d5bea12bdf870c1c88` (historical baseline; later extended by Focus Watch in `c2cda2e`).
- **PR:** [#10](https://github.com/I-am-Inso/NoNameBelowBot/pull/10), remains OPEN/DRAFT; not merged.
- **Implemented in code:** MediaProjection permission now prepares capture only and leaves `BotControlRuntime` STOPPED; overlay `ACTION_SHOW` no longer starts automation; the floating Start control is enabled only when capture and Accessibility are ready; only its explicit click starts/resumes the engine. The overlay resets the input emergency latch before a new STOPPED→RUNNING session and serializes engine stop before restart.
- **State-driven behavior:** the engine classifies the first recognized screen and logs `INITIAL_SCREEN_CLASSIFIED`; HOME and dungeon-entry controls require a consistent follow-up frame before the first tap. Failed screen transitions are re-observed; at most two retries are allowed only while the source screen remains recognized. A different recognized state supersedes the stale transition. UNKNOWN, combat and loading remain wait/interrupt states.
- **Tests added/updated:** `initialScreenIsClassifiedBeforeFirstTap`, `failedTransitionIsReobservedAndRetriedAtMostTwice`, `differentRecognizedScreenSupersedesPendingTransition`, and frame-pixel dispatch now verifies the startup confirmation frame.
- **CI:** the later integrated source tree was verified by push run #492 and PR run #493 (both PASS) for `c2cda2e`; see the current-state block above.
- **Physical verification:** not yet installed or tested on a phone. No claims of successful in-game behavior. Next step after CI: install the exact CI APK and test manual start from HOME, entry menu, loading, FLOOR_MAP and COMBAT.

## Исторический статус до Focus Watch (устаревший снимок)

Ниже ранее записанные ветки, коммиты и сборки отражают состояние проекта на момент соответствующих дат. Они сохранены для истории и не являются текущей точкой разработки. Текущая ветка, актуальный коммит, CI и APK указаны в блоке CURRENT PROJECT STATE в начале файла.

---

## 1. Конечная точка проекта

Создать автономное Android-приложение для повторяемых прохождений подземелий в **No Name Below**. Бот должен работать непосредственно на телефоне, без постоянно подключённого ПК, используя изображение игры и обычные действия через Android UI.

### Целевой пользовательский сценарий v1

1. Пользователь открывает игру и запускает бота из плавающей панели.
2. Бот распознаёт главный экран и входит в подземелье.
3. Бот определяет текущий этаж, мини-карту, положение персонажа и доступные проходы.
4. Исследует карту, выбирает достижимые цели и проверяет результат каждого перемещения.
5. Распознаёт бой и ожидает завершения автоматической боевой системы игры.
6. Распознаёт сундуки и корректно обрабатывает награды.
7. Находит выход, выполняет переход на следующий этаж и выбирает доступный маршрут.
8. При достижении условий отступления безопасно завершает забег.
9. После забега выбирает между «Повторить забег» и «Вернуться в убежище» по заданной политике.
10. Ведёт понятный журнал действий и ошибок; пользователь в любой момент может поставить бота на паузу или аварийно остановить.

### Критерий готовности v1

Полный контролируемый забег должен быть успешно выполнен на реальном телефоне: от главного экрана до завершения/отступления и корректного выбора следующего действия. Все важные действия подтверждаются визуальным постусловием. Неизвестный экран, низкая уверенность, потеря захвата или отсутствие прогресса должны останавливать автоматизацию, а не запускать угадывающие нажатия.

### Не входит в v1

- Обход античита, сокрытие автоматизации, вмешательство в сетевой протокол.
- Замена боевой системы игры автоматическим использованием навыков.
- Безусловная продажа/утилизация предметов и разрушительные действия с инвентарём.
- Сложная универсальная система плагинов/скриптов до появления реальной необходимости.

---

## 2. Исходная точка и ограничения

- Android-приложение на Kotlin; package/application ID: `com.nonamebelow.bot`.
- Целевая платформа: универсальное Android-приложение для телефонов разных производителей и моделей, разрешений, плотностей, соотношений сторон и версий Android. Конкретная модель телефона и физическое разрешение не являются целевой или обязательной конфигурацией.
- Захват: Android MediaProjection с явным согласием пользователя.
- Ввод: AccessibilityService `dispatchGesture()`; root не требуется и не планируется.
- Обработка кадров и принятие решений выполняются локально на телефоне.
- GitHub — основной источник кода, версий, сборок, проверок и проектной памяти.
- Сначала наблюдение и диагностика, затем ограниченные действия с проверкой результата, затем расширение автономности.
- Приоритет — надёжность и безопасная остановка, а не максимальная скорость прохождения.
- Не использовать платные облачные модели или отправку игровых кадров во внешние сервисы без отдельного решения пользователя.

---

## 3. Текущее состояние — что уже сделано

Статусы имеют строгое значение:
- **В коде** — реализация присутствует.
- **CI PASS** — автоматические проверки/сборка прошли.
- **Проверено на устройстве** — поведение реально наблюдалось на телефоне.
- **Ожидает проверки** — нельзя считать функцию готовой только по наличию кода или успешной сборке.

### 3.1 Android-платформа и управление

- [x] Kotlin Android-приложение и базовая структура модулей.
- [x] MediaProjection захват экрана с системным разрешением пользователя.
- [x] AccessibilityService для отправки касаний через Android.
- [x] Нормализованные координаты касаний.
- [x] Аварийная остановка захвата/ввода.
- [x] CI GitHub Actions: Kotlin-проверки, unit-тесты и сборка APK.
- [x] Пользователь ранее подтвердил работу захвата и базового касания на тестовом устройстве.
- [x] Плавающая панель управления реализована в PR #5: RUNNING / PAUSED / STOPPED, перетаскивание, запуск/пауза/остановка.
- [x] Пользователь подтвердил на телефоне, что плавающая панель работает.
- [x] Пользователь подтвердил одно успешное автоматическое касание/движение.
- [ ] Повторяемость движения и правильность направления пока НЕ подтверждены: персонаж иногда стоит или идёт не туда.

### 3.2 Распознавание игры и навигация

- [x] Выделены игровые состояния и политика принятия решений.
- [x] Реализован детектор кандидата положения персонажа и временное подтверждение позиции.
- [x] Реализованы области мини-карты, сегментация, сетка проходимости, поиск пути и планировщик frontier-маршрута.
- [x] Добавлены тесты для распознавания главного экрана, навигационных решений, пути и безопасной остановки.
- [x] Для главного экрана определена целевая точка входа: нормализованные координаты X=0.847, Y=0.319.
- [x] По предоставленным изображениям/видео изучены экран Великого зала и экран подземелья; сохранены исходные ориентиры для калибровки.
- [x] PR #6 добавил распознавание HOME, мини-карту, поиск frontier и ограничение движения.
- [x] Первая интеграционная проверка на телефоне: плавающая панель работает, одно движение произошло.
- [ ] Навигация Build 101 не принята: пользователь сообщил о неправильном направлении и остановках.
- [x] Уточнена гибридная схема управления: мини-карта используется для дальних пробежек по открытым областям; основное поле — для открытия неизвестных проходов.
- [x] В коде добавлен выбор ввода: маршруты длиной от 4 клеток используют точку назначения на мини-карте; короткие подходы к frontier — касание основного поля. Для мини-карты проверяется достижение конечной клетки маршрута, для игрового поля — следующего шага.
- [x] Сетка мини-карты нормализована до 60×65 клеток; размеры захваченного кадра определяются во время работы.
- [x] Добавлена память посещённых клеток на текущей карте и ограниченный JSONL-журнал событий в приватном хранилище приложения.
- [x] Гибридная навигация реализована в коде; CI run #127 и PR run #128 прошли успешно. Реальная игра ещё не проверена.
- [x] Исправлено: `DungeonScreenRecognizer` больше не очищает visitedCells при изменении mapRevision; память сбрасывается при распознавании главного экрана перед новым забегом.
- [ ] `NavigationProgressTracker` пока ещё не подключён к live `GameAutomationEngine`; его учёт failed edges пока не влияет на реальные решения.
- [ ] `NavigationProgressTracker` существует, но ещё не подключён к live `GameAutomationEngine`; фиксация failed edges пока не влияет на реальные решения.
- [x] Подготовлен проектный дизайн надёжного исследования мини-карты: сохранение памяти между инкрементальными раскрытиями, явные floor sessions, учёт неудачных направлений, статусы frontier и строгий жизненный цикл одного действия. См. [Minimap navigation reliability design](superpowers/specs/2026-12-13-minimap-navigation-reliability-design.md).
- [x] Первый кодовый шаг: исправлено сохранение посещённых клеток при раскрытии новых областей; `NavigationProgressTracker` теперь сохраняет failed edges/счётчик no-progress при смене mapRevision и имеет явный `resetForNewFloor()`. Добавлены/обновлены unit-тесты; CI ожидает запуска/завершения.
### 3.3 Последняя опубликованная сборка и текущий код

- **Последняя опубликованная Release:** [ci-build-547-1](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-547-1), source commit `503a20b0e6c8575b9982864c93663d204fad51d2`.
- Этот APK не содержит live-recognition/compact-overlay изменений из текущего HEAD.
- **Текущий source commit:** `8422a402e7f8989e1984897d5eadbd33a2defdf8`; push CI #557 и PR CI #558 PASS.
- Для текущего source commit assembleDebug и Release шаги пропущены намеренно; APK не создавался/не публиковался.
- Проверка на физическом устройстве и в игре не выполнена.

### 3.4 Открытые изменения

- PR #10 — [Fix dungeon entry, focus guard and session controls](https://github.com/I-am-Inso/NoNameBelowBot/pull/10), OPEN/DRAFT, base `feature/minimap-navigation-reliability`, head `fix/dungeon-entry-loading-and-overlay-safety`. Не сливать и не закрывать без явного разрешения.
- PR #9 / `feature/minimap-navigation-reliability` — родительский навигационный слой; сохранить как историю.
- Репозиторий default branch остаётся `work/android-capture-input-spike`; не менять без разрешения.


---

## 4. Дорожная карта и основные вехи

| Веха | Результат | Статус |
|---|---|---|
| M0. Android foundation | Захват экрана, касание, аварийная остановка, CI и APK | Реализовано; базовые функции проверялись на устройстве |
| M1. Observation & recognition | Распознавание главного экрана/подземелья, игрока и мини-карты | Реализовано в коде; автоматические тесты пройдены, требуется игровая проверка |
| M2. First autonomous loop | Вход в подземелье, первое движение по направлению frontier и визуальная проверка | Частично: распознавание HOME/DUNGEON_ENTRY/FLOOR_MAP, frontier planner и combat wait/resume реализованы; проверка движения на телефоне ожидается |
| M3. Reliable exploration | Надёжное исследование комнаты/этажа, обнаружение тупиков и заблокированных проходов, восстановление после неудачного маршрута, защита от циклов | В работе: добавлена память посещённых клеток, требуется проверка на телефоне |
| M4. Combat & chests | Распознавание боя, ожидание результата, обнаружение сундуков, открытие/подтверждение наград | Частично: вход/бой/результат и wait/resume реализованы в коде; сундуки и награды предстоят; device test pending |
| M5. Floor transitions | Поиск выхода, переход на следующий этаж, распознавание выбора маршрута и выбор подходящего узла | Предстоит |
| M6. Retreat & run policy | Многофакторная политика отступления и выбор повторного забега/убежища | Предстоит |
| M7. Operations & observability | Компактные логи, сводка забега, настройки, watchdog, восстановление после ошибок | Частично: локальный ограниченный JSONL-журнал добавлен в код; экспорт ещё предстоит |
| M8. Reliability & v1 acceptance | Длительные тесты, регрессии, проверка производительности/нагрева/памяти, подтверждённый полный забег | Предстоит |

### Приоритеты

1. **Следующий шаг:** supervised-проверка APK `ci-build-378-1` на Android-устройстве: автоматический вход, подтверждение карты, ожидание реального боя/победы и возобновление исследования с одним подтверждённым движением.
2. Если распознавание или направление движения ошибочно — пауза/стоп и анализ локального диагностического кадра; не добавлять повторные касания вслепую.
3. После проверки M2/M3 реализовать распознавание комнат, проходов, дверей/ключей, сундуков и лестниц и формирование `FloorCoverageEvidence`. До этого FULL_CLEAR остаётся fail-closed.
4. Затем добавить подтверждённый переход между этажами и безопасную политику отступления/повторного забега.
5. Проверить геометрию игрового viewport на дополнительных Android aspect ratio, ориентациях и системных inset/cutout.
6. M8 — обязательная контрольная точка: полный игровой забег на реальном устройстве.

---
 
## 5.---

## 5. Следующий конкретный шаг

**Проверить APK ci-build-378-1 на Android-устройстве.**

Условия:
1. Установить APK поверх текущей версии, не очищая данные приложения.
2. Открыть игру на главном экране, запустить захват и бота через плавающую панель.
3. Убедиться, что панель показывает переход HOME → DUNGEON_ENTRY → FLOOR_MAP. Если состояние UNKNOWN или бот ставит паузу — не продолжать движение.
4. При появлении боевого экрана проверить COMBAT: бот должен ждать автоматического боя и не отправлять касания. После победы COMBAT_RESULT должен ждать возврата мини-карты.
5. После возврата FLOOR_MAP проверить одно движение к frontier и изменение позиции игрока на следующих кадрах.
6. Не запускать длительное исследование, пока этот короткий цикл не подтверждён. При неверном направлении или отсутствии прогресса нажать «Стоп».

APK: [ci-build-378-1](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-378-1), [прямая загрузка](https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-378-1/app-debug.apk).
SHA-256: `df7221485c845ebd14bc72943eeb8a8f41ef83702107e4ee74bd52f216a508c1`.

Это тест входа, автоматического боя и одного шага исследования, а не тест полного прохождения. Локальный JSONL-журнал остаётся в приватной папке приложения `files/diagnostics/`; экспорт из приложения пока не реализован.

---
 
## 6.---

## 6. Что пока не реализовано или не подтверждено

- Надёжное распознавание всех вариантов комнат, дверей, проходов и мини-карты на реальном устройстве.
- Восстановление навигации при тупике, заблокированном проходе, изменении карты или потере позиции.
- Бой: распознавание начала/окончания и результата.
- Сундуки и диалоги наград.
- Выход с этажа и выбор маршрута на следующий этаж.
- Отступление по нескольким условиям и выбор следующего забега.
- Экспорт локального JSONL-журнала из приложения; сейчас файл создаётся в приватном хранилище.
- Автоматическая отправка журнала в GitHub; намеренно отложена до отдельной безопасной авторизации и явного действия пользователя.
- Длительная работа без утечек памяти, перегрева и деградации захвата.
- Совместимость с другими разрешениями/устройствами.

Не записывать эти пункты как выполненные до появления кода, тестов и, где применимо, доказательства на реальном устройстве.

---

## 7. Архитектурные и продуктовые решения, которые нельзя забывать

1. **Android/Kotlin остаётся основной платформой.** Не заменять приложение Python/ADB-скриптом или настольным агентом.
2. **Захват и ввод отделены от игровой логики.** Не смешивать Android API с распознаванием и политикой игры.
3. **Локальная обработка.** Не отправлять игровые кадры в облачные модели; не вводить платные API без отдельного согласования.
4. **Видимые UI-действия.** Не обходить античит, не скрывать автоматизацию, не вмешиваться в сетевой протокол.
5. **Fail-safe.** Неизвестный экран, устаревший кадр, низкая уверенность, пропавший персонаж или неподтверждённое действие → пауза/остановка.
6. **Ограниченные действия.** Не делать бесконечных повторов и длинных серий касаний; каждое важное движение подтверждать визуально.
7. **Не переписывать работающий код ради абстракции.** Сначала проверить существующие интерфейсы и модули; расширять их минимально.
8. **Функции должны быть расширяемыми.** Распознавание, навигация, бой, сундуки, отступление и управление забегом — отдельные модули с узкими интерфейсами и безопасными настройками.
9. **Инвентарь — отдельная поздняя фаза.** Не выполнять необратимые операции с неизвестными/редкими предметами; сначала только анализ и dry-run.
10. **Пользователь утверждает слияние.** Не сливать PR самостоятельно.\n11. **Частное использование, не Google Play.** Бот не публикуется в Google Play и не распространяется третьим лицам; правила Google Play не являются ограничением выбора Android API/техник. См. [ADR-003](adr/ADR-003-private-use-and-game-automation-mechanisms.md). Остальные технические границы проекта сохраняются.
---

## 8. Обязательный рабочий процесс для каждого нового чата и каждой задачи

Перед тем как отвечать на просьбу продолжить разработку:

1. Прочитать `AGENTS.md` в корне репозитория.
2. Прочитать этот `docs/PROJECT_ROADMAP.md` целиком.
3. Проверить актуальные ветки, открытые PR, последний commit, CI и Release через GitHub.
4. Найти соответствующий раздел спецификации/плана и исходный код уже существующего функционала.
5. Сверить, что функция действительно отсутствует, а не просто описана в другом файле или реализована в другой ветке.
6. Определить один следующий шаг, его критерии приёмки, риски и тесты.
7. Не повторять уже выполненную работу. Если есть сомнение — сначала проверить код/тесты/историю GitHub.
8. После важного действия обновить этот документ: статус вехи, что изменено, commit/PR/build, результаты проверок, оставшиеся риски и следующий шаг.
9. Если принято важное архитектурное решение, записать его отдельным ADR в `docs/adr/` и добавить ссылку сюда. Не переписывать историю принятого решения задним числом — новое решение должно ссылаться на заменяемое.
10. Перед завершением сессии обновить краткий статус и handoff, чтобы следующий чат мог продолжить без повторного сбора контекста.

### Когда обязательно обновлять дорожную карту

- добавлена/изменена/удалена функциональность;
- изменились архитектура, ограничения, интерфейсы или политика безопасности;
- завершена важная проверка на телефоне;
- CI/build/release прошёл или провалился;
- создан/обновлён/слит/закрыт PR;
- изменился приоритет, критерий готовности или следующий шаг;
- обнаружено расхождение между документацией и кодом.

Мелкие правки текста и локальные эксперименты без изменения статуса можно объединять в одно обновление.

---

## 9. Карта проектной документации

- [Главная спецификация продукта](superpowers/specs/2026-12-13-no-name-below-bot-design.md) — цель, функциональные требования, ограничения и Definition of Done.
- [Спецификация зрения и навигации](superpowers/specs/2026-12-13-reuse-game-bot-vision-navigation-design.md) — анализ существующих проектов и выбранная архитектура.
- [План Android capture/input spike](superpowers/plans/2026-12-13-android-capture-input-spike.md) — ранний этап платформенной основы.
- [План vision/navigation](superpowers/plans/2026-12-13-reuse-game-bot-vision-navigation.md) — подробный план реализации подсистемы карты.
- [ADR-001 — гибридная навигация](adr/ADR-001-hybrid-minimap-game-field-navigation.md) — обязательная логика выбора способа движения.\n- [ADR-003 — частное использование и механизмы игровых ботов](adr/ADR-003-private-use-and-game-automation-mechanisms.md) — Google Play не ограничивает выбор технологий; сравнительный обзор открытых игровых автоматизаторов и решение по MediaProjection/Accessibility/CV.
- [ADR-004 — Android-native боты и модернизация изометрической навигации](adr/ADR-004-native-android-game-bots-and-isometric-navigation-roadmap.md) — строгий обзор Android-приложений FGA, Uma, Granblue и Backpacker; этапы развития распознавания и навигации No Name Below.
- [Проверка навигации](navigation-validation.md) — исходные кадры, схема движения и результаты тестирования.
- [PR #5](https://github.com/I-am-Inso/NoNameBelowBot/pull/5), [PR #6](https://github.com/I-am-Inso/NoNameBelowBot/pull/6) и [PR #7](https://github.com/I-am-Inso/NoNameBelowBot/pull/7) — открытые изменения.
- [Build 127 / CI](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49114137572) и [Release](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-127-1).

---

## 10. История обновлений

### 2026-12-13 — Первичная сводка проекта
- Сопоставлены текущие ветки, PR #5/#6, Build 101, существующие спецификации и планы.
- Зафиксировано разделение «в коде», «CI PASS» и «проверено на устройстве».
- Зафиксировано, что следующий шаг — единый тест Build 101, а не новая функция.
- Обнаружено документальное расхождение в старом README и navigation-validation.


### 2026-12-13 — Исправление навигации после первого теста на телефоне
- Пользователь подтвердил работу плавающей панели и одно движение; направление и повторяемость оказались нестабильными.
- Уточнено правило игры: касание открытой области мини-карты позволяет персонажу бежать к ней на дальнее расстояние; этот способ нужен и должен использоваться.
- Зафиксирована гибридная навигация: мини-карта — для известных открытых достижимых точек и дальних пробежек; основное поле — для открытия неизвестных проходов.
- Запрет касается только нажатий по неизвестным/неоткрытым клеткам мини-карты; нельзя запрещать использование мини-карты целиком.
- Геометрия сетки зафиксирована как 60×65 нормализованных клеток; добавлена память посещённых клеток текущей карты.
- Добавлен ограниченный локальный JSONL-журнал (активный файл + один резервный, без кадров/видео).
- Автоматические тесты и новая сборка ожидают результата CI. Проверка на телефоне ещё не выполнена.


### Уточнение пользователя — 2026-12-13
Мини-карта является также полноценным средством управления. Нажатие по уже открытой области отправляет персонажа в дальнюю пробежку, что удобнее повторных касаний игрового поля. Бот должен выбирать между двумя способами: (а) открытая достижимая точка на мини-карте — для дальнего перемещения; (б) направление на основном игровом поле — для открытия неизвестной области. Маршрут может комбинировать оба способа. Нельзя нажимать только на неизвестные клетки мини-карты. Это правило обязательно для всех следующих реализаций и тестов.


### 2026-12-13 — Реализация гибридного выбора способа движения
- Проверка исходного кода после ADR-001 выявила расхождение: документ описывал гибридную навигацию, но GameAutomationPolicy всё ещё отправляла только касания по игровому полю.
- Исправлено: NavigationProposal теперь содержит длину маршрута и нормализованную координату подтверждённой открытой цели на мини-карте.
- DungeonScreenRecognizer переводит центр клетки цели в координаты мини-карты с учётом ROI и сетки 60×65.
- GameAutomationPolicy выбирает касание мини-карты для маршрута от 4 клеток и касание игрового поля для короткого подхода к frontier. После minimap tap ожидается конечная клетка маршрута; после game-field tap — ближайший шаг.
- Добавлены unit-тесты на оба режима и их ожидаемые постусловия.
- Коммиты кода: 56241bfd, 83779398, d84fbdfd, 2a7e5f09. CI run #116 выполняется; проверка на телефоне не проводилась.
- Порог 4 клетки — начальная эвристика, не подтверждённая игрой; будет уточняться по логам/поведению, если потребуется.


### 2026-12-13 — Build 127 готов к проверке на телефоне
- Ветка `feature/navigation-rework-diagnostics`, PR #7: гибридное управление мини-картой и игровым полем.
- Пользовательское правило закреплено в ADR-001: открытые достижимые точки мини-карты применяются для дальних пробежек; игровое поле — для исследования неизвестных проходов; неизвестные клетки мини-карты не нажимаются.
- Последний commit: `ad2aafa2dce6e60c3e92211b3a4ae3fc0af10598`.
- CI push run #127 и PR run #128 завершились успешно; опубликован APK Build 127.
- SHA-256 APK: `4e067b7d34fb953d85355ac9ac6c1f611a701df740bfd935bfce94ee2763f1e8`.
- Локальный JSONL-журнал добавлен, но экспорт из приложения и отправка в GitHub ещё не реализованы.
- При ревью найден риск: `DungeonScreenRecognizer` очищает visitedCells при каждом изменении mapRevision; при раскрытии новой области fingerprint закономерно меняется. Защиту от повторных маршрутов нельзя считать надёжной до исправления.
- Проверка на реальном телефоне для Build 127 ещё не выполнялась. Следующая веха — короткая проверка дальнего minimap-перехода и game-field-направления.


### 2026-12-13 — План надёжности исследования мини-карты
- Проверен реальный код навигации, не только ADR-001.
- Подтверждены две проблемы: `DungeonScreenRecognizer` очищает visitedCells при каждом изменении mapRevision; `NavigationProgressTracker` пока не используется `GameAutomationEngine`.
- Добавлен дизайн `superpowers/specs/2026-12-13-minimap-navigation-reliability-design.md`: отдельная память этажа, сохранение истории при раскрытии карты, учёт неудачных направленных рёбер, статусы frontier, единичные действия с визуальным подтверждением, безопасная остановка.
- Создана ветка `feature/minimap-navigation-reliability` от `feature/navigation-rework-diagnostics`.
- Документирование — выполнено; кодовая реализация и CI — ещё не выполнялись; проверка на телефоне не проводилась.


### 2026-12-13 — Исправление памяти навигации
- В `DungeonScreenRecognizer` удалён сброс visitedCells при каждом изменении mapRevision. Память очищается при распознавании главного экрана, то есть на границе забега, а не при каждом новом открытом участке карты.- В `NavigationProgressTracker` смена mapRevision больше не стирает failed directed edges и счётчик no-progress; добавлен явный `resetForNewFloor()`.
- Обновлены тесты: новая открытая область сохраняет историю посещений и заблокированные направления; явный сброс этажа очищает их.
- Исправлено в последующих коммитах: NavigationProgressTracker подключён к live engine; visited/failed edges передаются в recognizer, а прерванный боем переход отменяется без пометки коридора как blocked. См. раздел Navigation-memory integration status в docs/navigation-validation.md.
- CI и проверка на устройстве: ожидаются.


### Уточнение пользователя — 2026-12-13: цель зачистки этажа
- Навигация не должна всегда оптимизировать только кратчайший путь к лестнице вниз.
- Добавлены два явных режима цели этажа: **FAST_EXIT** (быстрый выход) и **FULL_CLEAR** (полная зачистка перед спуском).
- В FULL_CLEAR бот должен посетить все обнаруженные достижимые комнаты и коридоры, исследовать все доступные ответвления/фронтиры и обработать распознанные дополнительные цели (например, сундуки) согласно отдельной игровой логике.
- Повторное прохождение уже посещённых комнат и коридоров является нормальным: посещённые клетки остаются проходимыми транзитными узлами. История посещения нужна для оценки покрытия, а не для запрета движения.
- Лестница вниз не завершает FULL_CLEAR, пока остаются достижимые неисследованные фронтиры или незавершённые цели этажа.
- Недоступные, закрытые ключом или неуверенно распознанные места фиксируются как blocked/uncertain; бот не должен зацикливаться или ложно объявлять 100% зачистку.
- В спецификацию навигации добавлен раздел 12 с режимами, учётом покрытия и правилами возврата по уже пройденным областям. Это требование к проектированию; распознавание всех комнат/сундуков и полная зачистка ещё не реализованы и не проверены на устройстве.


### 2026-12-13 — Основа учёта полной зачистки этажа
- Добавлен `FloorCoverageTracker`: отдельный журнал целей этажа (фронтиры, комнаты, сундуки, лестница) со статусами DISCOVERED / IN_PROGRESS / COMPLETED / BLOCKED / UNCERTAIN.
- Добавлены режимы `FULL_CLEAR` (режим по умолчанию для нового ledger) и `FAST_EXIT`. В FULL_CLEAR подтверждённая лестница не разрешает спуск, пока остаются обнаруженные незавершённые цели; BLOCKED/UNCERTAIN не считаются завершёнными и не позволяют заявить 100%.
- Повторное использование посещённых коридоров остаётся допустимым: журнал целей отделён от visited cells и не превращает посещённые клетки в препятствия.
- Добавлены unit-тесты для полного/быстрого режима, заблокированных целей, новых открытий и сброса этажа.
- `NavigationProgressTracker` теперь публикует неизменяемый snapshot failed directed edges; исправлен устаревший тест, который ожидал ошибочный сброс failed edge при mapRevision.
- Важно: ledger пока является изолированной основой и ещё не подключён к распознаванию комнат/сундуков/лестницы и live `GameAutomationEngine`. Поэтому полноценный FULL_CLEAR в реальной игре пока НЕ заявляется. Следующий шаг — связать память навигации и coverage ledger с игровым циклом и существующим frontier planner, затем добавить распознавание/обработку игровых целей.
- CI run #185 ранее завершился FAIL: один старый тест ожидал сброс failed edge при смене mapRevision. Тест исправлен; новая проверка ожидается после текущих коммитов. Проверка на телефоне не проводилась.


### 2026-12-13 — Уточнение идентификации этажа по HUD

- Изучен скриншот подземелья Screenshot_2026-12-13-12-59-48-813_com.elsegate.nonamebelow.jpg (691×1536; пропорции кадра сохранены в материалах проверки).
- В верхнем левом углу обнаружена вертикальная плашка: T2, римская цифра текущего слоя I, подпись СЛОЙ и общий предел /10.
- Зафиксировано новое правило: идентификатор этажа получать из HUD, а не выводить из mapRevision, изменения мини-карты или самого факта движения к лестнице. Значение T2 пока сохраняется как непрозрачный descriptor — его точная семантика не подтверждена.
- Спецификация расширена: локальное распознавание верхнего левого HUD, отдельное извлечение descriptor/current layer/total, подтверждение минимум двумя последовательными кадрами, безопасное удержание памяти при неуверенном OCR и сброс ledger только при подтверждённой смене слоя/новом забеге.
- Реализация распознавателя HUD и его интеграция с live engine ещё не выполнены; скриншот подтверждает визуальный источник, но не доказывает точность автоматического OCR.
- CI PR #9 run #200 всё ещё имеет статус pending; jobs API пока не вернул задания. Проверка на устройстве отсутствует.


### 2026-12-13 — Подключение памяти навигации к игровому циклу

- Добавлен контракт NavigationMemoryAwareRecognizer: движок перед распознаванием кадра передаёт распознавателю снимки посещённых клеток и неудачных направленных переходов.
- DungeonScreenRecognizer объединяет внутреннюю историю с памятью движка; MinimapFrameAnalyzer передаёт failed directed edges в FrontierRoutePlanner.
- Для короткого движения к frontier (касание игрового поля) движок регистрирует ожидаемый переход из одной клетки в соседнюю. Подтверждённое прибытие фиксирует успех.
- Если игрок остался в исходной клетке после тайм-аута, переход помечается неудачным; движок ждёт следующий кадр перед перепланированием, чтобы не использовать устаревшее предложение маршрута.
- Дальнее движение по мини-карте не записывается как одно ребро между далёкими клетками. Ошибка отправки касания отменяет ожидающий переход, не помечая ребро как препятствие.
- Добавлен regression test: движок должен передать неудачное ребро распознавателю и на следующем кадре выбрать альтернативную цель.
- Проверка CI для текущих изменений запущена (run #218); результат ещё не получен. Проверки на реальном телефоне нет.
- Ограничения: распознавание комнат/сундуков/лестницы и интеграция FloorCoverageTracker в live policy ещё не сделаны; HUD OCR также пока не реализован.


### 2026-12-13 — Debounce HUD-идентификатора этажа

- Добавлен FloorHudIdentityTracker: хранит descriptor (например, T2), номер слоя и общий лимит; требует два последовательных уверенных распознавания для инициализации/смены этажа.
- GameObservation получил необязательное поле floorHudReading; GameAutomationEngine сбрасывает навигационную память и ledger зачистки только после подтверждённой смены идентификатора.
- Если HUD подтверждает новый этаж при ожидающем касании/переходе, движок останавливает ввод и очищает старое ожидающее действие до сброса данных этажа.
- Добавлены unit tests на инициализацию, одиночное шумовое чтение, смену I→II, низкую уверенность и сброс новой сессии.
- Важно: распознаватель текста/шаблона, который будет извлекать T2/I/10 из пикселей, пока не реализован. Без него поле floorHudReading остаётся null, поэтому текущая работа не утверждает, что HUD уже распознаётся на телефоне.
- CI run #233 поставлен в очередь для актуального PR head; run #230 был отменён при старте нового задания до выполнения Kotlin checks.


### 2026-12-13 — Исправление теста тайм-аута движения

- Проверены реальные логи GitHub Actions, а не только итоговый статус. Run #202 сначала упал на компиляции из-за состояния исходников на том коммите; после добавления недостающего импорта в тест run #247 дошёл до unit tests.
- Run #247 выявил дефект теста `movementTimeoutHaltsFurtherInput`: тест повторно подавал кадр с временной меткой 1000 мс, поэтому движок корректно отклонял его как устаревший вместо проверки тайм-аута движения.
- Исправлен тест: после каждого продвижения тестовых часов обновляется `capturedAtMillis`; теперь он ожидает NO_PROGRESS как WAIT на первом свежем кадре после тайм-аута, затем безопасную PAUSE при попытке повторить уже исключённое ребро.
- Коммит: `589c51e38c8fe15ea503303362c0ce565ba24834`.
- Новый результат CI для этого коммита ещё не подтверждён. До зелёного CI нельзя считать Android unit tests или APK сборку успешными.
- Следующий шаг M3: повторно проверить CI, затем расширить регрессионные тесты на смену этажа/остановку pending action и только после этого переходить к интеграции floor coverage с распознаванием целей. HUD pixel/OCR adapter пока отсутствует; `floorHudReading` не заполняется реальным распознавателем.


### 2026-12-13 — Переменный формат HUD этажа

- Уточнено требование: надпись в верхнем левом углу нельзя считать постоянной строкой `T2 / I /10`. Название/код подземелья, номер слоя и общее число слоёв могут меняться.
- `FloorHudTextParser` больше не требует префикс `T` и конкретный код подземелья. Дескриптор нормализуется как переменный текст.
- Номер слоя принимается в арабской или канонической римской записи (I–C); общее число слоёв — переменное от 1 до 100.
- Добавлены тесты для изменяемого названия, арабских чисел, римских чисел за пределами X, больших этажностей и ошибочного OCR.
- Идентичность этажа сравнивается по полному набору: дескриптор + текущий слой + общее число слоёв. Смена любого поля требует двух последовательных уверенных чтений.
- Важно: это только универсальная валидация уже распознанного текста. Реальный on-device pixel/OCR adapter пока отсутствует, поэтому автоматическое считывание HUD на телефоне ещё не работает.
- CI для нового набора тестов: run #256 (`49122900407`) ожидает выполнения на момент записи.


### 2026-12-13 — Защита от преждевременного спуска

- Добавлен контракт FloorCoverageEvidence: распознаватель передаёт только обнаруженные цели, подтверждение исчерпания фронтиров и достижимости лестницы.
- GameAutomationEngine применяет evidence к ledger этажа и блокирует FLOOR_EXIT, если лестница не подтверждена или tracker не разрешает спуск.
- В FULL_CLEAR отсутствие evidence не трактуется как зачистка: без подтверждения фронтиров и завершённых целей спуск блокируется. FAST_EXIT разрешает выход при подтверждённой лестнице (режим задаётся конфигурацией tracker).
- Добавлены unit-тесты для объединения evidence, блокировки преждевременного выхода и разрешённого выхода после подтверждённой зачистки.
- Важно: текущий DungeonScreenRecognizer пока не формирует FloorCoverageEvidence; защита работает fail-closed и удерживает спуск до появления локального распознавания целей. Распознавание комнат/сундуков/лестниц и OCR HUD остаются следующими задачами. CI ожидается.


### 2026-12-13 — Проверка CI и устойчивость журнала зачистки

- PR #9 остаётся OPEN/DRAFT; ветка `feature/minimap-navigation-reliability`, базовая ветка `feature/navigation-rework-diagnostics`. Слияние не выполнялось.
- Текущий проверенный исходный коммит: `896c447b5f635d300855d09c94c37b2e421c8573`.
- GitHub Actions run #271 завершился SUCCESS: Kotlin core checks, Android unit tests, debug APK build и публикация pre-release asset прошли.
- Опубликован APK [ci-build-271-1](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-271-1); SHA-256: `d833fcb1e743581730fd9639d374b497ffa4e19f0ccd486d15fc22c0fa872e7d`.
- Обнаружен риск в `FloorCoverageTracker.applyEvidence`: повторный неполный кадр мог понизить уже COMPLETED/BLOCKED/IN_PROGRESS цель обратно до DISCOVERED. Добавлено монотонное объединение статусов: завершённые и терминальные статусы не регрессируют от более слабого наблюдения; явное COMPLETED может разрешить ранее BLOCKED/UNCERTAIN цель. Удаляется устаревшая причина блокировки после подтверждённого завершения.
- Добавлен регрессионный тест на регрессию статусов и сохранение причины блокировки.
- Проверка на реальном устройстве не проводилась. Текущий распознаватель всё ещё не формирует `FloorCoverageEvidence`; комнаты, сундуки, лестницы и локальный HUD OCR автоматически не распознаются. FULL_CLEAR намеренно не должен спускаться без этих доказательств.
- Следующий шаг: получить/проверить реальные игровые кадры как тестовые данные и спроектировать локальный распознаватель объектов на подтверждённых пиксельных признаках. Не подбирать цвета/ROI на вымышленных данных.

---

## 2026-12-13 — Local HUD OCR and minimap marker hardening (latest)

- Added `LocalFloorHudOcrReader` using bundled on-device ML Kit Text Recognition. It crops only the upper-left HUD badge, scales that crop for OCR, and does not upload frames or OCR text.
- Added a pure Kotlin `FloorHudOcrInterpreter`: it separates the top descriptor, central layer numeral and bottom total-layer count by badge layout, then delegates validation to `FloorHudTextParser`. Added tests for `T2 / I /10`, variable descriptor/Arabic layer/total and malformed or incomplete readings.
- Connected the optional `FloorHudFrameReader` injection to `DungeonScreenRecognizer`; valid readings are placed into `GameObservation.floorHudReading` and the existing two-frame identity tracker can consume them.
- Important limitation: ML Kit's bundled default recognizer is Latin-script OCR. It can read the sample descriptor `T2` and Roman/Arabic numerals, but a Cyrillic-only dungeon descriptor may be unreadable. If OCR cannot produce all three badge fields, the reader returns null and floor memory is retained.
- Added violet as a second candidate color for the minimap player marker, alongside the existing gold marker, and added a synthetic regression test. Two-frame stabilization remains required.
- The OCR reader is now wired into the existing FloatingBotOverlayService GameAutomationEngine. It runs only when the dungeon screen anchors are accepted. This is code integration, not device verification; real HUD accuracy and floor-transition behavior still need phone testing.
- Real chest, enemy, door/key, room and stairs classification remains intentionally unimplemented until we have representative local game frames; no guessed colors or click coordinates are being promoted to actionable targets.
- Current branch head at this entry: `2f868cf8512b92d6cb3ed6382ea0bc6c168269a6`. CI result must be checked for this exact head before publishing an APK.

- Follow-up wiring fix: FloatingBotOverlayService now constructs LocalFloorHudOcrReader, injects it into DungeonScreenRecognizer and closes it with the service. The current build's HUD reading is therefore connected to the active observe-decide-act engine, while navigation/objective evidence remains conservative.


## 2026-12-13 — Floor-session reset and pause/resume correctness

- Fixed a floor-memory lifecycle bug: a confirmed HUD floor change now clears both engine-level and recognizer-local visited/frontier state. The transition frame is deliberately returned as WAIT; the bot does not act on a minimap proposal produced before the floor reset.
- Starting a new run resets the full floor session. Resuming after a pause now uses a separate resume path and preserves visited cells, failed directed edges, floor identity and coverage ledger.
- Pending movement/postcondition timeouts are rebased on resume so time spent paused cannot cause an immediate false timeout.
- Added regression tests for preserved navigation memory on resume and a confirmed HUD layer transition clearing memory and waiting for a fresh map.
- CI for the exact branch head is pending; no APK is claimed until unit tests and assembleDebug finish.


## 2026-12-13 — CI build verified

- Verification completed for head `72edfa95ba04f0717a944055f3de4b182e227cce`: push CI #323 and pull-request CI #324 both passed (Kotlin core checks, Android unit tests, debug APK build).
- Published debug APK: [ci-build-323-1](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-323-1); direct asset: [app-debug.apk](https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-323-1/app-debug.apk). GitHub asset SHA-256: `e954286b70826fdedb39f04fa32c055b4c5c1360e0ec808d9f70c7b2fb9e36e2`.
- This APK is a CI debug build. No on-device gameplay verification has yet been performed; keep the installed app's data/logs before replacing an existing installation.

## 2026-12-14 — Persistent AI agent instructions

- Added [AI_AGENT_WORKFLOW.md](AI_AGENT_WORKFLOW.md) as the full reusable instruction for AI agents: mandatory context recovery, implementation workflow, safe boundaries, reuse/licensing checks, GitHub discipline, verification standards and roadmap updates.
- Updated root [AGENTS.md](../AGENTS.md) to require reading the full workflow document on every task, alongside this roadmap.
- These are documentation-only changes on `feature/minimap-navigation-reliability`; latest documentation commit: `345c0cb4c2ae3c4c28af4d7685198684b3cace7a` (the preceding workflow-file commit is `3510e34fab769e57fe5b71c72757b842210cb315`).
- No application code, APK or runtime behavior changed. No build or device test was run for these documentation-only changes.
- PR #9 remains a draft; no merge was performed.


## 2026-12-14 — Универсальная Android-цель и исправление распознавания подземелья

- Уточнена продуктовая цель: универсальное приложение для Android-телефонов разных моделей. Запрещено связывать игровую логику с моделью телефона, физическим разрешением или плотностью; геометрию следует вычислять по фактическому кадру и игровому viewport.
- Проверка GitHub: PR #9 OPEN/DRAFT, head перед исправлением `3db73deddae17c4894193f33c805bb4eef147f01`, base `feature/navigation-rework-diagnostics`. Push CI #49166876588 и PR CI #49166881224 завершились FAILURE: Kotlin core checks PASS, Android unit tests FAILED (103 теста, 1 ошибка); сборка APK была пропущена.
- Первопричина: `DungeonScreenRecognizer` включал `titleTextLikeRatio >= TITLE_MIN` в обязательные признаки подземелья. Заголовок комнаты является временным и может исчезать, поэтому экран ошибочно становился UNKNOWN. Новый тест `dungeonScreenRemainsRecognizedWhenTransientRoomTitleIsAbsent` воспроизвёл это поведение (RED подтверждён CI).
- Исправление в `DungeonScreenRecognizer.kt`: удалена зависимость распознавания от заголовка; сохранены устойчивые признаки HUD этажа, мини-карты, нижнего HUD и игрового поля. Тест без заголовка оставлен как регрессия.
- Коммит исправления: `b93f89e760ed0a3eea454a9620adc55cd41cd88c`. CI для этого коммита ещё не получен. APK не собран/не опубликован; проверка на телефоне и в игре не проводилась.
- Ограничения: ROI/цветовые пороги всё ещё требуют проверки на реальных кадрах и разных Android viewport/aspect ratio. Удаление заголовка устраняет одну лишнюю зависимость, но само по себе не доказывает универсальное распознавание.
- Следующий шаг: дождаться CI для исправления; при PASS перейти к одному короткому supervised-тесту навигации на Android-устройстве, затем проверить адаптацию геометрии на нескольких размерах экрана и aspect ratio до заявления о широкой совместимости.


## 2026-12-14 — Dungeon recognition regression fixed; current head CI PASS

- Исправление `DungeonScreenRecognizer.kt` удаляет временный заголовок комнаты из обязательных признаков экрана подземелья. Теперь распознавание опирается на отдельный HUD этажа, мини-карту, нижний HUD и игровое поле.
- Регрессионный тест `dungeonScreenRemainsRecognizedWhenTransientRoomTitleIsAbsent` оставлен в `DungeonScreenRecognizerTest.kt`; отсутствие заголовка больше не должно сбрасывать состояние в UNKNOWN.
- Текущий branch head: `dae0dea3e6d0072288e9749af1b2ebd2d87343fc`. PR #9 остаётся OPEN/DRAFT; base — `feature/navigation-rework-diagnostics`; слияния не было.
- Push CI #342 ([run](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49167414122)) и PR CI #343 ([run](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49167417961)) завершились SUCCESS: Kotlin core checks, Android unit tests и debug APK build — PASS. Публикация APK выполнена push workflow.
- Опубликован debug APK [ci-build-342-1](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-342-1); прямая ссылка: [app-debug.apk](https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-342-1/app-debug.apk). SHA-256 из GitHub Release asset digest: `78f0262a8ddb2ea690846ab0bb7d57b204f8185e400005d75dfb96bb862680e0`.
- Проверка на телефоне и в реальной игре не проводилась. CI подтверждает тесты и сборку, но не точность распознавания HUD/мини-карты и не корректность направления движения.
- Ограничения, требующие внимания перед расширением автоматизации: координаты/ROI мини-карты, HUD и главного экрана пока заданы фиксированными нормализованными пропорциями; сетка мини-карты фиксирована 60×65. Это не привязка к модели телефона, но не доказывает адаптацию к любому aspect ratio, letterboxing, вырезам и различным игровым viewport. Реальные игровые кадры на разных устройствах ещё не проверены. Классификация комнат, врагов, сундуков, дверей/ключей и лестниц не реализована; FULL_CLEAR поэтому остаётся fail-closed.
- Следующий шаг: supervised-проверка APK на первом устройстве — подтвердить распознавание FLOOR_MAP и маркера игрока, затем выполнить ровно одно движение и проверить изменение позиции по следующему кадру. Если координаты/маска не совпадают, остановить бота и собрать локальный диагностический кадр; не включать автоматические повторные касания.


## 2026-12-14 — Entry, automatic combat wait, and resume loop

- Изучены исходные файлы приложения и локально повторно просмотрены сохранённые скриншоты/видео. Кадры не добавлялись в GitHub и не отправлялись во внешние сервисы.
- Добавлен `CombatScreenAnalyzer.kt`: нормализованные ROI распознают переходный экран входа, активный боевой интерфейс и экран результата. Для боя используются одновременно панель журнала, две верхние кнопки, HUD этажа и полосы здоровья; на коротком переходе без полос допускается только усиленная сигнатура боевого интерфейса с очень тёмной панелью.
- Для экрана входа используется центральная надпись/метка слоя и отсутствие HUD этажа. Проверка отсутствия золотого цвета в области мини-карты удалена: на переходном кадре фон сам давал ложный золотой сигнал.
- `DungeonScreenRecognizer.kt` теперь возвращает DUNGEON_ENTRY, COMBAT и COMBAT_RESULT до попытки распознать обычную мини-карту. Домашний экран проверяется раньше, а обычная комната с заголовком «БОЕВАЯ КОМНАТА» не считается активным боем без боевых признаков.
- `GameAutomationPolicy.kt` переводит вход, бой и результат боя в WAIT-only. `GameAutomationEngine.kt` останавливает незавершённый ввод при начале боя, отменяет ожидаемое направленное ребро без записи его как blocked, сохраняет память этажа и ждёт возвращения FLOOR_MAP. Вход имеет ограничение ожидания 45 секунд, после которого бот безопасно останавливается.
- Добавлены unit tests на активный бой, временное исчезновение полос здоровья, победу, экран входа, отсутствие ложного боя в обычной комнате, wait-only policy и отмену pending movement.
- Кодовый коммит: `ae9d13684dd368c1d3a0101c77e8d833036b11f8`. PR #9 остаётся OPEN/DRAFT, base `feature/navigation-rework-diagnostics`; merge не выполнялся.
- Push CI #378 и PR CI #379 завершились SUCCESS: Kotlin core checks, Android unit tests и debug APK build — PASS.
- APK: [ci-build-378-1](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-378-1); [прямая загрузка](https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-378-1/app-debug.apk); SHA-256 `df7221485c845ebd14bc72943eeb8a8f41ef83702107e4ee74bd52f216a508c1`.
- Проверка на телефоне и в игре ещё не проводилась. ROI и пороги сверены с одним локально доступным игровым видео и скриншотами; это не доказывает работу на всех viewport/aspect ratio.
- Навигация может исследовать доступные фронтиры мини-карты, но распознавание комнат, сундуков, дверей/ключей и лестниц не реализовано. Полная зачистка и спуск не подтверждены; FULL_CLEAR остаётся fail-closed.
- Следующий шаг: один короткий supervised-тест на первом Android-телефоне по разделу 5.


## 2026-12-14 — исправление входа в подземелье и восстановления после загрузки

По записи `Screenrecorder-2026-12-14-12-06-57-344.mp4` подтверждены четыре дефекта: отдельное меню `ВХОД В СКЛЕП — СТУПЕНЬ 2` не имело действия `СПУСТИТЬСЯ`; короткий экран загрузки приводил к немедленной паузе на `UNKNOWN`; временное прерывание навигации использовало аварийный `InputController.stop()`; плавающее окно могло перекрывать точку касания.

Изменения в ветке `fix/dungeon-entry-loading-and-overlay-safety`:
- добавлено распознавание меню входа по заголовку, кнопкам `СПУСТИТЬСЯ`/`НАЗАД` и отсутствию мини-карты; целевая точка — `(0.50, 0.928)`;
- добавлено распознавание загрузочного экрана по верхнему заголовку/подзаголовку;
- отдельные кнопки разрешений объединены в одну кнопку `ЗАПУСТИТЬ БОТА`: приложение последовательно открывает только недостающие настройки Accessibility/overlay, затем запрашивает системное разрешение захвата;
- неизвестное состояние теперь безопасно ожидается до 30 секунд без касаний, после чего бот останавливается;
- временная отмена действия отделена от защёлки аварийной остановки;
- на время касания окно overlay становится прозрачным и `FLAG_NOT_TOUCHABLE`, затем восстанавливается в `finally`; если подготовка не удалась, касание отменяется.

Спецификация: `docs/superpowers/specs/2026-12-14-dungeon-entry-loading-recovery.md`.
План: `docs/superpowers/plans/2026-12-14-dungeon-entry-loading-recovery.md`.

Статус на момент записи:
- код и регрессионные тесты добавлены в feature-ветку;
- CI / APK: ожидаются проверки PR;
- на Android-устройстве и в самой игре эти изменения ещё не проверялись;
- PR будет оставлен открытым, без слияния;
- следующий шаг: CI, исправление возможных ошибок сборки, затем APK и проверка на телефоне.

Актуализация CI 2026-12-14:
- Для исходного кода PR commit `c65236200bdf1808e252a2461a2b19cadaa51088` запуск #390 завершился **SUCCESS**: Kotlin core checks, Android unit tests и `assembleDebug` прошли.
- Публикация APK в запуске PR пропущена штатно, так как workflow публикует релиз только для push / workflow_dispatch.
- Чтобы получить прямую ссылку на APK именно этой ветки, workflow расширен на push `fix/**`. Коммит workflow: `60baecc1f4790491db9802f39ea05a587aebe367`. Запуск #391 выполняется; до его завершения ссылка и SHA APK не подтверждены.
- PR #10 остаётся открытым Draft. Реальное устройство и игровой забег не проверены.
## 2026-12-14 — Исправлена последовательность подтверждения входа в подземелье

Повторный аудит GameAutomationEngine показал точную причину остановки на меню спуска: GameAutomationPolicy уже умела распознавать DUNGEON_ENTRY_MENU и формировать DESCEND_DUNGEON, но действие с главного экрана HOME сохраняло pendingExpectedState = FLOOR_MAP. Пока движок ожидал FLOOR_MAP, промежуточное меню не доходило до политики и кнопка СПУСТИТЬСЯ не нажималась.

Исправление:
- GameAutomationPolicy.kt: нажатие ENTER_DUNGEON теперь ожидает DUNGEON_ENTRY_MENU, то есть ближайшее реальное постусловие первого нажатия.
- GameAutomationEngineTest.kt: добавлен сквозной сценарий HOME → DUNGEON_ENTRY_MENU → DUNGEON_ENTRY → FLOOR_MAP; он проверяет отправку ровно двух входных касаний, отсутствие касаний во время загрузки и подтверждение обоих переходов.
- GameAutomationPolicyTest.kt: ожидаемое состояние первого нажатия синхронизировано с новым контрактом.

Проверка GitHub:
- PR #10 остаётся OPEN/DRAFT, слияния не выполнялось.
- Кодовый коммит с исправлением и тестами: 5e6a861eb88d421bbb9e933a32f464f24b3b2ebe.
- Push CI #399 и PR CI #400 запущены; результаты unit tests / APK build на момент этой записи ещё не подтверждены.
- APK из этого коммита пока не подтверждён; предыдущий APK не содержит данное исправление.
- Проверка на Android-устройстве и в самой игре не проводилась.

Ограничение: тест проверяет управляющую последовательность на синтетических наблюдениях. Он не доказывает, что реальные игровые кадры будут распознаны как меню/загрузка/карта, и не подтверждает, что игра принимает касание. Следующий шаг: получить CI PASS для актуального коммита, затем установить соответствующий APK и выполнить один контролируемый вход в подземелье с проверкой журналов.

## 2026-12-14 — Универсальная совместимость Android-устройств

По уточнению пользователя закреплено продуктовое требование: No Name Below Bot разрабатывается как универсальное Android-приложение для телефонов разных производителей и моделей. Конкретная модель телефона и физическое разрешение экрана не являются целевой, основной или обязательной конфигурацией.

Обновлены:
- `AGENTS.md` и `docs/AI_AGENT_WORKFLOW.md`: убрана привязка к конкретной модели/разрешению; закреплено требование универсальности.
- Этот roadmap: удалены упоминания модели телефона и её разрешения как тестового baseline; проверки описываются как выполняемые на Android-устройстве.
- `docs/superpowers/plans/2026-12-14-dungeon-entry-loading-recovery.md`: проверка APK сформулирована без привязки к модели.

Техническое следствие: игровая логика должна использовать размеры фактически захваченного кадра, геометрию игрового viewport, системные inset/cutout и масштабирование интерфейса. Нельзя рассчитывать на фиксированное физическое разрешение, плотность или модель. Проверка совместимости должна охватывать несколько Android-устройств и aspect ratio.

Изменения документации внесены в PR #10, ветка `fix/dungeon-entry-loading-and-overlay-safety`. Код приложения не менялся; CI/APK не перезапускались. Проверка на разных физических устройствах не проводилась.


## 2026-12-14 — Переход на пиксельные координаты кадра для касаний

Реализован сквозной переход от распознанной точки к Android-касанию через пиксели фактически захваченного кадра. Фиксированная модель телефона, разрешение и плотность не используются.

Изменения:
- `DisplayCoordinateMapper.kt`: добавлен `FramePixelPoint(x, y, frameWidth, frameHeight)`, преобразование нормализованной цели в пиксели кадра и перевод пикселей кадра в пиксели текущего дисплея.
- `InputController.kt`: добавлен `tapFramePixel`; старый нормализованный метод сохранён для диагностической совместимости.
- `GameAutomationEngine.kt`: перед каждым действием цель привязывается к размерам кадра из `GameObservation` и отправляется через `tapFramePixel`.
- `BotAccessibilityService.kt`: использует актуальный размер дисплея на момент касания. Если соотношение сторон кадра и дисплея отличается более чем на 1%, касание отклоняется безопасно.
- Добавлены тесты на разные разрешения, сохранение пиксельных координат, неверное соотношение сторон и сквозную передачу пиксельной точки из движка.
- PR #10 обновлён: убрана устаревшая ссылка на конкретную модель телефона; описан новый контракт координат.

Решение: `docs/adr/ADR-002-frame-pixel-coordinate-mapping.md`.

GitHub:
- Ветка: `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 остаётся OPEN/DRAFT, base `feature/minimap-navigation-reliability`; слияние не выполнялось.
- Тест-first commit `96e6ed151d636e7041cff8a93760343aa7ea7fea` завершился ожидаемым FAIL на отсутствующих `FramePixelPoint`/mapper API.
- Реализация: `86abb34` (mapper), `71a77a5` (input interface), `8a4dd5f` (AccessibilityService), `f6fc167` (automation engine); тестовые обновления: `ab5978f`.
- На момент записи CI #426 для head `ab5978f1957891e63ebd8d2772ec0b00d71de05a` выполняет Android unit tests; Kotlin core checks уже PASS. APK ещё не собран/подтверждён для этой версии.
- На физическом устройстве и в игре пиксельные касания ещё не проверялись.

Ограничения:
- Сейчас координаты хранятся в пикселях полного захваченного кадра; внутренние распознаватели по-прежнему могут использовать нормализованную геометрию, которая переводится в пиксели на границе ввода.
- Преобразование покрывает полный экран и масштабирование с совпадающими пропорциями. Срезанные окна приложений, letterboxing и смещения viewport пока не поддерживаются; при несовпадении пропорций действие блокируется.
- Универсальность на разных физических устройствах не подтверждена до отдельного тестирования.

Следующий шаг: дождаться CI для реализации, исправить возможные регрессии, получить APK только из CI PASS-коммита и проверить одно контролируемое касание с подтверждением по следующему кадру на доступном Android-устройстве.

## 2026-12-14 — Частный режим проекта и аудит механизмов игровых ботов

По прямому решению пользователя зафиксировано: No Name Below Bot предназначен только для частного использования; публикации в Google Play и распространения третьим лицам не планируется. Поэтому ограничения Google Play не являются критерием выбора Android API и не должны сами по себе исключать полезные способы автоматизации. Это не отменяет Android runtime permissions, применимое законодательство, правила самой игры и действующие инженерные границы проекта.

Создан [ADR-003](adr/ADR-003-private-use-and-game-automation-mechanisms.md). В нём сравниваются ALAS, AutoJs6, Tencent GAutomator, NIKKEAutoScript, Uma Musume Android Automation и OpenAutoJS; зафиксированы применяемые механизмы, ограничения применимости и выбранная стратегия.

Результат аудита:
- Базовая связка **MediaProjection + AccessibilityService.dispatchGesture()** подтверждается как правильная для автономного no-root Android-приложения. Она также используется в опубликованном Android game automation проекте Uma Musume.
- Accessibility tree не следует делать основным способом распознавания игрового мира: кастомно отрисованный игровой экран часто не предоставляет семантические узлы карты/врагов/сундуков. Дерево можно использовать дополнительно, если игра действительно отдаёт полезные UI-узлы.
- У зрелых игровых ботов зрение многослойное: шаблоны/OpenCV, OCR там, где нужен текст, цветовые/геометрические маски, карта/сетка, временная стабилизация и подтверждение результата действия.
- Наш текущий распознаватель пока проще: sampled RGB/ROI-анализ и 60×65 minimap grid; полноценное OpenCV template matching и object detection пока не являются текущей реализацией. YOLO/ONNX оставлен опциональным до появления локального набора реальных размеченных кадров и измерений производительности.
- Существующие тесты в основном проверяют синтетические кадры и алгоритмические контракты. Они не доказывают надёжность распознавания на реальном разнообразном геймплее.

GitHub и проверка:
- Изменения внесены в ветку `fix/dungeon-entry-loading-and-overlay-safety`, PR #10 остаётся OPEN/DRAFT; слияние не выполнялось.
- Предыдущий head до записи ADR: `55f03fc5ad5f9eb152d8f8be9f7831354c985b8d`.
- Для этого head PR CI #429 завершился SUCCESS; APK `ci-build-428-1` опубликован из того же source commit, SHA-256 `873785ce8cf338a2b0ddacfa47f210827d15c3df9c68c34fd0b1ead4b63980f4`.
- Новый коммит ADR/roadmap — документационный; его CI ещё не запускался на момент записи. APK не пересобирался из документационного коммита.
- Проверка на физическом телефоне и в самой игре для последних изменений всё ещё не подтверждена.

Следующий конкретный шаг: установить APK `ci-build-428-1` и выполнить короткую контролируемую проверку входа и одного движения; затем на реальных локальных кадрах No Name Below проверить, какие именно шаблоны/признаки нужны для сундуков, дверей, врагов и лестниц. Не добавлять YOLO или крупную CV-зависимость без измеримого выигрыша.


## 2026-12-14 — Уточнение обзора Android-native игровых ботов и план модернизации зрения

Создан [ADR-004](adr/ADR-004-native-android-game-bots-and-isometric-navigation-roadmap.md), чтобы отделить настоящие Android-приложения от desktop/ADB-автоматизаторов и зафиксировать практические выводы для No Name Below.

Ключевые результаты:
- FGA (~2.4k stars) — самый заметный найденный native Android пример: Kotlin, MediaProjection, AccessibilityService, OpenCV и state/script selection. Подходит как образец структуры Android-бота, но не как навигатор изометрического подземелья.
- Uma Android Automation (~143 stars) — Kotlin engine + Android UI, MediaProjection/Accessibility, OpenCV templates, OCR и опциональный YOLO/ONNX. Подтверждает слоистое зрение; его фиксированные FHD/240 DPI рекомендации к нашему универсальному приложению не применяются.
- Granblue Android (~74 stars) — ещё один реальный Kotlin Android bot с MediaProjection, Accessibility, OpenCV template matching и OCR; полезен для UI/workflow, но не для свободной изометрической навигации.
- Backpacker — небольшой native Android проект, но наиболее полезный низкоуровневый пример CV: HSV/color masks, contours/components, геометрические маски, Canny/template matching, debug overlays и проверка результата после действия.
- Популярного зрелого open-source Android-приложения, которое автономно исследует именно изометрические dungeon/RPG карты с комнатами и переходами, в рамках поиска не найдено. Значит, карту и игровую логику No Name Below нужно разрабатывать самостоятельно, используя проверенные Android/CV механизмы.

## 2026-12-14 — Сквозное исправление передачи пиксельных координат через overlay guard

Повторная проверка обнаружила, что frame-pixel координаты не доходили до Android ввода без преобразования: FloatingBotOverlayService оборачивал InputController, переопределяя только нормализованный tap(x, y). У tapFramePixel(point) оставалась стандартная совместимая реализация интерфейса, которая переводила пиксельную точку обратно в normalized coordinates и вызывала старый метод. Поэтому DisplayCoordinateMapper и проверка aspect ratio могли обходиться именно на основном автоматическом пути.

Исправление:
- Добавлен GuardedInputController: оба входных контракта проходят через одинаковую проверку RUNNING и временное окно доступа к касанию.
- tapFramePixel(FramePixelPoint) теперь делегируется без изменения x/y/frameWidth/frameHeight; повторной нормализации нет.
- Состояние RUNNING проверяется повторно непосредственно перед вызовом delegate, после подготовки overlay. При паузе/остановке действие не отправляется.
- Временное отключение касаний overlay и alpha=0 сохранены; исходные flags/alpha восстанавливаются в finally. Если подготовка overlay не удалась, касание отклоняется.
- Добавлены регрессионные тесты: точная передача FramePixelPoint, отсутствие fallback в normalized tap, сохранение старого диагностического tap, отмена при паузе между подготовкой overlay и отправкой.

Проверка:
- Test-first commit 14cdfa6526b02de4536be9e7a90172da1358b5de дал ожидаемый CI FAIL: новый тест ссылался на ещё не добавленный GuardedInputController. Это подтвердило регрессию до реализации.
- Реализация: eedc4689e88b0dbba606bc0520bd93e9297dbc2f (контроллер) и bb3fe42ee495fb499ad2c21179e9bbd8b7cf70c9 (подключение к FloatingBotOverlayService).
- Push CI #441 и PR CI #442 завершились SUCCESS: Kotlin core checks, Android unit tests, debug APK build — PASS.
- APK ci-build-441-1: https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-441-1; прямая загрузка https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-441-1/app-debug.apk; SHA-256: 659af3598d883fc948f2a4fe809f066e1c79d086d1c9cd254b47eb48c61a88ee.
- PR #10 остаётся OPEN/DRAFT; слияние не выполнялось.

Повторный анализ локальной записи Screenrecorder-2026-12-14-12-06-57-344.mp4 уточнил ранее сделанный вывод о распознавании игрока: на 15-й секунде live-диагностика показывает игрока в GridPoint(37,27), confidence 85%, карту 90%; на 30-й секунде — GridPoint(37,25), confidence 88%, карту 90%. Это подтверждает обнаружение маркера мини-карты и изменение позиции на два ряда в этой записи. На 34–38-й секундах персонаж визуально находится дальше по комнате, а движок продолжает ждать перемещение к GridPoint(37,24). Следовательно, утверждение, что в записи маркер игрока не распознаётся и движение отсутствует, было неверным; текущий MinimapFrameAnalyzer не менялся, поскольку фактические кадры показывают рабочее обнаружение и движение. В записи также видна краткая PAUSED → RUNNING смена; причина паузы из отображённой сводки однозначно не устанавливается.

Ограничения:
- Видео подтверждает один ограниченный эпизод распознавания и движения, но не доказывает стабильную навигацию, полное исследование комнаты/этажа или прохождение подземелья.
- Новый GuardedInputController прошёл автоматические тесты и CI, но сам APK ещё не установлен/не проверен на физическом устройстве.
- Координатное преобразование рассчитано на полный захваченный кадр с совместимой геометрией. Crop/letterbox/смещение viewport остаются отдельным ограничением ADR-002; при небезопасном несовпадении пропорций касание должно блокироваться.
- Реальные распознаватели сундуков, дверей/ключей и лестниц/выходов ещё не реализованы. Пороги мини-карты не подгонялись без необходимости: запись подтверждает работу маркера на этом конкретном игровом экране.

Следующий шаг: установить именно APK ci-build-441-1; сначала проверить HOME → меню спуска → FLOOR_MAP, затем выполнить одно ограниченное движение и подтвердить изменение GridPoint по свежему кадру. Отдельно зафиксировать причину любой автоматической паузы. После этого перейти к локальной разметке игровых кадров для первого POI-детектора (лестница/выход или сундук).

## 2026-12-14 — Шаблоны входа в подземелье генерируются из полноразмерных эталонов

Подтверждены три оригинальных JPEG в `docs/assets/reference/` (все 1220×2712):
- `Вход в подземелье.jpg` — открытое меню «ВХОД В СКЛЕП — СТУПЕНЬ 2», 1 944 753 байта.
- `Вход в подземелье 2.jpg` — открытое меню «КРЫСИНЫЕ ТУННЕЛИ — СТУПЕНЬ 1», 2 183 918 байт.
- `Вход в подземелье 3 (закрыто).jpg` — закрытое меню «ЗАТОПЛЕННЫЕ КАТАКОМБЫ», 1 679 184 байта.

Изменение в PR #10 / `fix/dungeon-entry-loading-and-overlay-safety`:
- Добавлен Gradle task `generateDungeonEntryTemplates`: читает оригиналы через JDK ImageIO, проверяет разрешение и генерирует компактные 64×8 grayscale-шаблоны для панели, действия и кнопки «НАЗАД».
- Удалён вручную встроенный старый feature bank. Kotlin-банк создаётся в `app/build/generated/` и используется существующим `DungeonEntryTemplateMatcher`.
- Полные JPEG не попадают в Android assets/APK. Runtime сравнивает компактные шаблоны с нормализованными областями текущего кадра; физическое разрешение телефона не зашивается.
- Добавлен регрессионный тест количества и размера шаблонов.

Проверка текущего коммита `0132cada8f7bcf3a748ae4f4d83a18dbb33db896`: push CI #589 и PR CI #590 завершились FAILURE на шаге Android unit tests; Kotlin core checks прошли. Сборка APK и публикация были пропущены, APK для этого коммита нет. Подробный вывод упавшего теста из доступной сводки GitHub не получен; первопричина пока не установлена. Последний опубликованный APK — `ci-build-587-1` из более раннего `363d7fefcf0984bd9a7949dc67ba1dd25975b8dc`, он не содержит генератор шаблонов из текущего коммита. На физическом устройстве и в игре три варианта не проверены. PR #10 остаётся OPEN/DRAFT, слияние не выполнялось.

Следующий шаг: получить подробный лог Android unit tests для CI #589/#590 и устранить первопричину; только после PASS обоих CI собрать APK из точного проверенного коммита и проверить два открытых меню и закрытое меню в игре.


## 2026-12-15 — Confirmed screen recognition, click dispatch and dungeon entry on device

The user's follow-up confirms that the bot correctly identifies the screens and performs the expected transitions. Re-analysis of the captured JSONL from the supervised run on the installed `ci-build-655-1` agrees with that assessment for the tested segment: HOME → dungeon-entry menu → loading → DUNGEON_ENTRY → FLOOR_MAP, ending with `POSTCONDITION_CONFIRMED FLOOR_MAP`. This is real-device/in-game verification of the entry path, not merely a unit-test result.

### What was actually verified
- The engine classified the initial HOME screen before acting. It dispatched `ENTER_DUNGEON` at normalized frame point `(0.847, 0.319)` (captured frame 1220×2712).
- The open dungeon menu was recognized on two fresh observations from structural templates. Panel, descend-action and Back anchors matched together under a consistent transform. The diagnostics were `entry-menu=open`; the OCR-assisted path (`open-ocr`) was not used. The menu's variable title/background/portraits were not needed for this strong three-anchor match.
- The matcher supplied the descend target; the engine dispatched `DESCEND_DUNGEON` at normalized point approximately `(0.502, 0.930)`. The action point is derived from the matched button geometry, not from OCR text or a hard-coded screen pixel.
- During the loading transition, the bot waited through UNKNOWN observations without issuing exploratory taps. It then recognized DUNGEON_ENTRY and FLOOR_MAP, and confirmed the expected FLOOR_MAP postcondition.
- The first HOME→menu postcondition was interrupted by a COMBAT classification. The bot did not continue tapping on that observation; later fresh observations recognized the entry menu and the descent sequence completed. The log does not establish whether that early COMBAT label was a real transient screen or a false positive, so keep it as a monitoring item rather than changing thresholds.

### Reusable screen-recognition and click procedure
1. Process only a fresh captured frame; reject stale/invalid frames. Classify the current screen before choosing any action.
2. For the initial screen, emit `INITIAL_SCREEN_CLASSIFIED` and wait for a subsequent consistent observation before the first tap.
3. Evaluate structural entry/loading/combat states before the weaker HOME heuristic. For the entry menu, compare normalized local templates for the panel, open/locked action button and Back button; require their geometric transforms to agree. Strong independent anchors may confirm the menu without relying on its variable title. A locked match produces no descend target; ambiguous structure may be corroborated by fresh Russian OCR, but OCR never creates coordinates or authorizes a tap by itself.
4. Obtain the click target from the relevant detector: HOME uses its recognized enter control anchor; dungeon descent uses `DungeonEntryTemplateMatcher.openDescendTarget()`. Keep targets normalized to the captured frame, then convert them to frame-pixel coordinates at dispatch. Do not reuse screen pixels from a different resolution, crop or stale frame.
5. Dispatch one bounded action, retain its expected postcondition, and re-observe. A different recognized state supersedes/cancels the pending expectation; UNKNOWN/loading, combat and result states wait without movement input. Confirm success only when the expected screen is actually observed. If confirmation fails, use the bounded retry/pause policy rather than blind repeated taps.
6. Preserve the safety invariants: no tap on UNKNOWN/locked/combat/loading; no OCR-derived tap coordinates; no action from stale frames; emergency Stop remains authoritative.

### Evidence boundary and remaining work
- Verified on the tested device/game: initial HOME recognition, enter click, open-menu structural recognition, descend click, loading wait, map recognition and FLOOR_MAP postcondition.
- Automated verification remains Kotlin core checks + 159 Android unit tests + debug APK packaging PASS on build commit `cb9d8820` (push #655 / PR #656). Documentation-only commit `5313bc0` push CI #659 also completed successfully; it did not build an APK.
- The installed APK is release `ci-build-655-1`, source `cb9d8820c8eac010427f79960b9b5f4a37b3ea74`, SHA-256 `ddcf768549b52b75b0996015630cdd2a9045a9dfc515f1c442d829be7e6e0521`.
- Not yet verified: successful frontier movement (the user stopped 7.774 s after dispatch, before the 15 s postcondition timeout), minimap long-route taps, Russian HUD OCR/floor identity initialization, combat wait/resume end-to-end, chest/room/stairs recognition and a complete dungeon run.
- Keep the current code/APK unchanged. Next practical test: one supervised frontier move with the full postcondition window; then address the missing `FLOOR_IDENTITY_INITIALIZED` event only if it remains absent.

## 2026-12-15 — Hybrid dungeon exploration design (variant B)

- User selected **variant B: existing minimap grid + floor-local semantic graph of rooms, passages and points of interest** as the canonical direction.
- Proposed design saved at [`docs/superpowers/specs/2026-12-15-hybrid-dungeon-exploration-design.md`](superpowers/specs/2026-12-15-hybrid-dungeon-exploration-design.md), commit `1b6f0459549c5d212b45adaa9494297ac4b7bbf6`.
- Reuses the current `MinimapFrameAnalyzer`, `NavigationGrid`, `FrontierRoutePlanner`, `NavigationProgressTracker`, `GameAutomationPolicy`, `GameAutomationEngine`, local Russian Tesseract OCR and combat wait/resume behavior; does not create a second movement/input stack.
- The design explicitly addresses the current FULL_CLEAR gate defect: BLOCKED/UNCERTAIN objectives must not be silently treated as cleared. Strict descent requires all required objectives completed, frontier exhaustion confirmed and stairs positively confirmed reachable/activated. FAST_EXIT remains separate.
- Proposed implementation order: strict floor-clear contract → semantic graph model → evidence-backed room/passage recognition → graph/frontier integration → chest lifecycle → stairs/descent → supervised one-floor run → multi-floor expansion.
- **Status:** design document is awaiting user approval. No application code, dependency, implementation plan, APK or release was changed/created for this feature. No device/game test was performed.
- **Current active line:** PR #10 OPEN/DRAFT, base PR #9; PR #9 OPEN/DRAFT. No PR merged, closed or retargeted.
- **Next step:** user reviews and approves the design; only then prepare the detailed implementation plan. No code before approval of both design and plan.

## 2026-12-15 — Variant B approved; implementation plan prepared

- User confirmed the recommended **variant B** direction and clarified the two existing movement surfaces: (1) tap the main game field to direct the character toward/reveal a frontier, and (2) tap the minimap to run to a destination **only inside the revealed/open area**.
- The design now makes the distinction normative: `MAP_FRONTIER` is a game-field action; `MINIMAP_DESTINATION` requires the destination and every route cell to be confirmed WALKABLE at the current map revision, with valid minimap-ROI geometry. Unknown/fogged minimap cells are never tap targets. If route evidence is missing, the bot waits/pauses rather than guessing.
- Design: `docs/superpowers/specs/2026-12-15-hybrid-dungeon-exploration-design.md`, latest clarification/required-objective commit `b4a713ec6ee9abd30472bad720cc1f0c0f41d120` (initial draft `1b6f0459549c5d212b45adaa9494297ac4b7bbf6`; movement clarification `18dba169f35828cca034e35398742eaa2c63ce77`).
- Detailed plan: `docs/superpowers/plans/2026-12-15-hybrid-dungeon-exploration.md`, latest commit `a2ba6a675d01efe316fddbd94c6ecb1c3f1f47fd`. It starts with strict FULL_CLEAR gate tests, then semantic graph, explicit validation of both movement modes, engine lifecycle integration, evidence-backed room/passage recognition, chest lifecycle, stairs/descent and supervised device verification.
- The plan preserves the current movement/input stack. Existing `FrontierRoutePlanner` BFS already routes only through confirmed WALKABLE cells; existing `GameAutomationPolicy` already selects game-field clicks for short frontier approaches and minimap taps for long routes. The plan strengthens the proposal contract so a minimap tap cannot rely on endpoint-only evidence.
- Objectives are required by default; optional status must be explicit. FULL_CLEAR cannot pass with DISCOVERED, IN_PROGRESS, BLOCKED or UNCERTAIN required objectives.
- **Status:** design and plan documents only; no Kotlin/app code, dependency, APK or release changed. No phone/game test performed. The user has not yet approved the implementation plan.
- **Branch/PR:** `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, base `feature/minimap-navigation-reliability`; PR #9 remains its open predecessor. No PR merged/closed/retargeted.
- **CI:** previous docs CI #673 PASS on `a4e1801`; CI #675 for the intermediate design-only commit was cancelled by a subsequent push; CI #676 for the initial plan commit was running at last check. Recheck CI for the latest head before any code work.
- **Next:** user reviews the plan and chooses execution method (native implementation in this session or task-by-task subagent-driven implementation). Do not change application code until the plan is approved.
