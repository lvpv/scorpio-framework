package com.lvpb.scorpio.framework.datasource.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * datasource 机制失败原因（非对外 11 位码）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum DataSourceReason implements FrameworkReason {

    /** 驱动或 JDBC URL 不在白名单 */
    DRIVER_NOT_WHITELISTED("驱动或 URL 不在白名单——请在管理端登记或配置 scorpio.datasource.driver-whitelist 种子"),

    /** JDBC 驱动 Class 加载失败 */
    DRIVER_LOAD_FAILED("JDBC 驱动加载失败"),

    /** 动态数据源注册失败 */
    DATASOURCE_REGISTER_FAILED("动态数据源注册失败"),

    /** 已开启事务时切换数据源 */
    TRANSACTION_DATASOURCE_CONFLICT("不能在已开启的事务中切换数据源"),

    /** 多库迁移执行失败 */
    MULTI_DS_MIGRATION_FAILED("多库迁移执行失败"),

    /** 方言未注册且无自定义 AbstractDatabase */
    DATABASE_DIALECT_NOT_FOUND("数据库方言未注册——可注册自定义 AbstractDatabase Bean 扩展支持"),

    /** 连接池参数非法 */
    POOL_CONFIG_INVALID("连接池参数校验失败");

    /** 可读说明 */
    private final String message;

    /**
     * @param message 可读说明
     */
    DataSourceReason(String message) {
        this.message = message;
    }

    /**
     * @return 模块短名
     */
    @Override
    public String module() {
        return "datasource";
    }

    /**
     * @return 稳定原因名（枚举常量名）
     */
    @Override
    public String reason() {
        return name();
    }

    /**
     * @return 可读说明
     */
    @Override
    public String message() {
        return message;
    }
}
