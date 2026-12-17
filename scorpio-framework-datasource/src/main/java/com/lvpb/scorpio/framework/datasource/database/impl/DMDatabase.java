package com.lvpb.scorpio.framework.datasource.database.impl;

import com.baomidou.mybatisplus.annotation.DbType;
import com.lvpb.scorpio.framework.datasource.database.AbstractDatabase;

/**
 * 达梦（DM）数据库实现
 *
 * @author lvpb
 * @since 2026-09-08
 */
public class DMDatabase extends AbstractDatabase {

    /** URL 前缀 */
    private static final String URL_PREFIX = "jdbc:dm:";

    /** 默认端口 */
    private static final int DEFAULT_PORT = 5236;

    /** 默认驱动 */
    private static final String DEFAULT_DRIVER = "dm.jdbc.driver.DmDriver";

    /**
     * 返回数据库类型。
     *
     * {@inheritDoc}
     *
     * @return 结果
     */
    @Override
    public DbType getDbType() {
        return DbType.DM;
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
        return "jdbc:dm://" + host + ":" + actualPort + "/" + dbName;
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
        // 达梦兼容 Oracle 的 ALL_TABLES 视图
        return "SELECT TABLE_NAME AS tableName, COMMENTS AS tableComment, "
                + "NULL AS createTime, NUM_ROWS AS dataLength, "
                + "NULL AS indexLength, NUM_ROWS AS tableRows "
                + "FROM ALL_TABLES t "
                + "LEFT JOIN ALL_TAB_COMMENTS c ON t.TABLE_NAME = c.TABLE_NAME "
                + "WHERE t.OWNER = USER AND c.TABLE_TYPE = 'TABLE' "
                + "ORDER BY t.TABLE_NAME";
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
        return "SELECT COLUMN_NAME AS fieldName, DATA_TYPE AS dataType, "
                + "DATA_LENGTH AS dataLength, DATA_SCALE AS dataScale, "
                + "COMMENTS AS fieldComment, "
                + "CASE WHEN COLUMN_NAME IN "
                + "(SELECT COLUMN_NAME FROM ALL_CONS_COLUMNS WHERE TABLE_NAME = '" + tableName.toUpperCase()
                + "' AND CONSTRAINT_TYPE = 'P') THEN 'PRI' ELSE '' END AS columnKey, "
                + "NULLABLE AS nullable, DATA_DEFAULT AS extra "
                + "FROM ALL_TAB_COLUMNS "
                + "WHERE TABLE_NAME = '" + tableName.toUpperCase() + "' "
                + "ORDER BY COLUMN_ID";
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
        return "CREATE SCHEMA \"" + databaseName + "\"";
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
        return "DROP SCHEMA \"" + databaseName + "\" CASCADE";
    }
}
