package com.lvpb.scorpio.framework.log.annotation;

/**
 * 风险等级（高风险操作建议 RELIABLE/SYNC 的注解声明位）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public enum RiskLevel {

    /**
     * 低风险（缺省——普通读写）
     */
    LOW,

    /**
     * 中风险（配置变更/批量操作）
     */
    MEDIUM,

    /**
     * 高风险（权限/密钥/资金——建议 SYNC 或 RELIABLE）
     */
    HIGH
}
