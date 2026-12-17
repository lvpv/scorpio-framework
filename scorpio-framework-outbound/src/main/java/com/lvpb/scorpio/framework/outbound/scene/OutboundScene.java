package com.lvpb.scorpio.framework.outbound.scene;

/**
 * 内置出站场景，含 WEBHOOK_DELIVERY。
 *
 * <p>能力声明经 {@link OutboundSceneDefinition} 统一形态（枚举也实现该接口
 * 注册表对枚举与业务 SPI 一视同仁）。私网能力=平台规则可给本场景开的上限，
 * 实际开仍要 PLATFORM-only 双条件。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public enum OutboundScene implements OutboundSceneDefinition {

    /**
     * 定时任务回调外部（公网 webhook）
     */
    JOB_WEBHOOK("JOB_WEBHOOK", false, false),

    /**
     * 任务间/内部服务 RPC（私网可经平台规则放行）
     */
    JOB_RPC("JOB_RPC", true, true),

    /**
     * 流程节点调外部 API（私网可经平台规则放行——内部流程服务）
     */
    FLOW_API("FLOW_API", true, true),

    /**
     * 协同提供方（企微等官方 API——公网 https）
     */
    COLLABORATION_PROVIDER("COLLABORATION_PROVIDER", false, false),

    /**
     * 外部连接器（第三方系统对接）
     */
    EXTERNAL_CONNECTOR("EXTERNAL_CONNECTOR", false, false),

    /**
     * Webhook 投递（mq 生态衔接——integration 业务层的可靠投递出站段）
     */
    WEBHOOK_DELIVERY("WEBHOOK_DELIVERY", false, false);

    private final String code;
    private final boolean allowPrivateByPlatformRule;
    private final boolean allowHttp;

    OutboundScene(String code, boolean allowPrivateByPlatformRule, boolean allowHttp) {
        this.code = code;
        this.allowPrivateByPlatformRule = allowPrivateByPlatformRule;
        this.allowHttp = allowHttp;
    }

    /**
     * 返回场景编码。
     *
     * @return 文本
     */
    @Override
    public String scene() {
        return code;
    }

    /**
     * 是否允许平台规则放行私网地址。
     *
     * @return 是否满足
     */
    @Override
    public boolean allowPrivateByPlatformRule() {
        return allowPrivateByPlatformRule;
    }

    /**
     * 是否允许使用 HTTP。
     *
     * @return 是否满足
     */
    @Override
    public boolean allowHttp() {
        return allowHttp;
    }
}
