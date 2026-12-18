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
- [x] Run Kotlin core checks for app-code commit 084e017c (PASS in push #603 and PR #604).
- [x] Fix Android unit-test compile failure in CombatScreenAnalyzerTest by indexing lockedPanel[0] and lockedDescend[0]; production matcher logic unchanged.
- [x] Run Android unit tests for 084e017c (PASS in push #603 and PR #604).
- [ ] Trigger a normal push CI build from the verified source (the 084e017c commit intentionally used [no-apk], so assembleDebug was skipped).
- [ ] After build CI PASS, install the APK and verify both open menus and the locked menu on a real phone/game screen.
- [ ] Install the APK and verify both open menus and the locked menu on a real phone/game screen.

Acceptance: both open examples expose only the descend target; the locked example exposes no descend target and waits. Background, title, description and monster portraits may vary without changing the state. Unknown or low-confidence frames remain fail-safe.

No cloud inference, image upload, OpenCV dependency or fixed phone-resolution assumption is introduced.

## Live-capture degraded-anchor recovery checkpoint — 2026-12-18

- RED evidence: commit `8dfde31e5fb5be2a61d2ff70e8346258cf4223cc`, CI #1195/#1196; the new test failed with the expected menu-ambiguous assertion while the remaining 240/241 Android tests passed. Exact observed scores: title 0.0726, panel 0.9865, descend 0.7603, Back 1.0.
- Root cause: the descend score floor of 0.90 rejected a partially degraded button despite three aligned anchors and confirmed title evidence.
- GREEN implementation: add a separate degraded-open path with panel >=0.82, descend >=0.70, Back >=0.90, confirmed title, shared transform, and open-vs-locked template comparison. Locked recognition runs first. Emit confidence 0.93 for this path.
- Negative guard: if Back anchor is missing, recognition stays uncertain and policy waits; no DESCEND_DUNGEON target.
- Exact-head CI pending. No APK/device/game verification.


## Live-capture regression correction — 2026-12-18

- [x] Add a regression with a degraded open panel (~0.7585) while action and Back anchors remain strong and aligned; verify it fails UNKNOWN before the fix.
- [x] Preserve the locked-menu-first guard and missing-Back negative.
- [x] Add a degraded-open gate requiring title, panel >= 0.75, descend >= 0.70, Back >= 0.90, common transform, and open-over-locked score margins >= 0.30/0.18.
- [x] Exact-head PR CI #1239 on `b857260d6d927807fe4a086e21fbbfaf8e91c91a`: Kotlin Core Checks and Android Unit Tests PASS.
- [ ] Physical-device/game verification: pending; no APK was built for the app-code commit.
