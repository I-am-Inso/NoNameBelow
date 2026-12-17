## Актуальная контрольная точка — 2026-12-17 (baseline restored; candidate-first redesign required)

- **Ветка / PR:** `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, PR #9 OPEN/DRAFT. Не сливать и не закрывать.
- **Текущий HEAD:** `489885456de51f8a84c7dfa395318d4552c4fce0`; app-code restore commit `03175bdb2c137019796deab5d24f9b4991ed455c`. Код `DoorPassageAnalyzer.kt` восстановлен в точности к менее регрессивному baseline `6085b473`; сохранено исправление тестового oracle для боковых дверей.
- **CI exact HEAD:** Push #1063 (`50054640609`) и PR #1064 (`50054648895`) — FAILURE, оба 218/219. Kotlin core checks PASS; единственная ошибка — `ordinaryDoorTemplatesRemainRecognizableUnderLocalizedWarmSpotlights`: door-reference-2 under localized warm spotlight returns `detections=[]`. PR test runtime 5m18s; push 6m17s. APK steps skipped.
- **Проверка геометрии:** тест `bothSideDoorsKeepIndependentNormalizedGeometryOn691x1536Capture` теперь сравнивает с размеченными центрами исходного изображения (144,1282) и (960,1234), а не с выводом того же детектора. Этот тест проходит.
- **Отклонённые эксперименты:** Census/LBP (`c3d4bac`) — 217/219; HOG (`391aca3`) — 214/219 с ложными дверями на ключевом кадре, open-arch confusion и потерей tap point. Оба эксперимента удалены. Возвращаться к ним через простое снижение порогов нельзя.
- **Подтверждённая архитектурная причина:** генератор `app/build.gradle.kts` создаёт только положительные door/passage шаблоны. `DoorPassageAnalyzer` скользит ими по почти всему игровому полю (0.02–0.98 X, 0.15–0.80 Y), а NMS удаляет только пересекающиеся окна. Нет полноценного hard-negative класса для стен, пола, факелов, ящиков, игрока и UI. Смена признака без отрицательных примеров либо теряет дверь, либо принимает похожий участок за дверь.
- **Существующие компоненты:** `MinimapFrameAnalyzer` классифицирует только WALKABLE/UNKNOWN в миникарте и находит маркер игрока; он не строит геометрию стен/дверей основного игрового поля. Его нельзя ошибочно использовать как готовый wall/door candidate detector. `FloorSemanticGraph` уже требует две независимые кадр-сессии, но temporal confirmation не исправит неверную классификацию постоянной стены как двери.
- **Следующая архитектура:** candidate-first detector на основном игровом поле: ограниченная генерация геометрически правдоподобных дверных проёмов → discriminative classifier с positive и hard-negative примерами → отдельный key-symbol veto. При неопределённом классе/замке targetPoint отсутствует и tap запрещён.
- **Данные до следующего production изменения:** разметить все доступные скриншоты 1220×2712: ordinary doors, key-locked door, open passage, hard negatives (wall, floor, torch, crate, player, UI/minimap). Негативные окна должны быть сопоставимы по размеру/aspect ratio с положительными. После первого обучения/классификации выполнять hard-negative mining из ложных срабатываний.
- **Тестовый критерий:** проверять локализацию каждого положительного объекта в его annotation box, отсутствие закрытых дверей в negative regions, open-arch и lock exclusion, precision/recall и false positives per frame; native 1220×2712 и 691×1536. Не ограничиваться утверждением «в кадре нашлась хотя бы одна дверь».
- **APK / устройство:** APK не создавался; телефон и реальная игра не проверялись.
- **Следующий шаг:** реализовать annotation manifest и тестовый отчёт для текущих референсов; затем разработать candidate generator и classifier отдельно. Не добавлять четвёртый descriptor fallback к текущему sliding-window matcher.

---


## Актуальная контрольная точка — 2026-12-17 (HOG shape descriptor; CI pending)

- Базовый HEAD: `c3d4bac2266c4724678c1932e582652d5c7a3457`; PR #10 OPEN/DRAFT. Census experiment CI #1059 push / #1060 PR завершился FAILURE: 217/219 Android unit tests.
- Ошибка подсветки сместилась на `door-reference-0`: localized warm spotlight returned empty detections. Это показывает, что Census/LBP-подобный порядок яркости недостаточно устойчив к пространственно меняющемуся аддитивному свету в этом кадре.
- Вторая ошибка была дефектом тестового oracle: `bothSideDoorsKeepIndependentNormalizedGeometryOn691x1536Capture` сравнивал масштабированный результат с результатом того же детектора на исходном кадре, который сам мог содержать неверное совпадение. Теперь тест сравнивает с известными координатами двух дверей (144,1282) и (960,1234) из исходного 1220×2712 кадра.
- Новый shape-first fallback в `DoorPassageAnalyzer.kt`: HOG — unsigned 9-bin gradient orientation histograms, 2×3 cells, overlapping 2×2 blocks, L2-Hys normalization. Template HOG precomputed; candidate scratch arrays reused. Нормальный grayscale path и пороги 0.78/0.81 сохранены.
- Обоснование: HOG с локальной нормализацией контраста разработан для устойчивого распознавания формы при локальных изменениях освещения/контраста. В отличие от Census, он агрегирует направления границ в пространственных ячейках.
- RED: точный базовый CI #1058 показывал одну исходную регрессию (door-reference-2); Census CI #1060 — две (door-reference-0 и ошибочный oracle масштабирования). Новый exact-HEAD CI pending.
- APK не создавать; телефон и игра не проверены.
- Следующий шаг: полный CI на HOG-версии; обязательно проверить door-reference-0..4, warm-wall, open-arch, key-lock, обе боковые двери, яркую дверь и 691×1536.

---

## Актуальная контрольная точка — 2026-12-17 (Census illumination fallback; CI pending)

- Ветка: `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9. PR #9 также OPEN/DRAFT. Не сливать/закрывать/переназначать.
- Базовый HEAD: `6085b4738503440d5b46eb78b1cabb278c55f21f`. Текущая ветка проверена перед записью; точный PR #10 head совпадал с базовым SHA.
- CI #1057 (push) и #1058 (PR) завершились FAILURE: 219 tests, 1 failed. Kotlin core checks PASS; падал только `ordinaryDoorTemplatesRemainRecognizableUnderLocalizedWarmSpotlights`: door-reference-2 under a localized warm spotlight returned `detections=[]`. PR job: 6m14s; push job: 8m20s. APK steps skipped.
- Повторный анализ выявил дефект предыдущей логики: high-pass score объединялся с gradient score через max, но после этого всё равно требовалось 4/6 gradient patches. Следовательно, high-pass не мог независимо подтвердить дверь, даже если его полное структурное совпадение было сильным. Одновременно 5×5 high-pass выполнял повторные попиксельные циклы и выделял временные массивы на каждого кандидата.
- Новый подход в `DoorPassageAnalyzer.kt`: компактный 3×3 Census/LBP-style дескриптор локального порядка яркости. Шаблонные коды рассчитываются один раз; кандидат сравнивается через Hamming similarity. Для illumination fallback требуется global score ≥0.82 и не менее 4/6 локальных участков ≥0.60. Обычные пороги кандидата/подтверждения 0.78/0.81 не менялись; locked-door priority и NMS сохранены.
- Обоснование: локальный порядок интенсивностей устойчив к монотонным изменениям grayscale; Census/LBP — опубликованный способ получить такую устойчивость. Это более прямой подход к локальному световому пятну, чем добавление новых высокочастотных фильтров.
- RED: тест подсветки door-reference-2 уже стабильно падал на точном базовом HEAD. Новый exact-HEAD CI ещё не завершён; до PASS не считать проблему решённой.
- APK не создавать. Телефон и игра не проверены.
- Следующий шаг: проверить полный exact-HEAD CI, особенно door-reference-2, warm-wall, open-arch, key-lock, две боковые двери и 691×1536. Если suite зелёный — сравнить runtime с 6–8 минутами предыдущих запусков; затем подготовить отдельный план физической проверки, без APK до разрешения пользователя.

---

## Актуальная контрольная точка — 2026-12-17 (door detector: curved-light normalization + candidate NMS; CI pending)

- Рабочая ветка: `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 OPEN/DRAFT, stacked on PR #9. Не сливать, не закрывать и не переназначать.
- Базовый HEAD перед изменением: `ef296e88454a7f53d5fc9f4945f349c90e5e8c8d`; предыдущий PR CI #1056 завершился FAILURE: 217/219 Android unit tests passed.
- Точные регрессии: `ordinaryDoorTemplatesRemainRecognizableUnderLocalizedWarmSpotlights` (первый door-reference under Gaussian spotlight returned no detections) и `bothSideDoorsKeepIndependentNormalizedGeometryOn691x1536Capture` (candidate list retained a wrong-position `closed-west` match instead of the east side door).
- Root-cause analysis: the illumination fallback used only mean-centered first derivatives, which remove constant/linear light offsets but do not fully remove a curved Gaussian spotlight; a single low-scoring patch could reject an otherwise strong whole-door match. Separately, per-template candidate deduplication used independent X/Y distance thresholds before the top-8 cap, allowing vertically shifted peaks from one narrow side door to consume slots before the second spatially separate door was retained.
- Code correction in `DoorPassageAnalyzer.kt`: add a 5×5 high-pass residual correlation descriptor to suppress smooth low-frequency illumination; retain the 0.82 whole-structure floor and require at least 4 of 6 gradient patches to agree at 0.52. Candidate peaks are now deduplicated by the same bounding-box IoU threshold used by final NMS before the top-8 cap. Confidence thresholds (0.78 candidate / 0.81 confirmed) are unchanged.
- Test update: the 691×1536 geometry failure now prints the complete scaled detection list to make any remaining candidate-crowding or wrong-template issue diagnosable.
- Verification: pending exact-HEAD CI. Do not claim the correction works until the complete Android unit suite passes, including warm-wall/open-arch/key-lock hard negatives.
- APK: intentionally skipped; no APK or Release created.
- Device/game: not tested.
- Next: inspect exact-HEAD CI and full failure output; if green, measure detector runtime before physical-device validation. Do not begin attempt-ledger/camera-drift work until the detector suite is green.

---

## 2026-12-17 — door detector: illumination fallback trigger and descriptor-aware scan (CI pending)

- **Branch / PR:** `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 remains OPEN/DRAFT, stacked on PR #9. Do not merge, close or retarget.
- **App-code commit:** `9a4380bb34e3f0963ec8fbc472149544fc5b1942` — `fix: trigger door structure fallback on local mismatch [no-apk]`.
- **Failure evidence:** exact CI for prior HEAD `7ea264a` (Push #1052 / PR #1053; runs `50041603178` / `50041613587`) failed 4/219 Android unit tests: `ordinaryDoorTemplatesRemainRecognizableUnderLocalizedWarmSpotlights`, `keyRequiredDoorRemainsLockedUnderStrongWarmSpotlight`, `keySymbolProducesLockedDoorInsteadOfOrdinaryDoor`, and `localizedWarmSpotlightPreservesOrdinaryDoorAndKeyLockClassification`. Kotlin core checks passed; the four failures returned empty detections. The preceding 2×3 gradient-patch change in `ddd325f` did not resolve them.
- **Root-cause findings from code/data flow:** (1) structural fallback was entered only when whole-image grayscale correlation was below 0.78; a localized spotlight can leave the global score above that boundary while invalidating the local grayscale-patch gate, so the code returned the weak global score without trying structural matching; (2) locked-door templates use 24×36 samples, but scan stride was still derived from a fixed 12-division constant, so the denser key descriptor was searched too coarsely and could miss its alignment.
- **Change:** run gradient fallback when either global grayscale correlation is low **or** local grayscale-patch validation fails; derive X/Y scan stride from each template's actual sample width/height, including the 24×36 key-lock descriptor. Existing confidence floors (0.78/0.81 candidate/confirmed; 0.82 whole-gradient; 0.52 gradient patch) were not lowered. Existing wall/open-arch/door and spotlight regression tests remain the hard-negative/positive suite.
- **CI for app-code commit:** verify the newest exact-HEAD Push and PR runs after this documentation checkpoint; no PASS is claimed yet.
- **APK:** intentionally skipped with `[no-apk]`; do not create or publish an APK.
- **Device/game:** not tested on a physical phone or in the game. Runtime impact of descriptor-aware denser scanning remains to be measured.
- **Next:** require the complete Android unit suite to pass, inspect all hard negatives and side-door cases, then measure analyzer runtime before any device test. Do not start camera-drift/attempt-ledger work until this detector suite is green.

---

## 2026-12-17 — door detector: gradient-patch geometry correction (CI pending)

- **Branch / PR:** `fix/dungeon-entry-loading-and-overlay-safety`; PR #10 remains OPEN/DRAFT, stacked on PR #9. Do not merge, close or retarget.
- **App-code commit:** `ddd325feccf45d07e413a10ca0f58e9c26220d76` — `fix: use larger gradient patches for spotlighted doors [no-apk]`.
- **Failure evidence on previous HEAD `b4ab618`:** both Push CI #1047 and PR CI #1048 failed Android unit tests. Four detector regressions were reported: `ordinaryDoorTemplatesRemainRecognizableUnderLocalizedWarmSpotlights`, `keyRequiredDoorRemainsLockedUnderStrongWarmSpotlight`, `keySymbolProducesLockedDoorInsteadOfOrdinaryDoor`, and `localizedWarmSpotlightPreservesOrdinaryDoorAndKeyLockClassification`. Kotlin core checks passed; failure detections were empty.
- **Root-cause hypothesis tested in this change:** gradient validation divided 12×18 ordinary templates into 3×3 patches of only 4×6 samples. Central-difference gradients discard the patch border, leaving only 2×4 usable locations; requiring every tiny patch to exceed the local gradient floor is too brittle under spatially varying light.
- **Change:** retain the conservative whole-template gradient floor and all-patch requirement, but use a 2×3 grid for gradient-only validation (6×6 patches for ordinary templates). Grayscale local-correlation grid remains 3×3. No confidence thresholds were lowered.
- **CI for app-code commit:** Push #1050 (run `50041158744`) and PR #1051 (run `50041166858`) were started; Kotlin core checks passed in both, Android unit tests were still running at the time of this checkpoint. These runs may be superseded by this documentation checkpoint; verify the newest exact-HEAD runs.
- **APK:** intentionally skipped via `[no-apk]`; do not create or publish an APK.
- **Device/game:** not tested on a physical phone or in the game.
- **Next:** inspect the exact full-suite results. If spotlight cases pass but the unlit key-symbol case remains, address the separate high-resolution-template scan-stride mismatch: the current 24×36 descriptor is scanned with a stride derived from 12 divisions. Do not start attempt-ledger work until the door detector suite is green; then measure analyzer runtime before device validation.

---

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

