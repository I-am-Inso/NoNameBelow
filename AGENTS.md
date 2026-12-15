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
- **Only active work branch:** `fix/dungeon-entry-loading-and-overlay-safety`. The repository default branch `work/android-capture-input-spike` is an older spike, not the active project line. Always pass the active ref explicitly.
- **Baseline branch head before this documentation/build-verification commit:** `122b380f290a11c2bd7a1b12d0a5f4e6ef384593` (`docs: record diagnostics export and door reference status [no-apk]`). Re-read PR #10 head and branch ref before every write.
- **Latest application-code commit:** `c00e3db93ba6d9de908453ad1a0d0283bd06047d` — one-tap local JSONL diagnostics export in the floating overlay. **Latest test-fix commit:** `0b7e58060313314cce89207f1a7e52bf451b8b56` — fixes JSON escaping in the logger export regression test. Later commits up to the baseline above are documentation-only.
- **PR #9:** OPEN/DRAFT; navigation reliability scope; head `feature/minimap-navigation-reliability` at `41c9bc303c936b9b7a8e499d442551e40b95492d`, base `feature/navigation-rework-diagnostics`.
- **PR #10:** OPEN/DRAFT; autonomous floor engine / dungeon-entry scope; head `fix/dungeon-entry-loading-and-overlay-safety` at the baseline above, based on PR #9's head. These are intentionally stacked PRs in one repository, not duplicate projects. Do not merge, close, retarget or delete either without explicit user approval.
- **Current CI for baseline head:** push run [#49492201905](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49492201905) and PR run [#49492212067](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49492212067) both **PASS** for exact SHA `122b380f290a11c2bd7a1b12d0a5f4e6ef384593`: Kotlin core checks and full Android unit-test suite. APK packaging/publication was skipped because the commit message contains `[no-apk]`.
- **Latest published release before this build-validation task:** [`ci-build-715-1`](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-715-1), source `2ef49206ba64dfbfc35762a383ae5c8b0099c8be`, direct APK [`app-debug.apk`](https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-715-1/app-debug.apk), 33,384,028 bytes, SHA-256 `8f2d89a9973905f8dd936978b0df8c7480ccb8393472f79d6ae7b280b0de6439`. This build predates the later floor-evidence, typed-obstruction, map-revision and diagnostics-export changes; it is not a validation APK for the current source.
- **Last device/game-verified APK:** [`ci-build-655-1`](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-655-1), source `cb9d8820c8eac010427f79960b9b5f4a37b3ea74`, SHA-256 `ddcf768549b52b75b0996015630cdd2a9045a9dfc515f1c442d829be7e6e0521`. It verified HOME → open entry menu → loading → FLOOR_MAP, but predates the current exploration/coverage and diagnostics changes.
- **Hybrid exploration direction:** keep the existing minimap grid and route planner as the only geometry/navigation layer; add the already-implemented floor-local semantic graph as the objective layer. Short frontier movement uses a fresh game-field target; long minimap taps require every route cell to be confirmed WALKABLE in the current map revision and the destination inside the minimap ROI.
- **FULL_CLEAR contract:** not literal 100% map coverage. A blocked FRONTIER resolves only with typed `ConfirmedObstructionEvidence` from the same detector on two distinct source frames; timeouts, failed movement and generic no-progress are not proof. BLOCKED ROOM/CHEST/STAIRS and all UNCERTAIN/IN_PROGRESS/DISCOVERED required objectives remain unresolved. Stairs and reachable-frontier exhaustion must still be positively confirmed.
- **Local OCR:** the existing `LocalFloorHudOcrReader` uses pinned local Russian Tesseract4Android/Tesseract and the Apache-2.0 `tessdata_fast` model; OCR is corroboration only and never supplies tap coordinates or independently authorizes descent.
- **Recognition boundary:** current live recognizer does not yet emit room, passage/door, chest or stairs semantic observations and never confirms frontier exhaustion. No detector fixtures for these objects are committed. Do not fabricate samples or implement a detector without representative positive and hard-negative game frames.
- **Door reference status:** the previously uploaded arched-door screenshot/video are candidate references only, not approved closed-door positives. The user said they will provide a representative closed-door screenshot; retain that evidence boundary. An open-passage negative is also required.
- **Next validation target:** build a debug APK from the current green source tree, then on the phone test one bounded frontier move with the full 15-second postcondition window, confirm or reject player-cell movement, check whether HUD OCR produces `FLOOR_IDENTITY_INITIALIZED`, and exercise the new `Лог` export/share control. Do not claim floor exploration or completion from this test alone.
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
