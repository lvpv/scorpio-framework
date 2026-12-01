package com.lvpb.scorpio.framework.auth.resolver;

import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;

import cn.dev33.satoken.apikey.template.SaApiKeyUtil;
import cn.dev33.satoken.apikey.exception.ApiKeyException;
import com.lvpb.scorpio.framework.auth.session.CompositeLoginId;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import org.jspecify.annotations.Nullable;
import cn.hutool.core.util.ObjectUtil;

/**
 * ApiKey 解析分支（18 号规格 Q-O04——UnifiedTokenResolver 第三分支）
 *
 * <p>机器身份：apikey param 校验 → loginId 提取（双形态：
 * USER 委托型=普通用户 id / SERVICE 服务型=服务账号 id——extra.actorType 声明）。
 * ApiKey 请求不走 scorpio-token header 而走 apikey 参数。</p>
 *
 * @author lvpb
 */
public class ApiKeyResolver implements UnifiedTokenResolver {

    /**
     * ApiKey 请求参数名
     */
    private static final String APIKEY_PARAM = "apikey";

    @Override
    public boolean supports(@Nullable String tokenValue) {
        return ObjectUtil.isNotNull(tokenValue) && tokenValue.startsWith("AK-");
    }

    @Override
    public String resolve(@Nullable String tokenValue) {
        if (ObjectUtil.isNull(tokenValue)) {
            throw new BusinessException(CoreExceptionCode.TOKEN_INVALID);
        }
        try {
            SaApiKeyUtil.checkApiKey(tokenValue);
            Object loginId = SaApiKeyUtil.getLoginIdByApiKey(tokenValue);
            if (ObjectUtil.isNull(loginId)) {
                throw new BusinessException(CoreExceptionCode.TOKEN_INVALID);
            }
            return String.valueOf(loginId);
        } catch (ApiKeyException e) {
            throw new BusinessException(CoreExceptionCode.TOKEN_INVALID);
        }
    }
}
