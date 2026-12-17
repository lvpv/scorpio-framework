package com.lvpb.scorpio.framework.protection.sign;

import com.lvpb.scorpio.framework.protection.config.ScorpioProtectionProperties;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Objects;
import org.springframework.util.StringUtils;

/**
 * 配置面签名应用凭据
 *
 * <p>Map 配置形态（{@code scorpio.protection.sign.apps.{appId}}），无 DB 即
 * 可用——单应用/少量应用/开发期友好；业务需要 DB 加载时覆盖 Bean。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class ConfigSignAppProvider implements SignAppProvider {

    private final Map<String, ScorpioProtectionProperties.Sign.AppCredential> apps;

    /**
     * 构造注入。
     *
     * @param properties 配置面
     */
    public ConfigSignAppProvider(ScorpioProtectionProperties properties) {
        this.apps = properties.getSign().getApps();
    }

    /**
     * 按应用标识读取配置中的签名凭证。没有可用密钥时返回 null。
     *
     * @param appId 应用标识
     * @return 凭证；未配置为 null
     */
    @Override
    public @Nullable SignAppCredentials findByAppId(String appId) {
        ScorpioProtectionProperties.Sign.AppCredential credential = apps.get(appId);
        if (Objects.isNull(credential) || (!StringUtils.hasText(credential.getSecretKey()))) {
            return null;
        }
        return new SignAppCredentials(
                appId,
                credential.getSecretKey(),
                (StringUtils.hasText(credential.getPreviousKey()))
                        ? credential.getPreviousKey() : null,
                credential.getTenantId(),
                credential.getServiceUserId(),
                credential.getRateLimitQps());
    }
}