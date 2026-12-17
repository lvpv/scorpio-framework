package com.lvpb.scorpio.framework.websocket.constant;

/**
 * websocket 模块常量（key 空间与协议契约的单一事实源）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class WebsocketConstants {

    /**
     * 配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.websocket";

    /**
     * 协议版本（version=1 锚：新增操作是协议升级需 version+1）
     */
    public static final int PROTOCOL_VERSION = 1;

    /**
     * 框架内置消息类型（type 稳定字符串三件；业务类型经
     * RealtimeMessageType SPI 注册）
     */
    public static final String TYPE_AUTH_KICKOUT = "auth.kickout";
    /**
     * 类型SYSTEMNOTICE。
     */
    public static final String TYPE_SYSTEM_NOTICE = "system.notice";
    /**
     * 类型任务进度。
     */
    public static final String TYPE_TASK_PROGRESS = "task.progress";

    /**
     * PLATFORM 频道订阅权限码（平台广播仅持有此权限码的会话；
     * 魔法字符串上收常量源）
     */
    public static final String PERMISSION_PLATFORM_BROADCAST = "platform:ws:broadcast";

    /**
     * 频道前缀（五频道模型）
     */
    public static final String CHANNEL_PREFIX_USER = "USER:";
    /**
     * 通道PREFIX房间。
     */
    public static final String CHANNEL_PREFIX_ROOM = "ROOM:";
    /**
     * 通道PREFIX租户。
     */
    public static final String CHANNEL_PREFIX_TENANT = "TENANT:";
    /**
     * 通道PREFIX平台。
     */
    public static final String CHANNEL_PREFIX_PLATFORM = "PLATFORM";
    /**
     * 通道PREFIX设备。
     */
    public static final String CHANNEL_PREFIX_DEVICE = "DEVICE:";

    /**
     * 关闭码（认证失败 4401/4403；治理关闭 4429 等）
     */
    public static final int CLOSE_AUTH_TIMEOUT = 4401;
    /**
     * 关闭认证失败。
     */
    public static final int CLOSE_AUTH_FAILED = 4403;
    /**
     * 关闭KICKED。
     */
    public static final int CLOSE_KICKED = 4408;
    /**
     * 关闭策略。
     */
    public static final int CLOSE_POLICY = 4409;
    /**
     * 关闭SLOW客户端。
     */
    public static final int CLOSE_SLOW_CLIENT = 4429;
    /**
     * 关闭OVERLOAD。
     */
    public static final int CLOSE_OVERLOAD = 4430;

    /**
     * Redis 路由通道前缀（节点定向/广播）
     */
    public static final String ROUTE_NODE_CHANNEL_PREFIX = "scorpio:ws:node:";
    /**
     * 路由广播通道。
     */
    public static final String ROUTE_BROADCAST_CHANNEL = "scorpio:ws:broadcast";

    /**
     * Redis 会话索引 key 前缀（ws:session:{tenantId}:{userId} → Set<nodeId:sessionId>）
     */
    public static final String SESSION_INDEX_PREFIX = "scorpio:ws:session:";

    private WebsocketConstants() {
    }
}
