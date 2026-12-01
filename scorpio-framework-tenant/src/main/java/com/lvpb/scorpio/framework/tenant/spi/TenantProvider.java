package com.lvpb.scorpio.framework.tenant.spi;

import org.jspecify.annotations.Nullable;

/**
 * 租户元数据提供者 SPI（16 号规格 Q-T05——两接口合并版，业务实现）
 *
 * <p>业务实现侧自由选择存储（租户表结构）与缓存策略（低频变高频读，建议缓存；
 * 模式变更时业务同侧 evict——16 号 Q-T07 SOP 第⑤步）。</p>
 *
 * <p>必需性按模式（Q-T05）：{@code isolation-mode=DATABASE} 时必需
 * （无 Bean 启动报 10020050104）；FIELD 模式不需要（行级直读 TenantContext，
 * 本接口仅 Filter 的 status 防线可选使用——未注册时防线跳过）。</p>
 *
 * @author lvpb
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
