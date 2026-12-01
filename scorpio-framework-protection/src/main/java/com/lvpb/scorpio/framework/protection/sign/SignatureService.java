package com.lvpb.scorpio.framework.protection.sign;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.cache.client.CacheClient;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.protection.config.ScorpioProtectionProperties;
import com.lvpb.scorpio.framework.protection.constant.ProtectionConstants;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import org.jspecify.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;

/**
 * 验签内核（25 号 Q4——材料化门面 + 三防线 + 身份链注入）
 *
 * <p><b>三防线序列</b>（顺序即安全语义）：</p>
 * <ol>
 *   <li><b>时钟窗</b>：{@code |now − timestamp| ≤ window}（abs 双向容忍）</li>
 *   <li><b>nonce 防重放</b>：cache KV 直通 SETNX——TTL = <b>2×window</b>
 *   （覆盖窗口正负全区间——22 号 backlog "abs/TTL×2" 落地）；重放 401</li>
 *   <li><b>签名校验</b>：六要素规范化串 → HMAC-SHA256 →
 *   {@code MessageDigest.isEqual} 常数时间比较（防时序侧信道）——不匹配 401</li>
 * </ol>
 *
 * <p><b>双密钥轮换窗</b>：previousKey 非 null 时先 active 后 previous——
 * 两把都失败才拒 401。</p>
 *
 * <p><b>fail-closed</b>（Q8 矩阵）：Redis（nonce 存储）不可用 → 503 拒绝
 * ——防重放不跳过。</p>
 *
 * <p><b>身份链注入</b>：验签成功且凭据绑定了 tenantId 且 TenantContext 当前
 * 为空（未登录用户）→ setTenantId（登录用户保留原租户不覆盖）。</p>
 *
 * @author lvpb
 */
public class SignatureService {

    private final SignAppProvider appProvider;
    private final CacheClient cacheClient;
    private final ScorpioProtectionProperties properties;

    /**
     * 构造注入。
     *
     * @param appProvider 凭据 SPI（配置面默认/DB 覆盖）
     * @param cacheClient cache 门面（KV 直通——nonce SETNX）
     * @param properties   配置面（时钟窗）
     */
    public SignatureService(SignAppProvider appProvider, CacheClient cacheClient,
                            ScorpioProtectionProperties properties) {
        this.appProvider = appProvider;
        this.cacheClient = cacheClient;
        this.properties = properties;
    }

    /**
     * 验签（三防线 + 身份链注入——材料化：Interceptor/openapi/非 HTTP 均可消费）。
     *
     * @param material 验签材料
     * @return 验证结果（凭据 + 注入态）
     * @throws BusinessException 401（appId 未知/超窗/nonce 重放/签名不符/头不全）
     *                           或 503（nonce 存储不可用 fail-closed）
     */
    public SignVerificationResult verify(SignVerificationMaterial material) {
        validateMaterial(material);
        // 时钟窗（abs 双向容忍——22 号 backlog 要点）
        long now = System.currentTimeMillis();
        long windowMillis = properties.getSign().getWindow().toMillis();
        if (Math.abs(now - material.timestamp()) > windowMillis) {
            throw invalid();
        }
        // 凭据查证
        SignAppCredentials credentials = appProvider.findByAppId(material.appId());
        if (ObjectUtil.isNull(credentials)) {
            throw invalid();
        }
        // nonce 防重放（SETNX TTL=2×窗——覆盖正负全区间）
        assertNotReplayed(material.appId(), material.nonce(), windowMillis);
        // 签名（双密钥轮换窗：active → previous）
        boolean verified = verifySignature(material, credentials.activeKey())
                || (StrUtil.isNotBlank(credentials.previousKey())
                        && verifySignature(material, credentials.previousKey()));
        if (!verified) {
            throw invalid();
        }
        // 身份链注入（未登录用户填绑租户——登录用户保留原租户不覆盖）
        boolean injected = false;
        if (ObjectUtil.isNotNull(credentials.tenantId())
                && ObjectUtil.isNull(TenantContext.getTenantId())) {
            TenantContext.setTenantId(credentials.tenantId());
            injected = true;
        }
        return new SignVerificationResult(credentials, injected);
    }

    private void validateMaterial(SignVerificationMaterial material) {
        if (ObjectUtil.isNull(material) || StrUtil.isBlank(material.appId())
                || StrUtil.isBlank(material.nonce()) || StrUtil.isBlank(material.signature())
                || StrUtil.isBlank(material.method()) || StrUtil.isBlank(material.uri())) {
            throw invalid();
        }
        if (!ProtectionConstants.NONCE_PATTERN.matcher(material.nonce()).matches()) {
            throw invalid();
        }
    }

    private void assertNotReplayed(String appId, String nonce, long windowMillis) {
        try {
            String nonceKey = ProtectionConstants.NONCE_PREFIX + appId + ":" + nonce;
            boolean firstUse = cacheClient.setIfAbsent(nonceKey, "1",
                    Duration.ofMillis(windowMillis * 2));
            if (!firstUse) {
                throw new BusinessException(CoreExceptionCode.CLIENT_UNAUTHORIZED);
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            // fail-closed：nonce 存储不可用→503（防重放不跳过——Q8 矩阵）
            throw new BusinessException(CoreExceptionCode.MIDDLEWARE_UNAVAILABLE);
        }
    }

    private boolean verifySignature(SignVerificationMaterial material, String secretKey) {
        String canonical = material.appId() + "\n" + material.timestamp() + "\n"
                + material.nonce() + "\n" + material.method().toUpperCase(Locale.ROOT)
                + "\n" + material.uri() + "\n" + material.bodyDigest();
        String expected = hmacSha256Hex(canonical, secretKey);
        // 常数时间比较——防时序侧信道（forge plugin 层精华）
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                material.signature().getBytes(StandardCharsets.UTF_8));
    }

    private String hmacSha256Hex(String data, String secretKey) {
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(
                    secretKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] hash = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 计算失败", e);
        }
    }

    private BusinessException invalid() {
        return new BusinessException(CoreExceptionCode.CLIENT_UNAUTHORIZED);
    }

    /**
     * Body 摘要便捷工厂（Interceptor/网关消费用——空 body 用空串摘要）。
     *
     * @param body 原始 body 字节（可 null）
     * @return sha256 hex 摘要
     */
    public static String bodyDigest(@Nullable byte[] body) {
        try {
            byte[] raw = ObjectUtil.isNull(body) ? new byte[0] : body;
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 摘要算法不可用", e);
        }
    }
}
