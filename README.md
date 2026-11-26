# ComboBreaker — MTG Deck Companion

Android-приложение-помощник для игроков Magic: The Gathering.

Приложение полностью локальное: регистрация и собственный облачный сервис не нужны, все данные пользователя хранятся на устройстве (Room + DataStore).
Интернет нужен только для импорта колоды по ссылке и для первой загрузки картинок карт.

> **Статус: библиотека колод, импорт, активная колода, матчапы и режим игры.**
>
> - **Библиотека.** Работают поиск по названию, фильтр по формату, просмотр, удаление, обновление из источника и выбор активной колоды.
> - **Импорт.** Можно импортировать текстовый список (MTG Arena / MTGO / Moxfield / Archidekt) или публичную ссылку Moxfield через Commander Spellbook.
> - **Офлайн.** Колода, все её разделы и данные отдельных карт доступны без интернета.
> - **Матчапы.** Планы сайдбординга (IN/OUT) и заметки против архетипов соперников, отдельные для каждой колоды.
> - **Режим игры.** Готовый план IN / OUT / совет против выбранного соперника, только для чтения, работает без интернета.
>
> Экраны «Пул карт» и «Комбо» пока остаются заглушками с плашкой «В разработке».

## Запуск

| Что | Версия |
|---|---|
| JDK для Gradle | 21+ (toolchain демона — 25, скачивается через foojay) |
| Android SDK Platform | `android-37.0` (compileSdk/targetSdk 37), minSdk 28 |
| Gradle | 9.6.0 (wrapper) |

Путь к SDK задаётся в `local.properties` (`sdk.dir=...`), этот файл не коммитится. Ключи API и настройка внешних сервисов не нужны.

```powershell
./gradlew assembleDebug                # сборка debug APK
./gradlew installDebug                 # установка на устройство/эмулятор
./gradlew testDebugUnitTest            # JVM-тесты, включая Robolectric (Room, навигационные аргументы)
./gradlew connectedDebugAndroidTest    # инструментальные тесты (нужен эмулятор/устройство)
```

## Импорт колод

### Источники и их ограничения

| Источник | Как работает | Что передаёт | Сеть |
|---|---|---|---|
| **Текстовый список** (`TextDeckImportSource`) | Разбор вставленного текста (`DeckListTextParser`) | Все разделы: Commander, Companion, Main, Sideboard, Maybeboard, Tokens. Количество, издание (`SET` + номер), название колоды (Arena `Name …`) | нет |
| **Ссылка Moxfield** (`MoxfieldDeckImportSource`) | `GET https://api2.moxfield.com/v3/decks/all/{publicId}`; запасной путь — Commander Spellbook | Вся колода: название, формат, описание, автор, дата изменения на Moxfield, все разделы, у каждой карты — id Moxfield, Scryfall id издания, сет, номер, редкость, отделка (foil/etched) и данные карты (мана, тип, текст, цвета) | да |

Как работает ссылка Moxfield:

1. **Основной путь — Moxfield deck API v3** (`api2.moxfield.com/v3/decks/all/{publicId}`). Этим API пользуется сам сайт Moxfield. Официально он **не документирован**, поэтому DTO в `core/network/moxfield/MoxfieldApi.kt` описывают только поля, которые наблюдались в реальных ответах, и все они необязательны.
   Наблюдаемое поведение:
   - 200 — публичная колода или колода, доступная по ссылке;
   - 404 — закрытая или несуществующая колода;
   - 403 — запрос без User-Agent.

   Приложение представляется честным User-Agent `ComboBreaker-Android/<версия>` и не выдаёт себя за браузер.
   Moxfield может в любой момент изменить или ограничить этот API. Условия использования Moxfield автоматически прочитать не удалось: страницы правил отдают 403. Перед публикацией приложения их стоит проверить вручную или запросить у Moxfield разрешение на доступ к API.
2. **Запасной путь — Commander Spellbook `/card-list-from-url`.** Срабатывает, если Moxfield ответил 403, 429 или 5xx, либо прислал ответ в незнакомом формате.
   Это публичный документированный API с OpenAPI-схемой на `/schema/`. Он передаёт только командира и основную колоду (компаньон попадает в основную), без названия, формата, изданий и данных карт.
   Пользователь видит предупреждение. При обновлении такие данные заменяют только эти два раздела, а название и формат сохраняются прежними.
3. **Текстовый импорт** работает без интернета.

Ответ Moxfield раскладывается так:

| Moxfield | Приложение |
|---|---|
| `boards.commanders/companions/signatureSpells/mainboard/sideboard/maybeboard/attractions/contraptions/stickers/planes/schemes/tokens` | соответствующий `DeckBoard`; незнакомые разделы пропускаются с предупреждением и не попадают в другие разделы |
| корневой `tokens` — связанные с колодой карты (Scryfall `all_parts`): токены **и** не-токены, например Alchemy-версии карт | в раздел `TOKENS` попадают только настоящие токены: `isToken: true`, а если флага нет — layout `token`, `double_faced_token` или `emblem`. Количество 1, дубли изданий схлопываются, токены из `boards.tokens` не дублируются |
| `format` (`commander`, `paupercommander`, `duel`, …) | `DeckFormat` (незнакомый формат превращается в `OTHER`) |
| `card.id` / `scryfall_id` / `set` / `set_name` / `cn` / `rarity`, `entry.finish` | `CardPrinting` конкретной записи колоды |
| `mana_cost`, `cmc`, `type_line`, `oracle_text` (у многосторонних карт — тексты `card_faces`), `colors`, `color_identity`, `layout` | данные карты `Card` (общие для всех колод, обновляются последним источником, который их передал) |

Чего приложение **не делает**:
- не парсит HTML-страницы Moxfield;
- не запрашивает пароль Moxfield;
- не извлекает токены из браузера или WebView;
- не подменяет User-Agent под браузер.

### Формат текстового списка

```
About
Name Atraxa Superfriends        ← необязательно, название колоды (MTG Arena)

Commander
1 Atraxa, Praetors' Voice (2X2) 190

Deck                            ← также Main / Mainboard
4 Lightning Bolt
4x Counterspell
1 Sol Ring (CMM) 400 *F*        ← издание и номер сохраняются, пометки *F* отбрасываются

Sideboard                       ← также «// Sideboard:», «Sideboard (15)», префикс «SB: 2 Card»
2 Pyroblast

Maybeboard
Companion
Tokens
```

Без заголовков действует правило MTGO: пустая строка отделяет основную колоду от сайдборда.
Нераспознанные строки не превращаются в карты, а показываются пользователю списком.

### Обновление (повторный импорт)

`ImportDeckUseCase` с `targetDeckId` вызывает `DeckRepository.updateDeckContent` и выполняет всё в одной транзакции Room.

| Обновляется | Сохраняется |
|---|---|
| название, формат, описание, автор, источник и время синхронизации, `updated_at` | заметки, отметка активной колоды, `created_at`, матчапы и планы сайдборда |
| карты **только тех разделов, которые передал источник** (`ImportedDeck.providedBoards`): у Moxfield v3 и у текста это все разделы | при запасном пути через Spellbook — всё, кроме командира и основной колоды, а также прежние название и формат |

На экране импорта по ссылке нет полей «Название» и «Формат»: их передаёт Moxfield. Для текстового импорта эти поля есть.

Обновление идёт тем же способом, каким колода была создана: колоду из Moxfield обновляют по ссылке, колоду из текста — новым текстом.

## Матчапы и сайдбординг

Матчап всегда принадлежит одной колоде (`matchups.deck_id`, обязательный внешний ключ), глобальных матчапов нет.
Один архетип можно описать по-разному в разных колодах.

- **Где.** Список — на вкладке «Матчапы» страницы колоды: поиск по названию, формат, количество IN и OUT, наличие заметок, пометки о проблемах.
  В меню матчапа: «Изменить», «Копировать», «Удалить». Копирование и удаление есть и в редакторе.
- **Редактор.** Название соперника, формат (по умолчанию как у колоды), текстовый совет и два списка:
  - **IN** — только карты из раздела Sideboard этой колоды;
  - **OUT** — только карты из основной колоды (Mainboard). Командир, компаньон и maybeboard не предлагаются.
- **Несохранённые изменения.** Перед выходом приложение просит подтверждение. Черновик переживает уничтожение процесса (`SavedStateHandle`).
- **Копирование** создаёт копию сохранённого матчапа в той же колоде, вместе с планом и заметками.

### Правила проверки (`core/domain/matchup/SideboardPlanValidator`)

| Правило | Тип |
|---|---|
| IN: не больше копий, чем есть в сайдборде | ошибка |
| OUT: не больше копий, чем есть в основной колоде | ошибка |
| Карта должна быть в соответствующем разделе | ошибка |
| Количество больше нуля | ошибка |
| Сумма IN не равна сумме OUT | **только предупреждение**: допустимо ли это, зависит от формата и состава колоды |

Проверка выполняется в трёх местах:
- **Редактор:** кнопка «+» не даёт превысить доступное количество.
- **`SaveMatchupUseCase`:** перед записью план ещё раз сверяется с актуальной колодой, поэтому неверный план не сохранится никаким путём.
- **Сохранённые планы:** они не хранят флаг «проверен», а заново сверяются с колодой при каждом показе (`ObserveMatchupOverviewsUseCase`), поэтому изменения колоды учитываются сразу.

После изменения колоды:
- матчапы **не удаляются и не меняются автоматически**;
- после повторного импорта приложение называет матчапы, планы которых перестали подходить;
- в списке такие матчапы отмечены «План не соответствует колоде»;
- в редакторе проблемные карты подсвечены, включая те, которых в разделе больше нет;
- кнопка «Подогнать под колоду» по желанию пользователя уменьшает или убирает неподходящие строки; сохранить план можно только после исправления.

При удалении колоды её матчапы и планы удаляются каскадом (с подтверждением). Матчапы других колод не затрагиваются.

## Режим игры

Вкладка «Игра» — это режим только для чтения: на её экранах нет ни одного редактирующего элемента.

1. Приложение само берёт **активную колоду**. Если она не выбрана, предлагает выбрать. Колоду можно сменить кнопкой «Сменить». Это та же отметка активной колоды, что и в библиотеке.
2. Крупный список **матчапов активной колоды** с числом IN и OUT.
3. **План:** итоги `IN n · OUT m`, затем блоки **IN**, **OUT** и **ADVICE**. У каждой карты крупно показаны количество и название, а также картинка (по нажатию увеличивается).
   Кнопка «Другой соперник» и «Назад» возвращают к списку.

Если после подготовки плана колода изменилась, сверху появляется предупреждение, а проблемные карты помечены. Если активную колоду сменили, открытый план закрывается: режим игры всегда относится к активной колоде.

### Картинки карт и офлайн

- Весь сценарий работает **без интернета**: колоды, планы и советы читаются только из Room. Картинки необязательны. Без сети и кэша на их месте стоит «Нет фото».
- Источник картинок скрыт за интерфейсом `CardImageSource`. Реализация `ScryfallCardImageSource` использует Scryfall API с `format=image`:
  - сначала `GET https://api.scryfall.com/cards/{id}` — точное издание, когда известен Scryfall id (колоды из Moxfield);
  - затем `GET https://api.scryfall.com/cards/named?exact={название}`.

  API отвечает редиректом на картинку. URL картинок вручную не строятся. Код сета и номер из текстовых списков не используются: нумерация других инструментов может не совпадать, а неверная картинка перед игрой хуже другого издания.
- Загрузкой занимается Coil 3. Скачанные картинки лежат в дисковом кэше (`cacheDir/card_images`, до 200 МБ) и потом показываются офлайн. Это кэш: система может очистить его при нехватке места. Заранее картинки не скачиваются — они появляются офлайн только после хотя бы одного показа.
- Запросы к `api.scryfall.com` идут **не чаще двух в секунду** (`RequestSpacingInterceptor`), с честным User-Agent и заголовком `Accept`. Запросы на хост картинок не задерживаются.
  Страницы документации Scryfall при разработке не открылись (403), поэтому поведение эндпоинтов проверено реальными запросами, а лимит взят с запасом по сторонним источникам. Перед публикацией приложения стоит прочитать правила Scryfall об API и использовании изображений.
- Картинка показывается целиком, без обрезки.

### Задел на будущее

Сейчас эти функции не реализованы:
- **Play/Draw, Game 1/2/3, несколько вариантов плана.** Доменная модель уже разделяет матчап (`PlayPlan.matchup`) и набор замен (`PlayPlan.guide: SideboardGuide`), поэтому у матчапа может стать несколько наборов. Экран плана получит аргумент варианта в `PlayPlanRoute` со значением по умолчанию. В БД понадобится миграция: таблица вариантов или колонка варианта в `matchup_sideboard_changes` с новым уникальным индексом. Существующие строки станут вариантом по умолчанию.
- **Дополнительные заметки** — новые поля или таблица, привязанные к матчапу или варианту.
- **История матчей** — отдельная таблица, ссылающаяся на колоду и матчап. Текущие таблицы менять не нужно. При проектировании стоит решить, должна ли история переживать удаление матчапа.

## Локализация

| Файл | Язык |
|---|---|
| `app/src/main/res/values/strings.xml` | английский — базовая локаль, используется для всех языков без своего перевода |
| `app/src/main/res/values-ru/strings.xml` | русский |

Язык интерфейса следует языку устройства. Названия экранов и кнопок в этом README приведены по русской локали.

Правила:
- Тексты не пишутся в коде. Новая строка добавляется в обе локали. Пропущенный перевод показывает lint (`MissingTranslation`).
- Одинаковое для всех языков помечается `translatable="false"` и в перевод не копируется: названия форматов и сервисов, шаблоны вроде `%1$s · %2$s`, пример списка карт в синтаксисе импортера.
- Количества со словами оформляются через `plurals` (например, `cards_count`).
- Названия, типы и тексты карт, названия изданий — это данные из источника, они не переводятся. Названия разделов в текстовом списке (`Deck`, `Sideboard` и другие) — это синтаксис импортера, он английский.
- IN / OUT / ADVICE в английской локали сохранены как термины. В русской это «Добавить», «Убрать», «Совет».

## Стек

- Kotlin 2.4 (встроенный Kotlin AGP 9; версия KGP переопределена, см. «Заметки о версиях»), Jetpack Compose + Material 3
- MVVM + Unidirectional Data Flow, иммутабельный UI State в `StateFlow`
- Kotlin Coroutines / Flow
- Hilt (KSP)
- Room 2.8: схемы экспортируются в `app/schemas`, миграции явные или `@AutoMigration`
- DataStore Preferences
- Retrofit 3 + OkHttp 5 + kotlinx.serialization
- Coil 3 — картинки карт
- Navigation Compose 2.10 с типобезопасными `@Serializable`-маршрутами
- Тесты: JUnit4, kotlinx-coroutines-test, Turbine, Robolectric, MockWebServer, Compose UI Test, Hilt testing, Room MigrationTestHelper
- Зависимости собраны в Gradle Version Catalog: `gradle/libs.versions.toml`

### Заметки о версиях

- **Kotlin.** AGP 9.4.1 приносит встроенный Kotlin на KGP 2.2.10, а `kotlinx-serialization` 1.13 требует Kotlin ≥ 2.4.10.
  Поэтому в корневом `build.gradle.kts` KGP добавлен в `buildscript.classpath`.
- **Compose BOM** закреплён на `2026.09.00` (Compose 1.12): BOM 2026.11.x требует `compileSdk` 37.1.
- **Navigation Compose 2.x вместо Navigation 3**: он из коробки сохраняет back stack каждой вкладки.
- **Robolectric** запускается на API 35 (`app/src/test/resources/robolectric.properties`).

## Архитектура

Один Gradle-модуль `:app`. Слои разделены пакетами (feature-first), поэтому позже любой пакет `core/*` или `feature/*` можно вынести в отдельный модуль.

```mermaid
flowchart LR
    subgraph UI["UI (feature/*, core/ui, core/designsystem)"]
        Screen["Composable"] -- события --> VM["ViewModel"]
        VM -- "StateFlow&lt;UiState&gt;" --> Screen
    end
    subgraph Domain["Domain (core/domain, core/model)"]
        UC["ImportDeckUseCase, ObserveAppSettingsUseCase, DeckLibraryFilter"]
        RepoI["Интерфейсы репозиториев"]
        Integr["DeckImportSource, ComboProvider"]
    end
    subgraph Data["Data (core/data, core/database, core/datastore, core/network)"]
        Repo["OfflineDeckRepository, ..."]
        Src["TextDeckImportSource, MoxfieldDeckImportSource"]
        Room[("Room")]
        DS[("DataStore")]
        Net["Commander Spellbook API"]
    end
    VM --> UC --> RepoI
    UC --> Integr
    VM --> RepoI
    Repo -. реализует .-> RepoI
    Src -. реализует .-> Integr
    Repo --> Room
    Repo --> DS
    Src --> Net
```

### Структура проекта

```
app/src/main/java/ru/nyxsed/combobreaker/
├── ComboBreakerApplication.kt, MainActivity.kt
├── app/                            # корневой Scaffold, нижняя навигация, MainViewModel (тема)
├── core/
│   ├── model/                      # Deck, Card, DeckCard, CardPrinting, DeckSource, Matchup, AppSettings, ...
│   ├── domain/
│   │   ├── error/                  # AppError, AppException, AppResult
│   │   ├── repository/             # DeckRepository (+DeckContent), MatchupRepository, SettingsRepository
│   │   ├── usecase/                # ImportDeckUseCase, SaveMatchupUseCase, ObservePlayPlanUseCase, ...
│   │   ├── play/                   # PlayPlan, SideboardGuide, PlayCard
│   │   ├── deck/                   # DeckLibraryFilter — правила поиска/фильтрации
│   │   ├── matchup/                # SideboardPlanValidator, MatchupOverview, MatchupSearch
│   │   └── integration/            # DeckImportSource, ImportedDeck, ImportWarning; ComboProvider
│   ├── data/
│   │   ├── importer/text/          # DeckListTextParser, TextDeckImportSource
│   │   ├── importer/moxfield/      # MoxfieldDeckImportSource (через Commander Spellbook)
│   │   ├── repository/             # OfflineDeckRepository (транзакции импорта), ...
│   │   ├── error/, mapper/
│   │   └── di/                     # DataModule, ImportModule (Set<DeckImportSource>), TimeModule (Clock)
│   ├── database/                   # Room: entity/, dao/, ComboBreakerDatabase (v4), миграции
│   ├── datastore/                  # настройки
│   ├── network/                    # OkHttp/Json, spellbook/CommanderSpellbookApi
│   ├── ui/                         # UiState, RetryTrigger, UiStateContent, тексты, даты
│   └── designsystem/               # тема, ScreenScaffold, состояния, FeatureStub, StatusBadge
└── feature/
    ├── decks/       library/ importdeck/ details/ card/ navigation/
    ├── matchups/    list/ (раздел на странице колоды), editor/, navigation/
    ├── playmode/    home/ (колода и соперник), plan/ (план), navigation/
    ├── cardpool/, combos/   (заглушки)
    └── settings/
```

### Правила слоёв

- Composable только отрисовывает состояние и передаёт события. Экран разделён на `XxxScreen` (получает ViewModel через Hilt) и stateless `XxxContent` для превью и UI-тестов.
- ViewModel обращается только к use case'ам и интерфейсам репозиториев.
- Бизнес-правила вынесены в domain-слой и покрыты unit-тестами:
  - нормализация импортированных карт: дубли складываются внутри раздела, разделы не смешиваются;
  - выбор источника импорта;
  - правило «обновлять только переданные разделы»;
  - поиск и фильтрация библиотеки.
- Репозитории — интерфейсы в `core/domain`, реализации в `core/data`. Источники данных тоже скрыты за интерфейсами.

### Новый источник импорта

1. Добавить значение в `DeckSourceType`. Значения хранятся по имени, поэтому переименовывать существующие нельзя.
2. Реализовать `DeckImportSource`: указать `kind` (LINK или TEXT), `canHandle`, `import`. Метод `import` возвращает `ImportedDeck` с честными `providedBoards` и `warnings`, сетевые ошибки оборачиваются в `remoteCall {}`.
3. Добавить строку `@Binds @IntoSet` в `ImportModule`.

`ImportDeckUseCase`, экраны и схема БД при этом не меняются.

### UI State и обработка ошибок

Общий `UiState` (Loading / Empty / Success / Error), перезапуск через `RetryTrigger`, отрисовка через `UiStateContent`.
Data-слой переводит исключения в `AppError`. Для импорта добавлены отдельные ошибки, у каждой понятный текст на экране:

| Ошибка | Когда возникает |
|---|---|
| `UnsupportedLink` | ссылка не на колоду Moxfield |
| `DeckNotAvailable` | колода закрыта или не существует |
| `EmptyDeckList` | в списке нет ни одной распознанной карты |
| `DeckNameRequired` | у колоды нет названия ни от пользователя, ни от источника |
| `Network`, `Remote(code)`, `InvalidData` | сбои сети и внешнего сервиса |

Ошибки действий (удаление, отметка активной колоды, заметки) показываются один раз в Snackbar.

### Навигация

| Экран | Маршрут | Статус |
|---|---|---|
| Deck Library | `DeckLibraryRoute` (граф `DecksGraph`) | поиск, фильтр по формату, меню колоды: открыть / сделать активной / обновить / удалить |
| Import Deck | `ImportDeckRoute(deckId?)` | новая колода (`deckId = null`) или обновление существующей |
| Deck Details | `DeckDetailsRoute(deckId)` | вкладки «Карты» (разделы, заметки) и «Матчапы» (список, поиск); активная колода, ссылка на источник, обновление, удаление |
| Card Details | `CardDetailsRoute(deckId, cardId)` | вхождения карты в колоду, издание и идентификаторы |
| Matchup Editor | `MatchupEditorRoute(deckId, matchupId?)` | создание, изменение, копирование, удаление матчапа |
| Play Mode | `PlayModeRoute` (граф `PlayModeGraph`) | выбор активной колоды и соперника |
| Play Plan | `PlayPlanRoute(deckId, matchupId)` | план IN / OUT / ADVICE, только чтение |
| Card Pool / Combos | `CardPoolRoute` / `CombosRoute` | заглушки |
| Settings | `SettingsRoute` | тема, цвета обоев |

## Схема базы данных (Room, версия 4)

Версия 4 добавила `matchups.format`. Это `@AutoMigration(3, 4)` со спецификацией `MatchupFormatMigration`: существующие матчапы получают формат своей колоды.
Миграцию проверяет `DatabaseMigrationTest.migrate3To4_givesExistingMatchupsTheFormatOfTheirDeck`.

Версия 3 добавила поля Moxfield:
- `decks`: `source_author`, `source_external_updated_at`;
- `cards`: `colors`, `mana_value`, `layout`;
- `deck_cards`: `set_name`, `rarity`, `finish`.

Это `@AutoMigration(2, 3)`, её проверяет `DatabaseMigrationTest.migrate2To3_keepsDataAndAddsMoxfieldColumns`.
Новые значения `DeckFormat` и `DeckBoard` хранятся как TEXT и миграции не требуют. На диаграмме ниже нет колонок, добавленных в версии 3 (они перечислены выше).

```mermaid
erDiagram
    decks ||--o{ deck_cards : "CASCADE"
    cards ||--o{ deck_cards : "RESTRICT"
    decks ||--o{ matchups : "CASCADE"
    matchups ||--o{ matchup_sideboard_changes : "CASCADE"
    cards ||--o{ matchup_sideboard_changes : "RESTRICT"

    decks {
        INTEGER id PK
        TEXT name
        TEXT format "DeckFormat"
        TEXT description "nullable, от источника"
        TEXT notes "nullable, заметки пользователя (v2)"
        INTEGER is_active "0/1, не более одной активной (v2)"
        TEXT source_type "TEXT / MOXFIELD / MANUAL"
        TEXT source_external_url "nullable"
        TEXT source_external_id "nullable, id колоды во внешнем сервисе"
        INTEGER source_last_synced_at "nullable, epoch ms"
        INTEGER created_at
        INTEGER updated_at
    }
    cards {
        INTEGER id PK
        TEXT name "UNIQUE, COLLATE NOCASE"
        TEXT oracle_id "nullable, Scryfall Oracle ID (v2)"
        TEXT mana_cost "nullable"
        TEXT type_line "nullable"
        TEXT oracle_text "nullable"
        TEXT color_identity "WUBRG"
    }
    deck_cards {
        INTEGER deck_id PK,FK
        INTEGER card_id PK,FK
        TEXT board PK "COMMANDER/COMPANION/MAIN/SIDEBOARD/MAYBEBOARD/TOKENS"
        INTEGER quantity
        TEXT source_card_id "nullable, id карты в источнике (v2)"
        TEXT printing_id "nullable, id издания (v2)"
        TEXT set_code "nullable (v2)"
        TEXT collector_number "nullable (v2)"
    }
    matchups {
        INTEGER id PK
        INTEGER deck_id FK
        TEXT opponent_name
        TEXT format "DeckFormat (v4)"
        TEXT notes "nullable, совет по матчапу"
        INTEGER created_at
        INTEGER updated_at
    }
    matchup_sideboard_changes {
        INTEGER id PK
        INTEGER matchup_id FK
        INTEGER card_id FK
        TEXT action "IN/OUT"
        INTEGER quantity
    }
```

- **Card** — одна строка на название карты. Устойчивый идентификатор `oracle_id` заполняется, если источник его передал, и никогда не перезаписывается.
- **DeckCard** — колода × карта × раздел. Сюда же входят идентификаторы конкретной записи: id в источнике, id издания, код сета и номер.
- Активная колода хранится флагом `is_active` и переключается одним `UPDATE`. Удалённая колода не может остаться активной.
- Карты используются колодами совместно, поэтому при обновлении колоды строки `cards` не удаляются. Планы сайдборда в матчапах продолжают ссылаться на свои карты.
- **Миграция 1→2** — `@AutoMigration`: только добавление колонок со значениями по умолчанию. Её проверяет `DatabaseMigrationTest.migrate1To2_keepsDataAndAddsDefaults`.
  `fallbackToDestructiveMigration` не используется.

## Тесты

| Где | Что проверяется |
|---|---|
| `test/.../importer/text/DeckListTextParserTest` | форматы Arena/MTGO/Moxfield, все разделы, издания, `SB:`, нераспознанные строки |
| `test/.../importer/moxfield/MoxfieldDeckImportSourceTest` (MockWebServer) | распознавание ссылок, запрос к Spellbook, маппинг `main`/`commanders`, предупреждения, ошибки 400/503, битый ответ |
| `test/.../usecase/ImportDeckUseCaseTest` | нормализация, выбор источника, название, создание и обновление, ошибки хранилища |
| `test/.../deck/DeckLibraryFilterTest` | поиск и фильтр |
| `test/.../database/ComboBreakerDatabaseTest` (Robolectric, реальная SQLite) | сохранение всех разделов и идентификаторов, сводки, единственная активная колода, обновление без потери заметок, матчапов и непереданных разделов, каскады |
| `test/feature/**/…ViewModelTest` | библиотека (фильтр, удаление с подтверждением, ошибки), импорт (создание, предупреждения, предзаполнение при обновлении), детали (заметки, удаление) |
| прочие `test/core/**` | UiState, обработка ошибок, мапперы, DataStore, Json |
| `androidTest/DeckImportFlowTest` (Hilt, in-memory БД) | сквозной офлайн-сценарий: импорт текста → колода → карта → активная → заметки → библиотека; предупреждения; поиск |
| `test/.../matchup/SideboardPlanValidatorTest` | все правила IN/OUT, предупреждение о балансе, подгонка плана, поиск |
| `test/.../database/MatchupRepositoryTest` (Robolectric, файловая БД) | несколько матчапов, независимость колод, сохранение после переоткрытия БД, обновление и копирование, пометки после изменения колоды, каскадное удаление |
| `test/.../matchups/editor/MatchupEditorViewModelTest` | списки IN/OUT, ограничения количества, сохранение, черновик, подтверждения |
| `androidTest/MatchupFlowTest` | сквозной сценарий в UI: создать план, сохранить, открыть снова, поиск, копирование |
| `test/.../usecase/ObservePlayPlanUseCaseTest` | сборка плана, выбор издания для картинки, изменившаяся колода |
| `test/.../data/image/CardImageLoadingTest` | URL картинок, интервал между запросами |
| `test/.../playmode/PlayModeViewModelTest`, `PlayPlanViewModelTest` | выбор и смена активной колоды, пустые состояния, ошибки |
| `androidTest/PlayModeFlowTest` | весь сценарий режима игры на локальных данных без картинок, смена колоды |
| `androidTest/AppLaunchTest` | запуск, вкладки, заглушки, настройки |
| `androidTest/core/database/DatabaseMigrationTest` | миграция 1→2 с данными, открытие актуальной схемой |

Инструментальные тесты подменяют базу на in-memory (`androidTest/.../di/TestDatabaseModule`), поэтому данные на устройстве не затрагиваются. Загрузчик картинок в них тоже подменён на офлайн (`TestImageLoaderModule`).
