package com.lvpb.scorpio.framework.datasource.database.impl;

import com.baomidou.mybatisplus.annotation.DbType;
import com.lvpb.scorpio.framework.datasource.database.AbstractDatabase;

/**
 * MySQL 数据库实现
 *
 * @author lvpb
 * @date 2026-09-08
 */
public class MySQLDatabase extends AbstractDatabase {

    /** URL 前缀 */
    private static final String URL_PREFIX = "jdbc:mysql:";

    /** 默认端口 */
    private static final int DEFAULT_PORT = 3306;

    /** 默认驱动 */
    private static final String DEFAULT_DRIVER = "com.mysql.cj.jdbc.Driver";

    @Override
    public DbType getDbType() {
        return DbType.MYSQL;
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
        return "jdbc:mysql://" + host + ":" + actualPort + "/" + dbName
                + "?useUnicode=true&characterEncoding=UTF-8&useSSL=false"
                + "&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true";
    }

    @Override
    public String getValidationQuery() {
        return "SELECT 1";
    }

    @Override
    public String getTablesSql() {
        return "SELECT TABLE_NAME AS tableName, TABLE_COMMENT AS tableComment, "
                + "CREATE_TIME AS createTime, DATA_LENGTH AS dataLength, "
                + "INDEX_LENGTH AS indexLength, TABLE_ROWS AS tableRows "
                + "FROM information_schema.TABLES "
                + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_TYPE = 'BASE TABLE' "
                + "ORDER BY TABLE_NAME";
    }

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

    @Override
    public String getUrlPrefix() {
        return URL_PREFIX;
    }

    @Override
    public String createDatabaseSql(String databaseName) {
        return "CREATE DATABASE IF NOT EXISTS `" + databaseName
                + "` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci";
    }

    @Override
    public String dropDatabaseSql(String databaseName) {
        return "DROP DATABASE IF EXISTS `" + databaseName + "`";
    }

    /**
     * 标识符转义：MySQL 反引号（覆盖基类默认双引号，15 号 Q-D07）。
     */
    @Override
    public String quoteIdentifier(String identifier) {
        return "`" + identifier + "`";
    }
}
