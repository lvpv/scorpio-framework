package com.lvpb.scorpio.framework.datasource.database.impl;

import com.baomidou.mybatisplus.annotation.DbType;
import com.lvpb.scorpio.framework.datasource.database.AbstractDatabase;

/**
 * MySQL 数据库实现
 *
 * @author lvpb
 * @since 2026-09-08
 */
public class MySQLDatabase extends AbstractDatabase {

    /** URL 前缀 */
    private static final String URL_PREFIX = "jdbc:mysql:";

    /** 默认端口 */
    private static final int DEFAULT_PORT = 3306;

    /** 默认驱动 */
    private static final String DEFAULT_DRIVER = "com.mysql.cj.jdbc.Driver";

    /**
     * 返回数据库类型。
     *
     * {@inheritDoc}
     *
     * @return 结果
     */
    @Override
    public DbType getDbType() {
        return DbType.MYSQL;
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
        return "jdbc:mysql://" + host + ":" + actualPort + "/" + dbName
                + "?useUnicode=true&characterEncoding=UTF-8&useSSL=false"
                + "&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true";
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
        return "SELECT TABLE_NAME AS tableName, TABLE_COMMENT AS tableComment, "
                + "CREATE_TIME AS createTime, DATA_LENGTH AS dataLength, "
                + "INDEX_LENGTH AS indexLength, TABLE_ROWS AS tableRows "
                + "FROM information_schema.TABLES "
                + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_TYPE = 'BASE TABLE' "
                + "ORDER BY TABLE_NAME";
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
                + "CHARACTER_MAXIMUM_LENGTH AS dataLength, NUMERIC_SCALE AS dataScale, "
                + "COLUMN_COMMENT AS fieldComment, COLUMN_KEY AS columnKey, "
                + "IS_NULLABLE AS nullable, EXTRA AS extra "
                + "FROM information_schema.COLUMNS "
                + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = '" + tableName + "' "
                + "ORDER BY ORDINAL_POSITION";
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
        return "CREATE DATABASE IF NOT EXISTS `" + databaseName
                + "` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci";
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
        return "DROP DATABASE IF EXISTS `" + databaseName + "`";
    }

    /**
     * 标识符转义：MySQL 反引号（覆盖基类默认双引号）。
     *
     * @param identifier SQL 标识符
     * @return 文本
     */
    @Override
    public String quoteIdentifier(String identifier) {
        return "`" + identifier + "`";
    }
}
