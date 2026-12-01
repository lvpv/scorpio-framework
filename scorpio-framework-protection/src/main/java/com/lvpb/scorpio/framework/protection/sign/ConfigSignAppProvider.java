package com.lvpb.scorpio.framework.protection.sign;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.protection.config.ScorpioProtectionProperties;
import org.jspecify.annotations.Nullable;

import java.util.Map;

/**
 * 配置面签名应用凭据（25 号 Q4 默认实现——S-Default）
 *
 * <p>Map 配置形态（{@code scorpio.protection.sign.apps.{appId}}），无 DB 即
 * 可用——单应用/少量应用/开发期友好；业务需要 DB 加载时覆盖 Bean。</p>
 *
 * @author lvpb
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

    @Override
    public @Nullable SignAppCredentials findByAppId(String appId) {
        ScorpioProtectionProperties.Sign.AppCredential credential = apps.get(appId);
        if (ObjectUtil.isNull(credential) || StrUtil.isBlank(credential.getSecretKey())) {
            return null;
        }
        return new SignAppCredentials(
                appId,
                credential.getSecretKey(),
                StrUtil.isNotBlank(credential.getPreviousKey())
                        ? credential.getPreviousKey() : null,
                credential.getTenantId(),
                credential.getServiceUserId(),
                credential.getRateLimitQps());
    }
}
