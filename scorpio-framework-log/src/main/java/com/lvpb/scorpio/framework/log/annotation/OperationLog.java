package com.lvpb.scorpio.framework.log.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作日志注解。只记录标了本注解的方法。
 *
 * <p>默认不记录请求、响应和差异。显式打开后记录脱敏并截断的快照。
 * Header 黑名单始终生效，注解不能绕过。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface OperationLog {

    /**
     * 模块编码（归属面——审计检索维度）。
     *
     * @return 模块编码
     */
    String module();

    /**
     * 操作类型（显式声明——不再 URL 猜测）。
     *
     * @return 类型
     */
    OperationType type();

    /**
     * 操作描述（人读——"审批通过订单"）。
     *
     * @return 描述
     */
    String desc() default "";

    /**
     * 记录请求参数（缺省 false——红线默认零 payload；显式 true 记脱敏快照）。
     *
     * @return true 记录
     */
    boolean recordRequest() default false;

    /**
     * 记录响应结果（缺省 false——减少敏感面与体积）。
     *
     * @return true 记录
     */
    boolean recordResponse() default false;

    /**
     * 记录前后差异（缺省 false——AuditContext 显式设置的 before/after 才落）。
     *
     * @return true 记录
     */
    boolean recordDiff() default false;

    /**
     * 投递模式（缺省 DEFAULT=跟随模块配置 default-delivery[ASYNC]）。
     *
     * @return 模式
     */
    LogDeliveryMode delivery() default LogDeliveryMode.DEFAULT;

    /**
     * 风险等级（高风险提示——审计检索维度，不强制投递模式）。
     *
     * @return 等级
     */
    RiskLevel risk() default RiskLevel.LOW;
}
