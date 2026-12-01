package com.lvpb.scorpio.framework.mybatis.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * mybatis 机制失败原因（非对外 11 位码）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum MybatisReason implements FrameworkReason {

    /** 引入 mybatis 且 enabled，但容器无 DataSource */
    DATASOURCE_MISSING("数据源未配置——请配置 spring.datasource.* 或设置 scorpio.mybatis.enabled=false"),

    /** 审计字段自动填充过程异常 */
    AUDIT_FILL_FAILED("审计字段自动填充失败"),

    /** 实体声明了加密字段，但容器无 TextEncryptor */
    ENCRYPTOR_REQUIRED("实体声明了 @EncryptedField 但容器无 TextEncryptor——请引入 crypto 或注册实现");

    /** 可读说明 */
    private final String message;

    /**
     * @param message 可读说明
     */
    MybatisReason(String message) {
        this.message = message;
    }

    /**
     * @return 模块短名
     */
    @Override
    public String module() {
        return "mybatis";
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
