package com.lvpb.scorpio.framework.sso.config;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.sso.processor.SaSsoClientProcessor;
import cn.dev33.satoken.sso.strategy.SaSsoClientStrategy;
import com.lvpb.scorpio.framework.auth.session.AuthSession;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.sso.constant.SsoConstants;
import com.lvpb.scorpio.framework.sso.core.SsoClientTicketLogin;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;

/**
 * SSO Client Strategy：ticketResultHandle → {@link SsoClientTicketLogin} + redirect。
 *
 * @author lvpb
 */
@Slf4j
public class SaSsoClientStrategyConfigurer {

    public SaSsoClientStrategyConfigurer(
            ObjectProvider<AuthSession> authSessionProvider,
            ObjectProvider<AuthProvider> authProviderProvider) {
        SaSsoClientStrategy strategy = SaSsoClientProcessor.instance.ssoClientTemplate.strategy;
        strategy.ticketResultHandle = (ctr, back) -> {
            SsoClientTicketLogin.login(
                    ctr,
                    authSessionProvider.getIfAvailable(),
                    authProviderProvider.getIfAvailable());
            return SaHolder.getResponse().redirect(back);
        };
        log.info("{} Client Strategy 已装配（ticketResultHandle → AuthSession）", SsoConstants.LOG_PREFIX);
    }
}
