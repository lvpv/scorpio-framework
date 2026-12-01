package com.lvpb.scorpio.framework.tenant.enums;

/**
 * 租户隔离模式（16 号规格 Q-T02）
 *
 * <p>三值契约、首版两实现：FIELD/DATABASE 完整可用；SCHEMA 为契约预留
 * （配置或租户声明时启动 fail-fast——16 号 Q-T06）。</p>
 *
 * @author lvpb
 */
public enum TenantIsolationMode {

    /**
     * 字段隔离：共享表 + tenant_id 列，TenantLine SQL 改写（默认）
     */
    FIELD,

    /**
     * 独立库隔离：每租户独立数据源 + 切库路由（一库多租户经 Provider 映射支持）
     */
    DATABASE,

    /**
     * 表前缀隔离：同库不同表名（契约预留——本版本未实现，配置即报 10020050102）
     */
    SCHEMA
}
