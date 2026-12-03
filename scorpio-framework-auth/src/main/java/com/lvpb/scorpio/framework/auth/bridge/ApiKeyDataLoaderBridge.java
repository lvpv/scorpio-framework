package com.lvpb.scorpio.framework.auth.bridge;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.auth.spi.apikey.ApiKeyData;
import com.lvpb.scorpio.framework.auth.spi.apikey.ApiKeyProvider;
import cn.dev33.satoken.apikey.model.ApiKeyModel;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;

/**
 * ApiKey 数据桥（18 号规格 Q-O04②——SaApiKeyDataLoader→ApiKeyProvider）
 *
 * <p>业务查表→ApiKeyData（scorpio record）→ApikeyModel（Sa-Token 内部模型）
 * —— SaApiKeyModel 不外泄（数据面归 SPI 三面分治）。</p>
 *
 * @author lvpb
 */
@RequiredArgsConstructor
public class ApiKeyDataLoaderBridge implements cn.dev33.satoken.apikey.loader.SaApiKeyDataLoader {

    /** ApiKey 数据 SPI */
    private final ApiKeyProvider apiKeyProvider;

    /**
     * 是否维护「账号→ApiKey」反向索引。
     *
     * <p>官方默认 true；scorpio 固定 false：{@code getLoginIdByApiKey} 的 loginId 取自
     * ApiKeyModel 数据源而非反向索引（字节码实证），关闭索引不影响鉴权解析链，
     * 仅影响「按账号反查 ApiKey 列表」管理场景——该能力归业务 SPI/管理端。</p>
     *
     * @return false
     */
    @Override
    public Boolean getIsRecordIndex() {
        return false;
    }

    /**
     * 按 apiKey 从 DB 加载模型（框架含缓存——实现侧零缓存代码）。
     *
     * @param namespace 命名空间
     * @param apiKey    key 值
     * @return SaApiKeyModel；不存在返回 null
     */
    @Override
    @Nullable
    public ApiKeyModel getApiKeyModelFromDatabase(String namespace, String apiKey) {
        ApiKeyData data = apiKeyProvider.findByApiKey(apiKey);
        if (ObjectUtil.isNull(data)) {
            return null;
        }
        return translate(data);
    }

    /**
     * ApiKeyData → SaApiKeyModel 转译。
     *
     * @param data scorpio record
     * @return Sa-Token 模型
     */
    private ApiKeyModel translate(ApiKeyData data) {
        ApiKeyModel model = new ApiKeyModel();
        model.setApiKey(data.apiKey());
        model.setLoginId(data.loginId());
        model.setTitle(data.title());
        if (ObjectUtil.isNotNull(data.scopes())) {
            model.setScopes(data.scopes());
        }
        model.setIsValid(data.isValid());
        // 过期时间（2026-11-01 实测修复：官方 timeExpired() 对默认 0 恒判过期——
        // scorpio 生命周期由 isValid 开关管理，此处显式 NEVER_EXPIRE；业务需要
        // 过期语义时扩展 ApiKeyData record 增设 expiresTime 字段）
        model.setExpiresTime(cn.dev33.satoken.dao.SaTokenDao.NEVER_EXPIRE);
        if (ObjectUtil.isNotNull(data.actorType())) {
            model.addExtra("actorType", data.actorType());
        }
        return model;
    }
}
