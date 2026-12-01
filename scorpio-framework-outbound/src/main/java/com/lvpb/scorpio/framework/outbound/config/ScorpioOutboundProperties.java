package com.lvpb.scorpio.framework.outbound.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * outbound 配置面（29 号 Q1/Q10——全键有消费点纪律）。
 *
 * @author lvpb
 */
@Data
@ConfigurationProperties(prefix = "scorpio.outbound")
public class ScorpioOutboundProperties {

    /**
     * 模块总开关。L3 能力，缺省关闭，须显式 {@code scorpio.outbound.enabled=true}。
     */
    private boolean enabled = false;

    /**
     * 未配置场景的缺省白名单控制档（Q1 裁决：WHITELIST-OFF 缺省免管——
     * 访问外部数据很常见非每个都需控制；运维想管逐场景显式开）
     */
    private ScenePolicyMode sceneDefaultPolicyMode = ScenePolicyMode.WHITELIST_OFF;

    /**
     * 超时四件（34 号 §5.10 默认——请求级只能缩小不能放大）
     */
    private Duration connectTimeout = Duration.ofSeconds(3);
    private Duration readTimeout = Duration.ofSeconds(5);
    private Duration writeTimeout = Duration.ofSeconds(5);
    private Duration callTimeout = Duration.ofSeconds(10);

    /**
     * 大小约束（默认 1MB/2MB——34 号 §5.10）
     */
    private int maxRequestBytes = 1024 * 1024;
    private int maxResponseBytes = 2 * 1024 * 1024;

    /**
     * 重定向默认关（Q7 逐跳校验由客户端实现；开关开后最多 3 跳）
     */
    private boolean redirectsEnabled = false;
    private int maxRedirects = 3;

    /**
     * 并发隔离（bulkhead 按 scene）
     */
    private Bulkhead bulkhead = new Bulkhead();

    /**
     * 白名单快照三通道（Q1——定时校准兜底）
     */
    private Snapshot snapshot = new Snapshot();

    /**
     * 审计（Q6——成功采样慢请求阈值）
     */
    private Audit audit = new Audit();

    /**
     * 签名场景集（Q7——HmacSha256OutboundSigner 的 supports 面；空=签名器不挂任何场景）
     */
    private List<String> signedScenes = new ArrayList<>();

    /**
     * 签密面（Q7——scene→secret；FPC1 密文或明文[解密服务缺席时 fail-open]）
     */
    private Signer signer = new Signer();

    /**
     * 未配置场景的白名单档位。
     */
    public enum ScenePolicyMode {

        /**
         * 免白名单（Q1 缺省——SSRF 硬防线仍全量拦截）
         */
        WHITELIST_OFF,

        /**
         * 场景白名单（该场景查白名单零命中即拒）
         */
        WHITELIST_ON,

        /**
         * 严格（一切出站必查——forge 原语义归档档）
         */
        STRICT
    }

    /**
     * bulkhead 段。
     */
    @Data
    public static class Bulkhead {

        /**
         * 按场景并发上限（缺省 32——34 号 §5.11）
         */
        private int maxConcurrent = 32;
    }

    /**
     * 快照段。
     */
    @Data
    public static class Snapshot {

        /**
         * 校准兜底间隔（policy 三通道同款——非正数关闭）
         */
        private Duration refreshInterval = Duration.ofSeconds(60);
    }

    /**
     * 审计段。
     */
    @Data
    public static class Audit {

        /**
         * 成功采样：慢请求阈值（超过才记 SUCCESS——Q6 采样策略）
         */
        private Duration slowThreshold = Duration.ofSeconds(3);

        /**
         * 全量记成功（true 时忽略采样阈值——高频场景审计表膨胀自负）
         */
        private boolean recordAllSuccess = false;
    }

    /**
     * 签密面段。
     */
    @lombok.Data
    public static class Signer {

        /**
         * 场景→密钥（FPC1:xxx 密文或明文）
         */
        private java.util.Map<String, String> secrets = new java.util.LinkedHashMap<>();

        /**
         * 签名身份标识（X-App-Id）
         */
        private String appId;
    }
}
