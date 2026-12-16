package com.lvpb.scorpio.framework.outbound.signer;

import java.util.UUID;

import com.lvpb.scorpio.framework.outbound.security.OutboundUrlNormalizer;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;

/**
 * HMAC-SHA256 出站签名器（29 号 Q7——protection 验签面的镜像生成面）。
 *
 * <p><b>镜像成对</b>：签名串与 protection SignatureService 的验签串字面一致
 * （appId\ntimestamp\nnonce\nmethod\nuri\nbodyDigest）——对方若也是 scorpio 系，
 * 直接用验签面校验（平台群互调零协议协商）。算法核心（HMAC-SHA256 工具）留在
 * 本实现的私有方法并同源对齐 protection——算法升级时一处改两端（批 7 镜像
 * 对验用例守护字面一致）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class HmacSha256OutboundSigner implements OutboundRequestSigner {

    private final java.util.Set<String> supportedScenes;

    /**
     * 构造注入。
     *
     * @param supportedScenes 服务场景集（Q7 配置面）
     */
    public HmacSha256OutboundSigner(java.util.Set<String> supportedScenes) {
        this.supportedScenes = supportedScenes;
    }

    @Override
    public boolean supports(String scene) {
        return supportedScenes.contains(scene);
    }

    @Override
    public void sign(String scene, String method, OutboundUrlNormalizer.NormalizedTarget target,
                     Map<String, String> headers, byte[] body,
                     @Nullable OutboundSecretProvider secretProvider) {
        if (secretProvider == null) {
            log.warn("[scorpio][outbound] 签名场景 {} 无密钥面——跳过签名", scene);
            return;
        }
        String secret = secretProvider.secretOf(scene);
        if ((secret == null || secret.isBlank())) {
            log.warn("[scorpio][outbound] 场景 {} 无签名密钥——跳过签名", scene);
            return;
        }
        String appId = (secretProvider.appId() == null || secretProvider.appId().isBlank() ? "" : secretProvider.appId());
        long timestamp = System.currentTimeMillis();
        String nonce = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
        String uri = (target.path() == null || target.path().isBlank() ? "/" : target.path());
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
            return HexFormat.of().formatHex(digest.digest(body == null ? new byte[0] : body));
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
