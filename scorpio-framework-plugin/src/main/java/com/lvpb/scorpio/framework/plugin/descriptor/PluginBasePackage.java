package com.lvpb.scorpio.framework.plugin.descriptor;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;

import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.util.StringUtils;

/**
 * 插件入口包。显式 {@code server.basePackage} 优先；否则仅当 id 不含连字符时使用 {@code plugin.<id>}。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public final class PluginBasePackage {

    private static final Pattern SEGMENT = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    private static final Set<String> KEYWORDS = Set.of(
            "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const",
            "continue", "default", "do", "double", "else", "enum", "extends", "final", "finally", "float",
            "for", "goto", "if", "implements", "import", "instanceof", "int", "interface", "long", "native",
            "new", "package", "private", "protected", "public", "return", "short", "static", "strictfp",
            "super", "switch", "synchronized", "this", "throw", "throws", "transient", "try", "void",
            "volatile", "while", "var", "yield", "record", "sealed", "permits", "_");

    private PluginBasePackage() {
    }

    /**
     * @param pkg 包名
     * @return 是否为可编译的 Java 包
     */
    public static boolean isLegal(String pkg) {
        if (!StringUtils.hasText(pkg) || pkg.length() > 256
                || pkg.startsWith(".") || pkg.endsWith(".") || pkg.contains("..")) {
            return false;
        }
        for (String part : pkg.split("\\.", -1)) {
            if (!SEGMENT.matcher(part).matches() || KEYWORDS.contains(part)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 解析 IN_PROCESS 扫描包。id 含连字符且未声明 basePackage 时拒绝。
     *
     * @param descriptor 已通过结构读取的描述
     * @return 组件扫描包
     */
    public static String resolve(PluginDescriptor descriptor) {
        String declared = Objects.isNull(descriptor.server()) ? null : descriptor.server().basePackage();
        if (StringUtils.hasText(declared)) {
            if (!isLegal(declared)) {
                throw new FrameworkException(PluginReason.PLUGIN_DESCRIPTOR_VALIDATION_FAILED,
                        "server.basePackage 不是合法 Java 包: " + declared);
            }
            return declared;
        }
        if (Objects.nonNull(descriptor.id()) && descriptor.id().indexOf('-') >= 0) {
            throw new FrameworkException(PluginReason.PLUGIN_DESCRIPTOR_VALIDATION_FAILED,
                    "插件 id 含连字符且未声明 server.basePackage: " + descriptor.id());
        }
        String fallback = "plugin." + descriptor.id();
        if (!isLegal(fallback)) {
            throw new FrameworkException(PluginReason.PLUGIN_DESCRIPTOR_VALIDATION_FAILED,
                    "无法从插件 id 得到合法包名: " + descriptor.id());
        }
        return fallback;
    }
}
