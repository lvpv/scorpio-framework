package com.lvpb.scorpio.framework.datapermission.spi;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * 用户数据范围 SPI（19 号规格——四 SPI 之二，S-Fail 红线：模块启用必须实现）
 *
 * <p><b>职责</b>：用户 → 生效范围集（角色范围并集的数据源）。业务侧从
 * sys_role.data_scope + sys_role_data_scope（自定义部门明细）等自有表查询——
 * 框架不建表不定义模型（零表依赖）。</p>
 *
 * <p><b>热路径契约</b>（Q8 裁决：业务自缓存）：每条被拦截 SQL 调用一次——
 * 实现方必须自缓存（角色/范围是低频管理面数据，缓存命中率天然极高）。</p>
 *
 * <p><b>返回语义</b>：空列表=用户无任何范围配置（框架走 SELF 兜底——09 号需求 1）；
 * 范围内含 {@link DataScope#ALL} 即全量直通（并集短路）。</p>
 *
 * @author lvpb
 */
public interface DataScopeUserProvider {

    /**
     * 查询用户生效范围集（多角色聚合——19 号并集裁决的原始数据面）。
     *
     * @param userId 用户 ID（来自 UserInfo——恒有值）
     * @return 范围列表（空=无配置走 SELF 兜底；多元素=并集）
     */
    @NonNull
    List<DataScope> loadScopes(@Nullable Long userId);

    /**
     * 用户单条范围（19 号并集裁决的载体）
     *
     * @param code           范围编码（1~7 内置 / 100+ 业务自定义 / null=未配置）
     * @param customOrgIds   自定义部门明细（code=6 时非空；其他范围恒 null）
     * @param resourceModule 资源模块限定（可空——预留：同角色在不同模块可不同范围，
     *                       对齐 forge sys_role_module_data_scope 的业务化实现，
     *                       19 号简化为单字段透传）
     */
    record DataScope(@Nullable Integer code,
                     @Nullable List<Long> customOrgIds,
                     @Nullable String resourceModule) {
    }
}
