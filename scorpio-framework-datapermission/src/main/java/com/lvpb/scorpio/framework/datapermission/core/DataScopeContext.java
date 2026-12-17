package com.lvpb.scorpio.framework.datapermission.core;

import lombok.Builder;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 数据权限上下文（UserInfo 数据面的快照提取）
 *
 * <p>来源 core {@code UserInfo}（auth ExecuteIdentityFilter 写入的 UserContext）：
 * 恒有值 userId/tenantId；可空 orgIds/regionCode/regionLevel。handler 每表回调时
 * 一次构建（同请求多表复用——避免每表重复取 context）。</p>
 *
 * @param userId     用户 ID（恒有——auth 预载）
 * @param tenantId   租户 ID（恒有——单租户=平台租户 1）
 * @param orgIds     部门集（可空集合——ORG/ORG_AND_CHILD 数据源）
 * @param regionCode 区划编码（REGION 数据源——可空）
 * @param regionLevel 区划级别（1=省 2=市 3=区县——省级放行判定）
 * @param scopes     用户生效范围集（DataScopeUserProvider 查询结果——并集原料）
 * @author lvpb
 * @since 2026-12-02
 */
@Builder
public record DataScopeContext(
        Long userId,
        Long tenantId,
        @Nullable Set<Long> orgIds,
        @Nullable String regionCode,
        @Nullable Integer regionLevel,
        @Nullable List<com.lvpb.scorpio.framework.datapermission.spi.DataScopeUserProvider.DataScope> scopes) {

    /**
     * 无登录用户哨兵（内部任务场景——框架按 fail-closed 拒绝，
     * 显式跳过通道经 @IgnoreDataScope 放行）
     *
     * @return 新的实例
     */
    public static DataScopeContext anonymous() {
        return new DataScopeContext(null, null, null, null, null, null);
    }

    /**
     * 是否无登录用户。
     *
     * @return true=未登录/内部线程
     */
    public boolean isAnonymous() {
        return Objects.isNull(userId);
    }
}
