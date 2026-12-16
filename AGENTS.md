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

## Current active development line (2026-12-16)

- **One source repository:** `I-am-Inso/NoNameBelowBot`; do not create a parallel repository.
- **Active branch:** `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9. Neither PR may be merged, closed, retargeted or deleted without explicit user approval.
- **Branch head before this checkpoint:** `38c4bc36567408e19933e650af597816a442afe5`; re-read the live branch and PR head before every write.
- **Current implementation:** Kotlin Android app using MediaProjection + AccessibilityService, local frame processing, minimap/frontier navigation, semantic floor graph, door/passage detector and bounded door interaction. No MaaFramework, Python runtime, ADB runtime, Shizuku or root dependency is selected.
- **Latest automated verification:** push CI #931 and PR CI #932 PASS for `38c4bc36567408e19933e650af597816a442afe5`.
- **Latest published APK:** `ci-build-931-1`, source `38c4bc36567408e19933e650af597816a442afe5`, [direct APK](https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-931-1/app-debug.apk), SHA-256 `aaa76da858ea5ab5e315a5281fd47ed3b16a6abc5b251082033b4d72fbecbb2a`. Built after CI PASS; not installed or tested on the phone/in the game.
- **Real-device boundary:** last reported game verification covers HOME → entry menu → loading → FLOOR_MAP only. Door interaction, movement, reward collection and full dungeon completion remain unverified.
- **Current implementation slice:** recognize the three supplied treasure-reward layouts, derive current-frame Continue-button geometry, and safely confirm return to FLOOR_MAP. Reward screenshots are positive fixtures; minimap, door and world-chest screenshots are hard negatives.
- **Chest interaction boundary:** world-chest detection and two-frame semantic evidence exist, but do not tap a chest until a reliable approach/reachability condition exists. Do not assume a center tap works from arbitrary distance.
- **Universal Android target:** do not hard-code Redmi Note 10 Pro dimensions or density. Use captured-frame dimensions and normalized coordinates; Redmi Note 10 Pro is the first physical test device, not the only supported target.
- **Architecture decision:** `docs/adr/ADR-010-native-android-product-architecture.md` and `docs/superpowers/specs/2026-12-16-native-android-product-direction-design.md`. Implementation plan: `docs/superpowers/plans/2026-12-16-treasure-reward-recognition.md`.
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
