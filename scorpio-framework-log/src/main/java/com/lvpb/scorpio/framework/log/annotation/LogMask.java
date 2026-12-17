package com.lvpb.scorpio.framework.log.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 日志脱敏注解（层 2——字段级细粒度声明）。
 *
 * <p>标注在<b>方法参数的实体字段</b>或<b>AuditContext 快照对象的字段</b>上——
 * LogMasker 序列化时按类型应用 crypto 规则族（PHONE/EMAIL 等）。字段名
 * 黑名单（层 1）无需注解自动生效——本注解是黑名单之外的补充声明。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface LogMask {

    /**
     * 脱敏类型。
     *
     * @return 类型
     */
    MaskType value();
}
