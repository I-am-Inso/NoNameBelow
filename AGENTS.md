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
- **Current branch/PR #10 head before this documentation-only status update:** `d92555f743a01ee2f6ac6644e4a7002c5de7b58a` (`docs: sync current project state and build validation APK`). Re-read PR #10 head and branch ref before every write.
- **Latest application-code commit:** `c00e3db93ba6d9de908453ad1a0d0283bd06047d` — one-tap local JSONL diagnostics export in the floating overlay. **Latest test-fix commit:** `0b7e58060313314cce89207f1a7e52bf451b8b56` — JSON escaping correction in the export regression test. The APK source `d92555f` includes these changes; commits after the latest app-code commit are documentation/test-only.
- **PR #9:** OPEN/DRAFT; navigation reliability scope; head `feature/minimap-navigation-reliability` at `41c9bc303c936b9b7a8e499d442551e40b95492d`, base `feature/navigation-rework-diagnostics`.
- **PR #10:** OPEN/DRAFT; autonomous floor engine / dungeon-entry scope; active head is the SHA above, based on PR #9's head. These are intentionally stacked PRs in one repository, not duplicate projects. Do not merge, close, retarget or delete either without explicit user approval.
- **Latest successful CI:** push run [#759](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49539883915) and PR run [#760](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49539894083) both **PASS** for exact SHA `d92555f743a01ee2f6ac6644e4a7002c5de7b58a`: Kotlin core checks and full Android unit-test suite. The push run also completed debug APK packaging and published the pre-release below; PR run correctly skipped publication.
- **Current validation APK:** [`ci-build-759-1`](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-759-1), source `d92555f743a01ee2f6ac6644e4a7002c5de7b58a`, direct download [`app-debug.apk`](https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-759-1/app-debug.apk), size 33,384,547 bytes, SHA-256 `0e2b61b93f7a4921d3f8d33c4d63f252654bc1c578dcf44b90c5bd12872f9ca9`. It includes the current exploration/coverage safeguards and the floating **Лог** export control. It has **not** yet been installed or tested in the game.
- **Last device/game-verified APK:** [`ci-build-655-1`](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-655-1), source `cb9d8820c8eac010427f79960b9b5f4a37b3ea74`, SHA-256 `ddcf768549b52b75b0996015630cdd2a9045a9dfc515f1c442d829be7e6e0521`. It verified HOME → open entry menu → loading → FLOOR_MAP only; it predates current exploration safeguards and log export.
- **Hybrid exploration direction:** keep the existing minimap grid and route planner as the only geometry/navigation layer; use the floor-local semantic graph as the objective layer. Short frontier movement uses a fresh game-field target; long minimap taps require every route cell to be confirmed WALKABLE in the current map revision and the destination inside the minimap ROI.
- **FULL_CLEAR contract:** not literal 100% map coverage. A blocked FRONTIER resolves only with typed `ConfirmedObstructionEvidence` from the same detector on two distinct source frames; timeouts, failed movement and generic no-progress are not proof. BLOCKED ROOM/CHEST/STAIRS and all UNCERTAIN/IN_PROGRESS/DISCOVERED required objectives remain unresolved. Stairs and reachable-frontier exhaustion must still be positively confirmed.
- **Local OCR:** the existing `LocalFloorHudOcrReader` is created by `FloatingBotOverlayService` and injected into `DungeonScreenRecognizer`. OCR is local corroboration only; no raw text/failed-read trace is currently recorded. The absent `FLOOR_IDENTITY_INITIALIZED` event is unresolved, not evidence of missing dependency wiring.
- **Recognition boundary:** current live recognizer does not yet emit room, passage/door, chest or stairs semantic observations and never confirms frontier exhaustion. No detector fixtures for these objects are committed. Do not fabricate samples or implement a detector without representative positive and hard-negative game frames.
- **Door reference status:** previously uploaded arched-door screenshot/video are candidate references only, not approved closed-door positives. The user plans to provide a representative closed-door screenshot; an open-passage negative is also required.
- **Next validation target:** install the current validation APK, allow one bounded frontier movement its full 15-second postcondition window, inspect `MOVEMENT_CONFIRMED`, `MOVEMENT_PROGRESS`, `NAVIGATION_EDGE_FAILED` or `MOVEMENT_TIMEOUT`, check `FLOOR_IDENTITY_INITIALIZED`, and test the `Лог` export/share control. Do not claim floor exploration or completion from this test alone.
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
