package com.lvpb.scorpio.framework.datapermission.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * datapermission 模块配置面（19 号规格——scorpio.datapermission 前缀）
 *
 * <p>sa-token/mybatis 原生前缀零透传（本模块无组件原生配置——全自定义面）。</p>
 *
 * @author lvpb
 */
@Data
@ConfigurationProperties("scorpio.datapermission")
public class ScorpioDatapermissionProperties {

    /**
     * 模块总开关（false=拦截器不装配零干预）
     */
    private boolean enabled = false;

    /**
     * 未配置表策略（19 号 Q3 与 06 号宪法：默认 DENY——"无配置默认 DENY"红线，
     * 生产永不默认放行；开发期可切 WARN 兼容迁移——放行+每表一次告警）
     */
    private UnconfiguredPolicy unconfiguredTablePolicy = UnconfiguredPolicy.DENY;

    /**
     * 策略枚举
     */
    public enum UnconfiguredPolicy {
        /**
         * 拒绝（默认——生产红线）
         */
        DENY,
        /**
         * 放行 + WARN 告警（开发期兼容）
         */
        WARN
    }
}
