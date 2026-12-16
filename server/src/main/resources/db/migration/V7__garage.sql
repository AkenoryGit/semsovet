CREATE TABLE garage_car (
    family_id TEXT NOT NULL REFERENCES family(id) ON DELETE CASCADE,
    id TEXT NOT NULL,
    payload TEXT NOT NULL,
    PRIMARY KEY (family_id, id)
);

CREATE TABLE garage_photo (
    family_id TEXT NOT NULL,
    car_id TEXT NOT NULL,
    entry_id TEXT NOT NULL,
    jpeg BYTEA NOT NULL,
    PRIMARY KEY (family_id, car_id, entry_id),
    FOREIGN KEY (family_id, car_id) REFERENCES garage_car(family_id, id) ON DELETE CASCADE
);
