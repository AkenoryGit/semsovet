# iosApp

Приложение для iPhone (iOS 16 и новее), шаг **1.2**, по образцу Персоналки. Всё, что на экране, — общие экраны Compose Multiplatform из `shared/ui` (фреймворк `SemsovetUI`); здесь только оболочка на Swift.

| Файл | Что |
| --- | --- |
| `iosApp.xcodeproj` | Проект Xcode: цель `iosApp` (пакет `com.akenory.semsovet`, имя на экране — «Семсовет»), расширение `ShareExtension` и виджет `ProductsWidget` |
| `Configuration/Config.xcconfig` | Пакет, команда Apple (`TEAM_ID`), версия |
| `Configuration/ExportOptions.plist` | Выгрузка в App Store Connect (TestFlight) |
| `iosApp/iOSApp.swift` | Запуск приложения (`MainViewControllerKt.startApp`: виджет и пуши — и когда пуш будит приложение в фоне без окна) и `AppDelegate` тихих пушей (шаг 1.9в): токен APNs → `onPushToken`, пуш «есть новое» → `onRemotePush` (обмен и перерисовка виджета, ответ iPhone — до 30 секунд) |
| `iosApp/ContentView.swift` | Экраны Compose на весь экран (`MainViewControllerKt.MainViewController()`) |
| `iosApp/Info.plist`, `PrivacyInfo.xcprivacy` | Русский язык, только портрет, без своего шифрования, фоновые пуши (`UIBackgroundModes: remote-notification`); манифест приватности App Store |
| `iosApp/iosApp.entitlements` | Пуши (`aps-environment`; при выкладке в TestFlight Xcode сам ставит production; у App ID `com.akenory.semsovet` включены Push Notifications) и группа приложений `group.com.akenory.semsovet` — общая папка с расширением «Поделиться» (шаг 2.8а) и виджетом (шаг 3.4а) |
| `ShareExtension/` | «Поделиться → Семсовет» (шаг 2.8а): цель `ShareExtension` (пакет `com.akenory.semsovet.share`), `ShareViewController.swift` кладёт ссылку, текст или до пяти картинок в папку `share` группы приложений и открывает `semsovet://share`; приложение забирает папку (`IosShares.kt`) и показывает шторку «В мой список». Своих экранов нет; не открылось приложение — «Готово», присланное заберётся при следующем открытии |
| `ProductsWidget/` | Виджет «Продукты» (шаг 3.4а): цель `ProductsWidget` (пакет `com.akenory.semsovet.widget`, WidgetKit). Приложение пишет снимок «нужно купить» в `widget/products.json` группы приложений (`IosWidget.kt`) и просит перерисовать виджет (`WidgetReloader` в `ContentView.swift`, передаётся из `iOSApp.swift`); с iOS 17 нажатие по плитке дописывает id в `widget/bought`, приложение отметит товар «куплено» при открытии |
| `iosApp/Assets.xcassets` | Значок «7Я» (копия `docs/design/icon/7ya/ios/AppIcon.appiconset`, сборка проверяет, что совпадает) и цвет заставки (фон темы: светлый и тёмный) |

Kotlin-часть для Swift — `shared/ui/src/iosMain/.../ui/ios/MainViewController.kt`, токен пушей — `IosPushes.kt` (вошли — `registerForRemoteNotifications`; разрешения на уведомления тихим пушам не нужно).

## Сборка на Mac

Обычно не нужна: всё собирает GitHub (ниже). Если понадобится:

1. Нужны Xcode, JDK 21 и Android SDK в `local.properties` (`sdk.dir=…`) — Gradle настраивает все модули.
2. Первый раз Kotlin-часть лучше собрать в Терминале: `./gradlew :shared:ui:linkDebugFrameworkIosSimulatorArm64` (качает Kotlin/Native и библиотеки).
3. Открыть `iosApp/iosApp.xcodeproj`, выбрать симулятор iPhone, ▶︎. Фаза «Compile Kotlin Framework» сама зовёт `./gradlew :shared:ui:embedAndSignAppleFrameworkForXcode`.

## TestFlight

Workflow «iPhone» (`.github/workflows/ios.yml`) на машине Mac GitHub:

- **при каждом push** с изменениями в `iosApp/`, `shared/` или Gradle — тесты общего кода на симуляторе iPhone и подписанный архив (проверка, что собирается);
- **из `main` или по кнопке** (Actions → «iPhone» → Run workflow) — ещё и выгрузка в App Store Connect. Через 10–30 минут обработки сборка в TestFlight, внутренняя группа «Семья».

Подпись автоматическая, по ключу App Store Connect API (секреты `ASC_KEY_ID`, `ASC_ISSUER_ID`, `ASC_KEY_P8`). **Ключу нужна роль «Администратор»**: с «Менеджером приложения» архив в ветке собирается и подписывается, а выгрузка падает с «Cloud signing permission error» и «No profiles for 'com.akenory.semsovet'» — Apple не даёт такому ключу облачную подпись для App Store (так было и у Персоналки). Роль готового ключа не меняется — нужен новый: App Store Connect → Пользователи и доступ → Интеграции → App Store Connect API → ключи команды → «+», доступ «Администратор», скачать `.p8` (скачивается один раз); `ASC_ISSUER_ID` остаётся прежним. Приложение в App Store Connect — «Семсовет», Bundle ID `com.akenory.semsovet`. Номер сборки — число коммитов, версия — `MARKETING_VERSION` в `Config.xcconfig`. Серверу приложение называет себя `ios/0.1.<номер сборки>` (major.minor из `MARKETING_VERSION`, третья цифра — номер сборки, как `versionName` Android): по ней сервер решает, показывать ли «Обновите Семсовет».

**Сертификаты.** Машина GitHub каждый раз чистая, и Xcode при архивации создаёт по ключу API новый сертификат «Apple Development»; у Apple их число ограничено. Поэтому в конце каждой сборки шаг «Отзыв временного сертификата» отзывает сертификат этой машины (`.github/scripts/revoke_runner_cert.py`, по серийному номеру из её связки ключей — чужие, в том числе Планово и Персоналки, не трогает). Если сборка всё же упадёт с «maximum number of certificates»: developer.apple.com → Certificates → отозвать старые «Apple Development» с пометкой «Created via API» → перезапустить «iPhone».

**Не ставится на iPhone** («Эта программа бета-тестирования сейчас не принимает новых тестировщиков» и т. п.) — Actions → «TestFlight: проверка» → Run workflow (`.github/workflows/testflight.yml`). Она только читает App Store Connect по тому же ключу и пишет в Summary: сборки и их состояние, группы и сборки в них, людей и непринятые приглашения — и что поправить. Имён, почт и названий групп (кроме «Семьи») не печатает: журнал открытый. Частые причины: человек открыл открытую ссылку **внешней** группы, где ещё нет сборки (внешним её сначала проверяет Apple, а проверяющему нужен вход в приложение — для семьи это лишнее); человек во внутренней группе «Семья», но не нажал «View in TestFlight» в письме-приглашении; человек ещё не принял приглашение в App Store Connect.

**Группа приложений** (шаги 2.8а и 3.4а). Приложение, расширение «Поделиться» и виджет подписаны с группой `group.com.akenory.semsovet`. Ключ App Store Connect API заводить группы и привязывать их к App ID не умеет: архив падает с «Authentication failed: Make sure a bearer token was provided…» и «No profiles for 'com.akenory.semsovet.share'» (проверено 08.12.2026). Поэтому один раз руками, developer.apple.com → Certificates, Identifiers & Profiles: 1) Identifiers → «+» → App Groups → описание «Семсовет», идентификатор `group.com.akenory.semsovet`; 2) Identifiers → App IDs → `com.akenory.semsovet` → галочка App Groups → Configure → отметить `group.com.akenory.semsovet` → Save; 3) Identifiers → «+» → App IDs → App → описание «Семсовет Поделиться», Bundle ID (Explicit) `com.akenory.semsovet.share`, галочка App Groups → Configure → та же группа → Register; 4) то же для `com.akenory.semsovet.widget` («Семсовет Виджет»); 5) Actions → «iPhone» → последний запуск ветки → Re-run jobs. Дальше профили подпись по ключу делает сама.
