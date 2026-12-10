package com.lvpb.scorpio.framework.sso.spi;

import cn.dev33.satoken.sso.message.SaSsoMessage;
import cn.dev33.satoken.sso.template.SaSsoTemplate;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * SSO 自定义消息处理器 SPI（业务扩展 push 类型；勿覆盖官方
 * {@code signout}/{@code logoutCall}/{@code checkTicket}）。
 *
 * <p>启动期由 {@code SsoMessageHandlerRegistrar} 注册进 Server/Client
 * {@code messageHolder}（随角色开关）。</p>
 *
 * @author lvpb
 * @since 2026-12-11
 */
public interface SsoMessageHandler {

    /**
     * 消息类型（与 SaSsoMessage.type 对齐）。
     *
     * @return 非空类型名
     */
    @NonNull
    String type();

    /**
     * 处理消息。
     *
     * @param ssoTemplate Server 或 Client 模板
     * @param message     推送消息
     * @return 处理结果（常为 {@code SaResult}）；可空
     */
    @Nullable
    Object handle(@NonNull SaSsoTemplate ssoTemplate, @NonNull SaSsoMessage message);

    /**
     * 是否注册到 SSO Server messageHolder。
     *
     * @return 默认 true
     */
    default boolean serverSide() {
        return true;
    }

    /**
     * 是否注册到 SSO Client messageHolder。
     *
     * @return 默认 true
     */
    default boolean clientSide() {
        return true;
    }
}
