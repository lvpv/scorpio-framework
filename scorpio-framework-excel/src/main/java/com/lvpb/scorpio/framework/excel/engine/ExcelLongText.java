package com.lvpb.scorpio.framework.excel.engine;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Objects;

/**
 * 超过 JS 安全整数（2^53-1）的整数，以及标注为长整型的值，按十进制文本写出。
 *
 * @author lvpb
 * @since 2026-12-16
 */
public final class ExcelLongText {

    /** {@code Number.MAX_SAFE_INTEGER} */
    public static final BigInteger SAFE_INTEGER = BigInteger.ONE.shiftLeft(53).subtract(BigInteger.ONE);

    private ExcelLongText() {
    }

    /**
     * 整数绝对值是否超过安全整数。非整数字符串返回 false。
     *
     * @param value 单元格原值
     * @return 超过安全整数时为 true
     */
    public static boolean exceedsSafeInteger(@Nullable Object value) {
        BigInteger integer = asInteger(value);
        return Objects.nonNull(integer) && integer.abs().compareTo(SAFE_INTEGER) > 0;
    }

    /**
     * 转成不带科学计数法的十进制文本。
     *
     * @param value 原值
     * @return 文本
     */
    public static String toPlain(@Nullable Object value) {
        if (Objects.isNull(value)) {
            return "";
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.toPlainString();
        }
        if (value instanceof BigInteger integer) {
            return integer.toString();
        }
        if (value instanceof Double || value instanceof Float) {
            return new BigDecimal(value.toString()).toPlainString();
        }
        if (value instanceof Number) {
            return value.toString();
        }
        return String.valueOf(value);
    }

    private static @Nullable BigInteger asInteger(@Nullable Object value) {
        if (Objects.isNull(value)) {
            return null;
        }
        if (value instanceof BigInteger integer) {
            return integer;
        }
        if (value instanceof BigDecimal decimal) {
            BigDecimal stripped = decimal.stripTrailingZeros();
            if (stripped.scale() > 0) {
                return null;
            }
            return stripped.toBigInteger();
        }
        if (value instanceof Long || value instanceof Integer || value instanceof Short || value instanceof Byte) {
            return new BigInteger(value.toString());
        }
        if (value instanceof String text) {
            String trimmed = text.trim();
            if (!trimmed.matches("-?\\d+")) {
                return null;
            }
            try {
                return new BigInteger(trimmed);
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return null;
    }
}
