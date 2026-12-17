package com.lvpb.scorpio.framework.auth.apikey;

import cn.dev33.satoken.apikey.loader.SaApiKeyDataLoader;
import cn.dev33.satoken.apikey.model.ApiKeyModel;
import cn.dev33.satoken.dao.SaTokenDao;
import com.lvpb.scorpio.framework.auth.constant.AuthConstant;
import com.lvpb.scorpio.framework.auth.spi.apikey.ApiKeyData;
import com.lvpb.scorpio.framework.auth.spi.apikey.ApiKeyProvider;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;

/**
 * SaApiKeyDataLoader → {@link ApiKeyProvider}。
 *
 * @author lvpb
 * @since 2026-12-04
 */
@RequiredArgsConstructor
public class ApiKeyDataConfiguration implements SaApiKeyDataLoader {

    private final ApiKeyProvider apiKeyProvider;

    /**
     * 关闭账号→ApiKey 反向索引（鉴权不依赖索引；列表管理归业务）。
     *
     * @return 是否成立
     */
    @Override
    public Boolean getIsRecordIndex() {
        return false;
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param namespace 命名空间
     * @param apiKey 接口键
     * @return 结果
     */
    @Override
    @Nullable
    public ApiKeyModel getApiKeyModelFromDatabase(String namespace, String apiKey) {
        ApiKeyData data = apiKeyProvider.findByApiKey(apiKey);
        if (Objects.isNull(data)) {
            return null;
        }
        ApiKeyModel model = new ApiKeyModel();
        model.setApiKey(data.apiKey());
        model.setLoginId(data.loginId());
        model.setTitle(data.title());
        if (Objects.nonNull((data.scopes()))) {
            model.setScopes(data.scopes());
        }
        model.setIsValid(data.isValid());
        Long expires = data.expiresTimeEpoch();
        model.setExpiresTime(Objects.nonNull(expires) && expires >= 0 ?
                expires : SaTokenDao.NEVER_EXPIRE);
        if (Objects.nonNull((data.actorType()))) {
            model.addExtra(AuthConstant.ACTOR_TYPE_KEY, data.actorType());
        }
        return model;
    }
}
