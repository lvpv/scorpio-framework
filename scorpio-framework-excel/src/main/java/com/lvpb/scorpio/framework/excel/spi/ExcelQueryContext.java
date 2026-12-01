package com.lvpb.scorpio.framework.excel.spi;

import org.jspecify.annotations.Nullable;

import java.util.Map;

/**
 * 动态导出查询上下文（32 号 Q3——数据源的查询入参）。
 *
 * @param tenantId  租户（数据源内部必须应用租户隔离——SPI 契约）
 * @param userId    触发用户
 * @param queryParams 查询参数（低代码动态查询协议/明确 DTO——由数据源实现解析）
 * @author lvpb
 */
public record ExcelQueryContext(
        Long tenantId,
        @Nullable Long userId,
        Map<String, Object> queryParams) {
}
