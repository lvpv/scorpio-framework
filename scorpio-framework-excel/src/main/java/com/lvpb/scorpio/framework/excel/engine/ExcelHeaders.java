package com.lvpb.scorpio.framework.excel.engine;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 表头名归一：去空白，并剥掉模板必填标记（末尾 {@code *} / {@code ＊}）。
 *
 * @author lvpb
 * @since 2026-12-16
 */
public final class ExcelHeaders {

    private ExcelHeaders() {
    }

    /**
     * 归一表头。
     *
     * @param raw 单元格文本
     * @return 用于和列名对齐的文本；空表头得到空串
     */
    public static String normalize(@Nullable String raw) {
        if (Objects.isNull(raw)) {
            return "";
        }
        String text = raw.trim();
        while (text.endsWith("*") || text.endsWith("＊")) {
            text = text.substring(0, text.length() - 1).trim();
        }
        return text;
    }
}
