package com.lvpb.scorpio.framework.auth.apikey;

import cn.dev33.satoken.apikey.model.ApiKeyModel;
import cn.dev33.satoken.apikey.template.SaApiKeyUtil;
import cn.dev33.satoken.dao.SaTokenDao;
import com.lvpb.scorpio.framework.auth.constant.AuthConstant;
import com.lvpb.scorpio.framework.auth.spi.apikey.ApiKeyData;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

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
     *
     * @param loginId 登录标识
     * @param title 标题
     * @param scopes 范围
     * @param actorType 操作者类型
     * @param expiresTimeEpoch 过期时刻（纪元秒）
     * @return 结果
     */
    public static @NonNull ApiKeyData createAndSave(
            @NonNull Object loginId,
            @Nullable String title,
            @Nullable List<String> scopes,
            @Nullable String actorType,
            @Nullable Long expiresTimeEpoch) {
        ApiKeyModel model = SaApiKeyUtil.createApiKeyModel(loginId);
        if ((StringUtils.hasText(title))) {
            model.setTitle(title);
        }
        if (Objects.nonNull(scopes)) {
            model.setScopes(scopes);
        }
        if (Objects.nonNull(actorType)) {
            model.addExtra(AuthConstant.ACTOR_TYPE_KEY, actorType);
        }
        model.setIsValid(true);
        model.setExpiresTime(Objects.nonNull(expiresTimeEpoch) && expiresTimeEpoch >= 0
                ? expiresTimeEpoch
                : SaTokenDao.NEVER_EXPIRE);
        SaApiKeyUtil.saveApiKey(model);
        return toData(model);
    }

    /**
     * 保存。
     *
     * @param data 数据
     */
    public static void save(@NonNull ApiKeyData data) {
        SaApiKeyUtil.saveApiKey(toModel(data));
    }

    /**
     * 删除。
     *
     * @param apiKey 接口键
     */
    public static void delete(@NonNull String apiKey) {
        SaApiKeyUtil.deleteApiKey(apiKey);
    }

    /**
     * 按登录标识删除。
     *
     * @param loginId 登录标识
     */
    public static void deleteByLoginId(@NonNull Object loginId) {
        SaApiKeyUtil.deleteApiKeyByLoginId(loginId);
    }

    /**
     * 按键读取。
     *
     * @param apiKey 接口键
     * @return 结果
     */
    @Nullable
    public static ApiKeyData get(@NonNull String apiKey) {
        ApiKeyModel model = SaApiKeyUtil.getApiKey(apiKey);
        return Objects.isNull(model) ? null : toData(model);
    }

    /**
     * 按登录标识列出。
     *
     * @param loginId 登录标识
     * @return 结果集合
     */
    public static @NonNull List<ApiKeyData> listByLoginId(@NonNull Object loginId) {
        List<ApiKeyModel> models = SaApiKeyUtil.getApiKeyList(loginId);
        if ((Objects.isNull(models) || models.isEmpty())) {
            return List.of();
        }
        List<ApiKeyData> list = new ArrayList<>(models.size());
        for (ApiKeyModel model : models) {
            list.add(toData(model));
        }
        return list;
    }

    /**
     * 执行检查。
     *
     * @param apiKey 接口键
     */
    public static void check(@NonNull String apiKey) {
        SaApiKeyUtil.checkApiKey(apiKey);
    }

    /**
     * 检查范围是否允许。
     *
     * @param apiKey 接口键
     * @param scopes 范围
     */
    public static void checkScope(@NonNull String apiKey, String... scopes) {
        SaApiKeyUtil.checkApiKeyScope(apiKey, scopes);
    }

    private static ApiKeyModel toModel(ApiKeyData data) {
        ApiKeyModel model = new ApiKeyModel();
        model.setApiKey(data.apiKey());
        model.setLoginId(data.loginId());
        model.setTitle(data.title());
        if (Objects.nonNull((data.scopes()))) {
            model.setScopes(data.scopes());
        }
        model.setIsValid(data.isValid());
        Long expires = data.expiresTimeEpoch();
        model.setExpiresTime(Objects.nonNull(expires) && expires >= 0
                ? expires
                : SaTokenDao.NEVER_EXPIRE);
        if (Objects.nonNull((data.actorType()))) {
            model.addExtra(AuthConstant.ACTOR_TYPE_KEY, data.actorType());
        }
        return model;
    }

    private static ApiKeyData toData(ApiKeyModel model) {
        Object actor = Objects.isNull(model.getExtraData())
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
                Objects.isNull(actor) ? null : String.valueOf(actor),
                expires);
    }
}
