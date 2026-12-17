package com.lvpb.scorpio.framework.web.config;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

/**
 * web 配置（{@code scorpio.web}）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Data
@ConfigurationProperties("scorpio.web")
public class ScorpioWebProperties {

    /** 是否装配 web 过滤器与异常处理。默认开启。 */
    private boolean enabled = true;

    /** 请求体上限，默认 20MB。 */
    private DataSize maxBodySize = DataSize.ofMegabytes(20);

    /** 安全响应头。 */
    private Security securityHeaders = new Security();

    /** 跨域。默认不启用。 */
    private Cors cors = new Cors();

    /**
     * 安全响应头。单项置空则不写该头。
     */
    @Data
    public static class Security {

        /** 是否注册安全头过滤器。 */
        private boolean enabled = true;

        /** {@code X-Content-Type-Options}。 */
        private String contentTypeOptions = "nosniff";

        /** {@code X-Frame-Options}。 */
        private String frameOptions = "SAMEORIGIN";

        /** {@code Referrer-Policy}。 */
        private String referrerPolicy = "strict-origin-when-cross-origin";

        /** {@code Permissions-Policy}。 */
        private String permissionsPolicy = "camera=(), microphone=(), geolocation=()";

        /** {@code Content-Security-Policy}。 */
        private String contentSecurityPolicy = "frame-ancestors 'self'";

        /** {@code Strict-Transport-Security}。只在 HTTPS 请求下发。 */
        private String strictTransportSecurity = "max-age=31536000";
    }

    /**
     * 跨域。{@code enabled=false} 时不注册过滤器。
     */
    @Data
    public static class Cors {

        /** 是否注册跨域过滤器。默认关闭。 */
        private boolean enabled = false;

        /** 路径模式。 */
        private String mapping = "/**";

        /** 允许的 Origin 模式。空则不设置。 */
        private List<String> allowedOriginPatterns = new ArrayList<>();

        /** 允许的方法。 */
        private List<String> allowedMethods = new ArrayList<>(List.of("*"));

        /** 允许的请求头。 */
        private List<String> allowedHeaders = new ArrayList<>(List.of("*"));

        /** 是否允许携带凭证。 */
        private Boolean allowCredentials = Boolean.FALSE;

        /** 预检缓存秒数。 */
        private Long maxAge = 1800L;
    }
}
