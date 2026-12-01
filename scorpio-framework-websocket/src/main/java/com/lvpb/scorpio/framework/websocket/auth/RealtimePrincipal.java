package com.lvpb.scorpio.framework.websocket.auth;

import cn.hutool.core.util.ObjectUtil;
import org.jspecify.annotations.Nullable;

import java.util.Set;

/**
 * 实时会话主体（36 号 Q5——租户级 Principal 五元组）。
 *
 * <p>连接认证成功后建立，随会话生命周期存在——推送路由与频道授权的
 * 身份锚（tenantId 参与频道 key 构成租户隔离）。permissions 为
 * 认证时快照（CHANNEL PLATFORM 判定与 ChannelAuthorizer 业务授权用）。</p>
 *
 * @param tenantId   租户
 * @param userId     用户
 * @param username   用户名
 * @param clientCode 客户端标识（admin/app/miniapp——连接治理与在线状态维度）
 * @param sessionId  会话标识（本连接唯一）
 * @param permissions 权限快照（可空——认证器提供的场景）
 * @author lvpb
 */
public record RealtimePrincipal(
        Long tenantId,
        Long userId,
        String username,
        String clientCode,
        String sessionId,
        @Nullable Set<String> permissions) {

    /**
     * 是否有指定权限码。
     *
     * @param permission 权限码
     * @return true 有（无权限快照时 false——fail-closed）
     */
    public boolean hasPermission(String permission) {
        return ObjectUtil.isNotNull(permissions) && permissions.contains(permission);
    }
}
