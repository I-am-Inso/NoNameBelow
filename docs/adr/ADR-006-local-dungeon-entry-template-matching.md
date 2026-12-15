# ADR-006: Build-time templates from high-resolution dungeon-entry references

- Date: 2026-12-14
- Status: Accepted

## Context

The dungeon-entry menu has variable dungeon names, descriptions, backgrounds, monster portraits and boss portraits. The project has three canonical original screenshots in `docs/assets/reference/`, all verified JPEGs at 1220×2712 and preserved without editing:

- `Вход в подземелье.jpg` — 1,944,753 bytes; open «ВХОД В СКЛЕП — СТУПЕНЬ 2».
- `Вход в подземелье 2.jpg` — 2,183,918 bytes; open «КРЫСИНЫЕ ТУННЕЛИ — СТУПЕНЬ 1».
- `Вход в подземелье 3 (закрыто).jpg` — 1,679,184 bytes; locked «ЗАТОПЛЕННЫЕ КАТАКОМБЫ».

The locked example displays «ЗАКРЫТО» instead of «СПУСТИТЬСЯ» while retaining «НАЗАД».

The runtime previously used a manually embedded compact feature bank derived from earlier 691×1536 samples. That created a drift risk: the documented high-resolution originals could change without updating the actual runtime templates.

## Decision

Generate the compact runtime feature bank from the three canonical high-resolution screenshots during the Gradle build:

- JDK ImageIO reads the source JPEGs and validates their dimensions.
- The task samples the stable normalized panel-header, action-button and back-button regions into 64×8 grayscale arrays.
- Two open samples, one locked sample and all three back-button samples are emitted as generated Kotlin source under `app/build/generated/`.
- Android compilation depends on the generator task.
- Full-resolution reference JPEGs remain in documentation/build inputs and are not packaged into the APK.

Runtime continues to use local normalized-correlation matching against the current captured frame. It does not assume the phone has the reference image's physical resolution. Similarity is not a calibrated probability.

## Safety consequences

- Open menus may expose `DESCEND_DUNGEON` only after the open panel and open action templates match.
- A locked menu exposes no actionable descend target and must wait.
- Variable title/background/portrait pixels are not required identity features.
- Partial or ambiguous matches fail safe.
- No cloud model, external frame transfer, OpenCV dependency or runtime image database is added.

## Validation still required

Automated regression tests and CI must pass for the exact commit. The open and locked states must then be verified on a physical phone and in the game. CI does not establish device/game correctness.


## Current validation status (2026-12-14)

The three original JPEG references are committed and documented. The Gradle build-time template generator is implemented in app-code commit `0132cada`; its test fixture compile error was corrected in `084e017c`. Push CI #603 and PR CI #604 both PASS for Kotlin core checks and Android unit tests. APK build/release were intentionally skipped due to `[no-apk]`; no APK from this implementation exists yet. Open/locked behavior has not been verified on a physical device or in-game. The design and test status must not be mistaken for runtime validation.

Next: create a normal CI build commit (without `[no-apk]`), wait for build PASS, then test two open menus and the locked menu on the real device.


## 2026-12-15 — First real-game validation

The current template matcher and entry-screen transition were verified on the user's device using release `ci-build-655-1`. The open menu matched the panel, descend-action and Back templates with agreeing transforms on two observations; the game then accepted the matcher-derived descend tap and the engine confirmed FLOOR_MAP after loading. The successful path used structural matching (`entry-menu=open`), not OCR. The locked-menu fail-closed behavior remains supported by unit tests and has not yet been independently exercised in this live run. This validation supersedes the previous statement that all device/game validation was pending, but it does not establish cross-device generality or full dungeon completion.
