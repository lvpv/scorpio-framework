package com.lvpb.scorpio.framework.excel.template;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.excel.engine.ExcelHeaders;
import com.lvpb.scorpio.framework.excel.exception.ExcelReason;
import com.lvpb.scorpio.framework.excel.spi.ExcelColumnDefinition;
import com.lvpb.scorpio.framework.excel.spi.ExcelDictProvider;
import com.lvpb.scorpio.framework.excel.validate.ExcelImportRule;
import lombok.extern.slf4j.Slf4j;
import org.apache.fesod.sheet.ExcelWriter;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.write.builder.ExcelWriterBuilder;
import org.apache.fesod.sheet.write.handler.SheetWriteHandler;
import org.apache.fesod.sheet.write.metadata.WriteSheet;
import org.apache.fesod.sheet.write.metadata.holder.WriteSheetHolder;
import org.apache.fesod.sheet.write.metadata.holder.WriteWorkbookHolder;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationConstraint;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 导入模板。只写表头一行：必填列名追加 {@code *}，示例和说明不落单元格，避免被导入进 handler。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class ExcelTemplateGenerator {

    /** 数据区从第 2 行（0-based 下标 1）起挂下拉 */
    private static final int DATA_START_ROW = 1;

    private static final int DROPDOWN_ROW_SPAN = 1000;

    private final @Nullable ExcelDictProvider dictProvider;

    /**
     * @param dictProvider 字典；可空时不挂下拉
     */
    public ExcelTemplateGenerator(@Nullable ExcelDictProvider dictProvider) {
        this.dictProvider = dictProvider;
    }

    /**
     * 生成只有表头的 xlsx。
     *
     * @param columns   列（顺序即表头顺序）
     * @param rules     规则（必填标记来源）
     * @param sheetName sheet 名
     * @return 模板字节
     */
    public byte[] generate(List<ExcelColumnDefinition> columns, @Nullable List<ExcelImportRule> rules,
                           String sheetName) {
        if ((Objects.isNull(columns) || columns.isEmpty())) {
            throw new FrameworkException(ExcelReason.EXCEL_COLUMNS_REQUIRED);
        }
        Map<String, ExcelImportRule> ruleMap = new HashMap<>();
        if (Objects.nonNull(rules)) {
            for (ExcelImportRule rule : rules) {
                ruleMap.putIfAbsent(rule.fieldName(), rule);
            }
        }
        List<String> headNames = new ArrayList<>();
        Map<Integer, List<String>> dropdowns = new LinkedHashMap<>();
        for (int i = 0; i < columns.size(); i++) {
            ExcelColumnDefinition column = columns.get(i);
            ExcelImportRule rule = ruleMap.get(column.fieldName());
            String displayName = ExcelHeaders.normalize(column.columnName());
            if (displayName.isEmpty()) {
                displayName = column.fieldName();
            }
            if (Objects.nonNull(rule) && rule.required()) {
                displayName = displayName + "*";
            }
            headNames.add(displayName);
            if ((StringUtils.hasText(column.dictType())) && Objects.nonNull(dictProvider)) {
                List<String> labels = dictProvider.dropdownLabels(column.dictType());
                if (!labels.isEmpty()) {
                    dropdowns.put(i, labels);
                }
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ExcelWriterBuilder builder = FesodSheet.write(out);
        builder.head(headBuilder -> {
            for (String name : headNames) {
                headBuilder.column(name);
            }
        });
        if (!dropdowns.isEmpty()) {
            builder.registerWriteHandler(new DropdownWriteHandler(dropdowns));
        }
        try (ExcelWriter writer = builder.build()) {
            WriteSheet sheet = FesodSheet.writerSheet((!StringUtils.hasText(sheetName) ? "导入模板" : sheetName)).build();
            writer.write(List.of(), sheet);
            writer.finish();
        }
        return out.toByteArray();
    }

        /**
         * 之后工作表创建。
         *
         * @param writeWorkbookHolder 写入WorkbookHolder
         * @param writeSheetHolder 写入工作表Holder
         */
    private record DropdownWriteHandler(Map<Integer, List<String>> dropdowns) implements SheetWriteHandler {

        @Override
        public void afterSheetCreate(WriteWorkbookHolder writeWorkbookHolder, WriteSheetHolder writeSheetHolder) {
            Sheet sheet = writeSheetHolder.getSheet();
            DataValidationHelper helper = sheet.getDataValidationHelper();
            for (Map.Entry<Integer, List<String>> entry : dropdowns.entrySet()) {
                int columnIndex = entry.getKey();
                try {
                    DataValidationConstraint constraint = helper.createExplicitListConstraint(
                            entry.getValue().toArray(String[]::new));
                    CellRangeAddressList range = new CellRangeAddressList(
                            DATA_START_ROW, DATA_START_ROW + DROPDOWN_ROW_SPAN, columnIndex, columnIndex);
                    DataValidation validation = helper.createValidation(constraint, range);
                    validation.setShowErrorBox(true);
                    sheet.addValidationData(validation);
                } catch (RuntimeException ex) {
                    log.warn("[scorpio][excel] 字典下拉生成失败（列序 {}）: {}", columnIndex, ex.getMessage());
                }
            }
        }
    }
}
