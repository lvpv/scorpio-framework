package com.lvpb.scorpio.framework.datasource.database.impl;

import com.baomidou.mybatisplus.annotation.DbType;
import com.lvpb.scorpio.framework.datasource.database.AbstractDatabase;

/**
 * PostgreSQL 数据库实现
 *
 * @author lvpb
 * @since 2026-09-08
 */
public class PostgreSQLDatabase extends AbstractDatabase {

    /** URL 前缀 */
    private static final String URL_PREFIX = "jdbc:postgresql:";

    /** 默认端口 */
    private static final int DEFAULT_PORT = 5432;

    /** 默认驱动 */
    private static final String DEFAULT_DRIVER = "org.postgresql.Driver";

    /**
     * 返回数据库类型。
     *
     * {@inheritDoc}
     *
     * @return 结果
     */
    @Override
    public DbType getDbType() {
        return DbType.POSTGRE_SQL;
    }

    /**
     * 返回默认 JDBC 驱动类名。
     *
     * {@inheritDoc}
     *
     * @return 文本
     */
    @Override
    public String getDefaultDriver() {
        return DEFAULT_DRIVER;
    }

    /**
     * 返回默认端口。
     *
     * {@inheritDoc}
     *
     * @return 数值
     */
    @Override
    public int getDefaultPort() {
        return DEFAULT_PORT;
    }

    /**
     * 按主机、端口和库名拼接 JDBC URL。
     *
     * {@inheritDoc}
     *
     * @param host 主机
     * @param port 端口
     * @param dbName 库名称
     * @return 文本
     */
    @Override
    public String getConnUrl(String host, int port, String dbName) {
        int actualPort = port == 0 ? DEFAULT_PORT : port;
        return "jdbc:postgresql://" + host + ":" + actualPort + "/" + dbName;
    }

    /**
     * 返回检测连接是否可用的 SQL。
     *
     * {@inheritDoc}
     *
     * @return 文本
     */
    @Override
    public String getValidationQuery() {
        return "SELECT 1";
    }

    /**
     * 返回查询表清单的 SQL。
     *
     * {@inheritDoc}
     *
     * @return 文本
     */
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

    /**
     * 返回查询表字段的 SQL。
     *
     * {@inheritDoc}
     *
     * @param tableName 表名称
     * @return 文本
     */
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

    /**
     * 返回本方言识别的 JDBC URL 前缀。
     *
     * {@inheritDoc}
     *
     * @return 文本
     */
    @Override
    public String getUrlPrefix() {
        return URL_PREFIX;
    }

    /**
     * 返回创建数据库的 SQL。
     *
     * {@inheritDoc}
     *
     * @param databaseName 数据库名称
     * @return 文本
     */
    @Override
    public String createDatabaseSql(String databaseName) {
        return "CREATE DATABASE \"" + databaseName + "\" ENCODING 'UTF8'";
    }

    /**
     * 返回删除数据库的 SQL。
     *
     * {@inheritDoc}
     *
     * @param databaseName 数据库名称
     * @return 文本
     */
    @Override
    public String dropDatabaseSql(String databaseName) {
        return "DROP DATABASE IF EXISTS \"" + databaseName + "\"";
    }
}
