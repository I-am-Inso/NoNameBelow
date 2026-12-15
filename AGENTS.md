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
- **Current branch head:** read the live PR #10 head / branch ref before each write. **Latest app-code commit:** `394b478569ae29ba89b2c0927a95f85dc5729e0b` (typed detector-backed obstruction evidence for FULL_CLEAR). **Latest integration-test commit:** `0f30c4a5c3c269d075c8f830dceba3e8c20fcb7f` (incremental map-revision lifecycle regression).
- **PR #9:** OPEN/DRAFT; navigation reliability scope, head `feature/minimap-navigation-reliability`, base `feature/navigation-rework-diagnostics`.
- **PR #10:** OPEN/DRAFT; dungeon entry and autonomous floor-engine scope, based on PR #9's `feature/minimap-navigation-reliability`. These are distinct, intentionally stacked scopes in the same repository. Keep both separate; do not merge, close, retarget or delete either without explicit user approval.
- **Current CI:** push run [#49478501102](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49478501102) and PR run [#49478507487](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49478507487) both **PASS** for exact test commit `0f30c4a5c3c269d075c8f830dceba3e8c20fcb7f`: Kotlin core checks and full Android unit-test suite. APK build/publication was intentionally skipped via `[no-apk]`.
- **Latest published release:** [`ci-build-715-1`](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-715-1), source `2ef49206ba64dfbfc35762a383ae5c8b0099c8be`, asset [`app-debug.apk`](https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-715-1/app-debug.apk), size 33,384,028 bytes, SHA-256 `8f2d89a9973905f8dd936978b0df8c7480ccb8393472f79d6ae7b280b0de6439`. This APK predates the evidence-gating changes and is not a test build for them.
- **Default branch caveat:** GitHub still defaults to `work/android-capture-input-spike`, an old spike. It is not the active line. Always pass the explicit active branch/ref; never read or write project files using the default branch implicitly. Do not change repository settings without explicit user approval.
- **Hybrid local OCR (stage C):** implemented in the existing `LocalFloorHudOcrReader` using Tesseract4Android 4.9.0 / Tesseract 5.5.1 and the pinned Apache-2.0 Russian `tessdata_fast` model. One reusable sequential native instance serves floor-HUD and entry-button ROIs; OCR runs off the main thread and locally. It never supplies tap coordinates or independently authorizes descent.
- **Entry-menu safeguards:** open/locked state uses panel, action and back-button templates with a consistent frame transform. The title is contextual; three strong anchors may confirm the menu without it, while partial geometry needs fresh OCR evidence. Locked menus never expose a descend target. The matcher refines coarse offsets in quarter-pixel steps to avoid tall-frame pixel-rounding errors.
- Three canonical 1220×2712 dungeon-entry JPEGs are committed in `docs/assets/reference/`; the README, roadmap, recognition spec/plan and ADR-006 document them. The Gradle build-time generator reads them and emits compact templates; full JPEGs are not APK assets.
- Do not start work from other old branches. Re-check this branch head before every write.
- **Device evidence (2026-12-15):** the installed `ci-build-655-1` successfully recognized HOME and the open entry menu, dispatched enter/descend taps, waited through loading and confirmed FLOOR_MAP in the real game. The live successful menu path used structural panel/action/Back templates, not OCR. Locked-menu live behavior, movement, HUD OCR and full dungeon completion remain unverified.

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
