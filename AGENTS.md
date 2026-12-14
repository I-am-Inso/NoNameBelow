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

## Current active development line (2026-12-14)

- **Use this branch for all new project work:** `fix/dungeon-entry-loading-and-overlay-safety`.
- **Latest source-code commit:** `8422a402e7f8989e1984897d5eadbd33a2defdf8`; push CI #557 and PR CI #558 both PASS (Kotlin core checks + full Android unit tests).
- **PR #10:** OPEN/DRAFT, base `feature/minimap-navigation-reliability`; do not merge or close without explicit user approval.
- Current code includes the screenshot-backed dungeon-entry recognition fix, 250 ms frame analysis/telemetry, and compact overlay. The real screenshot test also verifies that the policy selects DESCEND_DUNGEON.
- Current CI commits use `[no-apk]`: both latest push and PR workflows skipped assembleDebug and release publication. No APK was generated or published for current source commit.
- The last published release is `ci-build-547-1`, built from older source commit `503a20b0e6c8575b9982864c93663d204fad51d2`; it does not contain the current recognition/overlay changes.
- Do not start work from older feature/fix branches or switch branches without user request. Continue from the current head and re-check it before every write.
- PR #9 / `feature/minimap-navigation-reliability` is the predecessor/base layer of PR #10; preserve it as history.
- Other old branches, commits and releases are historical snapshots. Do not delete, rewrite, cherry-pick from or treat them as current without a specific reason and user approval.
- The repository default branch is still `work/android-capture-input-spike`; do not change repository settings.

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
