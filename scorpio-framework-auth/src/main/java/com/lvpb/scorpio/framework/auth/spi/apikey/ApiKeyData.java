package com.lvpb.scorpio.framework.auth.spi.apikey;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * API Key 数据载体（18 号规格 Q-O04——双形态字段）
 *
 * @param apiKey    key 值（AK- 前缀随机串）
 * @param loginId   绑定的用户/服务账号 ID
 * @param title     名称
 * @param scopes    权限范围
 * @param isValid   是否有效
 * @param actorType 形态声明（USER 委托型 / SERVICE 服务型——缺省 USER）
 */
public record ApiKeyData(
        String apiKey,
        String loginId,
        String title,
        List<String> scopes,
        boolean isValid,
        @Nullable String actorType) {
}
