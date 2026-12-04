package com.lvpb.scorpio.framework.auth.apikey;

import cn.dev33.satoken.apikey.loader.SaApiKeyDataLoader;
import cn.dev33.satoken.apikey.model.ApiKeyModel;
import cn.dev33.satoken.dao.SaTokenDao;
import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.auth.constant.AuthConstant;
import com.lvpb.scorpio.framework.auth.spi.apikey.ApiKeyData;
import com.lvpb.scorpio.framework.auth.spi.apikey.ApiKeyProvider;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;

/**
 * SaApiKeyDataLoader → {@link ApiKeyProvider}。
 *
 * @author lvpb
 */
@RequiredArgsConstructor
public class ApiKeyDataConfiguration implements SaApiKeyDataLoader {

    private final ApiKeyProvider apiKeyProvider;

    /**
     * 关闭账号→ApiKey 反向索引（鉴权不依赖索引；列表管理归业务）。
     */
    @Override
    public Boolean getIsRecordIndex() {
        return false;
    }

    @Override
    @Nullable
    public ApiKeyModel getApiKeyModelFromDatabase(String namespace, String apiKey) {
        ApiKeyData data = apiKeyProvider.findByApiKey(apiKey);
        if (ObjectUtil.isNull(data)) {
            return null;
        }
        ApiKeyModel model = new ApiKeyModel();
        model.setApiKey(data.apiKey());
        model.setLoginId(data.loginId());
        model.setTitle(data.title());
        if (ObjectUtil.isNotNull(data.scopes())) {
            model.setScopes(data.scopes());
        }
        model.setIsValid(data.isValid());
        Long expires = data.expiresTimeEpoch();
        model.setExpiresTime(ObjectUtil.isNotNull(expires) && expires >= 0 ?
                expires : SaTokenDao.NEVER_EXPIRE);
        if (ObjectUtil.isNotNull(data.actorType())) {
            model.addExtra(AuthConstant.ACTOR_TYPE_KEY, data.actorType());
        }
        return model;
    }
}
