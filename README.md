# ComboBreaker — MTG Deck Companion

Android-приложение-помощник для игроков Magic: The Gathering.

Приложение полностью локальное. Регистрация и собственный облачный сервис не нужны, все данные пользователя хранятся на устройстве (Room + DataStore).
Сеть понадобится только для внешних интеграций — импорта колод и поиска комбо.

> **Статус: этап 1 — архитектурная основа.**
>
> Готово: слои UI / Domain / Data, Room-схема всех сущностей, настройки в DataStore, навигация по 7 экранам, обработка ошибок, общий UI State, дизайн-система и тесты.
>
> Работают экраны «Колоды», «Колода» и «Настройки». Остальные экраны — заглушки с явной плашкой «В разработке».
>
> Импорт колод и бизнес-функции ещё не реализованы, поэтому библиотека колод пока пустая.

## Запуск

| Что | Версия |
|---|---|
| JDK для Gradle | 21+ (toolchain демона — 25, скачивается через foojay) |
| Android SDK Platform | `android-37.0` (compileSdk/targetSdk 37), minSdk 28 |
| Gradle | 9.6.0 (wrapper) |

Путь к SDK задаётся в `local.properties` (`sdk.dir=...`), файл не коммитится.

```powershell
./gradlew assembleDebug                # сборка debug APK
./gradlew installDebug                 # установка на подключённое устройство/эмулятор
./gradlew testDebugUnitTest            # JVM-тесты, включая Robolectric (Room, навигационные аргументы)
./gradlew connectedDebugAndroidTest    # инструментальные тесты (нужен эмулятор/устройство)
```

## Стек

- Kotlin 2.4 (встроенный Kotlin AGP 9; версия KGP переопределена, см. «Заметки о версиях»), Jetpack Compose + Material 3
- MVVM + Unidirectional Data Flow, иммутабельный UI State в `StateFlow`
- Kotlin Coroutines / Flow
- Hilt (KSP)
- Room 2.8: схема экспортируется в `app/schemas`, миграции явные
- DataStore Preferences
- Retrofit 3 + OkHttp 5 + kotlinx.serialization
- Navigation Compose 2.10 с типобезопасными `@Serializable`-маршрутами
- Тесты: JUnit4, kotlinx-coroutines-test, Turbine, Robolectric, Compose UI Test, Hilt testing, Room MigrationTestHelper
- Зависимости собраны в Gradle Version Catalog: `gradle/libs.versions.toml`

### Заметки о версиях

- **Kotlin.** AGP 9.4.1 приносит встроенный Kotlin на KGP 2.2.10, а `kotlinx-serialization` 1.13 требует Kotlin ≥ 2.4.10.
  Поэтому в корневом `build.gradle.kts` KGP добавлен в `buildscript.classpath`; версия `kotlin` в каталоге общая с плагинами compose и serialization.
  Плагин `org.jetbrains.kotlin.android` в AGP 9 не нужен и не применяется.
- **Compose BOM** закреплён на `2026.09.00` (Compose 1.12): BOM 2026.11.x требует `compileSdk` 37.1.
  Для обновления установите SDK Platform 37.1 и поднимите `compileSdk` вместе с BOM.
- **Navigation Compose 2.x вместо Navigation 3**: он из коробки сохраняет back stack каждой вкладки нижней навигации.
- **Robolectric** запускается на API 35 (`app/src/test/resources/robolectric.properties`): targetSdk 37 он пока не поддерживает.

## Архитектура

Один Gradle-модуль `:app`. Слои разделены пакетами (feature-first), поэтому позже любой пакет `core/*` или `feature/*` можно вынести в отдельный модуль, не меняя зависимостей.

```mermaid
flowchart LR
    subgraph UI["UI (feature/*, core/ui, core/designsystem)"]
        Screen["Composable"] -- события --> VM["ViewModel"]
        VM -- "StateFlow&lt;UiState&gt;" --> Screen
    end
    subgraph Domain["Domain (core/domain, core/model)"]
        UC["Use cases"]
        RepoI["Интерфейсы репозиториев"]
        Integr["DeckImportSource / ComboProvider"]
    end
    subgraph Data["Data (core/data, core/database, core/datastore, core/network)"]
        Repo["Реализации репозиториев"]
        Room[("Room")]
        DS[("DataStore")]
        Net["OkHttp / Retrofit"]
    end
    VM --> UC --> RepoI
    VM --> RepoI
    Repo -. реализует .-> RepoI
    Repo --> Room
    Repo --> DS
    Integr -. реализации в будущем .-> Net
```

### Структура проекта

```
app/src/main/java/ru/nyxsed/combobreaker/
├── ComboBreakerApplication.kt      # @HiltAndroidApp
├── MainActivity.kt                 # @AndroidEntryPoint, применяет тему из настроек
├── app/
│   ├── ComboBreakerApp.kt          # корневой Scaffold, нижняя навигация, NavHost
│   ├── MainViewModel.kt            # настройки, влияющие на всё приложение (тема)
│   └── navigation/TopLevelDestination.kt
├── core/
│   ├── model/                      # чистые доменные модели: Deck, Card, DeckCard, Matchup, ...
│   ├── domain/
│   │   ├── error/                  # AppError, AppException, AppResult
│   │   ├── repository/             # DeckRepository, MatchupRepository, SettingsRepository
│   │   ├── usecase/                # ObserveAppSettingsUseCase
│   │   └── integration/            # DeckImportSource, ComboProvider (контракты интеграций)
│   ├── data/
│   │   ├── error/                  # исключения → AppError (localCall, remoteCall, mapLocalErrors)
│   │   ├── mapper/                 # Entity ↔ модель
│   │   ├── repository/             # OfflineDeckRepository, OfflineMatchupRepository, DefaultSettingsRepository
│   │   └── di/DataModule.kt        # @Binds интерфейс → реализация
│   ├── database/                   # Room: entity/, dao/, ComboBreakerDatabase, миграции, di/
│   ├── datastore/                  # SettingsDataSource + реализация на Preferences DataStore, di/
│   ├── network/                    # общие OkHttpClient и Json, di/
│   ├── ui/                         # UiState, RetryTrigger, UiStateContent, тексты ошибок и enum'ов
│   └── designsystem/
│       ├── theme/                  # ComboBreakerTheme, цвета, типографика, Spacing
│       └── component/              # ScreenScaffold, Loading/Empty/ErrorState, FeatureStub, SectionHeader
└── feature/
    ├── decks/       library/ (Deck Library), details/ (Deck Details), navigation/
    ├── matchups/    editor/ (Matchup Editor — заглушка), navigation/
    ├── playmode/    Play Mode — заглушка
    ├── cardpool/    Card Pool — заглушка
    ├── combos/      Combos — заглушка
    └── settings/    Settings
```

### Правила слоёв

- **Composable** только отрисовывает состояние и передаёт события во ViewModel. Каждый экран разделён на две части:
  - `XxxScreen` получает ViewModel через Hilt;
  - `XxxContent` — stateless, используется в превью и UI-тестах.
- **ViewModel** обращается только к use case'ам и интерфейсам репозиториев, Room, DataStore и Retrofit ей не видны. Состояние она отдаёт как иммутабельный `StateFlow`.
- **Use case** заводится, когда логику используют несколько экранов или она выражает правило предметной области.
  Пример — `ObserveAppSettingsUseCase`: его используют и корень приложения (тема), и экран настроек.
- **Репозитории** объявлены интерфейсами в `core/domain`, реализации лежат в `core/data`. Источники данных тоже скрыты за интерфейсами: DAO Room и `SettingsDataSource`.
- **Офлайн-first:** UI всегда читает данные из локального хранилища. Будущие сетевые интеграции будут только записывать в него.

### Расширяемость: новые источники и сервисы

Контракты лежат в `core/domain/integration`, реализаций пока нет: импорт и поиск комбо относятся к следующим этапам.

```kotlin
interface DeckImportSource {
    val type: DeckSourceType
    fun canHandle(input: String): Boolean
    suspend fun import(input: String): AppResult<ImportedDeck>
}

interface ComboProvider {
    val providerName: String
    suspend fun findCombos(cardNames: List<String>): AppResult<List<Combo>>
}
```

Подключение новой интеграции, например `MoxfieldDeckImportSource`:
1. Добавить значение в `DeckSourceType`. Если меняется схема БД, нужна миграция Room.
2. Реализовать интерфейс в data-слое: свой Retrofit-сервис поверх общих `OkHttpClient` и `Json`, ошибки обернуть в `remoteCall {}`.
3. Добавить Hilt-биндинг `@Binds @IntoSet`. Экран импорта получит `Set<DeckImportSource>` и выберет источник по `canHandle`.

Экраны и use case'ы при этом не меняются.

### UI State и обработка ошибок

```kotlin
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data object Empty : UiState<Nothing>
    data class Success<out T>(val data: T) : UiState<T>
    data class Error(val error: AppError) : UiState<Nothing>
}
```

Как ошибка проходит по слоям:
1. **Data-слой** переводит технические исключения в `AppError`:
   - для локального хранилища `SQLException` и `IOException` дают `Storage`;
   - для сети `HttpException` даёт `Remote(code)`, `SerializationException` — `InvalidData`, `IOException` — `Network`.
   - Потоки данных пробрасывают `AppException(error)`, разовые операции возвращают `AppResult`.
   - `CancellationException` всегда пробрасывается дальше, не превращаясь в ошибку.
2. **ViewModel** получает `StateFlow<UiState<T>>` через `flow.asUiState(isEmpty)`. Кнопка «Повторить» перезапускает поток через `RetryTrigger`.
   Ошибки действий пользователя (например, запись настроек) хранятся в состоянии экрана и показываются один раз в Snackbar.
3. **UI** рисует все четыре состояния общим `UiStateContent`. Тексты ошибок берутся из `AppError.messageRes()`.
   «Повторить» показывается только для ошибок, которые повтор может исправить, — не для `NotFound` и `InvalidData`.
4. **DataStore** не роняет приложение:
   - повреждённый файл заменяется настройками по умолчанию (`ReplaceFileCorruptionHandler`);
   - `IOException` при чтении тоже даёт значения по умолчанию;
   - незнакомые сохранённые значения игнорируются.

### Навигация

| Экран | Маршрут | Вкладка | Статус |
|---|---|---|---|
| Deck Library | `DeckLibraryRoute` (в графе `DecksGraph`) | Колоды | работает: список колод из Room, Empty/Error |
| Deck Details | `DeckDetailsRoute(deckId)` | Колоды | работает: карты по разделам, матчапы, NotFound |
| Matchup Editor | `MatchupEditorRoute(deckId, matchupId?)` | Колоды | заглушка; открывается из Deck Details |
| Play Mode | `PlayModeRoute` | Игра | заглушка |
| Card Pool | `CardPoolRoute` | Пул карт | заглушка |
| Combos | `CombosRoute` | Комбо | заглушка |
| Settings | `SettingsRoute` | Настройки | работает: тема, цвета обоев (DataStore) |

Каждая фича объявляет свои `@Serializable`-маршруты и расширения `NavGraphBuilder` у себя в пакете, `ComboBreakerApp` только собирает их в `NavHost`.
Matchup Editor вложен в граф вкладки «Колоды». Поэтому вкладка остаётся выбранной и её back stack сохраняется при переключении вкладок.

## Схема базы данных (Room, версия 1)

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
        TEXT description "nullable"
        TEXT source_type "DeckSourceType"
        TEXT source_external_url "nullable"
        TEXT source_external_id "nullable"
        INTEGER source_last_synced_at "nullable, epoch ms"
        INTEGER created_at "epoch ms"
        INTEGER updated_at "epoch ms"
    }
    cards {
        INTEGER id PK
        TEXT name "UNIQUE, COLLATE NOCASE"
        TEXT mana_cost "nullable"
        TEXT type_line "nullable"
        TEXT oracle_text "nullable"
        TEXT color_identity "WUBRG, например UG"
    }
    deck_cards {
        INTEGER deck_id PK,FK
        INTEGER card_id PK,FK
        TEXT board PK "MAIN/SIDEBOARD/COMMANDER/MAYBEBOARD"
        INTEGER quantity
    }
    matchups {
        INTEGER id PK
        INTEGER deck_id FK
        TEXT opponent_name
        TEXT notes "nullable"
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

- **Card** хранится один раз и используется во всех колодах и планах сайдборда. Имя уникально без учёта регистра, потому что списки колод ссылаются на карты по имени.
- **DeckCard** — это связь колода × карта × раздел с количеством. Одна карта может одновременно лежать и в основной колоде, и в сайдборде.
- **DeckSource** не вынесен в отдельную таблицу: у колоды ровно один источник, поэтому он встроен в `decks` колонками `source_*`.
- **MatchupSideboardChange** — один шаг плана «убрать N копий / добавить N копий». В рамках матчапа пара (карта, действие) уникальна.
- Удаление колоды каскадно удаляет её карты-связи, матчапы и планы сайдборда. Карту, которая используется где-либо, удалить нельзя (`RESTRICT`).
- Enum'ы хранятся по имени, поэтому **переименование значения требует миграции**.
- **AppSettings** лежит не в Room, а в DataStore (`app_settings.preferences_pb`): ключи `theme_mode`, `use_dynamic_color`.

**Миграции.** `fallbackToDestructiveMigration` намеренно не включён: данные пользователя должны переживать обновления. Изменение схемы делается так:
1. Поднять `version`.
2. Room экспортирует новый JSON в `app/schemas` — его нужно закоммитить.
3. Добавить `Migration` в `DatabaseMigrations.ALL` или `@AutoMigration`.
4. Написать тест в `DatabaseMigrationTest` на `MigrationTestHelper`.

## Тесты

| Где | Что проверяется |
|---|---|
| `test/core/ui/UiStateTest` | Loading/Success/Empty/Error, `RetryTrigger`, какие ошибки можно повторить |
| `test/core/data/error/ErrorHandlingTest` | перевод исключений в `AppError`, проброс отмены |
| `test/core/data/mapper/EntityMappersTest` | маппинг сущностей, цвета WUBRG |
| `test/core/database/ComboBreakerDatabaseTest` (Robolectric) | реальная SQLite: каскады, RESTRICT, NOCASE-уникальность, агрегаты, репозитории |
| `test/core/datastore/PreferencesSettingsDataSourceTest` | реальный файл DataStore: значения по умолчанию, запись, незнакомые значения |
| `test/feature/**/…ViewModelTest` | состояния экранов, NotFound, повтор, ошибки действий (фейковые репозитории) |
| `test/core/network/di/NetworkJsonTest` | толерантность `Json` к новым полям внешних API |
| `androidTest/AppLaunchTest` (Hilt) | запуск, пустая библиотека, вкладки, плашки «В разработке», настройки |
| `androidTest/core/database/DatabaseMigrationTest` | экспортированная схема v1 совпадает с сущностями; база для будущих тестов миграций |

Фейки репозиториев и тестовые данные лежат в `test/testutil`.
