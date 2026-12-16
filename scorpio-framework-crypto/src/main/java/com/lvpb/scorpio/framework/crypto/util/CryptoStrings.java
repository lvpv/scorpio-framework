package com.lvpb.scorpio.framework.crypto.util;

import org.jspecify.annotations.Nullable;

/**
 * 脱敏/字符串小工具（替代 hutool-core StrUtil 常用片段）。
 */
public final class CryptoStrings {

    private CryptoStrings() {
    }

    public static boolean isBlank(@Nullable String value) {
        return value == null || value.isBlank();
    }

    public static @Nullable String blankToDefault(@Nullable String value, String defaults) {
        return isBlank(value) ? defaults : value;
    }

    public static String nullToEmpty(@Nullable String value) {
        return value == null ? "" : value;
    }

    public static String hide(@Nullable String value, int startInclude, int endExclude) {
        if (value == null || value.isEmpty()) {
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

    public static String repeat(char ch, int count) {
        if (count <= 0) {
            return "";
        }
        return String.valueOf(ch).repeat(count);
    }

    public static String subPre(String value, int length) {
        if (value == null) {
            return "";
        }
        return value.length() <= length ? value : value.substring(0, length);
    }

    public static String subSuf(String value, int fromIndex) {
        if (value == null) {
            return "";
        }
        int from = Math.max(0, fromIndex);
        return from >= value.length() ? "" : value.substring(from);
    }

    public static String maxLength(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, Math.max(0, max));
    }
}
