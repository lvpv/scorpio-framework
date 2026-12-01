package com.lvpb.scorpio.framework.datasource.database.impl;

import com.baomidou.mybatisplus.annotation.DbType;
import com.lvpb.scorpio.framework.datasource.database.AbstractDatabase;

/**
 * 人大金仓（KingbaseES）数据库实现
 *
 * <p>兼容 PostgreSQL 协议，元数据查询 SQL 复用 PostgreSQL 语法。
 *
 * @author lvpb
 * @date 2026-09-08
 */
public class KingbaseDatabase extends AbstractDatabase {

    /** URL 前缀 */
    private static final String URL_PREFIX = "jdbc:kingbase8:";

    /** 默认端口 */
    private static final int DEFAULT_PORT = 54321;

    /** 默认驱动 */
    private static final String DEFAULT_DRIVER = "com.kingbase8.Driver";

    @Override
    public DbType getDbType() {
        return DbType.KINGBASE_ES;
    }

    @Override
    public String getDefaultDriver() {
        return DEFAULT_DRIVER;
    }

    @Override
    public int getDefaultPort() {
        return DEFAULT_PORT;
    }

    @Override
    public String getConnUrl(String host, int port, String dbName) {
        int actualPort = port == 0 ? DEFAULT_PORT : port;
        return "jdbc:kingbase8://" + host + ":" + actualPort + "/" + dbName
                + "?currentSchema=public";
    }

    @Override
    public String getValidationQuery() {
        return "SELECT 1";
    }

    @Override
    public String getTablesSql() {
        // 金仓兼容 PostgreSQL 的 information_schema
        return "SELECT table_name AS tableName, NULL AS tableComment, "
                + "NULL AS createTime, pg_total_relation_size(table_name) AS dataLength, "
                + "NULL AS indexLength, NULL AS tableRows "
                + "FROM information_schema.tables "
                + "WHERE table_schema = 'public' AND table_type = 'BASE TABLE' "
                + "ORDER BY table_name";
    }

    @Override
    public String getFieldsSql(String tableName) {
        return "SELECT column_name AS fieldName, data_type AS dataType, "
                + "character_maximum_length AS dataLength, numeric_scale AS dataScale, "
                + "NULL AS fieldComment, "
                + "CASE WHEN column_name IN (SELECT kcu.column_name "
                + "FROM information_schema.table_constraints tc "
                + "JOIN information_schema.key_column_usage kcu "
                + "ON tc.constraint_name = kcu.constraint_name "
                + "WHERE tc.constraint_type = 'PRIMARY KEY' AND tc.table_name = '" + tableName + "') "
                + "THEN 'PRI' ELSE '' END AS columnKey, "
                + "is_nullable AS nullable, column_default AS extra "
                + "FROM information_schema.columns "
                + "WHERE table_name = '" + tableName + "' "
                + "ORDER BY ordinal_position";
    }

    @Override
    public String getUrlPrefix() {
        return URL_PREFIX;
    }
}
