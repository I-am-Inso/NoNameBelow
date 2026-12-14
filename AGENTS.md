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

- **One repository:** `I-am-Inso/NoNameBelowBot`. Do not create parallel repositories for this project.
- **Use this branch for all new work:** `fix/dungeon-entry-loading-and-overlay-safety`.
- **Current branch head:** read the live PR #10 head / branch ref in GitHub; documentation-only commits may advance it. **Latest app-code commit:** `0132cada8f7bcf3a748ae4f4d83a18dbb33db896` (`feat: generate dungeon templates from high-res references`).
- **PR #10:** OPEN/DRAFT; base `feature/minimap-navigation-reliability`. PR #9 is the predecessor/base navigation layer of PR #10, not a separate active project. Do not merge, close, retarget or delete either PR/branch without explicit user approval.
- **Current CI:** app-code commit `084e017c` passed push #603 and PR #604 (Kotlin core + Android unit tests). APK build/release were skipped due to `[no-apk]`; no APK exists for this implementation yet. Trigger a normal CI build from the verified source before device testing.
- **Latest published release:** `ci-build-587-1`, source `363d7fefcf0984bd9a7949dc67ba1dd25975b8dc`; it predates the current template-generator commit.
- **Default branch caveat:** GitHub still defaults to `work/android-capture-input-spike`, an old spike. It is not the active line. Always pass the explicit active branch/ref; never read or write project files using the default branch implicitly. Do not change repository settings without explicit user approval.
- Three canonical 1220×2712 dungeon-entry JPEGs are committed in `docs/assets/reference/`; the README, roadmap, recognition spec/plan and ADR-006 document them. The Gradle build-time generator reads them and emits compact templates; full JPEGs are not APK assets.
- Do not start work from other old branches. Re-check this branch head before every write.
- Physical-device/game verification of the three menu variants is still pending.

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
