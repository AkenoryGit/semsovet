-- Списки покупок (шаг 3.1, 03-shopping п. 3.1, architecture.md п. 3.2): кто какой список видит. От этого зависит,
-- на какие телефоны уходит область shop:<список>, поэтому состав — здесь, а не в журнале. Название и значок списка —
-- запись shop_list в самой области. «Продукты» (id products) есть у каждой семьи и без строки; строка с этим id —
-- если у «Продуктов» поменяли состав. members — id людей через запятую; NULL — вся семья без родственников,
-- и новые люди семьи тоже. Выложенную миграцию не правят: изменения — только новым файлом следующим номером.
CREATE TABLE shop_list (
    family_id  TEXT        NOT NULL REFERENCES family (id) ON DELETE CASCADE,
    id         TEXT        NOT NULL,
    members    TEXT,
    created_by TEXT        REFERENCES person (id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (family_id, id)
);
