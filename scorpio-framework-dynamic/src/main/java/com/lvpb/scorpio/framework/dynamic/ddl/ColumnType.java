package com.lvpb.scorpio.framework.dynamic.ddl;

/**
 * 动态表列类型（跨方言抽象——DDL Builder 再映射具体 SQL 类型）。
 *
 * @author lvpb
 * @since 2026-12-17
 */
public enum ColumnType {
    /** 长整数。 */
    BIGINT,
    /** 整数。 */
    INT,
    /** 变长字符串。 */
    VARCHAR,
    /** 长文本。 */
    TEXT,
    /** 定点小数。 */
    DECIMAL,
    /** 布尔。 */
    BOOLEAN,
    /** ANSI TIMESTAMP；MySQL 映射为 DATETIME(3)。 */
    TIMESTAMP,
    /** 显式日期时间；MySQL 为 DATETIME(3)，ANSI 为 TIMESTAMP。 */
    DATETIME
}
