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
| `POST /auth/verify` | `{"email", "code", "deviceName"}` → `{"token", "account": {"personId", "email", "name"}}` | `wrong_code` («Осталось попыток: 3»), `code_expired` — код устарел, уже использован, заменён новым или кончились 5 попыток |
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

### Прочее

- `GET /health` (и `HEAD`) — «ok», версия сборки и схемы; 503, если база не отвечает.

## Тесты

`./gradlew :server:test` — на настоящем PostgreSQL 16, адрес в `SEMSOVET_TEST_DB_URL` (`CLAUDE.md` → «Сборка»). Почта в тестах входа — в памяти (`AuthTest`), письмо целиком — через поддельный SMTP (`SmtpTest`).
