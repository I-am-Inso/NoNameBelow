## 2026-12-17 — structural door matching under localized illumination (CI pending)

- **Current HEAD before this documentation checkpoint:** `e9c8074715028a725657e85615748f1233c68351` on `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT.
- **Root evidence:** CI #1037 on `cf80f4c` failed 3/218 Android unit tests: ordinary doors under localized warm spotlights, a key-required door under strong warm light, and normal key-symbol recognition. Failure details show empty detections. Kotlin core checks passed.
- **Test coverage:** added `localizedWarmSpotlightPreservesOrdinaryDoorAndKeyLockClassification` in `645242d`; the corresponding CI runs were superseded before Android tests completed. The existing #1037 failures are the confirmed regression baseline.
- **Algorithm change:** `DoorPassageTemplate` now carries per-template sample dimensions. The locked-door template is generated at 24×36 rather than 12×18 to preserve the small key emblem. For low-global-correlation windows, the matcher compares mean-centered horizontal/vertical gradients across the template and local patches; the fallback requires whole-gradient score ≥0.82 and minimum patch score ≥0.52. Normal-light grayscale/local correlation and candidate/confirmed thresholds (0.78/0.81) are unchanged. Gradient scoring is deferred until the illumination fallback.
- **Code commits:** `8dfed808053847e68f63e4d5b50a31c589603b8f`, `61a0615e71c46659c749508d502ad20da7ab51b5`, `e0225d68f05b48964e0d16b508a0a82450f5ed7c`; current branch tree restored/verified at `e9c8074715028a725657e85615748f1233c68351`.
- **CI:** push #1045 and PR #1046 were in progress at the time of this entry; Kotlin core checks passed and Android unit tests were still running. Verify the exact latest HEAD after this documentation update.
- **APK:** intentionally skipped with `[no-apk]`; no APK/Release created.
- **Device/game:** not tested on phone or in game.
- **Limitations:** gradient thresholds and the 24×36 lock descriptor are not yet proven against the full suite or real gameplay; runtime cost remains to be measured.
- **Next:** inspect exact CI failures/results; keep the wall/open-arch/locked-door hard negatives green; verify side-door geometry; measure on-device analyzer runtime before moving to persistent attempt-ledger work.

---

