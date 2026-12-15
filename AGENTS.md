# Agent instructions — No Name Below Bot

## Mandatory project-memory procedure

Before doing any work in this repository, every AI agent MUST:

1. Read `docs/PROJECT_ROADMAP.md` completely.
2. Read `docs/AI_AGENT_WORKFLOW.md` completely; it contains the full persistent workflow and tool-selection rules.
3. Read the relevant product specification and implementation plan linked from the roadmap.
4. Inspect the current GitHub branch, PRs, latest commit, CI status, and releases before assuming what is implemented.
5. Inspect existing source code and tests before proposing or implementing a feature.
6. Distinguish implementation, automated verification, and real-device/game verification. Never promote one status into another without evidence.

The roadmap is the project's canonical high-level source of truth. Do not rely on chat history alone.

## Current active development line (2026-12-15)

- **One source repository:** `I-am-Inso/NoNameBelowBot`. Do not create parallel repositories.
- **Only active work branch:** `fix/dungeon-entry-loading-and-overlay-safety`. The repository default branch `work/android-capture-input-spike` is an older spike; always pass the active ref explicitly.
- **PR #10 head at the start of this documentation checkpoint:** `e95294b4742cf278a8cef118cb28c9a8db82e4f0` (real-minimap test commit); this documentation commit advances the branch. Re-read the live branch and PR head before every write.
- **Latest app-code commit:** `b0056bf2d9c9b108d0732bdd64ecac6ad297669a` corrects frontier input dispatch, removes the stationary-hold API and adds regression coverage. The decision is recorded in `docs/adr/ADR-008-game-field-frontier-tap.md`; the hybrid design and plan were updated in the same commit.
- **TDD evidence:** test commit `101910b3edacf3b6a6365e8775744427c76ad1d2` requires a real frame-bound tap. CI #808 failed at the expected assertion because the old engine still dispatched the stationary hold. Implementation then changed the dispatch path.
- **PR #9:** OPEN/DRAFT; navigation reliability predecessor; head `41c9bc303c936b9b7a8e499d442551e40b95492d`, base `feature/navigation-rework-diagnostics`. **PR #10:** OPEN/DRAFT; autonomous floor engine / dungeon-entry scope; head was `e95294b4742cf278a8cef118cb28c9a8db82e4f0` at the start of this documentation checkpoint, based on PR #9's head. These remain a deliberate stack in one repository. Do not merge, close, retarget or delete either without explicit user approval.
- **Latest CI:** push [#832](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49601901055) and PR [#833](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49601916596) both **PASS** for exact test commit `e95294b4742cf278a8cef118cb28c9a8db82e4f0`: Kotlin core checks and the full Android unit-test suite, including 10 real minimap frames and 3 reward-modal hard negatives. The commit is test/build-only (`[no-apk]`); no APK was produced.
- **Latest published APK:** [`ci-build-824-1`](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-824-1), source `c11d5b8621b1e69af62284399be39695e681f9bf` (same app code as `b0056bf2d9c9b108d0732bdd64ecac6ad297669a`), direct download [`app-debug.apk`](https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-824-1/app-debug.apk), 33,384,603 bytes, SHA-256 `91bc71b5d1e0587819ca26ac3fc8fc96e61ae6f9242e2c1788ecb7153fe48bdd`. This APK is CI-built but has not been installed or tested on a physical phone/in the game. The later minimap-validation commits are test-only and intentionally did not publish another APK.
- **Last game-verified APK:** [`ci-build-655-1`](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-655-1), source `cb9d8820c8eac010427f79960b9b5f4a37b3ea74`, SHA-256 `ddcf768549b52b75b0996015630cdd2a9045a9dfc515f1c442d829be7e6e0521`; it verified HOME → entry menu → loading → FLOOR_MAP only.
- **Movement contract:** `MAP_FRONTIER` is one detector-derived tap on the main game field; `MINIMAP_DESTINATION` is a tap only on a fresh, fully confirmed WALKABLE route inside the minimap ROI. The Android stationary-hold implementation was removed. Do not replace it with joystick dragging without evidence of the game's control model.
- **Safety / FULL_CLEAR:** failed movement, timeout and generic no-progress remain failed attempts, never proof of a wall or closed door. A BLOCKED FRONTIER resolves only with typed `ConfirmedObstructionEvidence` from the same detector across two distinct source frames. FULL_CLEAR is not 100% map coverage; blocked required room/chest/stairs and uncertain objectives remain unresolved.
- **Recognition boundary:** the live recognizer still does not produce room/passage/door/chest/stairs semantic observations or trustworthy frontier-exhaustion proof. Real static door references are now available, but no detector is implemented yet; no before/after door-open pair exists. Chest outcome and stairs evidence also remain incomplete.
- **Next validation target:** begin Task 5 static door/passage detection using the six no-key door references, the key-required door, and the open-archway candidate negative. Distinguish closed/no-key, key-locked, open passage and ambiguous geometry; do not infer an opened/blocked outcome from one frame. Phone/game validation remains pending.
- Re-check this branch head before every write. Do not start work from old branches.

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
