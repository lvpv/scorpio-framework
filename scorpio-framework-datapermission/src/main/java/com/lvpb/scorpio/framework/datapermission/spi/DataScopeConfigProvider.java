package com.lvpb.scorpio.framework.datapermission.spi;

import org.jspecify.annotations.Nullable;

/**
 * 表数据权限配置 SPI（19 号规格——四 SPI 之一，S-Fail 红线：模块启用必须实现）
 *
 * <p><b>职责</b>：表名 → 列映射。数据归业务（框架零表依赖——19 号对齐 auth/sso 哲学，
 * 与 forge 框架自带 sys_data_scope_config 实体+Mapper 的模式划界）。</p>
 *
 * <p><b>热路径契约</b>（19 号 Q8 裁决：业务自缓存）：本方法每条被拦截的 SQL 的
 * <b>每张表</b>各调用一次——实现方必须自行缓存（推荐启动期快照或 Caffeine 短 TTL），
 * 不得每次调用回查数据库。</p>
 *
 * <p><b>未配置表语义</b>：返回 null → 框架按 unconfigured-table-policy 处理
 * （默认 DENY 拒绝——06 号宪法"永不默认放行"；开发期可切 WARN 放行+告警）。</p>
 *
 * @author lvpb
 */
public interface DataScopeConfigProvider {

    /**
     * 按表名查询数据权限列配置。
     *
     * @param tableName 表名（MP Table 回调统一小写）
     * @return 列配置；null=未配置该表（走 unconfigured 策略）
     */
    @Nullable
    DataScopeTableConfig findByTableName(String tableName);
}
