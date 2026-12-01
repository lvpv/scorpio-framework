package com.lvpb.scorpio.framework.web.config;

import cn.hutool.core.collection.CollUtil;
import com.lvpb.scorpio.framework.core.config.ScorpioCoreConfiguration;
import com.lvpb.scorpio.framework.core.util.VersionUtils;
import com.lvpb.scorpio.framework.web.exception.GlobalExceptionHandler;
import com.lvpb.scorpio.framework.web.filter.ExceptionTranslationFilter;
import com.lvpb.scorpio.framework.web.filter.TraceContextFilter;
import com.lvpb.scorpio.framework.web.jackson.ScorpioWebJacksonConfiguration;
import com.lvpb.scorpio.framework.web.security.RequestBodyLimitFilter;
import com.lvpb.scorpio.framework.web.security.SecurityHeaderFilter;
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
 * web 自动装配：Trace → 异常转译 → 安全头 → 请求体限制 + 全局异常 + Jackson。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Slf4j
@AutoConfiguration
@Import({ScorpioCoreConfiguration.class, ScorpioWebJacksonConfiguration.class})
@ConditionalOnProperty(prefix = "scorpio.web", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioWebProperties.class)
public class ScorpioWebAutoConfiguration implements SmartInitializingSingleton {

    private final ScorpioWebProperties properties;

    public ScorpioWebAutoConfiguration(@NonNull ScorpioWebProperties properties) {
        this.properties = properties;
    }

    @Bean
    @ConditionalOnMissingBean
    public TraceContextFilter scorpioTraceContextFilter() {
        return new TraceContextFilter();
    }

    @Bean
    @ConditionalOnMissingBean
    public ExceptionTranslationFilter scorpioExceptionTranslationFilter() {
        return new ExceptionTranslationFilter();
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "scorpio.web.security-headers", name = "enabled", matchIfMissing = true)
    public SecurityHeaderFilter scorpioSecurityHeaderFilter() {
        return new SecurityHeaderFilter(properties.getSecurityHeaders());
    }

    @Bean
    @ConditionalOnMissingBean
    public RequestBodyLimitFilter scorpioRequestBodyLimitFilter() {
        return new RequestBodyLimitFilter(properties.getMaxBodySize());
    }

    @Bean
    @ConditionalOnMissingBean
    public GlobalExceptionHandler scorpioGlobalExceptionHandler() {
        return new GlobalExceptionHandler();
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "scorpio.web.cors", name = "enabled", havingValue = "true")
    public CorsFilter scorpioCorsFilter() {
        ScorpioWebProperties.Cors cors = properties.getCors();
        CorsConfiguration config = new CorsConfiguration();
        if (CollUtil.isNotEmpty(cors.getAllowedOriginPatterns())) {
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

    @Override
    public void afterSingletonsInstantiated() {
        log.info("[scorpio] web {} 已装配（Trace → 安全头 → 请求体上限 {} | 异常处理器 | Jackson）",
                VersionUtils.resolveRevision(ScorpioWebAutoConfiguration.class),
                properties.getMaxBodySize());
    }
}
