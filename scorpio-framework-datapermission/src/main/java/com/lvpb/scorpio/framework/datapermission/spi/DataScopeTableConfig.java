package com.lvpb.scorpio.framework.datapermission.spi;

import org.jspecify.annotations.Nullable;

/**
 * 表数据权限配置（19 号规格——DataScopeConfigProvider 的数据面）
 *
 * <p>按 tableName 维度（09 号契约）声明该表各范围类型的判断列——框架经
 * {@link DataScopeConfigProvider} 查询（SPI 契约：热路径高频调用，实现必须自缓存）。</p>
 *
 * <p><b>列语义</b>：全可空——某范围类型的列未配置时，按 19 号 Q3-A 降级链处理
 * （该范围缺列 → 降级 SELF + ERROR 告警；SELF 列也缺 → fail-closed 拒绝）。</p>
 *
 * @param tableName        表名（全小写规范——MP Table 回调统一小写匹配）
 * @param userIdColumn     本人/降级兜底列（如 create_by）
 * @param orgIdColumn      部门维度列（ORG / ORG_AND_CHILD / CUSTOM_ORG）
 * @param tenantIdColumn   租户维度列（TENANT_ALL）
 * @param regionCodeColumn 行政区划列（REGION）
 * @author lvpb
 */
public record DataScopeTableConfig(
        String tableName,
        @Nullable String userIdColumn,
        @Nullable String orgIdColumn,
        @Nullable String tenantIdColumn,
        @Nullable String regionCodeColumn) {
}
