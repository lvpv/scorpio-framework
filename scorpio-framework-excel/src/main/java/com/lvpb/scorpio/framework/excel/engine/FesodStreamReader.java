package com.lvpb.scorpio.framework.excel.engine;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.excel.exception.ExcelReason;
import com.lvpb.scorpio.framework.excel.spi.ExcelColumnDefinition;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.context.AnalysisContext;
import org.apache.fesod.sheet.event.AnalysisEventListener;
import org.apache.fesod.sheet.metadata.Head;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Fesod 流式读引擎（32 号 Q5——SAX 逐行监听器，修 forge 问题 9 readAllBytes 全量现场）。
 *
 * <p><b>行回调</b>：每行经 rowConsumer 参数回调（行号+表头字段名→值映射）——
 * 消费方（校验内核/handler 批量组装）零全量加载。表头校验在第一个表头事件处
 * （必需列缺失/未知列报错策略——Q8）。</p>
 *
 * @author lvpb
 */
public class FesodStreamReader {

    /**
     * 构造私有（经静态 read 入口——一次读一次实例）。
     */
    private FesodStreamReader() {
    }

    /**
     * 流式读取（表头校验+行回调）。
     *
     * @param inputStream Excel 流
     * @param expectedColumns 期望列（校验依据——null 跳过表头校验）
     * @param unknownColumnStrategy 未知列策略（"ignore"/"error"——null 按 ignore）
     * @param maxRows 行数上限（读到 maxRows+1 行抛 ROW_LIMIT——0=不限）
     * @param rowConsumer 行回调（参数一=全局行号从 2 起[1 是表头]，参数二=行数据）
     */
    public static void read(InputStream inputStream, @Nullable List<ExcelColumnDefinition> expectedColumns,
                           @Nullable String unknownColumnStrategy, int maxRows,
                           BiConsumer<Integer, Map<String, Object>> rowConsumer) {
        int[] rowIndexHolder = {1};
        FesodSheet.read(inputStream, new AnalysisEventListener<Map<Integer, Object>>() {
            @Override
            public void invokeHeadMap(Map<Integer, String> headMap, AnalysisContext context) {
                if (ObjectUtil.isNotNull(expectedColumns)) {
                    validateHead(headMap, expectedColumns,
                            "error".equalsIgnoreCase(StrUtil.nullToEmpty(unknownColumnStrategy)));
                }
            }

            @Override
            public void invoke(Map<Integer, Object> data, AnalysisContext context) {
                rowIndexHolder[0]++;
                if (maxRows > 0 && rowIndexHolder[0] > maxRows + 1) {
                    throw new FrameworkException(ExcelReason.EXCEL_ROW_LIMIT_EXCEEDED);
                }
                // 列序号→字段名映射（表头已校验——按 expectedColumns 的列序还原字段名）
                Map<String, Object> row = new LinkedHashMap<>();
                if (ObjectUtil.isNotNull(expectedColumns)) {
                    for (int i = 0; i < expectedColumns.size(); i++) {
                        row.put(expectedColumns.get(i).fieldName(), data.get(i));
                    }
                } else {
                    data.forEach((index, value) -> row.put("column" + index, value));
                }
                rowConsumer.accept(rowIndexHolder[0], row);
            }

            @Override
            public void doAfterAllAnalysed(AnalysisContext context) {
                // 流结束——无收尾动作（消费方自己汇总）
            }
        }).sheet().doRead();
    }

    /**
     * 表头校验（Q8——必需列存在性+未知列策略）。
     */
    private static void validateHead(Map<Integer, String> headMap,
                                     List<ExcelColumnDefinition> expectedColumns, boolean errorOnUnknown) {
        List<String> actual = new ArrayList<>(headMap.values());
        List<String> required = expectedColumns.stream()
                .map(ExcelColumnDefinition::columnName).toList();
        // 必需列缺失
        for (String column : required) {
            if (!actual.contains(column)) {
                throw new FrameworkException(ExcelReason.EXCEL_HEADER_MISMATCH);
            }
        }
        // 未知列报错策略（39 号 5.13：忽略[缺省]/报错可配）
        if (errorOnUnknown) {
            for (String column : actual) {
                if (!required.contains(column)) {
                    throw new FrameworkException(ExcelReason.EXCEL_HEADER_MISMATCH);
                }
            }
        }
    }
}
