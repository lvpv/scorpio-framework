CREATE TABLE demo_ticket (
    id          BIGINT       NOT NULL PRIMARY KEY,
    title       VARCHAR(128) NOT NULL,
    tenant_id   BIGINT       NOT NULL,
    create_time TIMESTAMP,
    create_by   BIGINT,
    update_time TIMESTAMP,
    update_by   BIGINT,
    del_flag    BIGINT       NOT NULL DEFAULT 0
);
