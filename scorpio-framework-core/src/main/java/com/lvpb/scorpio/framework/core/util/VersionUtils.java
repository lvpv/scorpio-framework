package com.lvpb.scorpio.framework.core.util;

import cn.hutool.core.lang.Assert;
import java.util.Optional;
import org.jspecify.annotations.NonNull;

/**
 * 模块版本解析。各模块须传本模块锚点类，禁止复用他模块结果。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public final class VersionUtils {

    private static final String FALLBACK_REVISION = "1.0.0-SNAPSHOT";

    private VersionUtils() {
    }

    public static String resolveRevision(@NonNull Class<?> anchor) {
        Assert.notNull(anchor, "锚点类不得为空");
        return Optional.ofNullable(anchor.getPackage())
                .map(Package::getImplementationVersion)
                .orElse(FALLBACK_REVISION);
    }
}
