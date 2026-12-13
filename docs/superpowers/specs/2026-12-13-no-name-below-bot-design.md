# No Name Below Bot — Design Specification

**Version:** 1.1  
**Date:** 2026-12-13  
**Status:** Approved by user; implementation planning  
**Target:** Android application for the online mode of No Name Below

## 1. Product goal

Build a standalone Android application that automates repeatable dungeon runs through the game's visible UI. It must run on-device without a permanently connected PC. The first test device is Redmi Note 10 Pro (8 GB RAM), but the architecture must adapt to other Android devices, screen sizes, densities, aspect ratios, refresh rates, and performance levels.

## 2. Explicit extensibility requirement

The initial feature set is not a permanent ceiling. Future functionality may be added, removed, replaced, or configured without rewriting the core game loop. Therefore:

- Keep game-state recognition, navigation, combat observation, chest handling, retreat policy, run policy, inventory, and UI separate behind narrow interfaces.
- Use versioned configuration with safe defaults; avoid scattering thresholds and coordinates through code.
- Use capability/feature flags so experimental features can be enabled independently and rolled back.
- Keep game-specific recognition rules separate from Android capture/input adapters.
- Persist settings and run data with schema-versioned migrations.
- Keep unknown future states fail-safe: pause or request user confirmation rather than guess.
- Do not prematurely build a generic plugin marketplace or complex scripting engine; extensibility should come from modular boundaries and versioned configuration first.

## 3. First-version scope

The bot shall:
1. Recognize the home screen and enter the dungeon.
2. Capture and classify game screens.
3. Open and analyze the minimap; support taps on both the minimap and main playfield.
4. Explore floors using a locally maintained map of discovered rooms, corridors, frontiers, dead ends, and blocked passages.
5. Detect combat and wait for the game's own automatic battle system; recognize victory, defeat, and unknown outcomes.
6. Detect chests, approach them, handle the reward/continue dialog, and verify return to the map.
7. Find the floor exit, activate descent, and choose an available route node marked with crossed swords.
8. Detect a collapsed minimap and reopen it via its icon.
9. Retreat based on a combination of configured conditions.
10. Automatically choose between “Run again” and “Return to shelter” after a run.
11. Record actions, state transitions, errors, and run summaries.

Normal loot after combat is collected by the game; no separate pickup routine is required initially.

## 4. Out of scope for v1

- Skill/talent allocation or build changes.
- Replacing the game's automatic combat behavior.
- Automatic sale or unconditional salvage of items.
- Destructive inventory actions without a preview/dry-run and explicit safety rules.
- Anti-cheat bypass, automation concealment, or network-protocol manipulation.

## 5. Architecture and technology

Native Android application in Kotlin. Android MediaProjection captures the screen with the required user consent and foreground-service lifecycle. OpenCV is the initial candidate for visual analysis; OCR is limited to text where it adds value (for example, key-required messages). AccessibilityService `dispatchGesture()` is the first input adapter to validate on the actual game/device; compatibility is not assumed until tested. Avoid root unless a later, documented technical blocker proves it necessary.

Logical modules:
- `ScreenCapture`: lifecycle-safe screen capture.
- `ScreenRecognizer`: game state and UI element recognition.
- `MapAnalyzer`: minimap and floor-map interpretation.
- `NavigationEngine`: frontier exploration and target selection.
- `InputController`: normalized taps/gestures through a replaceable adapter.
- `BattleMonitor`: battle start/end and outcome classification.
- `ChestHandler`: chest approach and reward dialog handling.
- `FloorTransitionHandler`: descent and route selection.
- `RetreatManager`: multi-factor retreat policy.
- `RunManager`: next-run choice.
- `InventoryManager`: future item classification and safe operations.
- `Watchdog`: stalls, timeouts, and repeated-action prevention.
- `EventLogger`: structured local diagnostics.
- `SettingsRepository`: versioned settings and migrations.

Core interaction loop: capture → recognize → decide → guard/precondition check → act → verify postcondition. No important action is considered successful merely because an input event was dispatched.

## 6. Game-state model

Initial states: `HOME`, `DUNGEON_ENTRY`, `FLOOR_MAP`, `MINIMAP_CLOSED`, `MOVING`, `COMBAT`, `COMBAT_RESULT`, `CHEST_APPROACH`, `CHEST_REWARD`, `FLOOR_EXIT`, `ROUTE_SELECTION`, `RETREAT_CONFIRMATION`, `RUN_RESULT`, `ERROR_RECOVERY`, `PAUSED`.

State transitions require visual evidence. Unknown or low-confidence states must pause safely rather than issue speculative actions.

## 7. Navigation

Maintain a per-floor internal map containing discovered rooms/areas, corridors, explored regions, frontiers, dead ends, blocked passages, chests, and the exit. Use frontier exploration to select useful unexplored boundaries. If a key-required message appears, mark that passage blocked and stop retrying it. If movement produces no position/map progress, cancel the target, try an alternate route, and eventually report a stall.

## 8. Combat and chests

Combat is observed, not controlled: detect the combat UI, wait for the game, classify the result, and resume only after confirming the map is restored. Whether movement is possible during combat remains unverified.

For chests: detect → approach → wait for interaction/reward UI → press the appropriate continue/open control → verify return to map. Never loop indefinitely on an unconfirmed action.

## 9. Floor transition

Approach the descent point, wait for the descent control, activate it, classify route nodes, prefer an available crossed-swords node, then verify the next floor. If multiple crossed-swords nodes exist, tie-breaking remains an explicit follow-up design decision based on further observation.

## 10. Retreat and run policy

Retreat is based on a combination of target floor, health, inventory fullness, recent battle difficulty, lack of progress, run duration, and UI/system errors. Thresholds are configurable and established during tests. Retreat policy and next-run policy are separate modules.

After a run, choose between `RUN_AGAIN` and `RETURN_TO_SHELTER` based on current character/inventory state and configured farming goal. The policy must be replaceable without rewriting the game loop.

## 11. Inventory safety (later phase)

Future classification categories: equip, preserve, salvage, unknown. Never salvage unique/rare/protected/unknown items. Begin with dry-run preview and explicit confirmation. Inventory automation is a later milestone, not part of the first playable loop.

## 12. Reliability and safety

Implement an action guard, watchdog, bounded retries, per-state timeouts, emergency stop, pause on capture loss, and diagnostic frame capture on recognition failures. If confidence is insufficient, pause rather than continue. Use only ordinary visible UI interaction; do not implement anti-cheat evasion, concealment, or network manipulation. Online automation rules are not assumed to be permitted; verify applicable game rules before unattended operation.

## 13. Performance and device support

Adapt to screen geometry and device capabilities. Coordinates must be normalized or derived from detected UI elements, not hardcoded as the sole recognition mechanism. Provide economical, balanced, and performance profiles. Analyze on relevant events rather than requiring full-frame-rate processing. Test long-run memory, thermal behavior, and capture stability.

## 14. Development and validation milestones

1. Android capture/input feasibility spike.
2. UI state recognition and labeled screenshot test set.
3. Minimap parsing and navigation prototype.
4. Combat/chest/floor transition integration.
5. Retreat and repeat-run policy.
6. Inventory analysis and safe operations (separate phase).
7. Long-duration regression and device compatibility testing.

Each milestone has observable pass criteria and regression artifacts. Begin in observation-only mode, then user-confirmed actions, then limited autonomy after tests.

## 15. Known unknowns

- Accessibility gesture compatibility with the game.
- Movement during combat.
- Minimap movement range and pathfinding constraints.
- Exact behavior around closed/locked passages.
- Chest detection and interaction variations.
- Tie-breaking among multiple crossed-swords route nodes.
- Whether `Run again` is always available and when shelter is required.
- Defeat screen behavior.
- Applicable online-game automation rules.

These are test questions, not assumed facts.

## 16. Definition of v1 success

An installable APK can capture the screen with user consent, reliably recognize supported states, safely execute a supervised full dungeon run, handle combat/chests/floor transitions/retreat, select the next-run path, and provide settings, logs, and emergency stop. No destructive inventory automation is enabled in this milestone.
