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

    private boolean enabled = true;
    private DataSize maxBodySize = DataSize.ofMegabytes(20);
    private Security securityHeaders = new Security();
    private Cors cors = new Cors();

    @Data
    public static class Security {
        private boolean enabled = true;
        private String contentTypeOptions = "nosniff";
        private String frameOptions = "SAMEORIGIN";
        private String referrerPolicy = "strict-origin-when-cross-origin";
        private String permissionsPolicy = "camera=(), microphone=(), geolocation=()";
        private String contentSecurityPolicy = "frame-ancestors 'self'";
        private String strictTransportSecurity = "max-age=31536000";
    }

    @Data
    public static class Cors {
        private boolean enabled = false;
        private String mapping = "/**";
        private List<String> allowedOriginPatterns = new ArrayList<>();
        private List<String> allowedMethods = new ArrayList<>(List.of("*"));
        private List<String> allowedHeaders = new ArrayList<>(List.of("*"));
        private Boolean allowCredentials = Boolean.FALSE;
        private Long maxAge = 1800L;
    }
}
