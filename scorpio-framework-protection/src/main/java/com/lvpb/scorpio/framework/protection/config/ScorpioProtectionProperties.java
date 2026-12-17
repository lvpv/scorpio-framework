package com.lvpb.scorpio.framework.protection.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 防护模块配置。
 *
 * <p>配置极简：防护策略在注解里显式声明；配置面只管
 * 实例级参数与签名域。评审 P2 增补：Token 端点路径可配（防业务路由冲突）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Data
@ConfigurationProperties(prefix = "scorpio.protection")
public class ScorpioProtectionProperties {

    /**
     * 模块总开关（false=装配类整体不生效）
     */
    private boolean enabled = true;

    /**
     * 幂等域配置
     */
    private Idempotent idempotent = new Idempotent();

    /**
     * 签名验签域配置
     */
    private Sign sign = new Sign();

    /**
     * 熔断域
     */
    private CircuitBreaker circuitBreaker = new CircuitBreaker();

    /**
     * 幂等域配置段。
     *
     * @author lvpb
     * @since 2026-11-27
     */
    @Data
    public static class Idempotent {

        /**
         * Token 子段（TOKEN_REQUIRED 策略——前端先取 Token 再提交）
         */
        private Token token = new Token();

        /**
         * 执行锁等待窗（RETURN_CACHE 策略抢锁等待——超时后退避探测再拒）
         */
        private Duration lockWaitTime = Duration.ofSeconds(3);

        /**
         * Token 子配置。
         *
         * @author lvpb
         * @since 2026-11-27
         */
        @Data
        public static class Token {

            /**
             * Token 有效期（未消费 TTL——过期即失效）
             */
            private Duration expire = Duration.ofSeconds(300);

            /**
             * 消费态保留期（CONSUMED 压缩 TTL——双击第二发显式拒绝而非过期误判）
             */
            private Duration consumedRetention = Duration.ofSeconds(60);
        }
    }

    /**
     * 签名验签域配置段。
     *
     * @author lvpb
     * @since 2026-11-27
     */
    @Data
    public static class Sign {

        /**
         * 受签路径（per-path 签名域——默认空=不启用，opt-in；
         * 协议端点不在默认范围内。
         */
        private List<String> paths = new ArrayList<>();

        /**
         * 域内豁免路径
         */
        private List<String> excludePaths = new ArrayList<>();

        /**
         * 时钟容忍窗（abs 双向——|now − timestamp| ≤ window）
         */
        private Duration window = Duration.ofSeconds(300);

        /**
         * 配置面应用凭据（默认实现——业务需要 DB 加载时覆盖 SignAppProvider Bean）
         */
        private Map<String, AppCredential> apps = new LinkedHashMap<>();

        /**
         * 应用凭据（配置面形态——activeKey/previousKey 双密钥轮换窗 + 身份链绑定）。
         *
         * @author lvpb
         * @since 2026-11-27
         */
        @Data
        public static class AppCredential {

            /**
             * 当前密钥
             */
            private String secretKey;

            /**
             * 轮换期旧密钥（非 null 时双密钥并存验——客户端无感切换）
             */
            private String previousKey;

            /**
             * 绑定租户（验签成功后由拦截器或 open 注入 TenantContext）
             */
            private Long tenantId;

            /**
             * 绑定服务身份（审计主体——请求属性传递）
             */
            private Long serviceUserId;

            /**
             * 调用方配额 QPS（null=不限，0=显式熔断）
             */
            private Integer rateLimitQps;
        }
    }

    /**
     * 熔断参数（跨实例态经 Redis——外部系统挂了所有实例一起开）。
     */
    @lombok.Data
    public static class CircuitBreaker {

        /**
         * 连续失败阈值（OPEN 触发线——缺省 5）
         */
        private int failureThreshold = 5;

        /**
         * OPEN 冷却时长（HALF_OPEN 探测窗——缺省 30s）
         */
        private java.time.Duration openDuration = java.time.Duration.ofSeconds(30);
    }
}