package com.lvpb.scorpio.framework.excel.spi;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.excel.exception.ExcelReason;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import org.springframework.util.StringUtils;

/**
 * Handler / DataSource 按 code 索引。重复或空白 code 在构造时失败。
 *
 * @author lvpb
 * @since 2026-12-16
 */
public final class ExcelSpiRegistry {

    private final Map<String, ExcelImportHandler> handlers;
    private final Map<String, ExcelDataSource> dataSources;

    /**
     * @param handlers    导入处理器
     * @param dataSources 导出数据源
     */
    public ExcelSpiRegistry(List<ExcelImportHandler> handlers, List<ExcelDataSource> dataSources) {
        this.handlers = index(handlers, ExcelImportHandler::code, ExcelReason.EXCEL_DUPLICATE_HANDLER);
        this.dataSources = index(dataSources, ExcelDataSource::code, ExcelReason.EXCEL_DUPLICATE_DATA_SOURCE);
    }

    /**
     * @param code 处理器 code
     * @return 处理器
     */
    public ExcelImportHandler requireHandler(String code) {
        ExcelImportHandler handler = handlers.get(code);
        if (Objects.isNull(handler)) {
            throw new FrameworkException(ExcelReason.EXCEL_IMPORT_HANDLER_NOT_FOUND,
                    "导入处理器未注册: " + code);
        }
        return handler;
    }

    /**
     * @param code 数据源 code
     * @return 数据源
     */
    public ExcelDataSource requireDataSource(String code) {
        ExcelDataSource dataSource = dataSources.get(code);
        if (Objects.isNull(dataSource)) {
            throw new FrameworkException(ExcelReason.EXCEL_DATA_SOURCE_NOT_FOUND,
                    "导出数据源未注册: " + code);
        }
        return dataSource;
    }

    /**
     * @return 已注册处理器数量
     */
    public int handlerCount() {
        return handlers.size();
    }

    /**
     * @return 已注册数据源数量
     */
    public int dataSourceCount() {
        return dataSources.size();
    }

    private static <T> Map<String, T> index(List<T> items, Function<T, String> codeFn, ExcelReason duplicate) {
        Map<String, T> map = new LinkedHashMap<>();
        if (Objects.isNull(items)) {
            return Map.of();
        }
        for (T item : items) {
            String code = codeFn.apply(item);
            if (!StringUtils.hasText(code)) {
                throw new FrameworkException(duplicate, "SPI code 不能为空");
            }
            if (map.containsKey(code)) {
                throw new FrameworkException(duplicate, "重复的 code: " + code);
            }
            map.put(code, item);
        }
        return Map.copyOf(map);
    }
}
