-- Журнал правок (architecture.md п. 3.3, шаг 1.5): каждая принятая правка одного поля — строка с номером
-- по порядку. Телефоны забирают чужие правки по номерам (/sync/pull, шаг 1.9), новые области — по области.
-- Выложенную миграцию не правят: изменения — только новым файлом следующим номером.
CREATE TABLE change_log (
    seq         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    scope       TEXT        NOT NULL,
    entity      TEXT        NOT NULL,
    record_id   TEXT        NOT NULL,
    field       TEXT        NOT NULL,
    value       TEXT,
    hlc         TEXT        NOT NULL,
    -- Кто прислал: id человека семьи (вход — шаг 1.7).
    author      TEXT        NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Догрузка области целиком: телефону дали доступ к папке или списку.
CREATE INDEX change_log_scope_seq ON change_log (scope, seq);
