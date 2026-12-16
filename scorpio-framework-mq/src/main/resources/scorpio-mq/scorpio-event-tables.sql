-- scorpio mq 三表。脚本随 jar 交付，由使用方执行。框架不执行 SQL，也不做自动 DDL。
-- 主键由使用方分配（不写 AUTO_INCREMENT，避免和 CosId 冲突）。
-- 聚合唯一键在 MySQL 下允许多个 NULL 聚合并存。
-- tenant_id 允许空：空租户保持空，不回写成 1。tenant_key 只给唯一索引占位。

CREATE TABLE IF NOT EXISTS scorpio_event_outbox (
    id BIGINT NOT NULL COMMENT '主键（使用方分配，不是数据库自增）',
    tenant_id BIGINT NULL COMMENT '租户ID（可空——空租户保持空，不回写成平台租户）',
    tenant_key BIGINT AS (IFNULL(tenant_id, 0)) STORED COMMENT '唯一键占位，不回写事件租户',
    event_id VARCHAR(64) NOT NULL COMMENT '事件ID（全局唯一——消费幂等依据）',
    event_type VARCHAR(128) NOT NULL COMMENT '事件类型码（@DomainEventType）',
    event_version INT NOT NULL DEFAULT 1 COMMENT '事件协议版本',
    source VARCHAR(64) DEFAULT NULL COMMENT '事件来源标识（业务携带）',
    aggregate_type VARCHAR(64) DEFAULT NULL COMMENT '聚合根类型（空=不参与排序）',
    aggregate_id BIGINT DEFAULT NULL COMMENT '聚合根ID',
    aggregate_sequence BIGINT DEFAULT NULL COMMENT '聚合内序号（scorpio_event_sequence 行锁分配）',
    payload LONGTEXT NOT NULL COMMENT '事件完整JSON（独立零定制协议）',
    checksum CHAR(64) NOT NULL COMMENT '载荷校验和',
    delivery_status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/PROCESSING/DELIVERED/FAILED/DEAD',
    retry_count INT NOT NULL DEFAULT 0 COMMENT '累计重试次数',
    next_retry_time DATETIME DEFAULT NULL COMMENT '退避到期时间（到期待重试池）',
    available_at DATETIME NOT NULL COMMENT '可投递时间（延迟投递闹钟）',
    lock_owner VARCHAR(64) DEFAULT NULL COMMENT '认领实例（租约持有者）',
    lock_time DATETIME DEFAULT NULL COMMENT '认领时间（租约起算）',
    delivered_time DATETIME DEFAULT NULL COMMENT '送达时间（保留清理锚点）',
    last_error VARCHAR(128) DEFAULT NULL COMMENT '最近失败异常类型（不存敏感原文）',
    trace_id VARCHAR(64) DEFAULT NULL COMMENT '链路追踪ID（发布时刻快照）',
    create_by BIGINT DEFAULT NULL COMMENT '创建人（调度线程无身份为NULL——不编造系统用户）',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by BIGINT DEFAULT NULL COMMENT '更新人',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_event_outbox_event (tenant_key, event_id),
    UNIQUE KEY uk_event_outbox_aggregate (tenant_id, aggregate_type, aggregate_id, aggregate_sequence),
    KEY idx_event_outbox_dispatch (delivery_status, available_at, next_retry_time, lock_time, id),
    KEY idx_event_outbox_aggregate (tenant_id, aggregate_type, aggregate_id, aggregate_sequence, delivery_status),
    KEY idx_event_outbox_cleanup (delivered_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '领域事件Outbox（框架投递台账）';

CREATE TABLE IF NOT EXISTS scorpio_event_sequence (
    tenant_id BIGINT NOT NULL COMMENT '租户ID',
    aggregate_type VARCHAR(64) NOT NULL COMMENT '聚合根类型',
    aggregate_id BIGINT NOT NULL COMMENT '聚合根ID',
    last_sequence BIGINT NOT NULL DEFAULT 0 COMMENT '已分配的最后一个序号（UPDATE +1 后 SELECT）',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (tenant_id, aggregate_type, aggregate_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '领域事件聚合序号（行锁取号器）';

CREATE TABLE IF NOT EXISTS scorpio_event_inbox (
    tenant_id BIGINT NULL COMMENT '租户ID（可空——空租户保持空）',
    tenant_key BIGINT AS (IFNULL(tenant_id, 0)) STORED COMMENT '主键占位，不回写事件租户',
    consumer_name VARCHAR(128) NOT NULL COMMENT '消费者标识（业务自定义，如 order-stock-consumer）',
    event_id VARCHAR(64) NOT NULL COMMENT '事件ID（幂等键）',
    consumed_time DATETIME NOT NULL COMMENT '首次消费时间',
    PRIMARY KEY (tenant_key, consumer_name, event_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '领域事件消费收件箱（可选幂等辅助）';
