package com.lvpb.scorpio.framework.web.config;

import com.lvpb.scorpio.framework.web.exception.GlobalExceptionHandler;
import com.lvpb.scorpio.framework.web.filter.ExceptionTranslationFilter;
import com.lvpb.scorpio.framework.web.filter.TraceContextFilter;
import com.lvpb.scorpio.framework.web.jackson.ScorpioWebJacksonConfiguration;
import com.lvpb.scorpio.framework.web.security.RequestBodyLimitFilter;
import com.lvpb.scorpio.framework.web.security.SecurityHeaderFilter;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

/**
 * Web 异常翻译、安全头与限体自动装配。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Slf4j
@AutoConfiguration
@Import(ScorpioWebJacksonConfiguration.class)
@ConditionalOnProperty(prefix = "scorpio.web", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioWebProperties.class)
public class ScorpioWebAutoConfiguration implements SmartInitializingSingleton {

    /** Web 配置 */
    private final ScorpioWebProperties properties;

    /**
     * @param properties Web 配置
     */
    public ScorpioWebAutoConfiguration(@NonNull ScorpioWebProperties properties) {
        this.properties = properties;
    }

    /**
     * 请求入口签发 traceId。
     *
     * @return 过滤器
     */
    @Bean
    @ConditionalOnMissingBean
    public TraceContextFilter scorpioTraceContextFilter() {
        return new TraceContextFilter();
    }

    /**
     * 把 Filter 链异常写成统一响应。
     *
     * @return 过滤器
     */
    @Bean
    @ConditionalOnMissingBean
    public ExceptionTranslationFilter scorpioExceptionTranslationFilter() {
        return new ExceptionTranslationFilter();
    }

    /**
     * 安全响应头。{@code scorpio.web.security-headers.enabled=false} 时不注册。
     *
     * @return 过滤器
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "scorpio.web.security-headers", name = "enabled", matchIfMissing = true)
    public SecurityHeaderFilter scorpioSecurityHeaderFilter() {
        return new SecurityHeaderFilter(properties.getSecurityHeaders());
    }

    /**
     * 按 {@code scorpio.web.max-body-size} 限制请求体。
     *
     * @return 过滤器
     */
    @Bean
    @ConditionalOnMissingBean
    public RequestBodyLimitFilter scorpioRequestBodyLimitFilter() {
        return new RequestBodyLimitFilter(properties.getMaxBodySize());
    }

    /**
     * 全局异常处理。
     *
     * @return 处理器
     */
    @Bean
    @ConditionalOnMissingBean
    public GlobalExceptionHandler scorpioGlobalExceptionHandler() {
        return new GlobalExceptionHandler();
    }

    /**
     * 跨域。仅 {@code scorpio.web.cors.enabled=true} 时注册。
     *
     * @return 过滤器
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "scorpio.web.cors", name = "enabled", havingValue = "true")
    public CorsFilter scorpioCorsFilter() {
        ScorpioWebProperties.Cors cors = properties.getCors();
        CorsConfiguration config = new CorsConfiguration();
        if (Objects.nonNull(cors.getAllowedOriginPatterns()) && !cors.getAllowedOriginPatterns().isEmpty()) {
            config.setAllowedOriginPatterns(cors.getAllowedOriginPatterns());
        }
        config.setAllowedMethods(cors.getAllowedMethods());
        config.setAllowedHeaders(cors.getAllowedHeaders());
        config.setAllowCredentials(cors.getAllowCredentials());
        config.setMaxAge(cors.getMaxAge());
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration(cors.getMapping(), config);
        return new CorsFilter(source);
    }

    /**
     * 启动时记录已装配的 Web 能力。
     */
    @Override
    public void afterSingletonsInstantiated() {
        log.info("[scorpio] web 已装配（Trace → 安全头 → 请求体上限 {} | 异常处理器 | Jackson）",
                properties.getMaxBodySize());
    }
}
