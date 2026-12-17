package com.lvpb.scorpio.framework.crypto.util;

import org.jspecify.annotations.Nullable;
import java.util.Objects;
import org.springframework.util.StringUtils;

/**
 * 脱敏/字符串小工具（替代 hutool-core StrUtil 常用片段）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public final class CryptoStrings {

    private CryptoStrings() {
    }

    /**
     * 判断空白。null、空串和纯空白都视为空白。
     *
     * @param value 文本
     * @return 是否空白
     */
    public static boolean isBlank(@Nullable String value) {
        return !StringUtils.hasText(value);
    }

    /**
     * 空白时返回默认值。
     *
     * @param value 文本
     * @param defaults 默认值
     * @return 原文本或默认值
     */
    public static @Nullable String blankToDefault(@Nullable String value, String defaults) {
        return isBlank(value) ? defaults : value;
    }

    /**
     * null 转成空串。
     *
     * @param value 文本
     * @return 非 null 文本
     */
    public static String nullToEmpty(@Nullable String value) {
        return Objects.isNull(value) ? "" : value;
    }

    /**
     * 把区间内的字符替换成星号。
     *
     * @param value 原文
     * @param startInclude 起始下标，含
     * @param endExclude 结束下标，不含
     * @return 脱敏后的文本
     */
    public static String hide(@Nullable String value, int startInclude, int endExclude) {
        if (Objects.isNull(value) || value.isEmpty()) {
            return value;
        }
        int start = Math.max(0, startInclude);
        int end = Math.min(value.length(), endExclude);
        if (start >= end) {
            return value;
        }
        char[] chars = value.toCharArray();
        for (int i = start; i < end; i++) {
            chars[i] = '*';
        }
        return new String(chars);
    }

    /**
     * 重复字符。次数不大于 0 时返回空串。
     *
     * @param ch 字符
     * @param count 次数
     * @return 重复结果
     */
    public static String repeat(char ch, int count) {
        if (count <= 0) {
            return "";
        }
        return String.valueOf(ch).repeat(count);
    }

    /**
     * 取前缀。不足长度时返回原文；null 返回空串。
     *
     * @param value 原文
     * @param length 前缀长度
     * @return 前缀
     */
    public static String subPre(String value, int length) {
        if (Objects.isNull(value)) {
            return "";
        }
        return value.length() <= length ? value : value.substring(0, length);
    }

    /**
     * 从下标取到末尾。null 返回空串。
     *
     * @param value 原文
     * @param fromIndex 起始下标
     * @return 后缀
     */
    public static String subSuf(String value, int fromIndex) {
        if (Objects.isNull(value)) {
            return "";
        }
        int from = Math.max(0, fromIndex);
        return from >= value.length() ? "" : value.substring(from);
    }

    /**
     * 超过上限则截断。
     *
     * @param value 原文
     * @param max 最大长度
     * @return 截断后的文本
     */
    public static String maxLength(String value, int max) {
        if (Objects.isNull(value) || value.length() <= max) {
            return value;
        }
        return value.substring(0, Math.max(0, max));
    }
}