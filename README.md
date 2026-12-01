# ComboBreaker

Android-помощник для игроков **Magic: The Gathering**: библиотека колод, планы сайдбординга, комбинации и AI-тренер колоды.

Собственного сервера и регистрации нет: колоды и заметки хранятся на устройстве.

<p align="center">
  <img src="docs/screenshots/decks.png" width="30%" alt="Библиотека колод">
  <img src="docs/screenshots/deck.png" width="30%" alt="Страница колоды со списком карт">
  <img src="docs/screenshots/card.png" width="30%" alt="Страница карты">
</p>

## Возможности

- **Библиотека колод** — поиск по названию, фильтр по формату, картинки карт.
- **Импорт** — текстовый список (MTG Arena, MTGO, Moxfield, Archidekt) или публичная ссылка Moxfield.
- **Матчапы** — планы сайдбординга IN / OUT и заметки против колод соперников.
- **Режим игры** — готовый план против выбранного соперника, работает без интернета.
- **Комбинации** — поиск через [Commander Spellbook](https://commanderspellbook.com).
- **Поиск карт по колодам** — в каких ещё ваших колодах есть те же карты.
- **AI-помощник и тренер колоды** — планы сайдбординга и разбор колоды. Можно вручную через любой ИИ-чат или через API со своим ключом.
- **Экспорт и импорт** — колоды с матчапами и анализами сохраняются в файл.
- **Три темы** в светлом и тёмном вариантах; интерфейс на русском и английском.

Без интернета доступны сохранённые колоды, данные карт, матчапы и режим игры. Сеть нужна для импорта по ссылке, поиска комбинаций, первой загрузки картинок и обращений к ИИ.

## Сборка

Нужны JDK 21+ и Android SDK Platform `android-37.0`. Приложение работает на Android 9 (API 28) и новее.

Укажите путь к SDK в `local.properties` (`sdk.dir=...`) или откройте проект в Android Studio. Ключи API для сборки не нужны.

```powershell
./gradlew assembleDebug
```

APK появится в `app/build/outputs/apk/debug/` под именем `ComboBreaker-1.0-debug.apk`.

### Release

```powershell
./gradlew assembleRelease
```

Ключ подписи в проекте не задан, поэтому Gradle собирает неподписанный `ComboBreaker-1.0-release-unsigned.apk`. Подписанную сборку делают в Android Studio: **Build → Generate Signed App Bundle or APK**. Имя файла берётся из названия проекта и `versionName`.

## Технологии

Kotlin · Jetpack Compose · Material 3 · MVVM + UDF · Coroutines / Flow · Hilt · Room · DataStore · Retrofit · OkHttp · kotlinx.serialization · Coil

## Документация

- [Устройство приложения, архитектура, API и тесты](docs/DEVELOPMENT.md)
- [Планы доработок](TODO.md)
- [Сторонние компоненты и их лицензии](THIRD_PARTY_NOTICES.md)

## Правовая информация

Неофициальное приложение для личного пользования. Оно не создано и не одобрено Wizards of the Coast, Moxfield, Scryfall или Commander Spellbook. Magic: The Gathering, изображения карт и символы маны принадлежат Wizards of the Coast.
