package com.lvpb.scorpio.framework.excel.engine;

import org.jspecify.annotations.Nullable;

/**
 * 公式注入防护。去掉首部空白后再看第一个字符，若是 {@code = + - @} 则在原文前加单引号。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class ExcelFormulaGuard {

    private ExcelFormulaGuard() {
    }

    /**
     * 防护文本单元格。非字符串原样返回。
     *
     * @param value 原值
     * @return 防护后的值
     */
    public static @Nullable Object guard(@Nullable Object value) {
        if (!(value instanceof String text) || text.isEmpty()) {
            return value;
        }
        int index = 0;
        while (index < text.length() && Character.isWhitespace(text.charAt(index))) {
            index++;
        }
        if (index >= text.length()) {
            return text;
        }
        char first = text.charAt(index);
        if (first == '=' || first == '+' || first == '-' || first == '@') {
            return "'" + text;
        }
        return text;
    }
}
