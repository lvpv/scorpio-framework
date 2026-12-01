package com.lvpb.scorpio.framework.plugin.version;

import cn.hutool.core.util.ObjectUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 版本范围（38 号 Q2——只支持 AND 比较式）。
 *
 * <p><b>形态</b>：空格分隔的比较式序列（AND 语义）——如
 * {@code >=1.0.0 <2.0.0}（1.x 线）、{@code >=1.2.0}（下限无上限）、
 * {@code =1.5.0}（精确钉）。<b>不支持 OR</b>（{@code ||}）——OR 范围
 * 的解析复杂度与表达收益不匹配（npm 生态的 OR 灾难前车之鉴——
 * 范围声明应保持"作者能一眼读对"的简单性）。</p>
 *
 * @author lvpb
 */
public final class VersionRange {

    /**
     * 单个比较式（操作符 + 版本）
     */
    private static final Pattern COMPARISON = Pattern.compile("(>=|<=|>|<|=)(\\d+\\.\\d+\\.\\d+)");

    private final List<Comparison> comparisons;

    private VersionRange(List<Comparison> comparisons) {
        this.comparisons = List.copyOf(comparisons);
    }

    /**
     * 解析 AND 比较式。
     *
     * @param text 范围串（如 ">=1.0.0 <2.0.0"）
     * @return 范围
     * @throws IllegalArgumentException 非法格式（含 OR 语法拒绝）
     */
    public static VersionRange parse(String text) {
        if (ObjectUtil.isNull(text) || text.isBlank()) {
            throw new IllegalArgumentException("版本范围为空");
        }
        if (text.contains("||")) {
            throw new IllegalArgumentException("不支持 OR 范围（||）: " + text);
        }
        List<Comparison> parsed = new ArrayList<>();
        Matcher matcher = COMPARISON.matcher(text);
        while (matcher.find()) {
            parsed.add(new Comparison(matcher.group(1), SemVer.parse(matcher.group(2))));
        }
        if (parsed.isEmpty()) {
            throw new IllegalArgumentException("无有效比较式: " + text);
        }
        return new VersionRange(parsed);
    }

    /**
     * 版本是否落在范围内（全部比较式 AND 满足）。
     *
     * @param version 待检版本
     * @return true 满足
     */
    public boolean matches(SemVer version) {
        for (Comparison comparison : comparisons) {
            if (!comparison.matches(version)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 单比较式。
     */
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
