# ComboBreaker — MTG Deck Companion

Android-приложение-помощник для игроков Magic: The Gathering.

> Статус: **этап 0 — фундамент проекта.** Подключены стек, DI, навигация и тема.
> Пользовательских функций пока нет: раздел «Колоды» честно сообщает, что он ещё не реализован.

## Требования

| Что | Версия |
|---|---|
| JDK для Gradle | 21+ (toolchain демона — 25, скачивается через foojay) |
| Android SDK Platform | `android-37.0` (compileSdk 37, targetSdk 37) |
| minSdk | 28 |
| Gradle | 9.6.0 (wrapper) |

Путь к SDK задаётся в `local.properties` (`sdk.dir=...`), файл не коммитится.

## Сборка и тесты

```powershell
./gradlew assembleDebug             # сборка debug APK
./gradlew testDebugUnitTest         # unit-тесты (JVM)
./gradlew connectedDebugAndroidTest # инструментальные тесты (нужен эмулятор/устройство)
```

## Стек

- Kotlin 2.4 (встроенный Kotlin AGP 9; версия KGP переопределена, см. ниже), Jetpack Compose + Material 3
- MVVM + Unidirectional Data Flow, `StateFlow` для иммутабельного UI State
- Kotlin Coroutines / Flow
- Hilt (KSP) — DI
- Room — локальное хранение (схемы экспортируются в `app/schemas` для миграций)
- DataStore Preferences — пользовательские настройки
- Retrofit 3 + OkHttp 5 + kotlinx.serialization — сеть
- Navigation Compose 2.10 с типобезопасными `@Serializable`-маршрутами
- Gradle Version Catalog: `gradle/libs.versions.toml`

### Заметки о версиях

- **Kotlin.** AGP 9.4.1 приносит встроенный Kotlin на KGP 2.2.10. Актуальному `kotlinx-serialization` 1.13 нужен Kotlin ≥ 2.4.10,
  поэтому в корневом `build.gradle.kts` KGP добавлен в `buildscript.classpath`.
  Версия задана в каталоге (`kotlin`) и общая с плагинами compose и serialization. Плагин `org.jetbrains.kotlin.android` **не** применяется: в AGP 9 он не нужен.
- **Compose BOM** закреплён на `2026.09.00` (Compose 1.12). Начиная с Compose 1.13 (BOM 2026.11.x) нужен `compileSdk` 37.1.
  Чтобы обновиться, установите SDK Platform 37.1 и поднимите `compileSdk` вместе с BOM.
- **Navigation.** Выбран Navigation Compose 2.x, а не Navigation 3: он из коробки сохраняет отдельные back stack'и вкладок нижней навигации (`saveState`/`restoreState`).

## Архитектура

Один Gradle-модуль `:app`, границы слоёв проведены **пакетами** (feature-first).
Когда модуль заметно разрастётся, пакеты можно выделить в отдельные Gradle-модули без изменения зависимостей между слоями.

```
ru.nyxsed.combobreaker
├── ComboBreakerApplication, MainActivity   # точка входа, @HiltAndroidApp / @AndroidEntryPoint
├── app/                                    # корневой scaffold, NavHost, нижняя навигация
│   └── navigation/TopLevelDestination      # разделы нижней панели
├── core/
│   ├── model/          # доменные модели (чистый Kotlin)
│   ├── domain/         # use cases, интерфейсы репозиториев
│   ├── database/       # Room: сущности, DAO, миграции
│   ├── network/        # OkHttp/Json, клиенты внешних API
│   └── designsystem/   # тема и общие UI-компоненты
└── feature/
    ├── decks/          # колоды
    ├── matchups/       # матчапы
    ├── playmode/       # режим игры
    ├── cardpool/       # пул карт
    └── combos/         # комбинации
```

Пакеты появляются в коде вместе с первым содержимым. Сейчас есть `app`, `core/designsystem`, `core/network` и `feature/decks`.

### Правила слоёв

- Composable-функции только отображают `UiState` и отправляют события во ViewModel, бизнес-логики в них нет.
- ViewModel работает только с use case'ами и репозиториями, к Room или Retrofit напрямую не обращается.
- Репозитории — интерфейсы в `core/domain`. Реализации лежат в data-слое и скрывают источники данных (Room, сеть).
- Офлайн-first: UI читает данные из локальной БД, сеть только обновляет её.
- Внешние сервисы подключаются через простые интерфейсы и Hilt-биндинги, без системы плагинов. Планируемые:
  - `DeckImportSource` → `MoxfieldDeckImportSource`, `TextDeckImportSource`
  - `ComboProvider` → `CommanderSpellbookProvider`

  Новая интеграция — это новая реализация интерфейса плюс биндинг в DI. Экраны и use case'ы при этом не меняются.

### Навигация

Каждая фича объявляет свой `@Serializable`-маршрут и расширение `NavGraphBuilder.<feature>Screen()` в пакете `feature/<name>/navigation`.
`ComboBreakerApp` собирает их в общий `NavHost`. Раздел попадает в `TopLevelDestination` (нижнюю панель) только когда у него есть рабочий экран.
Панель показывается, начиная с двух разделов.

### Сеть

`core/network/di/NetworkModule` предоставляет общие `OkHttpClient` и `Json`.
`Json` настроен на `ignoreUnknownKeys`, потому что внешние API могут добавлять поля.
Каждая интеграция создаёт собственный `Retrofit` со своим base URL. Разрешение `INTERNET` добавляется в манифест вместе с первой сетевой интеграцией.

## Тесты

- `app/src/test` — unit-тесты бизнес-логики (JUnit4, kotlinx-coroutines-test, Turbine).
- `app/src/androidTest` — инструментальные тесты с Hilt (`HiltTestRunner`, `@HiltAndroidTest`).
