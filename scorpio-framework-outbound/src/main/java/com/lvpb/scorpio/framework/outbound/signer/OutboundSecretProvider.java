package com.lvpb.scorpio.framework.outbound.signer;

import org.jspecify.annotations.Nullable;

/**
 * 出站签名密钥面（29 号 Q7——场景→secret；FPC1 解密）。
 *
 * <p><b>降级语义（P2-2 用户裁决 fail-open）</b>：FPC1 服务在场则密文解密；
 * 缺席按明文处理 + WARN——密钥管理是部署面问题，不炸开发环境。</p>
 *
 * @author lvpb
 */
public interface OutboundSecretProvider {

    /**
     * 场景密钥（签名的 HMAC secret）。
     *
     * @param scene 出站场景
     * @return 密钥；null=该场景不签名
     */
    @Nullable
    String secretOf(String scene);

    /**
     * 签名身份标识（X-App-Id 头值——对方验签的应用 ID）。
     *
     * @return 应用 ID；null=缺省空
     */
    @Nullable
    default String appId() {
        return null;
    }
}
