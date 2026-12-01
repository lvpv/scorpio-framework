package com.lvpb.scorpio.framework.datasource.database;

import cn.hutool.core.util.ObjectUtil;
import com.baomidou.mybatisplus.annotation.DbType;
import java.util.Locale;

/**
 * 数据库方言抽象基类（15 号规格 Q-D07）
 *
 * <p>每库方言的完整知识集：DbType 标识 / 默认驱动与端口 / URL 拼接 / 验证 SQL /
 * 元数据查询 SQL（低代码"导入已有表"能力基础）/ 建库删库 SQL（租户库初始化用）/
 * 标识符转义与 LIMIT 语法（Q-M09 cursor 分页与数据插件查询共用）。</p>
 *
 * <p>设计要点：</p>
 * <ul>
 *   <li><b>DbType 对齐 MP</b>（与分页拦截器方言同源，不造第二套枚举）；</li>
 *   <li><b>六库预置</b>（MySQL/DM 达梦/Kingbase 金仓/Oracle/PostgreSQL/SQLServer——
 *       信创两大库在列）+ <b>Spring Bean 自定义注册扩展第七库</b>（Registry 双通道）；</li>
 *   <li><b>元数据未实现自动回退 JDBC 标准接口</b>（{@link #hasCustomSql()} 为 false 时
 *       JdbcMetaDataUtil 走 DatabaseMetaData 通道）；</li>
 *   <li><b>两吸收方法</b>（Forge DbDialect 实证后补）：{@link #quoteIdentifier} 标识符
 *       转义与 {@link #buildLimitSql}——cursor 分页（Q-M09 归位定案）与平台数据插件
 *       查询的"取 N 条"共用，方言知识不外泄。</li>
 * </ul>
 *
 * @author lvpb
 */
public abstract class AbstractDatabase {

    /**
     * 获取数据库类型标识（对齐 MyBatis-Plus DbType，分页方言同源）。
     *
     * @return MP DbType 枚举
     */
    public abstract DbType getDbType();

    /**
     * 获取类型名（小写，白名单种子与 Registry 键——如 mysql / dm / kingbase）。
     *
     * @return 类型名
     */
    public String getTypeName() {
        return getDbType().getDb().toLowerCase(Locale.ROOT);
    }

    /**
     * 获取默认驱动类名（白名单三元组的框架侧来源之一）。
     *
     * @return JDBC 驱动类全限定名
     */
    public abstract String getDefaultDriver();

    /**
     * 获取默认端口。
     *
     * @return 默认端口号
     */
    public abstract int getDefaultPort();

    /**
     * 拼接 JDBC URL（平台数据源表单辅助）。
     *
     * @param host   主机地址
     * @param port   端口号（传 0 用默认端口）
     * @param dbName 数据库 / SID / Schema 名
     * @return 完整 JDBC URL
     */
    public abstract String getConnUrl(String host, int port, String dbName);

    /**
     * 获取验证 SQL（连通性测试用）。
     *
     * @return 验证 SQL
     */
    public abstract String getValidationQuery();

    /**
     * 获取表清单查询 SQL（低代码"导入已有表"元数据通道）。
     *
     * @return 查询 SQL（未实现的方言返回 null，走 JDBC 标准接口回退）
     */
    public abstract String getTablesSql();

    /**
     * 获取字段清单查询 SQL。
     *
     * @param tableName 表名
     * @return 查询 SQL（未实现的方言返回 null，走 JDBC 标准接口回退）
     */
    public abstract String getFieldsSql(String tableName);

    /**
     * 是否实现了自定义元数据 SQL（false 时 JdbcMetaDataUtil 回退 JDBC 标准接口）。
     *
     * @return true 表示 getTablesSql/getFieldsSql 可用
     */
    public boolean hasCustomSql() {
        return ObjectUtil.isNotNull(getTablesSql()) && ObjectUtil.isNotNull(getFieldsSql("t"));
    }

    /**
     * URL 前缀匹配（白名单 urlPrefix 与数据源类型识别）。
     *
     * @param url JDBC URL
     * @return true 表示该 URL 属于本方言
     */
    public boolean matches(String url) {
        return ObjectUtil.isNotNull(url) && url.toLowerCase(Locale.ROOT).startsWith(getUrlPrefix());
    }

    /**
     * 获取 URL 前缀（小写匹配口径）。
     *
     * @return 前缀，如 jdbc:mysql:
     */
    public abstract String getUrlPrefix();

    /**
     * 建库 SQL（租户库初始化：F3 / 平台数据源管理调用）。
     *
     * @param databaseName 库名 / Schema 名
     * @return 建库 SQL（部分方言为 CREATE SCHEMA 形态）
     */
    public String createDatabaseSql(String databaseName) {
        return "CREATE DATABASE `" + databaseName + "` DEFAULT CHARACTER SET utf8mb4";
    }

    /**
     * 删库 SQL。
     *
     * @param databaseName 库名 / Schema 名
     * @return 删库 SQL
     */
    public String dropDatabaseSql(String databaseName) {
        return "DROP DATABASE `" + databaseName + "`";
    }

    /**
     * 标识符转义（Forge 吸收，15 号 Q-D07）：元数据查询与生成器拼 SQL 时防关键字冲突。
     *
     * <p>默认 SQL 标准双引号；MySQL 系方言覆盖为反引号。</p>
     *
     * @param identifier 标识符（表名/列名）
     * @return 转义后的标识符
     */
    public String quoteIdentifier(String identifier) {
        return "\"" + identifier + "\"";
    }

    /**
     * LIMIT 取 N 条 SQL（Q-M09 cursor 分页归位定案 + 数据插件"取 N 条"共用）。
     *
     * <p>默认 MySQL/PG/Kingbase/DM/H2 的尾部 LIMIT 语法；Oracle（rownum 包装）与
     * SQLServer（TOP）在其 impl 覆盖。</p>
     *
     * @param sql   原始 SQL（不含分页语义）
     * @param limit 取前 N 条
     * @return 带 LIMIT 的 SQL
     */
    public String buildLimitSql(String sql, int limit) {
        return sql + " LIMIT " + limit;
    }
}
