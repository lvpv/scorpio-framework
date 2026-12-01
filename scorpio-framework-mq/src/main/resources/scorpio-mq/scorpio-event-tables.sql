-- scorpio mq 三表 DDL（27 号 Q2 裁决——随 jar 资源交付，装配期 auto-ddl 执行 CREATE IF NOT EXISTS；
-- 无 DDL 权限部署由 DBA 手工执行本脚本，置 scorpio.mq.outbox.auto-ddl=false）
-- 表为框架运行时设施（业务只读不写）：不继承租户插件改写（tenant_id 为框架自管普通列）、
-- 运行时中间表不使用逻辑删除（成功记录由保留任务物理清理、死信保留待人工处置）。

CREATE TABLE IF NOT EXISTS scorpio_event_outbox (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键（自增——投递顺序天然有序）',
    tenant_id BIGINT NOT NULL COMMENT '租户ID（框架自管普通列——非租户插件管辖）',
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
    UNIQUE KEY uk_event_outbox_event (tenant_id, event_id),
    KEY idx_event_outbox_dispatch (delivery_status, available_at, next_retry_time, lock_time, id),
    KEY idx_event_outbox_aggregate (tenant_id, aggregate_type, aggregate_id, aggregate_sequence, delivery_status),
    KEY idx_event_outbox_cleanup (delivered_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '领域事件Outbox（框架投递台账）';

CREATE TABLE IF NOT EXISTS scorpio_event_sequence (
    tenant_id BIGINT NOT NULL COMMENT '租户ID',
    aggregate_type VARCHAR(64) NOT NULL COMMENT '聚合根类型',
    aggregate_id BIGINT NOT NULL COMMENT '聚合根ID',
    last_sequence BIGINT NOT NULL DEFAULT 0 COMMENT '当前已分配序号（行锁递增）',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (tenant_id, aggregate_type, aggregate_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '领域事件聚合序号（行锁取号器）';

CREATE TABLE IF NOT EXISTS scorpio_event_inbox (
    tenant_id BIGINT NOT NULL COMMENT '租户ID',
    consumer_name VARCHAR(128) NOT NULL COMMENT '消费者标识（业务自定义，如 order-stock-consumer）',
    event_id VARCHAR(64) NOT NULL COMMENT '事件ID（幂等键）',
    consumed_time DATETIME NOT NULL COMMENT '首次消费时间',
    PRIMARY KEY (tenant_id, consumer_name, event_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '领域事件消费收件箱（可选幂等辅助）';
