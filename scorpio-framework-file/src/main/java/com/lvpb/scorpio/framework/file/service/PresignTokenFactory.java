package com.lvpb.scorpio.framework.file.service;

import java.util.UUID;

import com.lvpb.scorpio.framework.file.config.ScorpioFileProperties;
import com.lvpb.scorpio.framework.file.constant.FileConstants;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.util.StringUtils;

/**
 * local 预签名 HMAC 工厂（回落通道的短时可分享 URL；
 * 密钥配置化改造）。
 *
 * <p>URL 形态：{@code {fileId}.{expiryMillis}.{hmacHex}}——端点验签+过期校验，
 * 免登录直读（模拟"签名即授权"语义，与 S3 presign 对上层统一）。</p>
 *
 * <p><b>密钥双形态</b>（多实例缺口修复）：</p>
 * <ul>
 *   <li><b>配置密钥</b>（{@code scorpio.file.presign-hmac-secret} 非空）：
 *       多实例共享验签——集群部署 A 实例签的链接 B 实例验得过
 *       （多实例 local 存储本就共享文件系统，密钥同步共享即闭环）；</li>
 *   <li><b>进程级随机</b>（配置空——缺省，单实例行为不变）：启动期随机
 *       签发，多实例互不认签（原 记录项边界——单实例定位）。</li>
 * </ul>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class PresignTokenFactory {

    /**
     * HMAC 密钥（配置值或进程级随机——构造期定形）
     */
    private final String secret;

    /**
     * 是否配置态密钥（多实例共享验签语义——自知日志用）
     */
    private final boolean sharedSecret;

    /**
     * 私有构造（经 {@link #of} 工厂）。
     *
     * @param secret       HMAC 密钥
     * @param sharedSecret 是否配置态
     */
    private PresignTokenFactory(String secret, boolean sharedSecret) {
        this.secret = secret;
        this.sharedSecret = sharedSecret;
    }

    /**
     * 从配置构造（配置密钥优先，缺席进程级随机保底）。
     *
     * @param properties file 配置面
     * @return 工厂实例
     */
    public static PresignTokenFactory of(ScorpioFileProperties properties) {
        String configured = properties.getPresignHmacSecret();
        if ((StringUtils.hasText(configured))) {
            return new PresignTokenFactory(
                    FileConstants.PRESIGN_HMAC_SALT + ":" + configured, true);
        }
        return new PresignTokenFactory(
                FileConstants.PRESIGN_HMAC_SALT + ":" + UUID.randomUUID().toString().replace("-", ""), false);
    }

    /**
     * 是否配置态密钥（多实例共享验签语义——自知日志用）。
     *
     * @return true 配置密钥
     */
    public boolean isSharedSecret() {
        return sharedSecret;
    }

    /**
     * 签发（fileId+过期时间的 HMAC 令牌）。
     *
     * @param fileId 文件 ID
     * @param ttl    有效期
     * @return 令牌（fileId.expiry.hmac）
     */
    public String sign(String fileId, Duration ttl) {
        long expiry = System.currentTimeMillis() + ttl.toMillis();
        String hmac = hmac(fileId, expiry);
        return fileId + "." + expiry + "." + hmac;
    }

    /**
     * 校验（过期或签名不符返回 null）。
     *
     * @param token 令牌
     * @return fileId；无效 null
     */
    public String verify(String token) {
        if ((!StringUtils.hasText(token))) {
            return null;
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            return null;
        }
        String fileId = parts[0];
        long expiry;
        try {
            expiry = Long.parseLong(parts[1]);
        } catch (NumberFormatException e) {
            return null;
        }
        if (System.currentTimeMillis() > expiry) {
            return null;
        }
        return hmac(fileId, expiry).equals(parts[2]) ? fileId : null;
    }

    private String hmac(String fileId, long expiry) {
        return hmacSha256Hex(secret.getBytes(StandardCharsets.UTF_8), fileId + ":" + expiry);
    }

    private static String hmacSha256Hex(byte[] key, String body) {
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(key, "HmacSHA256"));
            return java.util.HexFormat.of().formatHex(
                    mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }
}
