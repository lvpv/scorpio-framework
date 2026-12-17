package com.lvpb.scorpio.framework.datasource.database.impl;

import com.baomidou.mybatisplus.annotation.DbType;
import com.lvpb.scorpio.framework.datasource.database.AbstractDatabase;

/**
 * Oracle 数据库实现
 *
 * @author lvpb
 * @since 2026-09-08
 */
public class OracleDatabase extends AbstractDatabase {

    /** URL 前缀 */
    private static final String URL_PREFIX = "jdbc:oracle:";

    /** 默认端口 */
    private static final int DEFAULT_PORT = 1521;

    /** 默认驱动 */
    private static final String DEFAULT_DRIVER = "oracle.jdbc.OracleDriver";

    /**
     * 返回数据库类型。
     *
     * {@inheritDoc}
     *
     * @return 结果
     */
    @Override
    public DbType getDbType() {
        return DbType.ORACLE;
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
        // SID 连接方式：jdbc:oracle:thin:@host:port:sid
        return "jdbc:oracle:thin:@" + host + ":" + actualPort + ":" + dbName;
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
        return "SELECT 1 FROM DUAL";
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
        return "SELECT t.TABLE_NAME AS tableName, c.COMMENTS AS tableComment, "
                + "NULL AS createTime, t.NUM_ROWS AS dataLength, "
                + "NULL AS indexLength, t.NUM_ROWS AS tableRows "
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
        return "SELECT col.COLUMN_NAME AS fieldName, col.DATA_TYPE AS dataType, "
                + "col.DATA_LENGTH AS dataLength, col.DATA_SCALE AS dataScale, "
                + "c.COMMENTS AS fieldComment, "
                + "CASE WHEN pk.COLUMN_NAME IS NOT NULL THEN 'PRI' ELSE '' END AS columnKey, "
                + "col.NULLABLE AS nullable, col.DATA_DEFAULT AS extra "
                + "FROM ALL_TAB_COLUMNS col "
                + "LEFT JOIN ALL_COL_COMMENTS c ON col.TABLE_NAME = c.TABLE_NAME "
                + "AND col.COLUMN_NAME = c.COLUMN_NAME "
                + "LEFT JOIN ALL_CONSTRAINTS con ON col.TABLE_NAME = con.TABLE_NAME "
                + "AND con.CONSTRAINT_TYPE = 'P' "
                + "LEFT JOIN ALL_CONS_COLUMNS pk ON con.CONSTRAINT_NAME = pk.CONSTRAINT_NAME "
                + "AND col.COLUMN_NAME = pk.COLUMN_NAME "
                + "WHERE col.OWNER = USER AND col.TABLE_NAME = '" + tableName.toUpperCase() + "' "
                + "ORDER BY col.COLUMN_ID";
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
     * 标识符转义（Oracle 双引号敏感——与基类默认一致，显式声明语义）。
     *
     * @param identifier SQL 标识符
     * @return 文本
     */
    @Override
    public String quoteIdentifier(String identifier) {
        return "\"" + identifier + "\"";
    }

    /**
     * LIMIT 语法覆盖：Oracle 用 ROWNUM 包装。
     *
     * @param sql SQL
     * @param limit 行数上限
     * @return 文本
     */
    @Override
    public String buildLimitSql(String sql, int limit) {
        return "SELECT * FROM (" + sql + ") WHERE ROWNUM <= " + limit;
    }
}
