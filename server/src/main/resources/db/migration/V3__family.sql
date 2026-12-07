-- Семья (шаг 1.8, 01-family п. 1.2–1.3 и 1.6, architecture.md п. 3.2): семьи, люди с ролями, приглашения,
-- QR-коды входа без почты, удаление аккаунта через 7 дней. Права на области сервер берёт отсюда.
-- Выложенную миграцию не правят: изменения — только новым файлом следующим номером.

-- Семья. id — 32 знака hex, как у людей. version растёт с каждым изменением состава: по нему телефон
-- узнает, что пора перечитать семью (шаг 1.9).
CREATE TABLE family (
    id         TEXT        PRIMARY KEY,
    name       TEXT        NOT NULL,
    owner_id   TEXT        NOT NULL REFERENCES person (id),
    version    BIGINT      NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Строка person — человек семьи с ролью и он же аккаунт (почта, телефоны): человек состоит в одной семье.
-- Профиль без телефона — строка без почты и телефонов, has_app = false; его ведут взрослые.
-- Вышедший — строка с left_at: его желания остаются семье под этим id, а почта и телефоны переезжают
-- в новую строку без семьи (moved_to — в какую), чтобы новая семья не видела старых желаний и наоборот.
-- notice — почему семьи больше нет («Семью «…» удалил владелец»), пока человек не создал новую.
ALTER TABLE person
    ADD COLUMN family_id TEXT REFERENCES family (id) ON DELETE SET NULL,
    ADD COLUMN role      TEXT,
    ADD COLUMN has_app   BOOLEAN NOT NULL DEFAULT true,
    ADD COLUMN joined_at TIMESTAMPTZ,
    ADD COLUMN left_at   TIMESTAMPTZ,
    ADD COLUMN moved_to  TEXT REFERENCES person (id) ON DELETE SET NULL,
    ADD COLUMN delete_at TIMESTAMPTZ,
    ADD COLUMN notice    TEXT;
CREATE INDEX person_family ON person (family_id, joined_at);
CREATE INDEX person_delete ON person (delete_at) WHERE delete_at IS NOT NULL;

-- Приглашение: одноразовое, 7 дней, отменяется. Код (120 случайных бит) знает только ссылка, здесь — SHA-256.
-- person_id — приглашение на место профиля без телефона: принявший становится этим профилем.
CREATE TABLE invite (
    id         BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    family_id  TEXT        NOT NULL REFERENCES family (id) ON DELETE CASCADE,
    code_hash  BYTEA       NOT NULL UNIQUE,
    role       TEXT        NOT NULL,
    person_id  TEXT        REFERENCES person (id) ON DELETE CASCADE,
    created_by TEXT        NOT NULL REFERENCES person (id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX invite_family ON invite (family_id);

-- QR-код входа без почты («Войти на его телефоне»): 10 минут, один телефон; новый заменяет прежний.
CREATE TABLE login_qr (
    person_id  TEXT        PRIMARY KEY REFERENCES person (id) ON DELETE CASCADE,
    code_hash  BYTEA       NOT NULL UNIQUE,
    created_by TEXT        NOT NULL REFERENCES person (id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL
);

-- Журнал правок — по семьям: области family и menu есть у каждой семьи. Удалили семью — удалился её журнал.
-- Журнал пока пуст: правки в него начнёт писать обмен (шаг 1.9).
ALTER TABLE change_log ADD COLUMN family_id TEXT NOT NULL REFERENCES family (id) ON DELETE CASCADE;
DROP INDEX change_log_scope_seq;
CREATE INDEX change_log_family_seq ON change_log (family_id, seq);
CREATE INDEX change_log_family_scope ON change_log (family_id, scope, seq);
