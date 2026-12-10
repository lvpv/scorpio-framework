package com.lvpb.scorpio.framework.sso.config;

import cn.dev33.satoken.sso.message.SaSsoMessage;
import cn.dev33.satoken.sso.message.handle.SaSsoMessageHandle;
import cn.dev33.satoken.sso.processor.SaSsoClientProcessor;
import cn.dev33.satoken.sso.processor.SaSsoServerProcessor;
import cn.dev33.satoken.sso.template.SaSsoTemplate;
import cn.dev33.satoken.sso.util.SaSsoConsts;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.sso.constant.SsoConstants;
import com.lvpb.scorpio.framework.sso.spi.SsoMessageHandler;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.Ordered;

/**
 * 将业务 {@link SsoMessageHandler} 注册进官方 messageHolder。
 *
 * <p>官方保留类型（signout / logoutCall / checkTicket）禁止被 SPI 覆盖。</p>
 *
 * @author lvpb
 * @since 2026-12-11
 */
@Slf4j
@RequiredArgsConstructor
public class SsoMessageHandlerRegistrar implements SmartInitializingSingleton, Ordered {

    private static final Set<String> RESERVED = Set.of(
            SaSsoConsts.MESSAGE_SIGNOUT,
            SaSsoConsts.MESSAGE_LOGOUT_CALL,
            SaSsoConsts.MESSAGE_CHECK_TICKET);

    private final List<SsoMessageHandler> handlers;
    private final ScorpioSsoProperties properties;

    @Override
    public void afterSingletonsInstantiated() {
        if (CollUtil.isEmpty(handlers)) {
            return;
        }
        boolean serverOn = properties.getServer().isEnabled();
        boolean clientOn = properties.getClient().isEnabled();
        int registered = 0;
        for (SsoMessageHandler handler : handlers) {
            if (handler == null || StrUtil.isBlank(handler.type())) {
                continue;
            }
            String type = handler.type().trim();
            if (RESERVED.contains(type)) {
                log.warn("{} 跳过 SPI 覆盖官方消息类型: type={}", SsoConstants.LOG_PREFIX, type);
                continue;
            }
            SaSsoMessageHandle adapter = adapt(handler, type);
            if (serverOn && handler.serverSide()) {
                SaSsoServerProcessor.instance.ssoServerTemplate.messageHolder.addHandle(adapter);
                registered++;
            }
            if (clientOn && handler.clientSide()) {
                SaSsoClientProcessor.instance.ssoClientTemplate.messageHolder.addHandle(adapter);
                registered++;
            }
        }
        log.info("{} 自定义消息处理器已注册: handlers={}, slots={}",
                SsoConstants.LOG_PREFIX, handlers.size(), registered);
    }

    private static SaSsoMessageHandle adapt(SsoMessageHandler handler, String type) {
        return new SaSsoMessageHandle() {
            @Override
            public String getHandlerType() {
                return type;
            }

            @Override
            public Object handle(SaSsoTemplate ssoTemplate, SaSsoMessage message) {
                return handler.handle(ssoTemplate, message);
            }
        };
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 10;
    }
}
