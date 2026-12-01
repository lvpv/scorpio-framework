package com.lvpb.scorpio.framework.auth.social;

import org.jspecify.annotations.Nullable;

/**
 * 社交用户归一化结果（17 号规格——各平台字段映射后统一形态）
 *
 * <p>idp 返回的原始 JSON 经 IdpProfile.fieldMapping 归一化——框架后续
 * 流程只处理此形态（平台差异在 Profile 层终结）。</p>
 *
 * @param platform 平台
 * @param openId    平台用户唯一标识（必须——绑定查询键）
 * @param unionId   主体级 ID（可空——平台支持才有）
 * @param nickname  昵称（展示用快照）
 * @param avatar    头像（展示用快照）
 */
public record SocialUser(
        SocialPlatform platform,
        String openId,
        @Nullable String unionId,
        @Nullable String nickname,
        @Nullable String avatar) {
}
