package com.lvpb.scorpio.framework.outbound.signer;

import org.jspecify.annotations.Nullable;

/**
 * 出站签名密钥面（场景→secret；FPC1 解密）。
 *
 * <p>FPC1 密文必须能解密。解密服务缺席或解密失败即拒绝，不把密文当明文。
 * 非 FPC1 明文可用，并告警（仅建议开发环境）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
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
