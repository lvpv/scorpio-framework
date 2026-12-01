package com.lvpb.scorpio.framework.websocket.auth;

import org.jspecify.annotations.Nullable;

/**
 * 实时认证器 SPI（36 号 Q5——Token 校验归 auth 侧，websocket 零 auth 依赖）。
 *
 * <p><b>实现义务</b>（auth 模块适配器或业务自实现——二选一）：</p>
 * <ul>
 *   <li>{@link #authenticate}：CONNECT 首帧 Token 校验——返回 Principal
 *       （无效 Token 抛 BusinessException 或返回 null）；</li>
 *   <li>{@link #checkAlive}：心跳期 Token 生命周期检查（过期/登出/封禁
 *       返回 false——连接将被关闭[Q8 第一层]）；缺省实现恒 true
 *       （不检查生命周期——简单部署形态）；</li>
 *   <li><b>Token 禁 URL</b>——本 SPI 只接收首帧 payload 里的 token。</li>
 * </ul>
 *
 * <p><b>启动防线</b>：本 SPI Bean 缺席时模块启动失败（WEBSOCKET_
 * AUTHENTICATOR_REQUIRED——连接无认证不可降级，fail-closed）。</p>
 *
 * @author lvpb
 */
public interface RealtimeAuthenticator {

    /**
     * 首帧认证。
     *
     * @param token      Bearer Token（CONNECT 帧 payload）
     * @param clientCode 客户端标识
     * @return 会话主体（null=认证失败——连接以 4403 关闭）
     */
    @Nullable
    RealtimePrincipal authenticate(String token, String clientCode);

    /**
     * Token 生命周期检查（心跳期调用——Q8 第一层）。
     *
     * @param principal 会话主体
     * @return true 存活；false 过期/登出/封禁（连接收 auth.kickout 后关闭）
     */
    default boolean checkAlive(RealtimePrincipal principal) {
        return true;
    }
}
