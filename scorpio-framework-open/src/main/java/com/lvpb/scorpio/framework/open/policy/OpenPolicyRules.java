package com.lvpb.scorpio.framework.open.policy;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.open.exception.OpenReason;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;
import org.springframework.web.util.pattern.PathPatternParser;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * 动态策略启动校验：空路径、{@code /**}、同一方法+路径重叠、免签兼幂等。
 *
 * @author lvpb
 * @since 2026-12-16
 */
final class OpenPolicyRules {

    private OpenPolicyRules() {
    }

    static void assertStrict(@Nullable List<OpenPolicyOverride> loaded) {
        List<OpenPolicyOverride> rows = Objects.isNull(loaded) ? List.of() : loaded;
        List<OpenPolicyOverride> accepted = new ArrayList<>();
        for (OpenPolicyOverride override : rows) {
            String violation = violation(override, accepted);
            if (Objects.nonNull(violation)) {
                throw new FrameworkException(OpenReason.OPEN_POLICY_INVALID, violation);
            }
            accepted.add(override);
        }
    }

    static List<OpenPolicyOverride> keepQuiet(@Nullable List<OpenPolicyOverride> loaded) {
        List<OpenPolicyOverride> accepted = new ArrayList<>();
        if (Objects.isNull(loaded)) {
            return List.of();
        }
        for (OpenPolicyOverride override : loaded) {
            if (Objects.isNull(violation(override, accepted))) {
                accepted.add(override);
            }
        }
        return List.copyOf(accepted);
    }

    private static @Nullable String violation(@Nullable OpenPolicyOverride override,
                                              List<OpenPolicyOverride> accepted) {
        if (Objects.isNull(override) || (!StringUtils.hasText(override.path()))) {
            return "开放动态策略行非法（path 空）";
        }
        String path = override.path();
        if (path.contains("/**")) {
            return "开放动态策略禁止 /**: " + path;
        }
        try {
            new PathPatternParser().parse(path);
        } catch (RuntimeException ex) {
            return "开放动态策略路径无法解析: " + path;
        }
        if (Boolean.FALSE.equals(override.sign()) && Boolean.TRUE.equals(override.idempotent())) {
            return "免签不能与幂等同时开启: " + path;
        }
        String method = normalize(override.method());
        for (OpenPolicyOverride previous : accepted) {
            if (previous.path().equals(path) && methodsOverlap(normalize(previous.method()), method)) {
                return "开放动态策略重叠: " + method + " " + path;
            }
        }
        return null;
    }

    private static boolean methodsOverlap(String left, String right) {
        return "*".equals(left) || "*".equals(right) || left.equals(right);
    }

    private static String normalize(@Nullable String method) {
        if ((!StringUtils.hasText(method))) {
            return "*";
        }
        return method.trim().toUpperCase(Locale.ROOT);
    }
}
