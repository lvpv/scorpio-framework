package com.lvpb.scorpio.framework.outbound.scene;

/**
 * 出站场景定义 SPI（29 号 Q4——业务注册新场景，修 forge 问题 8 硬编码坑）。
 *
 * <p>枚举 {@link OutboundScene} 内置六场景亦实现本接口——注册表一视同仁。
 * 业务注册即得（Spring Bean）。<b>业务实现不得返回
 * {@code allowPrivateByPlatformRule=true}</b>——私网上限只属于内置
 * JOB_RPC / FLOW_API，注册表启动即拒。</p>
 *
 * @author lvpb
 */
public interface OutboundSceneDefinition {

    /**
     * 场景码（白名单行引用键）。
     *
     * @return 场景码
     */
    String scene();

    /**
     * 本场景是否允许平台规则开私网（默认 false——仅内部协作场景开）。
     *
     * @return true 平台规则可给本场景开私网
     */
    default boolean allowPrivateByPlatformRule() {
        return false;
    }

    /**
     * 本场景是否允许 http 明文目标（默认 false——https 时代明文是显式例外）。
     *
     * @return true 可登记 http 目标
     */
    default boolean allowHttp() {
        return false;
    }
}
