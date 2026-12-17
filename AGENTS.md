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
