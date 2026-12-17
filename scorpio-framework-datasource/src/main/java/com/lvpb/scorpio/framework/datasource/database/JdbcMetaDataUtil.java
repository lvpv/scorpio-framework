package com.lvpb.scorpio.framework.datasource.database;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.datasource.exception.DataSourceReason;
import lombok.Data;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * JDBC 标准元数据兜底查询工具
 *
 * <p>当 {@link AbstractDatabase} 没有提供定制 SQL 时，回退到 JDBC 标准接口
 * （{@link DatabaseMetaData}）查询表和字段信息。
 *
 * <p>所有实现了 JDBC 规范的数据库都能通过此工具获取基础元数据，
 * 但部分信息（表注释、行数、数据大小）可能因驱动实现不同而缺失。
 *
 * @author lvpb
 * @since 2026-09-08
 */
public class JdbcMetaDataUtil {

    /**
     * 表元信息（JDBC 兜底版）
     */
    @Data
    public static class JdbcTableInfo {

        /** 表名 */
        private String tableName;

        /** 表注释（部分数据库驱动可能返回空） */
        private String tableComment;

        /** 表类型（TABLE / VIEW 等） */
        private String tableType;
    }

    /**
     * 字段元信息（JDBC 兜底版）
     */
    @Data
    public static class JdbcFieldInfo {

        /** 字段名 */
        private String fieldName;

        /** SQL 类型名（如 VARCHAR、INTEGER） */
        private String dataType;

        /** 字段长度 */
        private int dataLength;

        /** 小数位数 */
        private int dataScale;

        /** 字段注释（部分数据库驱动可能返回空） */
        private String fieldComment;

        /** 是否为主键 */
        private boolean primaryKey;

        /** 是否允许为空 */
        private boolean nullable;

        /** 默认值 */
        private String defaultValue;

        /** 是否自增 */
        private boolean autoIncrement;
    }

    /**
     * 查询数据源下所有表的基础信息
     *
     * <p>通过 JDBC 标准 {@link DatabaseMetaData#getTables} 查询，
     * 只返回 TABLE 类型，不包含视图和系统表。
     *
     * @param dataSource 数据源
     * @return 表信息列表
     * @throws FrameworkException 查询失败时抛出
     */
    public List<JdbcTableInfo> getTables(DataSource dataSource) {
        List<JdbcTableInfo> tables = new ArrayList<>();
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData metaData = conn.getMetaData();
            try (ResultSet rs = metaData.getTables(conn.getCatalog(), conn.getSchema(),
                    "%", new String[]{"TABLE"})) {
                while (rs.next()) {
                    JdbcTableInfo table = new JdbcTableInfo();
                    table.setTableName(rs.getString("TABLE_NAME"));
                    table.setTableComment(rs.getString("REMARKS"));
                    table.setTableType(rs.getString("TABLE_TYPE"));
                    tables.add(table);
                }
            }
        } catch (SQLException e) {
            throw new FrameworkException(DataSourceReason.DATABASE_DIALECT_NOT_FOUND, "JDBC 元数据查询表列表失败: " + e.getMessage(), e);
        }
        return tables;
    }

    /**
     * 查询指定表的所有字段信息
     *
     * <p>通过 JDBC 标准 {@link DatabaseMetaData#getColumns} 查询，
     * 主键信息通过 {@link DatabaseMetaData#getPrimaryKeys} 补充。
     *
     * @param dataSource 数据源
     * @param tableName  表名
     * @return 字段信息列表
     * @throws FrameworkException 查询失败时抛出
     */
    public List<JdbcFieldInfo> getFields(DataSource dataSource, String tableName) {
        List<JdbcFieldInfo> fields = new ArrayList<>();
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData metaData = conn.getMetaData();

            // 先查主键列表
            List<String> primaryKeys = new ArrayList<>();
            try (ResultSet pkRs = metaData.getPrimaryKeys(conn.getCatalog(), conn.getSchema(), tableName)) {
                while (pkRs.next()) {
                    primaryKeys.add(pkRs.getString("COLUMN_NAME"));
                }
            }

            // 查字段信息
            try (ResultSet rs = metaData.getColumns(conn.getCatalog(), conn.getSchema(), tableName, "%")) {
                while (rs.next()) {
                    JdbcFieldInfo field = new JdbcFieldInfo();
                    field.setFieldName(rs.getString("COLUMN_NAME"));
                    field.setDataType(rs.getString("TYPE_NAME"));
                    field.setDataLength(rs.getInt("COLUMN_SIZE"));
                    field.setDataScale(rs.getInt("DECIMAL_DIGITS"));
                    field.setFieldComment(rs.getString("REMARKS"));
                    field.setPrimaryKey(primaryKeys.contains(rs.getString("COLUMN_NAME")));
                    field.setNullable(rs.getInt("NULLABLE") == DatabaseMetaData.columnNullable);
                    field.setDefaultValue(rs.getString("COLUMN_DEF"));
                    field.setAutoIncrement("YES".equalsIgnoreCase(rs.getString("IS_AUTOINCREMENT")));
                    fields.add(field);
                }
            }
        } catch (SQLException e) {
            throw new FrameworkException(DataSourceReason.DATABASE_DIALECT_NOT_FOUND, "JDBC 元数据查询字段列表失败: " + e.getMessage(), e);
        }
        return fields;
    }
}
