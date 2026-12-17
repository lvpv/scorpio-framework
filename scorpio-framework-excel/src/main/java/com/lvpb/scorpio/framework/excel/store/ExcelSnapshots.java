package com.lvpb.scorpio.framework.excel.store;

import com.lvpb.scorpio.framework.core.util.JsonUtils;
import com.lvpb.scorpio.framework.excel.spi.ExcelColumnDefinition;
import com.lvpb.scorpio.framework.excel.validate.ExcelImportRule;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.type.TypeReference;

import java.util.List;
import java.util.Objects;

/**
 * 列与导入规则的 JSON 快照。
 *
 * @author lvpb
 * @since 2026-12-16
 */
public final class ExcelSnapshots {

    private static final TypeReference<List<ExcelColumnDefinition>> COLUMNS = new TypeReference<>() {
    };
    private static final TypeReference<List<ExcelImportRule>> RULES = new TypeReference<>() {
    };

    private ExcelSnapshots() {
    }

    /**
     * @param columns 列；null 当空列表
     * @return JSON
     */
    public static String columnsJson(@Nullable List<ExcelColumnDefinition> columns) {
        return JsonUtils.toJson(Objects.isNull(columns) ? List.of() : columns);
    }

    /**
     * @param json 列 JSON
     * @return 列；空白 JSON 得到空列表
     */
    public static List<ExcelColumnDefinition> columns(@Nullable String json) {
        List<ExcelColumnDefinition> list = JsonUtils.fromJson(json, COLUMNS);
        return Objects.isNull(list) ? List.of() : List.copyOf(list);
    }

    /**
     * @param rules 规则；null 当空列表
     * @return JSON
     */
    public static String rulesJson(@Nullable List<ExcelImportRule> rules) {
        return JsonUtils.toJson(Objects.isNull(rules) ? List.of() : rules);
    }

    /**
     * @param json 规则 JSON
     * @return 规则
     */
    public static List<ExcelImportRule> rules(@Nullable String json) {
        List<ExcelImportRule> list = JsonUtils.fromJson(json, RULES);
        return Objects.isNull(list) ? List.of() : List.copyOf(list);
    }
}
