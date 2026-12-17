package com.lvpb.scorpio.framework.outbound.policy;

import org.jspecify.annotations.Nullable;

/**
 * 出站白名单规则行（Store SPI 的结构化数据契约，框架零表）。
 *
 * <p><b>写入端硬校验面</b>（框架启动校验兜底，实现方写入端应先行）：</p>
 * <ul>
 *   <li>TENANT 规则 allowPrivate=true 拒（私网仅 PLATFORM——红线）</li>
 *   <li>allowPrivate=true 仅 JOB_RPC/FLOW_API 场景（双条件）</li>
 *   <li>host 为规范化精确值（UrlNormalizer 产物——通配不支持）</li>
 * </ul>
 *
 * @param tenantId     平台租户恒 1；TENANT 规则为归属租户
 * @param scopeType    PLATFORM / TENANT
 * @param scene        出站场景（注册表内）
 * @param protocol     https / http
 * @param host         规范化精确 host（小写）
 * @param portStart    允许端口起
 * @param portEnd      允许端口止
 * @param allowPrivate 私网放行（仅 PLATFORM+JOB_RPC/FLOW_API 可 true）
 * @param allowHttp    http 明文协议放行（显式声明）
 * @param enabled      启停（停用保留审计追溯）
 * @author lvpb
 * @since 2026-12-02
 */
public record OutboundWhitelistRule(
        Long tenantId,
        String scopeType,
        String scene,
        String protocol,
        String host,
        int portStart,
        int portEnd,
        boolean allowPrivate,
        boolean allowHttp,
        boolean enabled) {

    /**
     * 作用域常量。
     */
    public static final String SCOPE_PLATFORM = "PLATFORM";
    /**
     * 范围：租户。
     */
    public static final String SCOPE_TENANT = "TENANT";
}
