package com.lvpb.scorpio.framework.datapermission.spi;

import com.lvpb.scorpio.framework.datapermission.expression.SqlPredicate;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 自定义范围码谓词 SPI（需求 4 的兑现：业务注册新范围类型）
 *
 * <p><b>机制</b>：业务实现本接口并注册 Bean + scopeType() 声明自定义码
 * （100+，契约）→ 角色表 data_scope 填该码 → 框架聚合时回调
 * {@link #buildPredicate} 获取该范围的 SQL 谓词（结构化对象——红线禁字符串拼接）。</p>
 *
 * <p>框架不内置业务流程表。流程经手人这类范围由业务实现本 SPI。</p>
 *
 * <p><b>热路径契约</b>：仅当用户范围集含本码时回调——实现方自缓存。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface DataScopePredicateProvider {

    /**
     * 自定义范围码（100+——契约下界；同一码多 Provider 后注册覆盖）。
     *
     * @return 编码
     */
    int scopeCode();

    /**
     * 范围名称（日志与启动自知用）。
     *
     * @return 名称
     */
    @NonNull
    String scopeName();

    /**
     * 构建该范围的 SQL 谓词（按目标列动态构建）。
     *
     * @param userId      当前用户 ID
     * @param column      本表已配置的相关列（业务决定用哪列——可用 orgIdColumn/
     * userIdColumn/表配置外的业务自有列；返回 RAW 形态时列名由业务掌握）
     * @param tableConfig 本表完整配置（业务可访问全部列映射）
     * @return 结构化谓词（null=该用户在此范围无数据——恒假）
     */
    @Nullable
    SqlPredicate buildPredicate(@NonNull Long userId, @NonNull String column,
                                @NonNull DataScopeTableConfig tableConfig);
}
