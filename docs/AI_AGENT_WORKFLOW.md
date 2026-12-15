# AI Agent Workflow — No Name Below Bot

Этот документ содержит полную постоянную инструкцию для ИИ-агентов, работающих с репозиторием. Краткие обязательные правила находятся в корневом `AGENTS.md`; актуальное состояние, решения и следующий шаг — в `docs/PROJECT_ROADMAP.md`.

## 1. Обязательное восстановление контекста

В начале каждой новой задачи, до изменений:

1. Прочитай полностью `AGENTS.md`, этот документ и `docs/PROJECT_ROADMAP.md`.
2. Открой связанные с задачей спецификации, планы и ADR, на которые ссылаются эти документы.
3. Проверь GitHub: текущую рабочую ветку, открытые PR и их base/head, последние коммиты, статусы CI, последние Releases и APK.
4. Изучи относящиеся к задаче исходники, тесты и историю изменений. Найди существующую реализацию до создания новой.
5. Сверь документы с фактическим кодом и последним состоянием CI. При конфликте не угадывай: установи актуальное состояние и исправь документацию.

Не полагайся только на историю чата. Не проси пользователя повторять сведения, уже сохранённые в репозитории или доступные в предыдущих сообщениях.

## 2. Главная цель

Создать действительно работающего автономного Android-бота для No Name Below: вход в подземелье, исследование доступных комнат, перемещение, ожидание/обработка боя, сбор сундуков, переходы между этажами, безопасное отступление и повторный забег согласно политике.

Приоритет — довести до проверяемого игрового результата, а не бесконечно наращивать архитектуру, диагностику или документацию. Каждый технический шаг должен приближать к реальному прохождению или устранять конкретное препятствие.

## 3. Технические и безопасностные ограничения

- Android/Kotlin; продукт — универсальное приложение для Android-телефонов разных производителей и моделей, разрешений, плотностей, соотношений сторон и версий Android. Ни одна конкретная модель или физическое разрешение не является целевой либо обязательной конфигурацией; package ID `com.nonamebelow.bot`.
- Захват экрана через Android MediaProjection с согласием пользователя; касания через AccessibilityService. Root не нужен и не планируется.
- Обработка кадров и принятие решений — локально на телефоне.
- Не отправлять игровые кадры/данные во внешние сервисы и не использовать платные облачные модели без отдельного явного разрешения.
- Не добавлять обход античита, скрытие автоматизации или вмешательство в сетевой протокол.
- Неизвестное состояние, низкая уверенность, устаревший кадр, неудачная проверка результата или отсутствие прогресса должны приводить к безопасному ожиданию/паузе, а не к угадывающим действиям.
- Аварийная остановка должна оставаться приоритетной и прекращать захват/ввод.

## 4. Как выполнять работу

1. Сначала сформулируй конкретную проблему/цель и критерий, по которому будет понятно, что она решена.
2. Найди первопричину на основании кода, логов, кадров, тестов и истории. Не маскируй симптом случайными таймаутами, координатами или эвристиками.
3. Проверь, нельзя ли расширить существующий компонент вместо создания параллельной реализации.
4. Разделяй обязательное, полезное дополнительное и экспериментальное. Не добавляй абстракции, зависимости и функции «на будущее» без реальной необходимости.
5. Делай минимальное целостное изменение, которое закрывает причину и не ломает соседние сценарии.
6. Добавляй тесты на значимое поведение и регрессии. Предпочитай один интегрированный осмысленный набор проверок множеству дублирующих микро-тестов.
7. Перед завершением проверь diff, компиляцию, тесты и сборку. Если проверка недоступна — прямо укажи это, не заявляй успех.
8. Если изменение влияет на поведение игры, организуй проверку на реальном телефоне. Не выдавай успешный CI за подтверждение работы в игре.

## 5. Повторное использование стороннего кода

Можно изучать и переиспользовать подходы или код из других проектов, если это реально сокращает путь к надёжному результату. До копирования проверь:

- лицензию и разрешённые способы использования;
- язык, платформу, версии и совместимость;
- зависимости, размер, производительность и поддержку;
- соответствие локальной обработке и безопасной модели управления;
- необходимость сохранить copyright/license notice и указать источник.

Если лицензия отсутствует, неясна или несовместима — не копируй код. Можно перенести общую идею и реализовать её самостоятельно. Записывай существенное заимствование и атрибуцию в документации. Не добавляй зависимость только ради небольшой функции, которую проще поддержать самостоятельно.

## 6. GitHub и ветки

## Current active development line (2026-12-14)

- **One source repository:** `I-am-Inso/NoNameBelowBot`; do not create parallel repos.
- **Only active work branch:** `fix/dungeon-entry-loading-and-overlay-safety`.
- **Current branch head:** read the live PR #10 head / branch ref before each write. **Latest app-code commit:** `394b478569ae29ba89b2c0927a95f85dc5729e0b` (typed detector-backed obstruction evidence for FULL_CLEAR). **Latest integration-test commit:** `0f30c4a5c3c269d075c8f830dceba3e8c20fcb7f` (incremental map-revision lifecycle regression).
- **PR #9:** OPEN/DRAFT; navigation reliability scope, head `feature/minimap-navigation-reliability`, base `feature/navigation-rework-diagnostics`.
- **PR #10:** OPEN/DRAFT; dungeon entry and autonomous floor-engine scope, based on PR #9's `feature/minimap-navigation-reliability`. These are distinct, intentionally stacked scopes in the same repository. Keep both separate; do not merge, close, retarget or delete either without explicit user approval.
- **Current CI:** push run [#49478501102](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49478501102) and PR run [#49478507487](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49478507487) both **PASS** for exact test commit `0f30c4a5c3c269d075c8f830dceba3e8c20fcb7f`: Kotlin core checks and full Android unit-test suite. APK build/publication was intentionally skipped via `[no-apk]`.
- **Latest published release:** [`ci-build-715-1`](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-715-1), source `2ef49206ba64dfbfc35762a383ae5c8b0099c8be`, asset [`app-debug.apk`](https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-715-1/app-debug.apk), size 33,384,028 bytes, SHA-256 `8f2d89a9973905f8dd936978b0df8c7480ccb8393472f79d6ae7b280b0de6439`. This APK predates the evidence-gating changes and is not a test build for them.
- **Default branch warning:** repository default remains `work/android-capture-input-spike`, an older spike. It is not the current work line. Always specify `fix/dungeon-entry-loading-and-overlay-safety` explicitly in GitHub reads/writes. Do not change repository settings without explicit approval.
- **Hybrid local OCR (stage C):** implemented in the existing `LocalFloorHudOcrReader` using Tesseract4Android 4.9.0 / Tesseract 5.5.1 and the pinned Apache-2.0 Russian `tessdata_fast` model. One reusable sequential native instance serves floor-HUD and entry-button ROIs; OCR runs off the main thread and locally. It never supplies tap coordinates or independently authorizes descent.
- **Entry-menu safeguards:** open/locked state uses panel, action and back-button templates with a consistent frame transform. The title is contextual; three strong anchors may confirm the menu without it, while partial geometry needs fresh OCR evidence. Locked menus never expose a descend target. The matcher refines coarse offsets in quarter-pixel steps to avoid tall-frame pixel-rounding errors.
- Three original 1220×2712 JPEG references are committed in `docs/assets/reference/` and indexed in the README, roadmap, spec, plan and ADR-006. The Gradle task generates compact runtime templates from these originals; full JPEGs stay out of APK assets.
- **APK download:** https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-655-1/app-debug.apk
- **Device/game evidence (2026-12-15):** HOME → open dungeon-entry menu → loading → DUNGEON_ENTRY → FLOOR_MAP was confirmed on the installed CI APK; the open menu used structural panel/action/Back matching and the matcher-derived descend tap. This does not validate the locked variant, HUD OCR, movement or full run. Re-check the active branch head before every write.



- GitHub — основной источник кода, истории версий, CI, APK и проектной памяти.
- Работай в актуальной целевой feature-ветке или отдельной ветке задачи; перед записью убедись, что ветка и её head не изменились.
- Не перезаписывай чужие/пользовательские изменения и не делай force-push без отдельного разрешения.
- Существенные изменения оформляй отдельными понятными коммитами и PR.
- Не сливай и не закрывай PR, не меняй его base и не удаляй ветки без явного разрешения пользователя.
- Не публикуй APK, пока CI не прошёл для точного коммита, из которого он собран.
- В отчёте давай прямую ссылку на APK/Release и SHA-256, если APK создан. Не давай ссылку на промежуточный артефакт, требующий недоступной авторизации, если доступна прямая ссылка GitHub Release.

## 7. Проверка и формулировки статуса

Всегда различай:

- **Реализовано в коде** — код написан, но это ещё не подтверждение корректной работы.
- **Unit/CI PASS** — конкретные автоматические проверки прошли.
- **APK собран** — сборка создана из указанного коммита.
- **Проверено на устройстве** — действие реально проверено на телефоне.
- **Проверено в игре** — игровой сценарий реально выполнен и наблюдался.

Не называй функцию готовой, если критерии приёмки не проверены. Не скрывай известные ограничения и не подменяй реальную проверку синтетическими тестами.

## 8. Обязательное обновление проектной памяти

После каждого существенного изменения обнови `docs/PROJECT_ROADMAP.md` в той же ветке/PR. Запиши:

- дату и краткое описание изменения;
- затронутые модули/файлы и причину изменения;
- ветку, commit SHA, PR, CI run и build/release, если они есть;
- результаты тестов и сборки;
- результат проверки на телефоне/в игре или явное «не проверено»;
- ограничения, риски и один следующий конкретный шаг.

Обновляй статус этапа только после выполнения его критериев приёмки. Важные архитектурные решения фиксируй отдельными датированными ADR в `docs/adr/` и связывай с roadmap. Не удаляй историю устаревших решений — помечай их заменёнными.

Не превращай roadmap в копию исходников или подробного плана реализации. Подробные спецификации и планы оставляй в соответствующих файлах, а roadmap используй как индекс и достоверную сводку состояния.

## 9. Инструменты и документация

- GitHub: источник истины для репозитория, веток, PR, CI, релизов и файлов.
- Superpowers: применяй подходящие навыки для проектирования, диагностики, планирования, реализации и проверки; не запускай формальные процессы ради процесса, если задача — маленькое очевидное изменение.
- Context7: используй для актуальной документации библиотек, SDK, API, CLI и облачных сервисов, когда пишешь код или проверяешь их текущие возможности. Не вызывай ради общих понятий или простого редактирования существующих документов.
- Data: используй только для реальных задач анализа данных, метрик, таблиц, отчётов и дашбордов. Не используй для обычной разработки, редактирования текста или GitHub-операций.
- Не вызывай инструмент только потому, что пользователь упомянул его тегом; сначала определи, помогает ли он конкретной задаче.

## 10. Предпочтительный формат результата

Пользователь работает на Windows и предпочитает:

- готовые полные файлы/решения вместо фрагментов и инструкций «вставьте этот патч»;
- PowerShell/Windows-инструкции, а не Bash;
- прямые проверенные ссылки на скачивание;
- короткий список конкретных шагов проверки;
- заранее обозначенные риски и различие между обязательным и необязательным;
- отсутствие повторных запросов уже предоставленных логов/скриншотов/сведений.

В финальном отчёте кратко укажи: что изменено, где это находится, commit/PR, что именно прошло проверку, что осталось непроверенным, известные ограничения и следующий шаг. Не заявляй, что бот проходит игру, пока это не подтверждено реальным игровым тестом.
