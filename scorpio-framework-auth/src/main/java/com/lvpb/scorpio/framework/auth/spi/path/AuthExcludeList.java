package com.lvpb.scorpio.framework.auth.spi.path;

import com.lvpb.scorpio.framework.auth.config.ScorpioAuthProperties;
import com.lvpb.scorpio.framework.auth.constant.AuthExcludePaths;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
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

    /**
     * 按当前条件构建结果。
     *
     * @param properties 配置
     * @param contributors 贡献方
     * @param environment 环境
     * @return 结果集合
     */
    public static List<String> build(
            ScorpioAuthProperties properties,
            ObjectProvider<ExcludePathContributor> contributors,
            Environment environment) {
        List<String> excludes = new ArrayList<>(AuthExcludePaths.getBuiltinPaths());
        if (Boolean.parseBoolean(environment.getProperty("scorpio.web.doc.enabled", "false"))) {
            excludes.addAll(AuthExcludePaths.getDocPaths());
        }
        if ((Objects.nonNull((properties.getExcludeUrls())) && !(properties.getExcludeUrls()).isEmpty())) {
            excludes.addAll(properties.getExcludeUrls());
        }
        contributors.orderedStream()
                .flatMap(c -> c.excludePaths().stream())
                .distinct()
                .forEach(excludes::add);
        return excludes;
    }
}
