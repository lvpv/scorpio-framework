package com.lvpb.scorpio.framework.auth.config;

import com.lvpb.scorpio.framework.auth.spi.policy.PolicyAuthDecider;
import com.lvpb.scorpio.framework.policy.web.RequestPolicyContext;
import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * policy 在场时的默认鉴权判读桥。
 *
 * @author lvpb
 * @since 2026-12-04
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(name = "com.lvpb.scorpio.framework.policy.web.RequestPolicyContext")
public class AuthPolicyConfiguration {

    /**
     * 装配该 Bean。
     *
     * @return 结果
     */
    @Bean
    @ConditionalOnMissingBean(PolicyAuthDecider.class)
    public PolicyAuthDecider scorpioPolicyAuthDecider() {
        return () -> {
            var policy = RequestPolicyContext.getPolicy();
            return Objects.nonNull(policy) && !policy.needAuth();
        };
    }
}
