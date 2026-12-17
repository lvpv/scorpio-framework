package com.lvpb.scorpio.framework.open.config;

import com.lvpb.scorpio.framework.auth.spi.path.ExcludePathContributor;
import com.lvpb.scorpio.framework.auth.spi.path.LiveExcludePaths;
import com.lvpb.scorpio.framework.open.constant.OpenConstants;
import com.lvpb.scorpio.framework.open.web.OpenWhitelistPublisher;
import com.lvpb.scorpio.framework.open.web.OpenWhitelistRule;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * auth 在场时，把开放路由接到可变免登录名单。无 auth 时本配置不加载。
 *
 * @author lvpb
 * @since 2026-12-16
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = OpenConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true")
@ConditionalOnClass(ExcludePathContributor.class)
public class OpenAuthExcludeConfiguration {

    /**
     * 扫描完成后写入 {@link LiveExcludePaths}（请求期再匹配，含路径变量）。
     *
     * @return 发布口
     */
    @Bean
    public OpenWhitelistPublisher openWhitelistPublisher() {
        return rules -> {
            for (OpenWhitelistRule rule : rules) {
                LiveExcludePaths.add(rule.method(), rule.pattern());
            }
        };
    }

    /**
     * 白名单第四级。启动瞬间名单可能仍空，请求期以 {@link LiveExcludePaths} 为准。
     *
     * @return 贡献者
     */
    @Bean
    public ExcludePathContributor openExcludePathContributor() {
        return LiveExcludePaths::patterns;
    }
}
