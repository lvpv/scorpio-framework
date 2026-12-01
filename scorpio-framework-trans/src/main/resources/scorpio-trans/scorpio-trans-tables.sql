-- scorpio trans 两表（33 号 Q9——auto-ddl 随 jar；每列可溯源裁决号；
-- 装配条件：dict-store-enabled 开启[缺省 false——A 场景零表]）

CREATE TABLE IF NOT EXISTS scorpio_dict_type (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    dict_type VARCHAR(64) NOT NULL COMMENT '类型编码（@TranslateField.dictType 引用锚）',
    dict_name VARCHAR(128) NOT NULL,
    dict_group VARCHAR(64) NOT NULL DEFAULT '' COMMENT '分组（管理标签非业务实体——独立表成本不对等）',
    remark VARCHAR(255) DEFAULT NULL,
    enabled TINYINT NOT NULL DEFAULT 1,
    create_by BIGINT DEFAULT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_by BIGINT DEFAULT NULL,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    del_flag BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_dict_type (tenant_id, dict_type)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '字典类型（分组的注册锚）';

CREATE TABLE IF NOT EXISTS scorpio_dict_data (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    dict_type VARCHAR(64) NOT NULL,
    dict_value VARCHAR(64) NOT NULL COMMENT '字典值（租户+类型内唯一）',
    dict_label VARCHAR(128) NOT NULL COMMENT '字典标签（翻译产物）',
    style_type VARCHAR(32) DEFAULT NULL COMMENT '预设样式（default/primary/success/warning/danger——前端 tag 直接映射）',
    color VARCHAR(32) DEFAULT NULL COMMENT '自定义色值（#FF5733——styleType 不够用时；空用 styleType）',
    sort INT NOT NULL DEFAULT 0 COMMENT '排序（allLabels 保序锚）',
    is_default TINYINT NOT NULL DEFAULT 0 COMMENT '表单缺省值（新增表单默认选）',
    enabled TINYINT NOT NULL DEFAULT 1,
    create_by BIGINT DEFAULT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_by BIGINT DEFAULT NULL,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    del_flag BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_dict_data (tenant_id, dict_type, dict_value),
    KEY idx_dict_data_type (tenant_id, dict_type, enabled)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '字典数据（值-标签-样式对——颜色双列数据配置非代码）';
