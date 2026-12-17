package com.lvpb.scorpio.framework.outbound.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * outbound 配置。enabled 后缺省 {@link OutboundProfile#STRICT}。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Data
@ConfigurationProperties(prefix = "scorpio.outbound")
public class ScorpioOutboundProperties {

    /**
     * 模块总开关。缺省关闭，须显式 {@code scorpio.outbound.enabled=true}。
     */
    private boolean enabled = false;

    /**
     * 放行档位。enabled 后缺省 strict。
     */
    private OutboundProfile profile = OutboundProfile.STRICT;

    /**
     * yml 白名单。非空即策略源（{@code YmlOutboundWhitelistStore}）。
     */
    private List<RuleSpec> rules = new ArrayList<>();

    /**
     * 超时四件。请求级只能缩小不能放大。
     */
    private Duration connectTimeout = Duration.ofSeconds(3);
    private Duration readTimeout = Duration.ofSeconds(5);
    private Duration writeTimeout = Duration.ofSeconds(5);
    private Duration callTimeout = Duration.ofSeconds(10);

    /**
     * 大小约束（默认 1MB / 2MB）。
     */
    private int maxRequestBytes = 1024 * 1024;
    private int maxResponseBytes = 2 * 1024 * 1024;

    /**
     * 是否跟随重定向。保持关闭，客户端不跟随重定向。
     */
    private boolean redirectsEnabled = false;
    private int maxRedirects = 3;

    /**
     * 并发隔离。
     */
    private Bulkhead bulkhead = new Bulkhead();

    /**
     * 白名单快照刷新。
     */
    private Snapshot snapshot = new Snapshot();

    /**
     * 审计采样。
     */
    private Audit audit = new Audit();

    /**
     * 需要签名的场景码。空=不签名。
     */
    private List<String> signedScenes = new ArrayList<>();

    /**
     * 签密。FPC1 解密失败即拒；明文密钥仅告警。
     */
    private Signer signer = new Signer();

    /**
     * yml 白名单一行。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Data
    public static class RuleSpec {

        /**
         * 场景码（与注册表一致）。
         */
        private String scene;

        /**
         * https 或 http。缺省 https。
         */
        private String protocol = "https";

        /**
         * 精确 host。写入前会做 IDN 与小写规范化。
         */
        private String host;

        /**
         * 单端口。与 portStart/portEnd 二选一；都缺省时按协议取 443/80。
         */
        private Integer port;

        /**
         * 端口起（含）。
         */
        private Integer portStart;

        /**
         * 端口止（含）。
         */
        private Integer portEnd;

        /**
         * 私网放行。仅 PLATFORM + JOB_RPC/FLOW_API 能通过启动校验。
         */
        private boolean allowPrivate;

        /**
         * 明文 HTTP。还要求场景 allowHttp。
         */
        private boolean allowHttp;

        /**
         * 启停。
         */
        private boolean enabled = true;

        /**
         * PLATFORM 或 TENANT。缺省 PLATFORM。
         */
        private String scopeType = "PLATFORM";

        /**
         * TENANT 行必填。PLATFORM 缺省为平台租户。
         */
        private Long tenantId;
    }

    /**
     * bulkhead 段。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Data
    public static class Bulkhead {

        /**
         * 按场景并发上限。
         */
        private int maxConcurrent = 32;
    }

    /**
     * 快照段。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Data
    public static class Snapshot {

        /**
         * 校准间隔。非正数关闭。
         */
        private Duration refreshInterval = Duration.ofSeconds(60);
    }

    /**
     * 审计段。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Data
    public static class Audit {

        /**
         * 成功采样慢请求阈值。
         */
        private Duration slowThreshold = Duration.ofSeconds(3);

        /**
         * 成功请求全量记录。
         */
        private boolean recordAllSuccess = false;
    }

    /**
     * 签密段。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Data
    public static class Signer {

        /**
         * 场景 → 密钥。FPC1 密文或明文（明文告警）。
         */
        private Map<String, String> secrets = new LinkedHashMap<>();

        /**
         * 签名身份（X-App-Id）。
         */
        private String appId;
    }
}
