# Plan: use the three high-resolution dungeon-entry references

Canonical source files (unchanged originals, all JPEG 1220×2712):
- `Вход в подземелье.jpg` — 1,944,753 bytes; open «ВХОД В СКЛЕП — СТУПЕНЬ 2».
- `Вход в подземелье 2.jpg` — 2,183,918 bytes; open «КРЫСИНЫЕ ТУННЕЛИ — СТУПЕНЬ 1».
- `Вход в подземелье 3 (закрыто).jpg` — 1,679,184 bytes; locked «ЗАТОПЛЕННЫЕ КАТАКОМБЫ».

- [x] Locate all three canonical JPEGs in `docs/assets/reference/`.
- [x] Inspect all three images and verify JPEG dimensions 1220×2712 and file sizes.
- [x] Identify variable artwork/text and stable panel/action/back-button regions.
- [x] Add a Gradle build task that derives compact 64×8 grayscale templates directly from the high-resolution originals.
- [x] Keep full-resolution screenshots out of Android app assets/APK; compile only generated compact features.
- [x] Remove the stale manually embedded template bank and add a regression test for generated template counts and sizes.
- [x] Run Kotlin core checks for current head 0132cada (PASS in push #589 and PR #590).
- [ ] Diagnose and fix Android unit-test failure (push #589 / PR #590 for app-code commit 0132cada and docs-only push #599 / PR #600 all FAIL at this step).
- [ ] After both CI runs PASS, build the debug APK from that exact verified commit.
- [ ] Install the APK and verify both open menus and the locked menu on a real phone/game screen.

Acceptance: both open examples expose only the descend target; the locked example exposes no descend target and waits. Background, title, description and monster portraits may vary without changing the state. Unknown or low-confidence frames remain fail-safe.

No cloud inference, image upload, OpenCV dependency or fixed phone-resolution assumption is introduced.