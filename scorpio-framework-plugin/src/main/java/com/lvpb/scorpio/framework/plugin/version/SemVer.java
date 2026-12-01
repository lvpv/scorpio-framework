package com.lvpb.scorpio.framework.plugin.version;

import cn.hutool.core.util.ObjectUtil;
import java.util.regex.Pattern;

/**
 * SemVer 版本（38 号 Q2——严格 2.0.0 语义解析）。
 *
 * <p>只取 major.minor.patch 三段（pre-release/build metadata 不进插件版本
 * 协议——插件的灰度语义归 system 的渠道管理，版本本身保持简单可比）。</p>
 *
 * @param major 主版本
 * @param minor 次版本
 * @param patch 修订号
 * @author lvpb
 */
public record SemVer(int major, int minor, int patch) implements Comparable<SemVer> {

    /**
     * SemVer 格式（三段数字）
     */
    private static final Pattern PATTERN = Pattern.compile("^\\d+\\.\\d+\\.\\d+$");

    /**
     * 解析（非法格式抛 IllegalArgumentException）。
     *
     * @param text 版本串（如 1.2.3）
     * @return SemVer
     */
    public static SemVer parse(String text) {
        if (ObjectUtil.isNull(text) || !PATTERN.matcher(text).matches()) {
            throw new IllegalArgumentException("非法 SemVer: " + text);
        }
        String[] parts = text.split("\\.");
        return new SemVer(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
                Integer.parseInt(parts[2]));
    }

    /**
     * 是否合法。
     *
     * @param text 版本串
     * @return true 合法
     */
    public static boolean isValid(String text) {
        return ObjectUtil.isNotNull(text) && PATTERN.matcher(text).matches();
    }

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

    @Override
    public String toString() {
        return major + "." + minor + "." + patch;
    }
}
