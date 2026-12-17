package com.lvpb.scorpio.framework.plugin.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * plugin 配置。模块总开关缺省关闭；宿主缺省关闭。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Data
@ConfigurationProperties(prefix = "scorpio.plugin")
public class ScorpioPluginProperties {

    /**
     * 模块总开关。缺省关闭，须显式 {@code scorpio.plugin.enabled=true}。
     */
    private boolean enabled = false;

    /**
     * 插件目录。只供 plugin-runtime 扫描 {@code *.jar}。
     */
    private String descriptorDir = "./plugins";

    /**
     * 功能门禁。
     */
    private FeatureGate featureGate = new FeatureGate();

    /**
     * ZIP 限额。缺省 8MiB / 32MiB / 4MiB / 2000 条。
     */
    private PackageLimits packageLimits = new PackageLimits();

    /**
     * 宿主。缺省不装配。
     */
    private Runtime runtime = new Runtime();

    /**
     * 功能门禁配置。
     */
    @Data
    public static class FeatureGate {

        /**
         * STRICT 每次询问当前门禁。STARTUP 启动后只读快照。
         */
        private CheckMode checkMode = CheckMode.STRICT;
    }

    /**
     * 检查模式。
     */
    public enum CheckMode {
        /**
         * 每次调用当前门禁。
         */
        STRICT,
        /**
         * 启动时冻结已声明功能码。
         */
        STARTUP
    }

    /**
     * ZIP 限额。
     */
    @Data
    public static class PackageLimits {

        private long maxPackageSize = 8L * 1024 * 1024;

        private long maxTotalUnpacked = 32L * 1024 * 1024;

        private long maxFileSize = 4L * 1024 * 1024;

        private int maxEntries = 2000;
    }

    /**
     * 宿主配置。协议 jar 不创建宿主；plugin-runtime 在 {@code hostEnabled=true} 时创建。
     */
    @Data
    public static class Runtime {

        /**
         * 缺省 false。
         */
        private boolean hostEnabled = false;

        /**
         * keyId → X.509 公钥 base64。不接受公钥 URL。
         */
        private Map<String, String> trustedKeys = new LinkedHashMap<>();

        /**
         * 新实例健康检查超时。
         */
        private Duration healthTimeout = Duration.ofSeconds(30);

        /**
         * 切换后关闭旧实例的宽限。
         */
        private Duration swapGrace = Duration.ofSeconds(5);
    }
}
