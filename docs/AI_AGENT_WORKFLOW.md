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

## Current active development line (2026-12-15)

- **One source repository:** `I-am-Inso/NoNameBelowBot`; no parallel repositories.
- **Only active work branch:** `fix/dungeon-entry-loading-and-overlay-safety`. GitHub default remains the obsolete `work/android-capture-input-spike`; never use it implicitly.
- **Baseline head before this documentation/build-validation commit:** `122b380f290a11c2bd7a1b12d0a5f4e6ef384593`. Re-read the live PR #10 head before every write.
- **Latest application-code commit:** `c00e3db93ba6d9de908453ad1a0d0283bd06047d` (one-tap local JSONL log export). **Latest test-fix commit:** `0b7e58060313314cce89207f1a7e52bf451b8b56`. Later commits through the baseline are documentation-only.
- **PR #9:** OPEN/DRAFT; navigation reliability predecessor; head `41c9bc303c936b9b7a8e499d442551e40b95492d`, base `8472a93e1f712a6a4eb5f5d226fd930d11634df7`.
- **PR #10:** OPEN/DRAFT; autonomous floor engine and dungeon-entry controls; head is the active branch baseline above, base is PR #9 head `41c9bc303c936b9b7a8e499d442551e40b95492d`. Preserve the two-PR stack; do not merge, close or retarget without explicit user approval.
- **CI for baseline head:** push [#757](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49492201905) and PR [#758](https://github.com/I-am-Inso/NoNameBelowBot/actions/runs/49492212067) PASS on exact SHA `122b380f290a11c2bd7a1b12d0a5f4e6ef384593` (Kotlin core checks + full Android unit tests). Both skipped APK packaging because the commit contained `[no-apk]`.
- **Latest release before current build-validation task:** [`ci-build-715-1`](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-715-1), source `2ef49206ba64dfbfc35762a383ae5c8b0099c8be`, APK [direct download](https://github.com/I-am-Inso/NoNameBelowBot/releases/download/ci-build-715-1/app-debug.apk), 33,384,028 bytes, SHA-256 `8f2d89a9973905f8dd936978b0df8c7480ccb8393472f79d6ae7b280b0de6439`. It predates the latest floor-evidence/typed-obstruction/diagnostics-export source and is not a validation APK for it.
- **Last game-verified APK:** [`ci-build-655-1`](https://github.com/I-am-Inso/NoNameBelowBot/releases/tag/ci-build-655-1), source `cb9d8820c8eac010427f79960b9b5f4a37b3ea74`, SHA-256 `ddcf768549b52b75b0996015630cdd2a9045a9dfc515f1c442d829be7e6e0521`; it verified entry through FLOOR_MAP only.
- **Hybrid exploration:** keep the current minimap geometry/planner as the only navigation layer and the semantic graph as the floor objective layer. Main game-field taps explore short frontiers; minimap taps are allowed only inside currently revealed, confirmed WALKABLE routes.
- **FULL_CLEAR:** not 100% map coverage. Only a typed two-frame detector proof may resolve a BLOCKED FRONTIER. Failed movement/timeouts/no-progress are not obstruction proof; blocked room/chest/stairs and uncertain required work remain unresolved.
- **Local OCR:** pinned Russian Tesseract model runs on-device; OCR corroborates labels/counters but never creates tap coordinates or independently authorizes descent.
- **Remaining recognition gap:** live recognizer does not produce room/passage/door/chest/stairs observations and does not confirm frontier exhaustion. No representative positive/hard-negative fixtures are committed. The existing arched-door media are candidates only; the user plans to provide a proper closed-door reference. Do not fabricate detector fixtures.
- **Next validation:** generate a debug APK from the current green source tree; supervise one bounded frontier move through the full 15-second postcondition window, inspect HUD floor identity initialization, and exercise the `Лог` export/share button. A successful movement test is not a full-floor pass.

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
