package com.lvpb.scorpio.framework.excel.engine;

import cn.hutool.core.util.StrUtil;
import org.jspecify.annotations.Nullable;

/**
 * 公式注入防护器（32 号 Q7——修 forge 问题 12 完全没有的现场）。
 *
 * <p>所有文本单元格写出前过本类：{@code = + - @} 开头前加单引号；
 * {@code \t \r} 开头转义为可见标记；从根上禁止 Excel 把内容当公式执行。</p>
 *
 * @author lvpb
 */
public final class ExcelFormulaGuard {

    private ExcelFormulaGuard() {
    }

    /**
     * 防护文本单元格（null 安全）。
     *
     * @param value 原值
     * @return 防护后值（非文本类型原样——数字/日期不受影响）
     */
    public static @Nullable Object guard(@Nullable Object value) {
        if (!(value instanceof String text) || StrUtil.isEmpty(text)) {
            return value;
        }
        char first = text.charAt(0);
        // 公式触发前缀（Excel 公式语法四前缀）
        if (first == '=' || first == '+' || first == '-' || first == '@') {
            return "'" + text;
        }
        // 制表/回车开头（CSV 注入同族——转可见防 Excel 解析异常）
        if (first == '\t' || first == '\r') {
            return "'" + text;
        }
        return text;
    }
}
