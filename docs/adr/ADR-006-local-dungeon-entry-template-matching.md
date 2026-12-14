# ADR-006: Local template matching for the dungeon-entry menu

- Date: 2026-12-14
- Status: Accepted

## Context

Three user screenshots show the same dungeon-entry UI with changing title, description, background and monster/boss portraits. Two are open and one is locked. The old gold-pixel back-button gate rejects the second open screenshot (~2.04% versus a 2.5% requirement).

## Decision

Use compact 64×8 grayscale templates and normalized cross-correlation in the existing `CombatScreenAnalyzer`. Match the encounter-panel header, descend control and back control independently. Use two open examples and one locked example. Retain title/no-minimap checks as context. Add a distinct `DUNGEON_ENTRY_LOCKED` state with no targets and a wait-only policy.

Do not add OpenCV, OCR, ML models or network services for this narrow task. Only compact feature samples are stored; full screenshots are not copied. Similarity scores are not calibrated probabilities.

## Consequences

The two open examples no longer depend on fixed gold ratios for the bottom controls. The locked example is explicitly recognized but cannot authorize a tap. Background, title and portrait variation are excluded from the stable templates. More live samples and physical-device validation are still required.
