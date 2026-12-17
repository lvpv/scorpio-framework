package com.lvpb.scorpio.framework.auth.config;

import cn.dev33.satoken.apikey.exception.ApiKeyException;
import cn.dev33.satoken.apikey.template.SaApiKeyUtil;
import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.filter.SaServletFilter;
import cn.dev33.satoken.router.SaRouter;
import cn.dev33.satoken.stp.StpUtil;
import com.lvpb.scorpio.framework.auth.constant.AuthConstant;
import com.lvpb.scorpio.framework.auth.constant.AuthFilterOrders;
import com.lvpb.scorpio.framework.auth.spi.apikey.ApiKeyProvider;
import com.lvpb.scorpio.framework.auth.spi.apikey.ApiKeyTokens;
import com.lvpb.scorpio.framework.auth.spi.path.AuthExcludeList;
import com.lvpb.scorpio.framework.auth.spi.path.ExcludePathContributor;
import com.lvpb.scorpio.framework.auth.spi.path.LiveExcludePaths;
import com.lvpb.scorpio.framework.auth.spi.policy.PolicyAuthDecider;
import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;

/**
 * 全局门禁 Filter：Policy 匿名 + ApiKey 校验。
 *
 * <p>会话 {@code checkLogin} 放在 {@code SaInterceptor}（支持官方 {@code @SaIgnore}）。
 * ApiKey 校验失败直接抛出，不再伪装成未登录。</p>
 *
 * @author lvpb
 * @since 2026-12-04
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ScorpioAuthProperties.class)
@ConditionalOnClass(name = "cn.dev33.satoken.filter.SaServletFilter")
@ConditionalOnProperty(prefix = "scorpio.auth", name = "global-check", havingValue = "true",
        matchIfMissing = true)
public class AuthGlobalLoginConfiguration {

    /**
     * 装配该 Bean。
     *
     * @param properties 配置
     * @param contributors 贡献方
     * @param policyDeciderProvider 策略判定器提供方
     * @param apiKeyProvider 接口键提供方
     * @param environment 环境
     * @return 结果
     */
    @Bean
    @ConditionalOnMissingBean(name = "scorpioSaServletFilter")
    public FilterRegistrationBean<SaServletFilter> scorpioSaServletFilter(
            ScorpioAuthProperties properties,
            ObjectProvider<ExcludePathContributor> contributors,
            ObjectProvider<PolicyAuthDecider> policyDeciderProvider,
            ObjectProvider<ApiKeyProvider> apiKeyProvider,
            Environment environment) {
        List<String> excludes = AuthExcludeList.build(properties, contributors, environment);
        PolicyAuthDecider policyDecider = policyDeciderProvider.getIfAvailable();
        boolean apiKeyEnabled = Objects.nonNull((apiKeyProvider.getIfAvailable()));
        SaServletFilter filter = new SaServletFilter()
                .addInclude("/**")
                .setExcludeList(excludes)
                .setAuth(obj -> SaRouter.match("/**")
                        .notMatch(excludes.toArray(String[]::new))
                        .check(r -> {
                            if (LiveExcludePaths.matches(SaHolder.getRequest().getMethod(),
                                    SaHolder.getRequest().getRequestPath())) {
                                return;
                            }
                            if (Objects.nonNull(policyDecider) && policyDecider.skipAuth()) {
                                return;
                            }
                            if (apiKeyEnabled) {
                                String token = StpUtil.getTokenValueNotCut();
                                if (ApiKeyTokens.looksLikeApiKey(token)) {
                                    SaApiKeyUtil.checkApiKey(token);
                                }
                            }
                        }))
                .setError(AuthGlobalLoginConfiguration::writeAuthError);

        FilterRegistrationBean<SaServletFilter> bean = new FilterRegistrationBean<>();
        bean.setFilter(filter);
        bean.setName("scorpioSaServletFilter");
        bean.setOrder(AuthFilterOrders.SA_SERVLET);
        bean.addUrlPatterns("/*");
        log.info("[scorpio][auth] SaServletFilter order={} excludes={}（登录检查→Interceptor）",
                AuthFilterOrders.SA_SERVLET, excludes);
        return bean;
    }

    /**
     * Filter 层只可能抛出 ApiKey 校验失败；未登录/权限走 Interceptor + {@code SaTokenExceptionAdvice}。
     */
    private static String writeAuthError(Throwable e) {
        SaHolder.getResponse().setHeader(AuthConstant.CONTENT_TYPE_KEY, MediaType.APPLICATION_JSON_VALUE);
        if (e instanceof ApiKeyException ex) {
            SaHolder.getResponse().setStatus(HttpStatus.UNAUTHORIZED.value());
            return JsonUtils.toJson(ActionResult.error(
                    CoreExceptionCode.TOKEN_INVALID.code(),
                    !StringUtils.hasText(ex.getMessage())
                            ? CoreExceptionCode.TOKEN_INVALID.message()
                            : ex.getMessage()));
        }
        SaHolder.getResponse().setStatus(HttpStatus.INTERNAL_SERVER_ERROR.value());
        return JsonUtils.toJson(ActionResult.error(CoreExceptionCode.INTERNAL_ERROR));
    }
}

