# Сервер «Семсовета»

Ktor 3, Java 21, PostgreSQL 16 + Flyway (`docs/architecture.md` п. 6). Один файл `semsovet-server.jar`, на VPS — служба `semsovet.service` за Caddy (`deploy/README.md`). Что ходит между телефоном и сервером, описано один раз — в `shared/core/.../core/wire/` (JSON, классы `@Serializable`): сервер и приложение разойтись не могут.

## Настройки

Переменные окружения (`ServerConfig.kt`; на VPS их пишет `deploy/setup.sh` в `/etc/semsovet/semsovet.env`):

| Переменная | Что |
| --- | --- |
| `SEMSOVET_DB_URL`, `SEMSOVET_DB_USER`, `SEMSOVET_DB_PASSWORD` | База |
| `SEMSOVET_HOST`, `SEMSOVET_PORT` | Где слушать, по умолчанию `127.0.0.1:8100` |
| `SEMSOVET_SMTP_HOST`, `_PORT` (465), `_TLS` (`ssl`, `starttls`, `none`; по умолчанию по порту), `_USER`, `_PASSWORD`, `SEMSOVET_MAIL_FROM` | Ящик для писем с кодами — ящик Планово на Mail.ru. Нет ящика — `/auth/code` отвечает `mail_disabled` |
| `SEMSOVET_MIN_ANDROID`, `SEMSOVET_MIN_IOS` | Самая старая версия приложения («0.1.42»); старее — 426 `update_required` «Обновите Семсовет». Не заданы — любая |

## Запросы

Каждый запрос телефона несёт заголовок **`X-Semsovet-Client: android/0.1.42`** (или `ios/0.1.42`; у обоих последняя цифра — номер сборки, число коммитов): без него — 400 `no_client`, со старой версией — 426 `update_required`. Вошедший телефон добавляет **`Authorization: Bearer <токен>`**; токен не действует — 401 `unauthorized` (телефон стирает свои данные и показывает вход).

Ошибка — всегда JSON `ErrorBody`: `{"code": "too_many", "message": "Слишком часто — попробуйте через 42 секунды", "retryAfter": 42}`. `message` — текст для человека, его приложение показывает как есть; `code` — для решений приложения (`ErrorCodes`). У 429 — ещё заголовок `Retry-After`. Запрос больше 64 КБ — 413 `too_large`.

### Вход (шаг 1.7, `docs/spec/01-family.md` п. 1.1)

| Запрос | Тело → ответ | Ошибки |
| --- | --- | --- |
| `POST /auth/code` | `{"email"}` → `{"resendSeconds": 60, "validMinutes": 10}`; на почту — письмо с кодом из 6 цифр | `invalid_email`; `too_many` — на адрес раз в минуту и 5 в час, с одного IP 20 в час, всего 200 в сутки; `mail_disabled`, `mail_failed` (письмо не ушло — можно сразу ещё раз) |
| `POST /auth/verify` | `{"email", "code", "deviceName"}` → `{"token", "account": {"personId", "email", "name", "deleteAt"?}}` | `wrong_code` («Осталось попыток: 3»), `code_expired` — код устарел, уже использован, заменён новым или кончились 5 попыток |
| `GET /auth/me` | → `account` | `unauthorized` |
| `GET /auth/devices` | → `{"devices": [{"id", "name", "platform", "signedInAt", "lastSeenAt", "current"}]}`: этот телефон первым, время — миллисекунды UTC, «на связи» — с точностью до часа | `unauthorized` |
| `DELETE /auth/devices/{id}` | → `{"ok": true}`: выйти на своём телефоне, например потерянном | `device_not_found` — уже вышел или чужой |
| `POST /auth/logout` | → `{"ok": true}`: выйти на этом телефоне | `unauthorized` |

Устройство: `Auth.kt` (коды, токены, люди и телефоны), `AuthRoutes.kt` (адреса), `Mail.kt` и `Smtp.kt` (письма), миграция `V2__auth.sql`.

- **Код** — 6 цифр, 10 минут, 5 попыток, одноразовый; новый код заменяет прежний. В базе — SHA-256 от «почта:код».
- **Токен** — `ss1_` и 32 случайных байта; в базе только SHA-256. Свой на каждом телефоне, не устаревает: потерянный телефон выводят из «Мои телефоны».
- **Человек** заводится при первом входе с его почтой; его id (32 знака hex) — тот же, что в записях семьи и в `change_log.author`. Почта — ключ входа маленькими буквами: «Pasha@Example.com» и «pasha@example.com» — один человек.
- **Адрес телефона для предела** — последний в `X-Forwarded-For` (его дописывает Caddy).
- В журнал службы пишутся только код ответа, метод и путь: почты, кодов и токенов там нет.

### Семья (шаг 1.8, `docs/spec/01-family.md` п. 1.2–1.3 и 1.6)

Все запросы — от вошедшего телефона, кроме `GET /invites/{code}`, `POST /auth/qr` и `POST /auth/invite` (только `X-Semsovet-Client`). Всё, что меняет семью, отвечает её новым состоянием **`FamilyState`**: `{"account", "family", "notice"}`. `family` — `{"id", "name", "ownerId", "version", "members": [{"id", "name", "role", "hasApp", "joinedAt", "left", "deleteAt"}], "invites": [{"id", "role", "createdBy", "expiresAt", "personId"}]}` или нет, если человек не в семье (тогда `notice` — почему: «Семью «…» удалил владелец», «Вас удалили из семьи «…»»). Роли — `adult`, `child`, `relative`. Приглашения, которые ждут ответа, видят только взрослые. `version` растёт с каждым изменением состава.

| Запрос | Тело → ответ | Кто может и ошибки |
| --- | --- | --- |
| `GET /family` | → `FamilyState` | — |
| `POST /family` | `{"familyName", "name"}` → `FamilyState` | создатель — взрослый и владелец; `already_in_family`, `invalid_name` |
| `PATCH /family` | `{"familyName"}` → `FamilyState` | взрослый |
| `DELETE /family` | → `FamilyState` | владелец; у остальных — `notice` |
| `POST /family/invites` | `{"role", "personId"?}` → `{"link", "role", "expiresAt", "state"}` | взрослый; ссылка показывается один раз; `personId` — отдать профиль без телефона (роль — его); `limit` — 10 ждут ответа или 30 человек |
| `DELETE /family/invites/{id}` | → `FamilyState` | взрослый; `invite_not_found` |
| `GET /invites/{code}` | → `{"familyName", "invitedBy", "role", "personName"?}` | без входа; `invite_not_found` |
| `POST /family/join` | `{"code", "name"}` → `FamilyState` | вошедший по почте, не в семье; `name` — если ещё не назвался; на профиль — `account.personId` становится id профиля; `already_in_family`, `invite_not_found` |
| `POST /auth/invite` | `{"code", "deviceName", "name"}` → `{"token", "account"}` | без почты, только приглашение ребёнка; иначе `email_needed` |
| `POST /family/profiles` | `{"name", "role"}` → `FamilyState` | взрослый; человек без приложения |
| `PATCH /family/members/{id}` | `{"name"?, "role"?}` → `FamilyState` | роль — взрослый, владелец всегда взрослый; имя — сам или взрослый для ребёнка и профиля без телефона |
| `DELETE /family/members/{id}?forget=true` | → `FamilyState` | взрослый, не владельца и не себя; человек — «вышел», с `forget` или уже вышедший — стёрт с желаниями |
| `POST /family/members/{id}/login` | → `{"link", "expiresAt"}` | взрослый, для человека без почты: QR-код входа на 10 минут, новый заменяет прежний |
| `POST /auth/qr` | `{"code", "deviceName"}` → `{"token", "account"}` | без входа; одноразовый; `invite_not_found` |
| `POST /family/leave` | `{"forget"}` → `FamilyState` | не владелец; `account.personId` — новый |
| `POST /family/owner` | `{"personId"}` → `FamilyState` | владелец — взрослому со своим телефоном |
| `DELETE /auth/account` | → `FamilyState` с `account.deleteAt` | удаление через 7 дней; повтор срок не сдвигает |
| `POST /auth/account/restore` | → `FamilyState` | отменить удаление |

Чего нельзя по правилам — 403 `forbidden` с текстом из `FamilyRules` (`shared/core`): те же правила телефон использует, чтобы не показывать лишних кнопок. Нет семьи — 404 `no_family`, чужой человек — 404 `member_not_found`.

Устройство: `Families.kt` (вся логика), `FamilyRoutes.kt` (адреса), `Pages.kt` (страницы по ссылкам), миграция `V3__family.sql`; правила и ссылки — `core/family/FamilyRules.kt` и `Links.kt`, JSON — `core/wire/Family.kt`.

- **Строка `person` — и человек семьи, и аккаунт.** Человек состоит в одной семье. Профиль без телефона — строка без почты и телефонов (`has_app = false`). Уходит из семьи (сам или его удалили) — строка остаётся семье с пометкой «вышел»: желания живут под прежним id, а почта и телефоны переезжают в новую строку без семьи (`moved_to`). Так новая семья не увидит старых желаний, а старая — новых; телефон узнаёт об этом по новому `account.personId`.
- **Отдать профиль:** приглашение с `personId` — принявший становится этим профилем, почта и телефоны переезжают к нему, пустая строка, заведённая при входе, стирается. Вход по QR-коду делает то же для человека без почты.
- **Коды** приглашений и QR-входа — 24 знака base32 (120 случайных бит), в базе только SHA-256: подобрать нельзя, поэтому пределов попыток нет. В журнал службы код не попадает — путь пишется с «…» вместо кода (`logPath`).
- **Удаление аккаунта** — через 7 дней. Чистка раз в час (и при запуске): телефоны выходят, человек стирается из семьи с желаниями — и из семей, откуда вышел раньше. Владелец передаёт семью взрослому со своим телефоном, кто в ней дольше всех; такого нет — семья удаляется, у остальных — `notice`. Голоса и папки сейфа добавят шаги подарков и сейфа.
- **Удаление семьи** — сразу: аккаунты людей остаются без семьи с `notice`, профили без телефона, вышедшие, приглашения и журнал семьи стираются.
- **Журнал правок — по семьям** (`change_log.family_id`): области `family` и `menu` есть у каждой семьи. Права на области для обмена (шаг 1.9) — `Families.access`.

### Страницы по ссылкам

- `GET /i/{code}` — «Вас зовут в Семсовет»: APK из «Последней сборки», TestFlight для iPhone, кнопка «Открыть в Семсовете» (`semsovet://i/<код>`). Действует ли код и что за семья, страница не говорит: ссылку открывают и роботы мессенджеров для превью.
- `GET /q/{code}` — то же для QR-кода входа без почты (`semsovet://q/<код>`).
- Неполная ссылка — 404 «Ссылка неполная».

### Прочее

- `GET /health` (и `HEAD`) — «ok», версия сборки и схемы; 503, если база не отвечает.

## Тесты

`./gradlew :server:test` — на настоящем PostgreSQL 16, адрес в `SEMSOVET_TEST_DB_URL` (`CLAUDE.md` → «Сборка»). Почта в тестах входа — в памяти (`AuthTest`), письмо целиком — через поддельный SMTP (`SmtpTest`). Семья — `FamilyTest`: каждая роль, приглашения, QR-вход, выход, удаление семьи и аккаунта, права на области.
