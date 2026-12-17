package com.lvpb.scorpio.framework.file.config;

import com.lvpb.scorpio.framework.file.constant.FileConstants;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * path 档 embedded：{@code public-path-prefix/**} → 本地 base-path。非 RestController。
 *
 * @author lvpb
 * @since 2026-12-13
 */
@AutoConfiguration(after = ScorpioFileAutoConfiguration.class)
@ConditionalOnClass(name = "org.springframework.web.servlet.config.annotation.WebMvcConfigurer")
@ConditionalOnProperty(prefix = FileConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnProperty(prefix = FileConstants.CONFIG_PREFIX, name = "exposure", havingValue = "embedded", matchIfMissing = true)
@ConditionalOnProperty(prefix = FileConstants.CONFIG_PREFIX, name = "access", havingValue = "none", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioFileProperties.class)
public class FilePathResourceConfiguration implements WebMvcConfigurer {

    private final ScorpioFileProperties properties;

    /**
     * @param properties 配置
     */
    public FilePathResourceConfiguration(ScorpioFileProperties properties) {
        this.properties = properties;
    }

    /**
     * add资源处理器。
     *
     * @param registry 注册表
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        if (properties.isLibraryLike()) {
            return;
        }
        String prefix = properties.resolvedPublicPathPrefix();
        Path root = Paths.get(properties.resolvedBasePath()).toAbsolutePath().normalize();
        String location = root.toUri().toString();
        if (!location.endsWith("/")) {
            location = location + "/";
        }
        registry.addResourceHandler(prefix + "/**").addResourceLocations(location);
    }
}
