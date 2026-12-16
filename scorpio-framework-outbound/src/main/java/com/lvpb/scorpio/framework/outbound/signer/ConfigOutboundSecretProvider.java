package com.lvpb.scorpio.framework.outbound.signer;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.outbound.exception.OutboundReason;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 配置面密钥。FPC1 密文在解密服务缺席或解密失败时拒绝，不再按原文放行。
 * 非 FPC1 明文可用，并按场景告警一次（仅建议开发环境）。
 *
 * @author lvpb
 */
@Slf4j
public class ConfigOutboundSecretProvider implements OutboundSecretProvider {

    private final Map<String, String> configuredSecrets;
    private final @Nullable Object fpc1Decryptor;
    private final @Nullable String appId;
    private final Set<String> plaintextWarned = ConcurrentHashMap.newKeySet();

    /**
     * @param configuredSecrets 场景 → 密钥或 FPC1 密文
     * @param fpc1Decryptor     解密服务，可空
     * @param appId             签名身份
     */
    public ConfigOutboundSecretProvider(Map<String, String> configuredSecrets,
                                        @Nullable Object fpc1Decryptor,
                                        @Nullable String appId) {
        this.configuredSecrets = configuredSecrets == null ? Map.of() : configuredSecrets;
        this.fpc1Decryptor = fpc1Decryptor;
        this.appId = appId;
    }

    @Override
    public @Nullable String secretOf(String scene) {
        String raw = configuredSecrets.get(scene);
        if ((raw == null || raw.isBlank())) {
            return null;
        }
        return decrypt(scene, raw);
    }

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
        if (fpc1Decryptor == null) {
            throw new FrameworkException(OutboundReason.OUTBOUND_SECRET_INVALID);
        }
        try {
            Method method = fpc1Decryptor.getClass().getMethod("decrypt", String.class);
            Object decrypted = method.invoke(fpc1Decryptor, raw);
            if (decrypted == null || (String.valueOf(decrypted) == null || String.valueOf(decrypted).isBlank())) {
                throw new FrameworkException(OutboundReason.OUTBOUND_SECRET_INVALID);
            }
            String text = String.valueOf(decrypted);
            if (text.startsWith("FPC1:")) {
                throw new FrameworkException(OutboundReason.OUTBOUND_SECRET_INVALID);
            }
            return text;
        } catch (FrameworkException ex) {
            throw ex;
        } catch (InvocationTargetException ex) {
            throw new FrameworkException(OutboundReason.OUTBOUND_SECRET_INVALID, ex.getCause());
        } catch (ReflectiveOperationException ex) {
            throw new FrameworkException(OutboundReason.OUTBOUND_SECRET_INVALID, ex);
        }
    }
}
