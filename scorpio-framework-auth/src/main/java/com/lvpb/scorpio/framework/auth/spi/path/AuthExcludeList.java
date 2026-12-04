package com.lvpb.scorpio.framework.auth.spi.path;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.auth.config.ScorpioAuthProperties;
import com.lvpb.scorpio.framework.auth.constant.AuthExcludePaths;

import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;

/**
 * 登录白名单合并（内置 + 文档 + 配置 + SPI）。
 *
 * @author lvpb
 * @since 2026-12-04
 */
public final class AuthExcludeList {

    private AuthExcludeList() {
    }

    public static List<String> build(
            ScorpioAuthProperties properties,
            ObjectProvider<ExcludePathContributor> contributors,
            Environment environment) {
        List<String> excludes = new ArrayList<>(AuthExcludePaths.getBuiltinPaths());
        if (Boolean.parseBoolean(environment.getProperty("scorpio.web.doc.enabled", "false"))) {
            excludes.addAll(AuthExcludePaths.getDocPaths());
        }
        if (ObjectUtil.isNotEmpty(properties.getExcludeUrls())) {
            excludes.addAll(properties.getExcludeUrls());
        }
        contributors.orderedStream()
                .flatMap(c -> c.excludePaths().stream())
                .distinct()
                .forEach(excludes::add);
        return excludes;
    }
}
