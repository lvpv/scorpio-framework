package com.lvpb.scorpio.framework.outbound.signer;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.outbound.exception.OutboundReason;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * 配置面密钥。FPC1 密文在解密服务缺席或解密失败时拒绝，不再按原文放行。
 * 非 FPC1 明文可用，并按场景告警一次（仅建议开发环境）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class ConfigOutboundSecretProvider implements OutboundSecretProvider {

    private final Map<String, String> configuredSecrets;
    private final @Nullable Function<String, String> fpc1Decrypt;
    private final @Nullable String appId;
    private final Set<String> plaintextWarned = ConcurrentHashMap.newKeySet();

    /**
     * @param configuredSecrets 场景 → 密钥或 FPC1 密文
     * @param fpc1Decrypt       FPC1 解密函数，可空
     * @param appId             签名身份
     */
    public ConfigOutboundSecretProvider(Map<String, String> configuredSecrets,
                                        @Nullable Function<String, String> fpc1Decrypt,
                                        @Nullable String appId) {
        this.configuredSecrets = Objects.isNull(configuredSecrets) ? Map.of() : configuredSecrets;
        this.fpc1Decrypt = fpc1Decrypt;
        this.appId = appId;
    }

    /**
     * 按场景读取签名密钥。
     *
     * @param scene 场景
     * @return 文本
     */
    @Override
    public @Nullable String secretOf(String scene) {
        String raw = configuredSecrets.get(scene);
        if ((!StringUtils.hasText(raw))) {
            return null;
        }
        return decrypt(scene, raw);
    }

    /**
     * 返回签名使用的应用标识。
     *
     * @return 文本
     */
    @Override
    public @Nullable String appId() {
        return appId;
    }

    private String decrypt(String scene, String raw) {
        if (!raw.startsWith("FPC1:")) {
            if (plaintextWarned.add(scene)) {
                log.warn("[scorpio][outbound] 场景 {} 使用明文签名密钥（仅建议开发环境）", scene);
            }
            return raw;
        }
        if (Objects.isNull(fpc1Decrypt)) {
            throw new FrameworkException(OutboundReason.OUTBOUND_SECRET_INVALID);
        }
        try {
            String text = fpc1Decrypt.apply(raw);
            if ((!StringUtils.hasText(text)) || text.startsWith("FPC1:")) {
                throw new FrameworkException(OutboundReason.OUTBOUND_SECRET_INVALID);
            }
            return text;
        } catch (FrameworkException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new FrameworkException(OutboundReason.OUTBOUND_SECRET_INVALID, ex);
        }
    }
}
