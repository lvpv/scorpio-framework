package com.lvpb.scorpio.framework.id.segment;

import cn.hutool.core.util.StrUtil;

/**
 * 单号格式化器（37 号修订版——业务单号面向人读的格式层）。
 *
 * <p><b>格式</b>：{@code prefix + [周期段] + 补零序号}。示例：
 * {@code SN-20261114-000123}（周期单号）、{@code PO000123}（无周期）。
 * <b>永不重用</b>：格式化层不复位序号（37 号修订版裁决——与 31 号版本
 * 历史哲学一致，审计要求编号不可复用；CosId seal 语义配合）。</p>
 *
 * @author lvpb
 */
public final class SequenceFormatter {

    private SequenceFormatter() {
    }

    /**
     * 格式化（无周期——prefix + 补零序号）。
     *
     * @param prefix   前缀（空串=无）
     * @param value    序号
     * @param length   补零位数
     * @return 单号（如 PO000123）
     */
    public static String format(String prefix, long value, int length) {
        return StrUtil.nullToEmpty(prefix) + pad(value, length);
    }

    /**
     * 格式化（周期——prefix + 周期段 + 补零序号）。
     *
     * @param prefix   前缀（空串=无）
     * @param period   周期键（如 20261114 / 202611 / 2026）
     * @param value    序号
     * @param length   补零位数
     * @return 单号（如 SN-20261114-000123）
     */
    public static String formatPeriodic(String prefix, String period, long value, int length) {
        String head = StrUtil.nullToEmpty(prefix);
        if (head.isEmpty()) {
            return period + "-" + pad(value, length);
        }
        return head + "-" + period + "-" + pad(value, length);
    }

    /**
     * 补零（序号超位数时原样——不截断不报错，业务自行评估位数）。
     */
    private static String pad(long value, int length) {
        String text = String.valueOf(value);
        if (text.length() >= length) {
            return text;
        }
        return String.format("%0" + length + "d", value);
    }
}
