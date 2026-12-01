package com.lvpb.scorpio.framework.outbound.signer;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.util.Map;

/**
 * 配置面密钥实现（29 号 Q7/P2-2 fail-open——S-Default）。
 *
 * <p>密钥来自配置（FPC1 密文优先经 crypto 解密；无 FPC1 服务或解密失败按明文
 * + WARN——开发环境零负担）。业务 DB 化时 Bean 覆盖。</p>
 *
 * @author lvpb
 */
@Slf4j
public class ConfigOutboundSecretProvider implements OutboundSecretProvider {

    private final Map<String, String> configuredSecrets;
    private final @Nullable Object fpc1Decryptor;
    private final @Nullable String appId;

    /**
     * 构造注入。
     *
     * @param configuredSecrets 配置面密钥集（scene→secret 或 FPC1 密文）
     * @param fpc1Decryptor    FPC1 解密服务（可空——Object 形态避免对 crypto 的
     *                        装配期类型耦合，反射调 decrypt；null=明文模式）
     * @param appId           签名身份标识
     */
    public ConfigOutboundSecretProvider(Map<String, String> configuredSecrets,
                                        @Nullable Object fpc1Decryptor,
                                        @Nullable String appId) {
        this.configuredSecrets = configuredSecrets;
        this.fpc1Decryptor = fpc1Decryptor;
        this.appId = appId;
    }

    @Override
    public @Nullable String secretOf(String scene) {
        String raw = configuredSecrets.get(scene);
        if (StrUtil.isBlank(raw)) {
            return null;
        }
        return decrypt(raw);
    }

    @Override
    public @Nullable String appId() {
        return appId;
    }

    private String decrypt(String raw) {
        if (!raw.startsWith("FPC1:")) {
            return raw;
        }
        if (ObjectUtil.isNull(fpc1Decryptor)) {
            log.warn("[scorpio][outbound] 签名密钥为 FPC1 密文但解密服务缺席——按明文处理（P2-2 fail-open）");
            return raw;
        }
        try {
            java.lang.reflect.Method method = fpc1Decryptor.getClass().getMethod("decrypt", String.class);
            Object decrypted = method.invoke(fpc1Decryptor, raw);
            return String.valueOf(decrypted);
        } catch (Exception e) {
            log.warn("[scorpio][outbound] FPC1 解密失败按明文处理（P2-2 fail-open）: {}", e.getMessage());
            return raw;
        }
    }
}
