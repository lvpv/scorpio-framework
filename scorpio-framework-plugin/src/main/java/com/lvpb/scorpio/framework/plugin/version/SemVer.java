package com.lvpb.scorpio.framework.plugin.version;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * SemVer 版本（严格 2.0.0 语义解析）。
 *
 * <p>只取 major.minor.patch 三段（pre-release/build metadata 不进插件版本
 * 协议——插件的灰度语义归 system 的渠道管理，版本本身保持简单可比）。</p>
 *
 * @param major 主版本
 * @param minor 次版本
 * @param patch 修订号
 * @author lvpb
 * @since 2026-12-02
 */
public record SemVer(int major, int minor, int patch) implements Comparable<SemVer> {

    /**
     * SemVer 格式（三段数字）
     */
    private static final Pattern PATTERN = Pattern.compile("^\\d+\\.\\d+\\.\\d+$");

    /**
     * @param text 版本串，例如 1.2.3
     * @return SemVer
     */
    public static SemVer parse(String text) {
        if (Objects.isNull(text) || !PATTERN.matcher(text).matches()) {
            throw new FrameworkException(PluginReason.PLUGIN_DESCRIPTOR_VALIDATION_FAILED, "非法 SemVer: " + text);
        }
        String[] parts = text.split("\\.");
        try {
            return new SemVer(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        } catch (NumberFormatException ex) {
            throw new FrameworkException(PluginReason.PLUGIN_DESCRIPTOR_VALIDATION_FAILED, "非法 SemVer: " + text, ex);
        }
    }

    /**
     * @param text 版本串
     * @return 是否为三段 SemVer
     */
    public static boolean isValid(String text) {
        if (Objects.isNull(text) || !PATTERN.matcher(text).matches()) {
            return false;
        }
        try {
            parse(text);
            return true;
        } catch (FrameworkException ex) {
            return false;
        }
    }

    /**
     * 比较先后顺序。
     *
     * {@inheritDoc}
     *
     * @param other 另一方
     * @return 数值
     */
    @Override
    public int compareTo(SemVer other) {
        if (major != other.major) {
            return Integer.compare(major, other.major);
        }
        if (minor != other.minor) {
            return Integer.compare(minor, other.minor);
        }
        return Integer.compare(patch, other.patch);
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
        return major + "." + minor + "." + patch;
    }
}
