package com.lvpb.scorpio.framework.websocket.config;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.websocket.exception.WebsocketReason;

import java.util.Locale;
import org.springframework.util.StringUtils;

/**
 * 路由档位：auto、local、redis。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public enum WebsocketRouterMode {

    /** 有 RedissonClient 用 Redis，否则本地并告警 */
    AUTO,
    /** 永远本地，容器里有 Redis 也不升级 */
    LOCAL,
    /** 必须有 RedissonClient，否则启动失败 */
    REDIS;

    /**
     * 解析配置值。空白视为 auto。无法识别时启动失败。
     *
     * @param raw 配置原文
     * @return 档位
     */
    public static WebsocketRouterMode parse(String raw) {
        if (!StringUtils.hasText(raw)) {
            return AUTO;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "auto" -> AUTO;
            case "local" -> LOCAL;
            case "redis" -> REDIS;
            default -> throw new FrameworkException(
                    WebsocketReason.WEBSOCKET_CONFIG_INVALID,
                    "scorpio.websocket.router 只能是 auto、local、redis");
        };
    }
}
