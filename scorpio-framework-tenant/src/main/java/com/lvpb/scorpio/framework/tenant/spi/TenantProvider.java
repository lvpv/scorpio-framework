package com.lvpb.scorpio.framework.tenant.spi;

import org.jspecify.annotations.Nullable;

/**
 * 租户元数据提供者 SPI（两接口合并版，业务实现）
 *
 * <p>存储和缓存由业务实现。租户读多写少，建议缓存；隔离模式变更时由业务清除缓存。</p>
 *
 * <p>{@code isolation-mode=DATABASE} 时必需
 * （无 Bean 启动报 10020050104）；FIELD 模式不需要（行级直读 TenantContext，
 * 本接口仅 Filter 的 status 防线可选使用——未注册时防线跳过）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface TenantProvider {

    /**
     * 查询租户元数据（存在性 + 隔离模式覆盖声明 + status）。
     *
     * @param tenantId 租户 ID
     * @return 租户信息；不存在返回 null
     */
    @Nullable
    TenantInfo findById(Long tenantId);

    /**
     * 查询租户库连接配置（DATABASE 模式路由必需）。
     *
     * @param tenantId 租户 ID
     * @return 连接配置；FIELD 型租户或未配置时返回 null
     */
    @Nullable
    TenantDatasourceConfig findDatasourceConfig(Long tenantId);
}
