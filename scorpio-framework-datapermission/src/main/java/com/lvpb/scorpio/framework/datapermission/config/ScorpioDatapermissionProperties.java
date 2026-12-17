package com.lvpb.scorpio.framework.datapermission.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * datapermission 模块配置面（19 号规格——scorpio.datapermission 前缀）
 *
 * <p>未配置表一律 DENY（06 号宪法）。sa-token/mybatis 原生前缀零透传。</p>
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
}
