package com.lvpb.scorpio.framework.auth.config;

import cn.dev33.satoken.apikey.template.SaApiKeyUtil;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import com.lvpb.scorpio.framework.auth.constant.AuthFilterOrders;
import com.lvpb.scorpio.framework.auth.exception.SaTokenExceptionAdvice;
import com.lvpb.scorpio.framework.auth.filter.ExecuteIdentityFilter;
import com.lvpb.scorpio.framework.auth.filter.IpAccessFilter;
import com.lvpb.scorpio.framework.auth.spi.apikey.ApiKeyProvider;
import com.lvpb.scorpio.framework.auth.spi.apikey.ApiKeyTokens;
import com.lvpb.scorpio.framework.auth.spi.ip.IpAccessRuleSource;
import com.lvpb.scorpio.framework.auth.spi.path.AuthExcludeList;
import com.lvpb.scorpio.framework.auth.spi.path.ExcludePathContributor;
import com.lvpb.scorpio.framework.auth.spi.path.LiveExcludePaths;
import com.lvpb.scorpio.framework.auth.spi.policy.PolicyAuthDecider;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web 面：IP Filter / SaInterceptor（登录+注解，支持 {@code @SaIgnore}）/ Advice / 身份 Filter。
 *
 * <p>官方模式：{@code new SaInterceptor(r -> StpUtil.checkLogin()).isAnnotation(true)}；
 * {@code @SaIgnore} 在拦截器层生效。ApiKey 有效时跳过会话 checkLogin（权限用
 * {@code @SaCheckApiKey}，勿混用 {@code @SaCheckPermission}）。</p>
 *
 * @author lvpb
 * @since 2026-12-04
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ScorpioAuthProperties.class)
@ConditionalOnClass(name = "jakarta.servlet.ServletRequest")
public class AuthWebConfiguration {

    /**
     * 装配该 Bean。
     *
     * @param ruleSource 规则来源
     * @return 结果
     */
    @Bean
    @ConditionalOnMissingBean
    public FilterRegistrationBean<IpAccessFilter> scorpioIpAccessFilter(
            ObjectProvider<IpAccessRuleSource> ruleSource) {
        FilterRegistrationBean<IpAccessFilter> bean = new FilterRegistrationBean<>();
        bean.setFilter(new IpAccessFilter(ruleSource.getIfAvailable()));
        bean.setName("scorpioIpAccessFilter");
        bean.setOrder(AuthFilterOrders.IP_ACCESS);
        bean.addUrlPatterns("/*");
        return bean;
    }

    /**
     * 装配该 Bean。
     *
     * @param properties 配置
     * @param policyDeciderProvider 策略判定器提供方
     * @param apiKeyProvider 接口键提供方
     * @return 结果
     */
    @Bean
    @ConditionalOnMissingBean
    public SaInterceptor scorpioSaInterceptor(
            ScorpioAuthProperties properties,
            ObjectProvider<PolicyAuthDecider> policyDeciderProvider,
            ObjectProvider<ApiKeyProvider> apiKeyProvider) {
        boolean apiKeyEnabled = Objects.nonNull((apiKeyProvider.getIfAvailable()));
        PolicyAuthDecider policyDecider = policyDeciderProvider.getIfAvailable();
        SaInterceptor interceptor = new SaInterceptor();
        if (properties.isGlobalCheck()) {
            // 官方：登录校验放 Interceptor，才能识别 @SaIgnore
            interceptor.setAuth(handle -> {
                if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
                    HttpServletRequest request = attributes.getRequest();
                    if (LiveExcludePaths.matches(request.getMethod(), LiveExcludePaths.servletPath(request))) {
                        return;
                    }
                }
                if (Objects.nonNull(policyDecider) && policyDecider.skipAuth()) {
                    return;
                }
                if (apiKeyEnabled) {
                    String token = StpUtil.getTokenValueNotCut();
                    if (ApiKeyTokens.looksLikeApiKey(token)) {
                        SaApiKeyUtil.checkApiKey(token);
                        return;
                    }
                }
                StpUtil.checkLogin();
            });
        }
        return interceptor.isAnnotation(true);
    }

    /**
     * 装配该 Bean。
     *
     * @param saInterceptor Sa-Token拦截器
     * @param properties 配置
     * @param contributors 贡献方
     * @param environment 环境
     * @return 结果
     */
    @Bean
    @ConditionalOnClass(name = {
            "cn.dev33.satoken.interceptor.SaInterceptor",
            "org.springframework.web.servlet.config.annotation.WebMvcConfigurer"
    })
    @ConditionalOnMissingBean(name = "scorpioSaInterceptorConfigurer")
    public WebMvcConfigurer scorpioSaInterceptorConfigurer(
            SaInterceptor saInterceptor,
            ScorpioAuthProperties properties,
            ObjectProvider<ExcludePathContributor> contributors,
            Environment environment) {
        List<String> excludes = AuthExcludeList.build(properties, contributors, environment);
        return new WebMvcConfigurer() {
            /**
             * 注册拦截器。
             *
             * {@inheritDoc}
             *
             * @param registry 注册表
             */
            @Override
            public void addInterceptors(@NonNull InterceptorRegistry registry) {
                registry.addInterceptor(saInterceptor)
                        .addPathPatterns("/**")
                        .excludePathPatterns(excludes);
            }
        };
    }

    /**
     * 装配该 Bean。
     *
     * @return 结果
     */
    @Bean
    @ConditionalOnClass(name = "org.springframework.web.bind.annotation.RestControllerAdvice")
    @ConditionalOnMissingBean
    public SaTokenExceptionAdvice scorpioSaTokenExceptionAdvice() {
        return new SaTokenExceptionAdvice();
    }

    /**
     * 装配该 Bean。
     *
     * @return 结果
     */
    @Bean
    @ConditionalOnClass(name = "jakarta.servlet.Filter")
    @ConditionalOnMissingBean
    public FilterRegistrationBean<ExecuteIdentityFilter> scorpioExecuteIdentityFilter() {
        FilterRegistrationBean<ExecuteIdentityFilter> bean = new FilterRegistrationBean<>();
        bean.setFilter(new ExecuteIdentityFilter());
        bean.setName("scorpioExecuteIdentityFilter");
        bean.setOrder(AuthFilterOrders.EXECUTE_IDENTITY);
        bean.addUrlPatterns("/*");
        return bean;
    }
}
