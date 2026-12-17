package com.lvpb.scorpio.framework.outbound.signer;

import java.util.Objects;
import java.util.UUID;

import com.lvpb.scorpio.framework.outbound.security.OutboundUrlNormalizer;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;

/**
 * HMAC-SHA256 出站签名器。
 *
 * <p>签名串为 {@code appId\ntimestamp\nnonce\nmethod\nuri\nbodyDigest}，
 * 与 protection 的验签串一致，对方可直接验签。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class HmacSha256OutboundSigner implements OutboundRequestSigner {

    private final java.util.Set<String> supportedScenes;

    /**
     * 构造注入。
     *
     * @param supportedScenes 服务场景集（配置面）
     */
    public HmacSha256OutboundSigner(java.util.Set<String> supportedScenes) {
        this.supportedScenes = supportedScenes;
    }

    /**
     * 是否处理该场景的签名。
     *
     * @param scene 场景
     * @return 是否满足
     */
    @Override
    public boolean supports(String scene) {
        return supportedScenes.contains(scene);
    }

    /**
     * 按场景为出站请求写入签名头。
     *
     * @param scene 场景
     * @param method 方法
     * @param target 目标
     * @param headers 请求头
     * @param body 体
     * @param secretProvider 密钥提供者
     */
    @Override
    public void sign(String scene, String method, OutboundUrlNormalizer.NormalizedTarget target,
                     Map<String, String> headers, byte[] body,
                     @Nullable OutboundSecretProvider secretProvider) {
        if (Objects.isNull(secretProvider)) {
            log.warn("[scorpio][outbound] 签名场景 {} 无密钥面——跳过签名", scene);
            return;
        }
        String secret = secretProvider.secretOf(scene);
        if ((!StringUtils.hasText(secret))) {
            log.warn("[scorpio][outbound] 场景 {} 无签名密钥——跳过签名", scene);
            return;
        }
        String appId = (!StringUtils.hasText(secretProvider.appId()) ? "" : secretProvider.appId());
        long timestamp = System.currentTimeMillis();
        String nonce = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
        String uri = (!StringUtils.hasText(target.path()) ? "/" : target.path());
        String canonical = appId + "\n" + timestamp + "\n" + nonce + "\n"
                + method.toUpperCase() + "\n" + uri + "\n" + sha256Hex(body);
        String signature = hmacSha256Hex(canonical, secret);
        headers.put("X-App-Id", appId);
        headers.put("X-Timestamp", String.valueOf(timestamp));
        headers.put("X-Nonce", nonce);
        headers.put("X-Signature", signature);
    }

    /**
     * SHA-256 摘要（与 protection SignatureService.bodyDigest 同源——空体空串摘要同）。
     */
    private String sha256Hex(byte[] body) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(Objects.isNull(body) ? new byte[0] : body));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 摘要算法不可用", e);
        }
    }

    /**
     * HMAC-SHA256（与 protection 验签的 hmacSha256Hex 同源）。
     */
    private String hmacSha256Hex(String data, String secretKey) {
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(
                    secretKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 计算失败", e);
        }
    }
}
