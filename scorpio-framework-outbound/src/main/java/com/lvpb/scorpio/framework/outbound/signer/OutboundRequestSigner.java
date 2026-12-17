package com.lvpb.scorpio.framework.outbound.signer;

import com.lvpb.scorpio.framework.outbound.security.OutboundUrlNormalizer;
import org.jspecify.annotations.Nullable;

import java.util.Map;

/**
 * 出站签名 SPI（supports 场景路由，只加头不碰安全链）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface OutboundRequestSigner {

    /**
     * 本签名器服务的场景。
     *
     * @param scene 出站场景
     * @return true 签名
     */
    boolean supports(String scene);

    /**
     * 签名（只加头——目标与安全校验顺序不因签名改变）。
     *
     * @param scene  出站场景
     * @param method HTTP 方法大写
     * @param target 规范化目标（path 用于签名串）
     * @param headers 待注入的请求头集（只增不删）
     * @param body   请求体（空=空数组）
     * @param secretProvider 密钥面（可空——实现方按需判空降级）
     */
    void sign(String scene, String method, OutboundUrlNormalizer.NormalizedTarget target,
              Map<String, String> headers, byte[] body,
              @Nullable OutboundSecretProvider secretProvider);
}
