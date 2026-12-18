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

# Agent instructions — No Name Below Bot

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

## Mandatory project-memory procedure

Before doing any work in this repository, every AI agent MUST:

1. Read `docs/PROJECT_ROADMAP.md` completely.
2. Read `docs/AI_AGENT_WORKFLOW.md` completely; it contains the full persistent workflow and tool-selection rules.
3. Read the relevant product specification and implementation plan linked from the roadmap.
4. Inspect the current GitHub branch, PRs, latest commit, CI status, and releases before assuming what is implemented.
5. Inspect existing source code and tests before proposing or implementing a feature.
6. Distinguish implementation, automated verification, and real-device/game verification. Never promote one status into another without evidence.

The roadmap is the project's canonical high-level source of truth. Do not rely on chat history alone.

## Current active development line (2026-12-17)

- **One source repository:** `I-am-Inso/NoNameBelow`; do not create a parallel repository.
- **Active branch:** `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9 OPEN/DRAFT. Neither PR may be merged, closed, retargeted or deleted without explicit user approval.
- **Exact branch / PR #10 head at cleanup start:** `d8690fbdd1e3256875a9d1551a7d63d72287e79b`; re-read the live branch and PR head before every write.
- **Current navigation direction:** minimap-first exploration. The game pathfinds through ordinary non-key doors when a safe connected dark minimap destination is tapped. Ordinary door scanning is not in the live navigation loop; its analyzer and tests remain offline/legacy material for possible key-lock work.
- **Current detector scope:** the unused experimental `DoorwayCandidateGenerator.kt` and its failing annotation-coverage test are being removed; the legacy `DoorPassageAnalyzer` remains offline and outside the live minimap-first navigation loop. The candidate-first design note is deferred research, not an implemented feature.
- **Latest automated verification before cleanup:** CI #1129/#1130 on `d8690fb` completed with Kotlin Core Checks PASS and 233/234 Android tests passing; only the unused experimental candidate-generator coverage test failed. Exact-head CI after cleanup is pending.
- **APK policy:** no APK is being built or published for this work slice. Do not build one until the user explicitly changes that instruction and CI passes for the exact source commit.
- **Real-device boundary:** the previously installed `ci-build-655-1` verified only HOME → entry menu → loading → FLOOR_MAP. Current minimap navigation, ordinary door traversal, chest collection, stairs/descent and full dungeon completion remain unverified on the phone/in the game.
- **Architecture decision:** `docs/adr/ADR-010-native-android-product-architecture.md` and `docs/adr/ADR-011-minimap-frontier-continuation.md`; current minimap implementation and plans are indexed in `docs/PROJECT_ROADMAP.md`.

## Avoid duplicate work

- Search the codebase, tests, roadmap, specifications, plans, PRs, and commit history before creating a new module or repeating a task.
- Extend existing components where appropriate; do not create a second implementation of an existing capability.
- If documentation conflicts with the current code, inspect the latest code/PR/CI and update the roadmap with the discrepancy. Do not silently assume an old document is correct.
- Keep detailed implementation plans in their existing files. The roadmap is an index and status summary, not a duplicate implementation plan.

## Required updates

After every material change, update `docs/PROJECT_ROADMAP.md` in the same branch/PR when practical. Record:
- what changed and where;
- branch, commit, PR and build/release identifiers;
- automated test/build result;
- device/game test result (or explicitly "not tested");
- remaining limitations, risks and the next concrete step.

Update the milestone status only when its acceptance criteria are met. Record important architectural decisions as separate dated ADRs under `docs/adr/`, linking them from the roadmap. Preserve the history of superseded decisions.

## Safety and collaboration constraints

- Keep processing local on-device unless the user explicitly approves otherwise.
- Do not add root requirements, anti-cheat bypass, stealth, or network-protocol manipulation.
- Unknown/low-confidence states, stale frames, failed postconditions, or repeated no-progress must fail safe.
- Keep actions bounded and emergency stop authoritative.
- Do not merge or close pull requests without explicit user approval.
- Do not claim a feature works in the game solely because code compiles or unit tests pass.

## Android device compatibility

- Product target: a universal Android application for Android phones from different manufacturers, models, screen sizes, resolutions, densities, aspect ratios and Android versions.
- No specific phone model or physical resolution is the product's target or required baseline. Do not hard-code phone model, physical resolution, or density into game logic. Use captured-frame dimensions, normalized coordinates, and detected game viewport geometry. Validate aspect ratios, orientation, system insets/cutouts, and UI scaling across multiple Android devices before claiming broad compatibility.

## User workflow

- User works on Windows/PowerShell and prefers complete, ready-to-run deliverables and a small number of meaningful integrated tests.
- Give the architecture, required/optional/experimental elements, risks, and acceptance criteria before substantial implementation.
- Prefer one end-to-end validation pass over many redundant micro-tests when practical.
