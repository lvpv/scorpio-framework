package com.lvpb.scorpio.framework.datasource.database.impl;

import com.baomidou.mybatisplus.annotation.DbType;
import com.lvpb.scorpio.framework.datasource.database.AbstractDatabase;

/**
 * PostgreSQL 数据库实现
 *
 * @author lvpb
 * @date 2026-09-08
 */
public class PostgreSQLDatabase extends AbstractDatabase {

    /** URL 前缀 */
    private static final String URL_PREFIX = "jdbc:postgresql:";

    /** 默认端口 */
    private static final int DEFAULT_PORT = 5432;

    /** 默认驱动 */
    private static final String DEFAULT_DRIVER = "org.postgresql.Driver";

    @Override
    public DbType getDbType() {
        return DbType.POSTGRE_SQL;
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
        return "jdbc:postgresql://" + host + ":" + actualPort + "/" + dbName;
    }

    @Override
    public String getValidationQuery() {
        return "SELECT 1";
    }

    @Override
    public String getTablesSql() {
        return "SELECT t.table_name AS tableName, d.description AS tableComment, "
                + "NULL AS createTime, pg_total_relation_size(t.table_name) AS dataLength, "
                + "NULL AS indexLength, c.reltuples AS tableRows "
                + "FROM information_schema.tables t "
                + "LEFT JOIN pg_description d ON d.objoid = "
                + "(SELECT oid FROM pg_class WHERE relname = t.table_name) AND d.objsubid = 0 "
                + "LEFT JOIN pg_class c ON c.relname = t.table_name "
                + "WHERE t.table_schema = 'public' AND t.table_type = 'BASE TABLE' "
                + "ORDER BY t.table_name";
    }

    @Override
    public String getFieldsSql(String tableName) {
        return "SELECT column_name AS fieldName, data_type AS dataType, "
                + "character_maximum_length AS dataLength, numeric_scale AS dataScale, "
                + "col_description((table_oid), ordinal_position) AS fieldComment, "
                + "CASE WHEN pk.column_name IS NOT NULL THEN 'PRI' ELSE '' END AS columnKey, "
                + "is_nullable AS nullable, column_default AS extra "
                + "FROM information_schema.columns c "
                + "LEFT JOIN (SELECT kcu.column_name FROM information_schema.table_constraints tc "
                + "JOIN information_schema.key_column_usage kcu "
                + "ON tc.constraint_name = kcu.constraint_name "
                + "WHERE tc.constraint_type = 'PRIMARY KEY' AND tc.table_name = '" + tableName + "') pk "
                + "ON c.column_name = pk.column_name "
                + "WHERE c.table_name = '" + tableName + "' "
                + "ORDER BY c.ordinal_position";
    }

    @Override
    public String getUrlPrefix() {
        return URL_PREFIX;
    }

    @Override
    public String createDatabaseSql(String databaseName) {
        return "CREATE DATABASE \"" + databaseName + "\" ENCODING 'UTF8'";
    }

    @Override
    public String dropDatabaseSql(String databaseName) {
        return "DROP DATABASE IF EXISTS \"" + databaseName + "\"";
    }
}
