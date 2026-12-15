# ADR-007: Reachable-frontier semantics for FULL_CLEAR

- Date: 2026-12-15
- Status: Accepted
- Context: The game may contain closed doors or other confirmed inaccessible passages. FULL_CLEAR is not a demand for 100% map coverage and should not be blocked forever by a route that is positively known to be inaccessible. At the same time, a blocked passage must not make an undiscovered room or an unresolved chest appear completed.
- Decision:
  - FULL_CLEAR resolves discovered required objectives when they are COMPLETED.
  - A required objective with kind FRONTIER and status BLOCKED is resolved only when it carries a typed `ConfirmedObstructionEvidence`: a detector ID, two distinct source frame IDs, observation time and nonblank reason. A free-form detail, failed movement, timeout or generic no-progress signal is never proof of an obstruction.
  - BLOCKED ROOM, CHEST, or STAIRS objectives remain unresolved.
  - UNCERTAIN, DISCOVERED, and IN_PROGRESS objectives remain unresolved until rechecked or completed.
  - A planner changing its selected frontier is not evidence of blockage or uncertainty. The abandoned frontier remains IN_PROGRESS and can be selected again.
  - FULL_CLEAR still requires evidence that all currently reachable frontiers are exhausted and stairs are confirmed reachable. Unknown territory behind a closed door is not automatically marked explored.
  - Coverage percentage is informational only and is not the FULL_CLEAR gate.
- Consequences:
  - A closed door can be recorded without preventing the bot from finishing other reachable work.
  - The bot cannot claim that the room/loot behind that door was completed.
  - Until a real door detector and a trustworthy reachable-frontier exhaustion producer exist, the live recognizer must not manufacture BLOCKED or frontier-scan-complete evidence.
- Related: [Hybrid dungeon exploration design](../superpowers/specs/2026-12-15-hybrid-dungeon-exploration-design.md), [implementation plan](../superpowers/plans/2026-12-15-hybrid-dungeon-exploration.md), [ADR-001](ADR-001-hybrid-minimap-game-field-navigation.md).
