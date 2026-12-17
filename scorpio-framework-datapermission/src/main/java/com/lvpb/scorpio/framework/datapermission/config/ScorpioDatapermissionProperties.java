package com.lvpb.scorpio.framework.datapermission.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * datapermission 模块配置面（scorpio.datapermission 前缀）
 *
 * <p>未配置表一律 DENY。sa-token/mybatis 原生前缀零透传。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Data
@ConfigurationProperties("scorpio.datapermission")
public class ScorpioDatapermissionProperties {

    /**
     * 模块总开关（false=拦截器不装配零干预）
     */
    private boolean enabled = false;
}
