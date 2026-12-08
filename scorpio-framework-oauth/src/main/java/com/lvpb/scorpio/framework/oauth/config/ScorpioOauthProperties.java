package com.lvpb.scorpio.framework.oauth.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * oauth 开箱开关。客户端/超时等一律 {@code sa-token.oauth2-server.*}。
 *
 * @author lvpb
 * @since 2026-12-05
 */
@Data
@ConfigurationProperties("scorpio.oauth")
public class ScorpioOauthProperties {

    /** 总开关；true 才装配协议入口、Strategy、Handler */
    private boolean enabled = false;
}
