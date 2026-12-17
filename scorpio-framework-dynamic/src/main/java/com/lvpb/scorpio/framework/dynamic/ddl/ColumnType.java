package com.lvpb.scorpio.framework.dynamic.ddl;

/**
 * 动态表列类型（跨方言抽象——DDL Builder 再映射具体 SQL 类型）。
 */
public enum ColumnType {
    BIGINT,
    INT,
    VARCHAR,
    TEXT,
    DECIMAL,
    BOOLEAN,
    /** ANSI TIMESTAMP；MySQL 映射为 DATETIME(3)。 */
    TIMESTAMP,
    /** 显式日期时间；MySQL 为 DATETIME(3)，ANSI 为 TIMESTAMP。 */
    DATETIME
}
