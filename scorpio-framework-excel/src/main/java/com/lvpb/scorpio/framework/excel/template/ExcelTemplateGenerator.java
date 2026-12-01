package com.lvpb.scorpio.framework.excel.template;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.excel.spi.ExcelColumnDefinition;
import com.lvpb.scorpio.framework.excel.spi.ExcelDictProvider;
import com.lvpb.scorpio.framework.excel.validate.ExcelImportRule;
import lombok.extern.slf4j.Slf4j;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.ExcelWriter;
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

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 模板生成器（32 号 Q8——六件：必填标记(*)/示例值/字段说明/字典下拉/格式提示/图片列说明）。
 *
 * <p><b>三行结构</b>：行 1 表头（列名+必填*）/行 2 示例值/行 3 说明（字段说明+
 * 格式提示+字典可选值+图片列说明的合成）。<b>字典下拉</b>经 SheetWriteHandler
 * 挂 POI DataValidation（显式列表 255 字符超限或无 DictProvider 时降级为
 * 说明行可选值文字——fail-open 不炸生成）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class ExcelTemplateGenerator {

    /**
     * 下拉适用行范围（数据区行 3 起给 1000 行下拉——用户数据区）
     */
    private static final int DROPDOWN_ROW_SPAN = 1000;

    /**
     * 模板数据起始行（0 表头/1 示例/2 说明——数据从 3 起）
     */
    private static final int DATA_START_ROW = 3;

    /**
     * 日期格式缺省（与校验内核一致）
     */
    private static final String DEFAULT_DATE_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private final @Nullable ExcelDictProvider dictProvider;

    /**
     * 构造注入。
     *
     * @param dictProvider 字典提供者（可空——下拉与可选值提示降级跳过）
     */
    public ExcelTemplateGenerator(@Nullable ExcelDictProvider dictProvider) {
        this.dictProvider = dictProvider;
    }

    /**
     * 生成导入模板（列定义+规则合成——模板即导入规范文档）。
     *
     * @param columns   列定义集（序即列序）
     * @param rules     规则集（必填(*)/示例值/说明的来源——空集只出表头）
     * @param sheetName sheet 名
     * @return 模板字节（xlsx）
     */
    public byte[] generate(List<ExcelColumnDefinition> columns, List<ExcelImportRule> rules,
                           String sheetName) {
        Map<String, ExcelImportRule> ruleMap = new HashMap<>();
        for (ExcelImportRule rule : rules) {
            ruleMap.putIfAbsent(rule.fieldName(), rule);
        }
        // 件 1 必填标记（表头列名+*）与件 4 字典下拉计划
        List<String> headNames = new ArrayList<>();
        Map<Integer, List<String>> dropdowns = new LinkedHashMap<>();
        List<String> exampleCells = new ArrayList<>();
        List<String> descriptionCells = new ArrayList<>();
        for (int i = 0; i < columns.size(); i++) {
            ExcelColumnDefinition column = columns.get(i);
            ExcelImportRule rule = ruleMap.get(column.fieldName());
            String displayName = column.columnName();
            if (ObjectUtil.isNotNull(rule) && rule.required()) {
                displayName = displayName + "*";
            }
            headNames.add(displayName);
            exampleCells.add(exampleText(rule));
            descriptionCells.add(descriptionText(column, rule));
            if (StrUtil.isNotBlank(column.dictType()) && ObjectUtil.isNotNull(dictProvider)) {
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
            WriteSheet sheet = FesodSheet.writerSheet(
                    StrUtil.blankToDefault(sheetName, "导入模板")).build();
            // 单元素=一行（List 行——Fesod 2.1 对 Object[] 行炸 cglib，List 稳定）
            writer.write(Collections.singletonList((Object) exampleCells), sheet);
            writer.write(Collections.singletonList((Object) descriptionCells), sheet);
            writer.finish();
        }
        return out.toByteArray();
    }

    /**
     * 件 2 示例值（规则 example——无示例空串）。
     */
    private String exampleText(@Nullable ExcelImportRule rule) {
        if (ObjectUtil.isNull(rule) || StrUtil.isBlank(rule.example())) {
            return "";
        }
        return rule.example();
    }

    /**
     * 件 3/5/6 说明合成（字段说明+格式提示+字典可选值+图片列说明——一段文字多语义合成）。
     */
    private String descriptionText(ExcelColumnDefinition column, @Nullable ExcelImportRule rule) {
        List<String> segments = new ArrayList<>();
        if (ObjectUtil.isNotNull(rule) && StrUtil.isNotBlank(rule.description())) {
            segments.add(rule.description());
        }
        // 件 5 日期/数字格式提示
        if (ExcelColumnDefinition.TYPE_DATE.equals(column.columnType())) {
            segments.add("格式: " + StrUtil.blankToDefault(column.dateFormat(), DEFAULT_DATE_PATTERN));
        } else if (ExcelColumnDefinition.TYPE_NUMBER.equals(column.columnType())) {
            segments.add("数字");
        }
        // 字典可选值文字（下拉的降级锚——下拉失败仍有规范提示）
        if (StrUtil.isNotBlank(column.dictType())) {
            if (ObjectUtil.isNotNull(dictProvider)) {
                List<String> labels = dictProvider.dropdownLabels(column.dictType());
                if (!labels.isEmpty()) {
                    segments.add("可选值: " + String.join("/", labels));
                }
            } else {
                segments.add("值需符合字典 " + column.dictType());
            }
        }
        // 件 6 图片列说明
        if (ExcelColumnDefinition.TYPE_IMAGE.equals(column.columnType())) {
            segments.add("图片列：请填写图片 URL");
        }
        return String.join("；", segments);
    }

    /**
         * 字典下拉 handler（afterSheetCreate 挂 POI DataValidation——单列失败降级不阻断）。
         */
        private record DropdownWriteHandler(Map<Integer, List<String>> dropdowns) implements SheetWriteHandler {

        @Override
            public void afterSheetCreate(WriteWorkbookHolder writeWorkbookHolder,
                                         WriteSheetHolder writeSheetHolder) {
                Sheet sheet = writeSheetHolder.getSheet();
                DataValidationHelper helper = sheet.getDataValidationHelper();
                for (Map.Entry<Integer, List<String>> entry : dropdowns.entrySet()) {
                    int columnIndex = entry.getKey();
                    try {
                        DataValidationConstraint constraint = helper.createExplicitListConstraint(
                                entry.getValue().toArray(new String[0]));
                        CellRangeAddressList range = new CellRangeAddressList(
                                DATA_START_ROW, DATA_START_ROW + DROPDOWN_ROW_SPAN, columnIndex, columnIndex);
                        DataValidation validation = helper.createValidation(constraint, range);
                        validation.setShowErrorBox(true);
                        sheet.addValidationData(validation);
                    } catch (Exception e) {
                        log.warn("[scorpio][excel] 字典下拉生成失败（列序 {}）——降级为说明行可选值提示: {}",
                                columnIndex, e.getMessage());
                    }
                }
            }
        }
}
