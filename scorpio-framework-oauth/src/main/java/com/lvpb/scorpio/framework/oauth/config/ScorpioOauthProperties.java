package com.lvpb.scorpio.framework.oauth.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * oauth 模块配置面（18 号规格 Q-O07——2026-11-01 纯化）
 *
 * <p><b>纯化</b>（06 号裁决 3）：SSO Server/Client 配置面已迁
 * scorpio-framework-sso（scorpio.sso.* 两层开关）——oauth 纯化为
 * 用户委托授权协议门，仅保留 OAuth2-Server 总开关。</p>
 *
 * <p>sa-token 原生前缀零透传：sa-token.oauth2-server.* 直配。</p>
 *
 * @author lvpb
 */
@Data
@ConfigurationProperties("scorpio.oauth")
public class ScorpioOauthProperties {

    /**
     * OAuth2-Server 总开关（true=协议端点注册 + Strategy 三回调桥 + 原生密码门面停用——17 号二合一裁决）
     */
    private boolean enabled = false;

    /**
     * 协议端点让渡开关（默认 true=框架内置 /oauth2/* 端点）。
     *
     * <p><b>端点归属三态</b>（2026-11-01 用户诉求：普通认证登录接口在业务
     * Controller，而 oauth/sso 端点在 framework——应可业务自定义）：</p>
     * <ul>
     *   <li><b>默认</b>：true——零编码获得框架内置端点；</li>
     *   <li><b>让渡</b>：false——内置端点不注册，业务自写 Controller 挂
     *       {@code SaOAuth2ServerProcessor.instance.dister()}（聚合式）或各端点方法
     *       （拆分式——官方 custom-api 方式二），路径任意定；配合官方
     *       {@code SaOAuth2Consts.Api.*} 常量覆写（方式一）可改组件内部路由。</li>
     * </ul>
     */
    private boolean protocolEndpointEnabled = true;
}
