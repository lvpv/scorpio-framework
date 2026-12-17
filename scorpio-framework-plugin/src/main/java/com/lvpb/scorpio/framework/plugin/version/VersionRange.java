package com.lvpb.scorpio.framework.plugin.version;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.util.StringUtils;

/**
 * AND 版本范围。整串必须是比较式序列，拒绝 {@code ||} 和尾部垃圾。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class VersionRange {

    private static final Pattern FULL = Pattern.compile(
            "^(?:>=|<=|>|<|=)\\d+\\.\\d+\\.\\d+(?: (?:>=|<=|>|<|=)\\d+\\.\\d+\\.\\d+)*$");
    private static final Pattern COMPARISON = Pattern.compile("(>=|<=|>|<|=)(\\d+\\.\\d+\\.\\d+)");

    private final List<Comparison> comparisons;

    private VersionRange(List<Comparison> comparisons) {
        this.comparisons = List.copyOf(comparisons);
    }

    /**
     * @param text 例如 {@code >=1.0.0 <2.0.0}
     * @return 范围
     */
    public static VersionRange parse(String text) {
        if (!StringUtils.hasText(text)) {
            throw invalid("版本范围为空");
        }
        if (text.contains("||") || !FULL.matcher(text).matches()) {
            throw invalid("版本范围非法: " + text);
        }
        List<Comparison> parsed = new ArrayList<>();
        Matcher matcher = COMPARISON.matcher(text);
        while (matcher.find()) {
            parsed.add(new Comparison(matcher.group(1), SemVer.parse(matcher.group(2))));
        }
        if (parsed.isEmpty()) {
            throw invalid("无有效比较式: " + text);
        }
        return new VersionRange(parsed);
    }

    /**
     * @param version 待检版本
     * @return 是否全部比较式成立
     */
    public boolean matches(SemVer version) {
        for (Comparison comparison : comparisons) {
            if (!comparison.matches(version)) {
                return false;
            }
        }
        return true;
    }

    private static FrameworkException invalid(String message) {
        return new FrameworkException(PluginReason.PLUGIN_DESCRIPTOR_VALIDATION_FAILED, message);
    }

    private record Comparison(String operator, SemVer version) {

        boolean matches(SemVer candidate) {
            return switch (operator) {
                case ">=" -> candidate.compareTo(version) >= 0;
                case "<=" -> candidate.compareTo(version) <= 0;
                case ">" -> candidate.compareTo(version) > 0;
                case "<" -> candidate.compareTo(version) < 0;
                case "=" -> candidate.compareTo(version) == 0;
                default -> false;
            };
        }
    }
}
