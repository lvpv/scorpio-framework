package com.lvpb.scorpio.framework.outbound.policy;

/**
 * 出站场景白名单控制开关行（管理外部接口时逐场景单独配置）。
 *
 * @param scene            场景码
 * @param whitelistEnabled 该场景是否启用白名单控制（false=免管直出，SSRF 硬防线仍全量拦）
 * @author lvpb
 * @since 2026-12-02
 */
public record OutboundSceneControl(String scene, boolean whitelistEnabled) {
}
