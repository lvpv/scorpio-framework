package com.lvpb.scorpio.framework.log.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作日志注解（39 号 Q2——只记注解方法，修 forge 全量拦截+URL 猜类型病灶）。
 *
 * <p><b>红线分层裁决</b>（Q2 用户确认）：默认零 payload（recordRequest/
 * recordResponse 缺省 false——CONVENTIONS §7"框架默认只记元数据"）；
 * 显式声明开启后记录<b>脱敏快照</b>（业务主权——LogMasker 全字段规则+
 * 截断，记录行为本身可审计）。Header 黑名单无条件（显式声明也不可越过）。</p>
 *
 * @author lvpb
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
     * 记录响应结果（缺省 false——36 号决策⑧减少敏感面与体积）。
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
