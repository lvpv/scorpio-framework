package com.lvpb.scorpio.framework.websocket.push;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.websocket.exception.WebsocketReason;

import java.util.Collection;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 推送类型表。内置三类型由装配层放入。{@code auth.*} 保留给服务端。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public final class RealtimeTypeRegistry {

    private final Set<String> types = ConcurrentHashMap.newKeySet();

    /**
     * @param initial 初始类型，含内置三类型
     */
    public RealtimeTypeRegistry(Collection<String> initial) {
        if (Objects.nonNull(initial)) {
            types.addAll(initial);
        }
    }

    /**
     * 追加类型。未注册拦截仍然有效，追加本身不做频道授权。
     *
     * @param more 类型
     */
    public void addAll(Collection<String> more) {
        if (Objects.nonNull(more)) {
            types.addAll(more);
        }
    }

    /**
     * 是否已注册。
     *
     * @param type 类型
     * @return true 已注册
     */
    public boolean registered(String type) {
        return Objects.nonNull(type) && types.contains(type);
    }

    /**
     * {@code auth.*} 只允许服务端发送。
     *
     * @param type 类型
     * @return true 保留
     */
    public static boolean reserved(String type) {
        return Objects.nonNull(type) && type.startsWith("auth.");
    }

    /**
     * 推送侧同步校验。未注册立即抛出，不进入执行器。
     *
     * @param type 类型
     */
    public void requireRegistered(String type) {
        if (!registered(type)) {
            throw new FrameworkException(
                    WebsocketReason.WEBSOCKET_TYPE_NOT_REGISTERED, "未注册类型: " + type);
        }
    }
}
