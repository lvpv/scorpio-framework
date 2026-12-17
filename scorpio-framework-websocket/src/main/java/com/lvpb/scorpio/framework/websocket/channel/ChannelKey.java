package com.lvpb.scorpio.framework.websocket.channel;

import com.lvpb.scorpio.framework.websocket.constant.WebsocketConstants;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 频道 key（五频道模型的解析与构造）。
 *
 * <p><b>五频道</b>：USER:{tenantId}:{userId}（私有）/ ROOM:{tenantId}:{roomId}
 * （房间）/ TENANT:{tenantId}（租户广播）/ PLATFORM（平台广播）/
 * DEVICE:{tenantId}:{deviceId}（IoT 预留）。解析失败返回 null——
 * <b>未注册频道默认拒绝</b>。</p>
 *
 * @param type     频道类型
 * @param tenantId 租户（PLATFORM 为 null）
 * @param target   目标（userId/roomId/deviceId——TENANT/PLATFORM 为 null）
 * @param raw      原始 key
 * @author lvpb
 * @since 2026-12-02
 */
public record ChannelKey(
        Type type,
        @Nullable Long tenantId,
        @Nullable String target,
        String raw) {

    /**
     * 频道类型。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    public enum Type {
        /**
         * 用户私有
         */
        USER,
        /**
         * 房间
         */
        ROOM,
        /**
         * 租户广播
         */
        TENANT,
        /**
         * 平台广播
         */
        PLATFORM,
        /**
         * 设备（IoT 预留）
         */
        DEVICE
    }

    /**
     * 解析频道 key（未注册前缀/非法段返回 null——默认拒绝锚）。
     *
     * @param raw 原始频道串
     * @return 频道 key；null=无法识别
     */
    public static @Nullable ChannelKey parse(String raw) {
        if (Objects.isNull(raw) || raw.isEmpty()) {
            return null;
        }
        if (WebsocketConstants.CHANNEL_PREFIX_PLATFORM.equals(raw)) {
            return new ChannelKey(Type.PLATFORM, null, null, raw);
        }
        String[] parts = raw.split(":");
        try {
            if (raw.startsWith(WebsocketConstants.CHANNEL_PREFIX_USER) && parts.length == 3) {
                return new ChannelKey(Type.USER, Long.valueOf(parts[1]), parts[2], raw);
            }
            if (raw.startsWith(WebsocketConstants.CHANNEL_PREFIX_ROOM) && parts.length == 3) {
                return new ChannelKey(Type.ROOM, Long.valueOf(parts[1]), parts[2], raw);
            }
            if (raw.startsWith(WebsocketConstants.CHANNEL_PREFIX_TENANT) && parts.length == 2) {
                return new ChannelKey(Type.TENANT, Long.valueOf(parts[1]), null, raw);
            }
            if (raw.startsWith(WebsocketConstants.CHANNEL_PREFIX_DEVICE) && parts.length == 3) {
                return new ChannelKey(Type.DEVICE, Long.valueOf(parts[1]), parts[2], raw);
            }
        } catch (NumberFormatException e) {
            return null; // 租户段非数字——非法 key
        }
        return null;
    }

    /**
     * USER 频道构造。
     *
     * @param tenantId 租户
     * @param userId   用户
     * @return 频道 key
     */
    public static ChannelKey user(Long tenantId, Long userId) {
        return new ChannelKey(Type.USER, tenantId, String.valueOf(userId),
                WebsocketConstants.CHANNEL_PREFIX_USER + tenantId + ":" + userId);
    }

    /**
     * TENANT 频道构造。
     *
     * @param tenantId 租户
     * @return 频道 key
     */
    public static ChannelKey tenant(Long tenantId) {
        return new ChannelKey(Type.TENANT, tenantId, null,
                WebsocketConstants.CHANNEL_PREFIX_TENANT + tenantId);
    }

    /**
     * PLATFORM 频道构造。
     *
     * @return 频道 key
     */
    public static ChannelKey platform() {
        return new ChannelKey(Type.PLATFORM, null, null, WebsocketConstants.CHANNEL_PREFIX_PLATFORM);
    }

    /**
     * ROOM 频道构造。
     *
     * @param tenantId 租户
     * @param roomId   房间标识
     * @return 频道 key
     */
    public static ChannelKey room(Long tenantId, String roomId) {
        return new ChannelKey(Type.ROOM, tenantId, roomId,
                WebsocketConstants.CHANNEL_PREFIX_ROOM + tenantId + ":" + roomId);
    }

    /**
     * DEVICE 频道构造。
     *
     * @param tenantId 租户
     * @param deviceId 设备标识
     * @return 频道 key
     */
    public static ChannelKey device(Long tenantId, String deviceId) {
        return new ChannelKey(Type.DEVICE, tenantId, deviceId,
                WebsocketConstants.CHANNEL_PREFIX_DEVICE + tenantId + ":" + deviceId);
    }
}
