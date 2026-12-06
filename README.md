# Семсовет

![Варианты иконки](docs/design/icon/concepts.png)

Семейное приложение «всё для дома в одном»: списки желаний с тайным голосованием за подарки, покупки, меню и хотелки, семейный сейф документов. Android (Galaxy Z Fold) и iPhone, общие данные через свой сервер. Kotlin Multiplatform, Compose, Ktor, PostgreSQL.

- [Концепция](docs/concept.md) — что это, для кого, принципы, разделы
- [ТЗ по разделам](docs/spec/README.md) — подарки, покупки, меню, сейф, семья, главная
- [Как устроено](docs/architecture.md) — стек, обмен данными, защита сейфа, сервер
- [Дизайн](docs/design.md) — стиль, палитра, иконка, макеты
- [План работ](docs/plan.md) — этапы и шаги, отмечены сделанные
- [Ход работ](PROGRESS.md) — где остановились, что ждёт решения, следующий шаг

## Статус

Этап 1 — каркас: приложение для Android собирается, вкладки пустые. Свежий APK для Android — в [релизе «Последняя сборка»](https://github.com/AkenoryGit/semsovet/releases/tag/latest-build).

Сборка: `./gradlew check :androidApp:assembleDebug` (Java 21, Android SDK).
