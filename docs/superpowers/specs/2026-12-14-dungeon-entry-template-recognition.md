# Dungeon-entry recognition from three screenshots

Date: 2026-12-14
Status: Implemented in code; CI pending; device verification pending

## Samples and stable/variable regions

The private Library folder `Бот для игры No Name Below` contains:
- `Вход в подземелье.jpg` — open dungeon.
- `Вход в подземелье 2.jpg` — another open dungeon.
- `Вход в подземелье 3 (закрыто).jpg` — locked dungeon.

All are 691×1536. Dungeon title, description, background and monster/boss portraits vary. The encounter-panel header/layout and bottom buttons remain in stable normalized positions. The locked sample dims the encounter panel and replaces the descend label with “ЗАКРЫТО”.

## Design

- A Kotlin-only matcher compares 64×8 grayscale templates using normalized cross-correlation.
- The template bank includes two open examples and one locked example for the panel header and descend button, plus all three back-button examples.
- Each region is checked in a small normalized offset window. The title and absence of minimap remain contextual anchors.
- Gold-pixel ratios are no longer the sole evidence for the descend/back controls.
- Open menu maps to `DUNGEON_ENTRY_MENU` and alone exposes `DESCEND_DUNGEON`.
- Locked menu maps to `DUNGEON_ENTRY_LOCKED`, exposes no targets and policy waits.
- Similarity scores are not probabilities. Only compact feature samples are stored; full screenshots are not copied to the repository.

No OpenCV, OCR, ML model, cloud service or new dependency is added. All processing remains local.

## Evidence

The second open screenshot's back-button warm-gold ratio is about 2.04%, below the former 2.5% gate. The locked screenshot's back-button ratio is about 0.72%. The two open descend templates correlate at about 0.999; the open and locked descend templates correlate at about 0.24. The panel header template also distinguishes the open and dimmed locked layouts.

## Acceptance

1. Both open examples classify as an open entry menu and expose only the normalized descend target.
2. The locked example is recognized as locked and can never expose a descend tap.
3. Gold rectangles without matching templates are rejected.
4. Existing HOME/loading/combat/floor-map tests remain green.
5. CI passes for the exact commit; APK is not generated in this phase.
6. Device/game verification remains separate.
