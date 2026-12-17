package com.lvpb.scorpio.framework.expression.execute;

import com.lvpb.scorpio.framework.expression.spi.AggregateDataProvider;
import com.lvpb.scorpio.framework.expression.spi.LookupDataProvider;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * 公式执行上下文（引擎与业务数据的唯一接口）。
 *
 * <p><b>设计语义</b>：fieldValues 是求值变量环境（调用方组装）；三
 * Provider 是数据访问挂点（LOOKUP/AGGREGATE 占位调用在执行期转此处）。
 * 引擎不持有 SqlSession/DataSource/任何 Store（无循环路径）。</p>
 *
 * @param tenantId         租户
 * @param userId           用户
 * @param objectCode       对象编码
 * @param recordId         记录标识（LOOKUP 关联定位用）
 * @param formVersion      表单版本（trace 元数据）
 * @param fieldValues      变量环境（字段→值——含初始值与上游公式产出）
 * @param lookupProvider   跨对象取值 Provider（可空——LOOKUP 公式缺席时报错）
 * @param aggregateProvider 子表聚合 Provider（可空——同上）
 * @param traceId          链路标识（trace 元数据）
 * @author lvpb
 * @since 2026-11-27
 */
public record FormulaExecutionContext(
        @Nullable Long tenantId,
        @Nullable Long userId,
        String objectCode,
        @Nullable String recordId,
        String formVersion,
        Map<String, Object> fieldValues,
        @Nullable LookupDataProvider lookupProvider,
        @Nullable AggregateDataProvider aggregateProvider,
        @Nullable String traceId) {

    /**
     * 便捷构建器（fieldValues 可变 Map——执行引擎回填计算值）。
     *
     * @param objectCode   对象编码
     * @param formVersion  表单版本
     * @param fieldValues  变量环境
     * @return 上下文
     */
    public static FormulaExecutionContext of(String objectCode, String formVersion,
                                             Map<String, Object> fieldValues) {
        return new FormulaExecutionContext(null, null, objectCode, null, formVersion,
                fieldValues, null, null, null);
    }

    /**
     * 变量环境可变快照（执行引擎内回填用）。
     *
     * @return 可变 Map（原 fieldValues 的副本——不污染调用方原 Map）
     */
    public Map<String, Object> mutableEnv() {
        return new HashMap<>(fieldValues);
    }
}