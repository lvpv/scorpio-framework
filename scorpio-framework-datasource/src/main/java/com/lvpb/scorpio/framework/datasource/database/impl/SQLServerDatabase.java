package com.lvpb.scorpio.framework.datasource.database.impl;

import com.baomidou.mybatisplus.annotation.DbType;
import com.lvpb.scorpio.framework.datasource.database.AbstractDatabase;

/**
 * SQL Server 数据库实现
 *
 * @author lvpb
 * @since 2026-09-08
 */
public class SQLServerDatabase extends AbstractDatabase {

    /** URL 前缀 */
    private static final String URL_PREFIX = "jdbc:sqlserver:";

    /** 默认端口 */
    private static final int DEFAULT_PORT = 1433;

    /** 默认驱动 */
    private static final String DEFAULT_DRIVER = "com.microsoft.sqlserver.jdbc.SQLServerDriver";

    /**
     * 返回数据库类型。
     *
     * {@inheritDoc}
     *
     * @return 结果
     */
    @Override
    public DbType getDbType() {
        return DbType.SQL_SERVER;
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
        return "jdbc:sqlserver://" + host + ":" + actualPort
                + ";databaseName=" + dbName
                + ";encrypt=false;trustServerCertificate=true";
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
        return "SELECT t.name AS tableName, CAST(ep.value AS NVARCHAR(500)) AS tableComment, "
                + "t.create_date AS createTime, SUM(p.rows) * 8192 AS dataLength, "
                + "NULL AS indexLength, SUM(p.rows) AS tableRows "
                + "FROM sys.tables t "
                + "LEFT JOIN sys.extended_properties ep ON ep.major_id = t.object_id "
                + "AND ep.minor_id = 0 AND ep.name = 'MS_Description' "
                + "LEFT JOIN sys.partitions p ON p.object_id = t.object_id "
                + "WHERE t.is_ms_shipped = 0 "
                + "GROUP BY t.name, CAST(ep.value AS NVARCHAR(500)), t.create_date "
                + "ORDER BY t.name";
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
        return "SELECT c.name AS fieldName, ty.name AS dataType, c.max_length AS dataLength, "
                + "c.scale AS dataScale, CAST(ep.value AS NVARCHAR(500)) AS fieldComment, "
                + "CASE WHEN pk.column_id IS NOT NULL THEN 'PRI' ELSE '' END AS columnKey, "
                + "CASE WHEN c.is_nullable = 1 THEN 'YES' ELSE 'NO' END AS nullable, "
                + "CASE WHEN c.is_identity = 1 THEN 'auto_increment' ELSE '' END AS extra "
                + "FROM sys.columns c "
                + "JOIN sys.types ty ON c.user_type_id = ty.user_type_id "
                + "LEFT JOIN sys.extended_properties ep ON ep.major_id = c.object_id "
                + "AND ep.minor_id = c.column_id AND ep.name = 'MS_Description' "
                + "LEFT JOIN (SELECT ic.column_id, ic.object_id FROM sys.indexes i "
                + "JOIN sys.index_columns ic ON i.object_id = ic.object_id "
                + "AND i.index_id = ic.index_id WHERE i.is_primary_key = 1) pk "
                + "ON c.column_id = pk.column_id AND c.object_id = pk.object_id "
                + "WHERE c.object_id = OBJECT_ID('" + tableName + "') "
                + "ORDER BY c.column_id";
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
     * 标识符转义：SQL Server 方括号语义（覆盖基类默认双引号）。
     *
     * @param identifier SQL 标识符
     * @return 文本
     */
    @Override
    public String quoteIdentifier(String identifier) {
        return "[" + identifier + "]";
    }

    /**
     * LIMIT 语法覆盖：SQL Server 用 TOP。
     *
     * @param sql SQL
     * @param limit 行数上限
     * @return 文本
     */
    @Override
    public String buildLimitSql(String sql, int limit) {
        return sql.replaceFirst("(?i)^SELECT\\s+", "SELECT TOP " + limit + " ");
    }
}
