package com.lvpb.scorpio.framework.plugin.delivery;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * ZIP 条目路径。按 {@code /} 分段拒绝 {@code .}、{@code ..}、反斜杠、NUL、绝对路径、保留设备名和过深层级。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public final class PackagePathRules {

    /** 固定取值 32。 */
    public static final int MAX_DEPTH = 32;

    private static final Pattern RESERVED = Pattern.compile("CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]");

    private PackagePathRules() {
    }

    /**
     * @param name ZIP 条目名
     */
    public static void validate(String name) {
        if (Objects.isNull(name) || name.isEmpty()) {
            throw invalid("空路径条目");
        }
        if (name.indexOf('\0') >= 0) {
            throw invalid("路径含 NUL: " + visible(name));
        }
        if (name.indexOf('\\') >= 0) {
            throw invalid("路径含反斜杠: " + name);
        }
        if (name.charAt(0) == '/' || (name.length() >= 2 && Character.isLetter(name.charAt(0)) && name.charAt(1) == ':')) {
            throw invalid("绝对路径: " + name);
        }
        String[] segments = name.split("/", -1);
        int depth = 0;
        for (int i = 0; i < segments.length; i++) {
            String segment = segments[i];
            boolean last = i == segments.length - 1;
            if (segment.isEmpty()) {
                if (last && name.endsWith("/")) {
                    continue;
                }
                throw invalid("空路径段: " + name);
            }
            if (".".equals(segment) || "..".equals(segment)) {
                throw invalid("路径穿越: " + name);
            }
            if (isReserved(segment)) {
                throw invalid("Windows 保留设备名: " + name);
            }
            depth++;
        }
        if (depth == 0 || depth > MAX_DEPTH) {
            throw invalid("路径层级非法: " + name);
        }
    }

    private static boolean isReserved(String segment) {
        String stem = segment;
        int dot = stem.indexOf('.');
        if (dot >= 0) {
            stem = stem.substring(0, dot);
        }
        if (stem.isEmpty()) {
            return false;
        }
        return RESERVED.matcher(stem.toUpperCase(Locale.ROOT)).matches();
    }

    private static String visible(String name) {
        return name.replace("\0", "\\0");
    }

    private static FrameworkException invalid(String message) {
        return new FrameworkException(PluginReason.PLUGIN_PACKAGE_INVALID, message);
    }
}
