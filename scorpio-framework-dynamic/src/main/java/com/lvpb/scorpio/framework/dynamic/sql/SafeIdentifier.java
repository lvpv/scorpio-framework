package com.lvpb.scorpio.framework.dynamic.sql;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.dynamic.exception.DynamicReason;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 表名 / 列名安全标识符。
 *
 * <p>只允许 {@code [A-Za-z_][A-Za-z0-9_]*}，可选点分段（{@code schema.table}）。
 * 拒绝 SQL 片段、引号、空白与关键字注入面。引用形态由方言决定，缺省双引号。</p>
 *
 * @author lvpb
 * @since 2026-12-17
 */
public final class SafeIdentifier {

    private static final Pattern SEGMENT = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    private final @NonNull String raw;
    private final @NonNull String[] segments;

    private SafeIdentifier(@NonNull String raw, @NonNull String[] segments) {
        this.raw = raw;
        this.segments = segments;
    }

    /**
     * 解析并校验标识符。
     *
     * @param name 表名或列名（可含 schema.table）
     * @return 安全标识符
     */
    public static @NonNull SafeIdentifier of(@Nullable String name) {
        if (Objects.isNull(name) || name.isBlank()) {
            throw new FrameworkException(DynamicReason.IDENTIFIER_INVALID);
        }
        String trimmed = name.trim();
        if (trimmed.indexOf('"') >= 0 || trimmed.indexOf('\'') >= 0 || trimmed.indexOf('`') >= 0
                || trimmed.indexOf(' ') >= 0 || trimmed.indexOf(';') >= 0
                || trimmed.indexOf('-') >= 0 || trimmed.indexOf('/') >= 0) {
            throw new FrameworkException(DynamicReason.IDENTIFIER_INVALID);
        }
        String[] parts = trimmed.split("\\.");
        if (parts.length == 0 || parts.length > 3) {
            throw new FrameworkException(DynamicReason.IDENTIFIER_INVALID);
        }
        for (String part : parts) {
            if (!SEGMENT.matcher(part).matches()) {
                throw new FrameworkException(DynamicReason.IDENTIFIER_INVALID);
            }
        }
        return new SafeIdentifier(trimmed, parts);
    }

    /**
     * 要求落在白名单（大小写不敏感）。
     *
     * @param allowed 允许的标识符
     * @return 当前对象，便于链式调用
     */
    public @NonNull SafeIdentifier requireAllowed(@NonNull Set<String> allowed) {
        Objects.requireNonNull(allowed, "allowed");
        String needle = raw.toLowerCase(Locale.ROOT);
        String simple = simpleName().toLowerCase(Locale.ROOT);
        boolean ok = allowed.stream().anyMatch(a -> Objects.nonNull(a)
                && (a.equalsIgnoreCase(needle) || a.equalsIgnoreCase(simple)));
        if (!ok) {
            throw new FrameworkException(DynamicReason.IDENTIFIER_NOT_ALLOWED);
        }
        return this;
    }

    /**
     * 末段名（无 schema）。
     *
     * @return 文本
     */
    public @NonNull String simpleName() {
        return segments[segments.length - 1];
    }

    /**
     * 原始规范化文本。
     *
     * @return 文本
     */
    public @NonNull String raw() {
        return raw;
    }

    /**
     * 方言引用（缺省 ANSI 双引号）。
     *
     * @return 文本
     */
    public @NonNull String quoted() {
        return quoted('"');
    }

    /**
     * 指定引号字符引用。
     *
     * @param quote 引号
     * @return 文本
     */
    public @NonNull String quoted(char quote) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < segments.length; i++) {
            if (i > 0) {
                sb.append('.');
            }
            sb.append(quote).append(segments[i]).append(quote);
        }
        return sb.toString();
    }

    /**
     * 返回可读文本。
     *
     * {@inheritDoc}
     *
     * @return 文本
     */
    @Override
    public String toString() {
        return raw;
    }

    /**
     * 比较两者是否相等。
     *
     * {@inheritDoc}
     *
     * @param o 配置项
     * @return 是否成立
     */
    @Override
    public boolean equals(Object o) {
        return o instanceof SafeIdentifier other && raw.equalsIgnoreCase(other.raw);
    }

    /**
     * 返回哈希值。
     *
     * {@inheritDoc}
     *
     * @return 数值
     */
    @Override
    public int hashCode() {
        return raw.toLowerCase(Locale.ROOT).hashCode();
    }
}
