package com.lvpb.scorpio.framework.websocket.auth;

import org.jspecify.annotations.Nullable;

/**
 * 实时认证器。Token 校验由调用方实现，本模块不依赖 auth 包。
 *
 * <p>没有这个 Bean 时 Netty 不启动。若推送 Bean 仍在，每次投递和踢线都会抛
 * {@code WEBSOCKET_AUTHENTICATOR_REQUIRED}。不会把整个 Spring 上下文启动失败。</p>
 *
 * <p>{@link #checkAlive} 没有缺省实现。不检查生命周期的适配器必须在自己的类里 {@code return true}。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface RealtimeAuthenticator {

    /**
     * 首帧认证。Token 只来自 CONNECT 载荷，不从 URL 读取。
     *
     * @param token      Bearer Token
     * @param clientCode 客户端标识
     * @return 会话主体；null 表示认证失败，连接以 4403 关闭
     */
    @Nullable
    RealtimePrincipal authenticate(String token, String clientCode);

    /**
     * 心跳时检查 Token 是否仍然有效。
     *
     * @param principal 会话主体
     * @return true 仍然有效；false 过期、登出或封禁，连接收到 auth.kickout 后以 4408 关闭
     */
    boolean checkAlive(RealtimePrincipal principal);
}
