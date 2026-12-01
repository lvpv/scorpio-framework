package com.lvpb.scorpio.framework.auth.facade;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.jspecify.annotations.Nullable;

/**
 * 登录结果（17 号规格 Q-A04③ v1.2 纯净化重构，2026-11-01 用户裁决回填）
 *
 * <p><b>协议纯净原则（v1.1→v1.2 变更）：</b></p>
 * <ul>
 *   <li><b>loginId 字段移除</b>——复合 loginId（"tenantId-userId"）是 sa-token
 *       会话域的<b>内部编码</b>（实现细节），非业务契约：前端认证只依赖 token，
 *       内部标识进协议层属于实现泄漏；</li>
 *   <li><b>tenantId 改条件返回</b>——租户会话域（命令显式或 TenantContext 有值）
 *       返回归属租户；<b>纯单租户应用自然为 null</b>（无租户上下文不编造平台 1
 *       进协议层——内部会话仍恒有租户段，仅返回层面诚实化）；</li>
 *   <li><b>payload 扩展位</b>——业务自定义载荷（昵称/头像/部门等），经
 *       {@link LoginResultEnhancer} SPI 注入；业务也可在 Controller 层自行组装
 *       （双通道，零强制）。</li>
 * </ul>
 *
 * @param tokenValue Sa-Token 签发的 token 值（认证唯一凭据）
 * @param userId      用户 ID
 * @param tenantId    租户 ID（可空——纯单租户应用为 null）
 * @param payload     业务自定义载荷（可空——enhancer 未注册/未写入时 null）
 */
public record LoginResult(
        String tokenValue,
        Long userId,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        @Nullable Long tenantId,
        @Nullable Object payload) {
}
