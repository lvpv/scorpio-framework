package com.lvpb.scorpio.framework.datapermission.spi;

import com.lvpb.scorpio.framework.datapermission.expression.SqlPredicate;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 自定义范围码谓词 SPI（19 号规格——09 号需求 4 的兑现：业务注册新范围类型）
 *
 * <p><b>机制</b>：业务实现本接口并注册 Bean + scopeType() 声明自定义码
 * （100+，09 号契约）→ 角色表 data_scope 填该码 → 框架聚合时回调
 * {@link #buildPredicate} 获取该范围的 SQL 谓词（结构化对象——04 号红线禁字符串拼接）。</p>
 *
 * <p><b>官方示范</b>（09 号流程经手人 FLOW_HANDLER 场景）：框架不内置任何业务概念
 * （forge 内置 sys_flow_record_participant 表 EXISTS 的边界污染不学——19 号修正），
 * 流程经手人由业务实现本 SPI。</p>
 *
 * <p><b>热路径契约</b>（Q8）：仅当用户范围集含本码时回调——实现方自缓存。</p>
 *
 * @author lvpb
 */
public interface DataScopePredicateProvider {

    /**
     * 自定义范围码（100+——09 号契约下界；同一码多 Provider 后注册覆盖）。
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
     *                    userIdColumn/表配置外的业务自有列；返回 RAW 形态时列名由业务掌握）
     * @param tableConfig 本表完整配置（业务可访问全部列映射）
     * @return 结构化谓词（null=该用户在此范围无数据——恒假）
     */
    @Nullable
    SqlPredicate buildPredicate(@NonNull Long userId, @NonNull String column,
                                @NonNull DataScopeTableConfig tableConfig);
}
