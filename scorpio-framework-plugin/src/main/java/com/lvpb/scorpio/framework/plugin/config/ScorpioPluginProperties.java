package com.lvpb.scorpio.framework.plugin.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * plugin 配置面。L3 能力，模块总开关缺省关闭。
 *
 * @author lvpb
 */
@Data
@ConfigurationProperties(prefix = "scorpio.plugin")
public class ScorpioPluginProperties {

    /**
     * 模块总开关。缺省关闭，须显式 {@code scorpio.plugin.enabled=true}。
     */
    private boolean enabled = false;

    /**
     * 插件目录（描述+jar 的发现位置；host-enabled=auto 时扫描此目录）
     */
    private String descriptorDir = "./plugins";

    /**
     * 功能门禁段（38 号 Q3/Q4）
     */
    private FeatureGate featureGate = new FeatureGate();

    /**
     * ZIP 包限额段（38 号 Q6——缺省即 forge 数值：8/32/4MiB/2000）
     */
    private PackageLimits packageLimits = new PackageLimits();

    /**
     * 宿主段（38 号 Q5/Q7）
     */
    private Runtime runtime = new Runtime();

    /**
     * 功能门禁配置（Q3 检查模式——许可文件配置面已随 B-6-3 迁出业务授权层）。
     */
    @Data
    public static class FeatureGate {

        /**
         * 检查模式（38 号 Q3 裁决——项目级一档）：
         * STRICT（缺省）：每次调用检查——许可运行期可变场景（对外/商业交付）
         * STARTUP：启动期单次判定——许可生命周期恒定场景（内部项目/无许可部署；
         *           语义锚定"项目方对许可恒定的声明"——选型即自我检查）
         */
        private CheckMode checkMode = CheckMode.STRICT;

    }

    /**
     * 检查模式枚举。
     */
    public enum CheckMode {
        /**
         * 每次调用检查（许可运行期可变——过期感知）
         */
        STRICT,
        /**
         * 启动期单次判定（许可生命周期恒定——项目方声明）
         */
        STARTUP
    }

    /**
     * ZIP 限额（Q6——解压比 4x 封顶 zip bomb 数学上限）。
     */
    @Data
    public static class PackageLimits {

        /**
         * 包上限（缺省 8MiB）
         */
        private long maxPackageSize = 8 * 1024 * 1024;

        /**
         * 解压总量上限（缺省 32MiB）
         */
        private long maxTotalUnpacked = 32 * 1024 * 1024;

        /**
         * 单文件上限（缺省 4MiB）
         */
        private long maxFileSize = 4 * 1024 * 1024;

        /**
         * 条目数上限（缺省 2000）
         */
        private int maxEntries = 2000;
    }

    /**
     * 宿主配置（Q5/Q7）。
     */
    @Data
    public static class Runtime {

        /**
         * 宿主装配开关（auto：扫 descriptor-dir——目录存在且含合法描述→装配；
         * 否则跳过+WARN[纯协议件项目零负担]；true/false 显式强制）
         */
        private HostEnabled hostEnabled = HostEnabled.AUTO;

        /**
         * 新插件上下文健康检查超时（升级原子切换的就绪探针窗口）
         */
        private Duration healthTimeout = Duration.ofSeconds(30);
    }

    /**
     * 宿主开关枚举。
     */
    public enum HostEnabled {
        /**
         * 自动判定（目录扫描）
         */
        AUTO,
        /**
         * 显式强制开启
         */
        TRUE,
        /**
         * 显式强制关闭（纯协议件形态——只要门禁不要宿主）
         */
        FALSE
    }
}
