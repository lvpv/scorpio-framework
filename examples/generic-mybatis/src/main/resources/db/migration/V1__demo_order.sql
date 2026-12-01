CREATE TABLE demo_order (
    id          BIGINT       NOT NULL PRIMARY KEY,
    title       VARCHAR(128) NOT NULL,
    create_time TIMESTAMP,
    create_by   BIGINT,
    update_time TIMESTAMP,
    update_by   BIGINT,
    del_flag    BIGINT       NOT NULL DEFAULT 0
);
