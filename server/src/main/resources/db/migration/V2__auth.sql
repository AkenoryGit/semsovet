-- Вход (шаг 1.7, 01-family п. 1.1, architecture.md п. 6): люди, их телефоны с токенами, коды из писем.
-- Выложенную миграцию не правят: изменения — только новым файлом следующим номером.

-- Человек. id — тот же, что у человека в записях семьи и в change_log.author (32 знака hex, core/sync/Ids).
-- Почта — ключ входа маленькими буквами; у ребёнка, входящего по QR, и у профиля без телефона её нет (шаг 1.8).
-- Семью и роль добавит шаг 1.8.
CREATE TABLE person (
    id         TEXT        PRIMARY KEY,
    email      TEXT        UNIQUE,
    name       TEXT        NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Телефон, на котором человек вошёл («Мои телефоны»). Токен знает только телефон, здесь — его SHA-256:
-- по копии базы не войти. Выйти на телефоне — удалить строку.
CREATE TABLE device (
    id           BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    person_id    TEXT        NOT NULL REFERENCES person (id) ON DELETE CASCADE,
    token_hash   BYTEA       NOT NULL UNIQUE,
    platform     TEXT        NOT NULL,
    name         TEXT        NOT NULL,
    app_version  TEXT        NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- Последний раз на связи — обновляется не чаще раза в час.
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX device_person ON device (person_id);

-- Код из письма: один действующий на адрес, в базе — SHA-256 от «почта:код», 10 минут, 5 попыток.
CREATE TABLE login_code (
    email      TEXT        PRIMARY KEY,
    code_hash  BYTEA       NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    attempts   INT         NOT NULL DEFAULT 0
);

-- Отправленные письма с кодами — для пределов: на адрес раз в минуту и 5 в час, с одного IP 20 в час,
-- всего 200 в сутки. Старше суток стираются.
CREATE TABLE login_send (
    email   TEXT        NOT NULL,
    ip      TEXT,
    sent_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX login_send_email ON login_send (email, sent_at);
CREATE INDEX login_send_ip ON login_send (ip, sent_at);
CREATE INDEX login_send_time ON login_send (sent_at);
