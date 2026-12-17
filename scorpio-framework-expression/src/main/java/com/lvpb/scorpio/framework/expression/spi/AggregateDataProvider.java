package com.lvpb.scorpio.framework.expression.spi;

/**
 * 子表聚合 Provider SPI（AGGREGATE 公式的数据通道）。
 *
 * <p><b>契约条款</b>：同 {@link LookupDataProvider}——数据权限强制/
 * 返回值脱敏/超时行数框架施加。聚合语义按关系定义（主表+子表——
 * 不允许任意表连接）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public interface AggregateDataProvider {

    /**
     * 子表聚合。
     *
     * @param request 聚合请求
     * @return 聚合结果（数值）
     */
    Object aggregate(AggregateRequest request);

    /**
     * 聚合请求。
     *
     * @param relationCode 子表关系编码
     * @param fieldCode    聚合字段
     * @param aggregateFn  聚合函数（SUM/COUNT/AVG/MAX/MIN）
     */
    record AggregateRequest(String relationCode, String fieldCode, String aggregateFn) {
    }
}