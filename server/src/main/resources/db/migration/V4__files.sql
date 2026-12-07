-- Файлы (шаг 2.2, architecture.md п. 4): фото желаний, позже — сканы сейфа. Сам файл — на диске
-- (SEMSOVET_FILES_DIR/<id>), здесь — чей он и какой области: сервер отдаёт его только тем, кому область видна.
-- Файл не меняется никогда: новое фото — новый id. Удалили семью — строки уходят вместе с ней, а файлы
-- без строки стирает ежечасная чистка.
CREATE TABLE file (
    id         TEXT        PRIMARY KEY,
    family_id  TEXT        NOT NULL REFERENCES family (id) ON DELETE CASCADE,
    scope      TEXT        NOT NULL,
    size       BIGINT      NOT NULL,
    sha256     TEXT        NOT NULL,
    mime       TEXT        NOT NULL,
    created_by TEXT        REFERENCES person (id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX file_family ON file (family_id);
