package com.lvpb.scorpio.framework.websocket.constant;

/**
 * websocket 模块常量（36 号规格——key 空间与协议契约的单一事实源）。
 *
 * @author lvpb
 */
public final class WebsocketConstants {

    /**
     * 配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.websocket";

    /**
     * 协议版本（36 号 Q3——version=1 锚：新增操作是协议升级需 version+1）
     */
    public static final int PROTOCOL_VERSION = 1;

    /**
     * 框架内置消息类型（36 号 Q4——type 稳定字符串三件；业务类型经
     * RealtimeMessageType SPI 注册）
     */
    public static final String TYPE_AUTH_KICKOUT = "auth.kickout";
    public static final String TYPE_SYSTEM_NOTICE = "system.notice";
    public static final String TYPE_TASK_PROGRESS = "task.progress";

    /**
     * PLATFORM 频道订阅权限码（36 号 Q6——平台广播仅持有此权限码的会话；
     * 评审 P2-4：魔法字符串上收常量源）
     */
    public static final String PERMISSION_PLATFORM_BROADCAST = "platform:ws:broadcast";

    /**
     * 频道前缀（36 号 Q6 五频道模型）
     */
    public static final String CHANNEL_PREFIX_USER = "USER:";
    public static final String CHANNEL_PREFIX_ROOM = "ROOM:";
    public static final String CHANNEL_PREFIX_TENANT = "TENANT:";
    public static final String CHANNEL_PREFIX_PLATFORM = "PLATFORM";
    public static final String CHANNEL_PREFIX_DEVICE = "DEVICE:";

    /**
     * 关闭码（36 号 Q5——认证失败 4401/4403；治理关闭 4429 等）
     */
    public static final int CLOSE_AUTH_TIMEOUT = 4401;
    public static final int CLOSE_AUTH_FAILED = 4403;
    public static final int CLOSE_KICKED = 4408;
    public static final int CLOSE_POLICY = 4409;
    public static final int CLOSE_SLOW_CLIENT = 4429;
    public static final int CLOSE_OVERLOAD = 4430;

    /**
     * Redis 路由通道前缀（36 号 Q7——节点定向/广播）
     */
    public static final String ROUTE_NODE_CHANNEL_PREFIX = "scorpio:ws:node:";
    public static final String ROUTE_BROADCAST_CHANNEL = "scorpio:ws:broadcast";

    /**
     * Redis 会话索引 key 前缀（Q7——ws:session:{tenantId}:{userId} → Set<nodeId:sessionId>）
     */
    public static final String SESSION_INDEX_PREFIX = "scorpio:ws:session:";

    private WebsocketConstants() {
    }
}
