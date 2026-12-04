package com.lvpb.scorpio.framework.auth.apikey;

import cn.dev33.satoken.apikey.model.ApiKeyModel;
import cn.dev33.satoken.apikey.template.SaApiKeyUtil;
import cn.dev33.satoken.dao.SaTokenDao;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.constant.AuthConstant;
import com.lvpb.scorpio.framework.auth.spi.apikey.ApiKeyData;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * ApiKey 管理薄封装（官方 {@link SaApiKeyUtil}；持久化到 Sa-Token Dao）。
 *
 * <p>业务库表仍由 {@code ApiKeyProvider} 回源校验；本类负责框架侧 create/save/delete/list。
 * 业务若双写 DB，在调用本类后自行落库。</p>
 *
 * @author lvpb
 * @since 2026-12-04
 */
public final class AuthApiKey {

    private AuthApiKey() {
    }

    /**
     * 创建并保存（官方生成 key；可选过期 / actorType / scopes）。
     */
    public static @NonNull ApiKeyData createAndSave(
            @NonNull Object loginId,
            @Nullable String title,
            @Nullable List<String> scopes,
            @Nullable String actorType,
            @Nullable Long expiresTimeEpoch) {
        ApiKeyModel model = SaApiKeyUtil.createApiKeyModel(loginId);
        if (StrUtil.isNotBlank(title)) {
            model.setTitle(title);
        }
        if (ObjectUtil.isNotNull(scopes)) {
            model.setScopes(scopes);
        }
        if (ObjectUtil.isNotNull(actorType)) {
            model.addExtra(AuthConstant.ACTOR_TYPE_KEY, actorType);
        }
        model.setIsValid(true);
        model.setExpiresTime(ObjectUtil.isNotNull(expiresTimeEpoch) && expiresTimeEpoch >= 0
                ? expiresTimeEpoch
                : SaTokenDao.NEVER_EXPIRE);
        SaApiKeyUtil.saveApiKey(model);
        return toData(model);
    }

    public static void save(@NonNull ApiKeyData data) {
        SaApiKeyUtil.saveApiKey(toModel(data));
    }

    public static void delete(@NonNull String apiKey) {
        SaApiKeyUtil.deleteApiKey(apiKey);
    }

    public static void deleteByLoginId(@NonNull Object loginId) {
        SaApiKeyUtil.deleteApiKeyByLoginId(loginId);
    }

    @Nullable
    public static ApiKeyData get(@NonNull String apiKey) {
        ApiKeyModel model = SaApiKeyUtil.getApiKey(apiKey);
        return ObjectUtil.isNull(model) ? null : toData(model);
    }

    public static @NonNull List<ApiKeyData> listByLoginId(@NonNull Object loginId) {
        List<ApiKeyModel> models = SaApiKeyUtil.getApiKeyList(loginId);
        if (ObjectUtil.isEmpty(models)) {
            return List.of();
        }
        List<ApiKeyData> list = new ArrayList<>(models.size());
        for (ApiKeyModel model : models) {
            list.add(toData(model));
        }
        return list;
    }

    public static void check(@NonNull String apiKey) {
        SaApiKeyUtil.checkApiKey(apiKey);
    }

    public static void checkScope(@NonNull String apiKey, String... scopes) {
        SaApiKeyUtil.checkApiKeyScope(apiKey, scopes);
    }

    private static ApiKeyModel toModel(ApiKeyData data) {
        ApiKeyModel model = new ApiKeyModel();
        model.setApiKey(data.apiKey());
        model.setLoginId(data.loginId());
        model.setTitle(data.title());
        if (ObjectUtil.isNotNull(data.scopes())) {
            model.setScopes(data.scopes());
        }
        model.setIsValid(data.isValid());
        Long expires = data.expiresTimeEpoch();
        model.setExpiresTime(ObjectUtil.isNotNull(expires) && expires >= 0
                ? expires
                : SaTokenDao.NEVER_EXPIRE);
        if (ObjectUtil.isNotNull(data.actorType())) {
            model.addExtra(AuthConstant.ACTOR_TYPE_KEY, data.actorType());
        }
        return model;
    }

    private static ApiKeyData toData(ApiKeyModel model) {
        Object actor = model.getExtraData() == null
                ? null
                : model.getExtraData().get(AuthConstant.ACTOR_TYPE_KEY);
        Long expires = model.getExpiresTime();
        if (expires == SaTokenDao.NEVER_EXPIRE) {
            expires = null;
        }
        return new ApiKeyData(
                model.getApiKey(),
                String.valueOf(model.getLoginId()),
                model.getTitle(),
                model.getScopes(),
                Boolean.TRUE.equals(model.getIsValid()),
                ObjectUtil.isNull(actor) ? null : String.valueOf(actor),
                expires);
    }
}
