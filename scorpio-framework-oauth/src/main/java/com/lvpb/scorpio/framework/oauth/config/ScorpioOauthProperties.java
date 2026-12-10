package com.lvpb.scorpio.framework.oauth.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * oauth 开箱开关与 OIDC / PKCE / Device 增强。客户端登记/超时等仍走 {@code sa-token.oauth2-server.*}。
 *
 * @author lvpb
 * @since 2026-12-05
 */
@Data
@ConfigurationProperties("scorpio.oauth")
public class ScorpioOauthProperties {

    /** 总开关；true 才装配协议入口、Strategy、Handler */
    private boolean enabled = false;

    /** OIDC：id_token / discovery / JWKS */
    private final Oidc oidc = new Oidc();

    /** 授权码 PKCE（S256）；官方 Sa-Token 无内置，由本模块补齐 */
    private final Pkce pkce = new Pkce();

    /** Device Authorization Grant（RFC 8628） */
    private final Device device = new Device();

    @Data
    public static class Oidc {

        /** 随 oauth 开启时默认打开 */
        private boolean enabled = true;

        /** Issuer；空则 discovery / id_token 按当前请求 URL 推导 */
        private String issuer = "";

        /** id_token 有效期（秒），写入 {@code sa-token.oauth2-server.oidc.id-token-timeout} */
        private long idTokenTimeout = 600L;

        /** JWKS 路径（挂在 oauth2 下，免登录） */
        private String jwksPath = "/oauth2/jwks";

        /** OIDC Discovery 路径 */
        private String discoveryPath = "/.well-known/openid-configuration";

        /**
         * 密钥落盘目录；空则仅内存。存在 {@code oidc-rsa.json} 则加载，否则生成并写入。
         * 例：{@code ${user.home}/.scorpio/oauth-oidc}
         */
        private String keyStoreDir = "";
    }

    @Data
    public static class Pkce {

        /** 是否启用 PKCE 绑定与校验 */
        private boolean enabled = true;

        /**
         * true：授权码申请必须带 {@code code_challenge}（推荐公开客户端）；
         * false：有 challenge 才校验，无则兼容旧客户端。
         */
        private boolean required = false;
    }

    @Data
    public static class Device {

        private boolean enabled = true;

        /** device_code / user_code 有效期（秒） */
        private long codeTimeout = 600L;

        /** 建议轮询间隔（秒） */
        private int interval = 5;

        /** 用户确认页基址；空则用 issuer + /oauth2/device */
        private String verificationUri = "";
    }
}
