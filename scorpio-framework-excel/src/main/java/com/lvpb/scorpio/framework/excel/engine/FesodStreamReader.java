package com.lvpb.scorpio.framework.excel.engine;

import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.excel.exception.ExcelReason;
import com.lvpb.scorpio.framework.excel.spi.ExcelColumnDefinition;
import com.lvpb.scorpio.framework.excel.task.ExcelTaskCanceledException;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.context.AnalysisContext;
import org.apache.fesod.sheet.event.AnalysisEventListener;
import org.jspecify.annotations.Nullable;

import java.io.InputStream;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Fesod 流式读。按表头名绑定字段，不按下标。
 *
 * @author lvpb
 */
public final class FesodStreamReader {

    private FesodStreamReader() {
    }

    /**
     * 流式读取。
     *
     * @param inputStream           Excel 流
     * @param expectedColumns       期望列；null 时字段名为 column{下标}
     * @param unknownColumnStrategy ignore 或 error
     * @param maxRows               数据行上限；超过失败。小于等于 0 视为 1
     * @param rowConsumer           行回调（Excel 行号从 2 起，1 是表头；行 Map 的键是字段名）
     */
    public static void read(InputStream inputStream, @Nullable List<ExcelColumnDefinition> expectedColumns,
                            @Nullable String unknownColumnStrategy, int maxRows,
                            BiConsumer<Integer, Map<String, Object>> rowConsumer) {
        boolean errorOnUnknown = "error".equalsIgnoreCase(StrUtil.nullToEmpty(unknownColumnStrategy));
        Map<String, ExcelColumnDefinition> byName = index(expectedColumns);
        Map<Integer, String> headIndex = new HashMap<>();
        int limit = maxRows > 0 ? maxRows : 1;
        int[] dataRows = {0};
        try {
            FesodSheet.read(inputStream, new AnalysisEventListener<Map<Integer, Object>>() {
                @Override
                public void invokeHeadMap(Map<Integer, String> headMap, AnalysisContext context) {
                    headIndex.clear();
                    if (headMap != null) {
                        headIndex.putAll(headMap);
                    }
                    if (expectedColumns != null) {
                        validateHead(headIndex, byName, errorOnUnknown);
                    }
                }

                @Override
                public void invoke(Map<Integer, Object> data, AnalysisContext context) {
                    dataRows[0]++;
                    if (dataRows[0] > limit) {
                        throw new FrameworkException(ExcelReason.EXCEL_ROW_LIMIT_EXCEEDED);
                    }
                    rowConsumer.accept(dataRows[0] + 1, toRow(data, expectedColumns, byName, headIndex, errorOnUnknown));
                }

                @Override
                public void doAfterAllAnalysed(AnalysisContext context) {
                    // 消费方自行汇总
                }
            }).sheet().doRead();
        } catch (FrameworkException | ExcelTaskCanceledException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            RuntimeException specific = unwrap(ex);
            if (specific != ex) {
                throw specific;
            }
            throw ex;
        }
    }

    private static Map<String, Object> toRow(Map<Integer, Object> data,
                                             @Nullable List<ExcelColumnDefinition> expectedColumns,
                                             Map<String, ExcelColumnDefinition> byName,
                                             Map<Integer, String> headIndex,
                                             boolean errorOnUnknown) {
        Map<String, Object> row = new LinkedHashMap<>();
        if (data == null) {
            return row;
        }
        if (expectedColumns == null) {
            data.forEach((index, value) -> row.put("column" + index, value));
            return row;
        }
        for (Map.Entry<Integer, Object> entry : data.entrySet()) {
            String normalized = ExcelHeaders.normalize(headIndex.get(entry.getKey()));
            if (normalized.isEmpty()) {
                continue;
            }
            ExcelColumnDefinition column = byName.get(normalized);
            if (column == null) {
                if (errorOnUnknown) {
                    throw new FrameworkException(ExcelReason.EXCEL_HEADER_MISMATCH, "未知列: " + normalized);
                }
                continue;
            }
            row.put(column.fieldName(), entry.getValue());
        }
        return row;
    }

    private static Map<String, ExcelColumnDefinition> index(@Nullable List<ExcelColumnDefinition> columns) {
        Map<String, ExcelColumnDefinition> byName = new LinkedHashMap<>();
        if (columns == null) {
            return byName;
        }
        for (ExcelColumnDefinition column : columns) {
            String name = ExcelHeaders.normalize(column.columnName());
            if (name.isEmpty()) {
                throw new FrameworkException(ExcelReason.EXCEL_HEADER_MISMATCH, "列名为空: " + column.fieldName());
            }
            if (byName.put(name, column) != null) {
                throw new FrameworkException(ExcelReason.EXCEL_HEADER_MISMATCH, "列名重复: " + name);
            }
        }
        return byName;
    }

    private static void validateHead(Map<Integer, String> headMap, Map<String, ExcelColumnDefinition> byName,
                                     boolean errorOnUnknown) {
        Map<String, String> actual = new LinkedHashMap<>();
        for (String header : headMap.values()) {
            String name = ExcelHeaders.normalize(header);
            if (name.isEmpty()) {
                continue;
            }
            if (actual.put(name, header) != null) {
                throw new FrameworkException(ExcelReason.EXCEL_HEADER_MISMATCH, "表头重复: " + name);
            }
        }
        for (String required : byName.keySet()) {
            if (!actual.containsKey(required)) {
                throw new FrameworkException(ExcelReason.EXCEL_HEADER_MISMATCH, "缺少列: " + required);
            }
        }
        if (errorOnUnknown) {
            for (String name : actual.keySet()) {
                if (!byName.containsKey(name)) {
                    throw new FrameworkException(ExcelReason.EXCEL_HEADER_MISMATCH, "未知列: " + name);
                }
            }
        }
    }

    private static RuntimeException unwrap(RuntimeException error) {
        Throwable cursor = error;
        while (cursor != null) {
            if (cursor instanceof FrameworkException || cursor instanceof ExcelTaskCanceledException) {
                return (RuntimeException) cursor;
            }
            cursor = cursor.getCause();
        }
        return error;
    }
}
