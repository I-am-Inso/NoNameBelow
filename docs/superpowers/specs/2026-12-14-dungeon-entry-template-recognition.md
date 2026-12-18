# Dungeon-entry recognition and high-resolution reference assets

Date: 2026-12-14
Status: Three 1220×2712 references verified; build-time generator implemented; app-code commit 084e017c passed Kotlin core checks and Android unit tests in push CI #603 and PR CI #604. APK build was intentionally skipped due to [no-apk]; physical-device/game verification pending.

## Canonical source images

The canonical reference set is stored in `docs/assets/reference/`:

- `Вход в подземелье.jpg` — open menu, «ВХОД В СКЛЕП — СТУПЕНЬ 2» (1,944,753 bytes).
- `Вход в подземелье 2.jpg` — open menu, «КРЫСИНЫЕ ТУННЕЛИ — СТУПЕНЬ 1» (2,183,918 bytes).
- `Вход в подземелье 3 (закрыто).jpg` — locked menu, «ЗАТОПЛЕННЫЕ КАТАКОМБЫ» (1,679,184 bytes).

All three files were read from the active GitHub branch and visually inspected. Their JPEG dimensions were independently parsed as 1220×2712. Do not resize, crop, recompress, annotate or replace these canonical originals.

## Visual invariants and variations

Variable regions: dungeon name, stage number, description, background art, monster portraits and boss portrait. These must not be used as required identity anchors.

Stable regions: encounter-panel header/layout, lower action-button region and «НАЗАД» button. The first two screenshots expose «СПУСТИТЬСЯ». The third is locked: its action region says «ЗАКРЫТО» and must never expose a descend target; «НАЗАД» remains available.

## Build-time template generation

`app/build.gradle.kts` defines `generateDungeonEntryTemplates`. It reads the three high-resolution JPEGs with JDK ImageIO, checks that each is 1220×2712, and samples normalized ROIs into 64×8 grayscale feature arrays:

- panel header: two open templates and one locked template;
- action button: two open descend templates and one locked/closed template;
- back button: all three examples.

The task generates `DungeonEntryTemplateBank.kt` under `app/build/generated/source/dungeonEntryTemplates/main/`; Android compilation depends on this task. The old manually embedded feature bank is removed. The full-resolution JPEGs remain documentation/build inputs and are not packaged into APK assets.

Runtime matching remains Kotlin-only, local and dependency-free. It compares the compact generated templates against normalized regions in the current `ScreenFrame`, so it works with captured frame dimensions rather than assuming the reference image dimensions are the phone's display dimensions. Correlation scores are similarity measures, not probabilities.

## State and safety contract

- Two open examples classify as `DUNGEON_ENTRY_MENU` and expose only `DESCEND_DUNGEON`.
- The locked example classifies as `DUNGEON_ENTRY_MENU_CLOSED` / `DUNGEON_ENTRY_LOCKED`, exposes no descend target and results in WAIT.
- The «НАЗАД» template is checked independently from the changing dungeon art.
- Partial or ambiguous matches remain UNKNOWN; they must not authorize a tap.

No OpenCV, OCR, cloud service, external frame transfer or new runtime dependency is introduced.

## Acceptance

1. The build generator reads all three exact files and rejects missing, unreadable or incorrectly sized inputs.
2. Generated bank contains 2 open panel, 1 locked panel, 2 open descend, 1 locked action and 3 back-button templates; each is 512 bytes.
3. Existing open, locked, gold-only false-positive, HOME, loading, combat and floor-map regression tests pass.
4. Push and PR CI pass for the exact source commit; any APK must be built from that tested commit.
5. Open/locked behavior is then checked on a physical Android device and in the game. CI alone is not device/game verification.


## Live-capture degraded-anchor recovery — 2026-12-18

The strict open-menu matcher remains preferred. A bounded recovery is permitted only when title evidence is confirmed, panel score is at least 0.75, Back score at least 0.90, descend score at least 0.70, all three anchors share an aligned scale/translation, and open panel/action scores exceed their locked counterparts by at least 0.30/0.18. This path also requires confirmed title evidence; the strict path remains preferred. The locked-menu classifier runs first and cannot be upgraded by this path. Missing any required anchor remains UNKNOWN with no action target. Degraded recognition emits 0.93 confidence rather than the normal 0.96.


## Live-capture regression correction — 2026-12-18

- The production capture scored open panel 0.788, descend 0.808 and Back 0.926; the locked counterparts scored 0.231 and 0.514. The former 0.82 panel floor rejected this clearly open, aligned menu.
- The degraded path now uses panel >= 0.75 plus the independent open-vs-locked margins, confirmed title, descend and Back floors, and shared geometry. Locked-menu recognition remains first and authoritative.
- Regression test uses a degraded open-panel score of approximately 0.7585 while retaining aligned action/Back anchors; the no-Back negative remains fail-closed.
- Implementation commit `b857260d6d927807fe4a086e21fbbfaf8e91c91a`; exact-head PR CI #1239 PASS. APK and phone/game verification are separate and were not performed for this app-code commit.
