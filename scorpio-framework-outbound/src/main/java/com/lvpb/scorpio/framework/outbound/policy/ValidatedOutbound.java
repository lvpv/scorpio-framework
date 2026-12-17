package com.lvpb.scorpio.framework.outbound.policy;

import com.lvpb.scorpio.framework.outbound.security.OutboundUrlNormalizer;
import org.jspecify.annotations.Nullable;

import java.net.InetAddress;
import java.util.List;

/**
 * 出站校验通过上下文（客户端直连复用免二次解析）。
 *
 * @param scene       出站场景
 * @param target      规范化目标
 * @param addresses   已验证的全量解析地址（私网已判——客户端连接目标集合）
 * @param allowPrivate 私网放行态（快照行语义——本请求允许的私网连接）
 * @author lvpb
 * @since 2026-12-02
 */
public record ValidatedOutbound(
        String scene,
        OutboundUrlNormalizer.NormalizedTarget target,
        List<InetAddress> addresses,
        boolean allowPrivate) {
}
