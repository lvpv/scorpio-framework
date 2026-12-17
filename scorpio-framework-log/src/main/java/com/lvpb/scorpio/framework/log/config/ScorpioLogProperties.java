package com.lvpb.scorpio.framework.log.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * log 配置面（五段全安全缺省：零配置起步即完整可用）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Data
@ConfigurationProperties(prefix = "scorpio.log")
public class ScorpioLogProperties {

    /**
     * 模块总开关（缺省 true）。
     *
     * <p>本字段与 {@code ScorpioLogAutoConfiguration} 类级
     * {@code @ConditionalOnProperty(scorpio.log.enabled, matchIfMissing = true)}
     * 同键——字段补齐前该键仅存在于条件注解（F29 元数据只扫 Properties 字段），
     * IDE 对 {@code scorpio.log.enabled} 报"无法识别"告警；补字段后元数据
     * 生成提示，绑定语义不变（条件注解优先短路）。</p>
     */
    private boolean enabled = true;

    /**
     * 操作日志段
     */
    private Operation operation = new Operation();

    /**
     * 登录日志段
     */
    private Login login = new Login();

    /**
     * 安全日志段
     */
    private Security security = new Security();

    /**
     * 异步投递段（有界队列参数）
     */
    private Async async = new Async();

    /**
     * 脱敏段
     */
    private Mask mask = new Mask();

    /**
     * 操作日志配置。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Data
    public static class Operation {

        /**
         * 操作日志开关（缺省 true）
         */
        private boolean enabled = true;

        /**
         * 缺省投递模式。未单独指定时用 ASYNC
         */
        private String defaultDelivery = "ASYNC";

        /**
         * 排除路径（不产生操作日志——验证码/健康检查等高频低值接口）
         */
        private List<String> excludePaths = new ArrayList<>(List.of(
                "/auth/captcha", "/actuator"));
    }

    /**
     * 登录日志配置。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Data
    public static class Login {

        /**
         * 登录日志开关（缺省 true）
         */
        private boolean enabled = true;

        /**
         * 是否记录登出日志（缺省 false；可由系统配置 audit.login.record-logout 热更新）
         */
        private boolean recordLogout = false;

        /**
         * 投递模式（缺省 RELIABLE）
         */
        private String delivery = "RELIABLE";
    }

    /**
     * 安全日志配置。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Data
    public static class Security {

        /**
         * 安全日志开关（缺省 true）
         */
        private boolean enabled = true;

        /**
         * 投递模式（缺省 RELIABLE）
         */
        private String delivery = "RELIABLE";
    }

    /**
     * 异步批量投递配置。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Data
    public static class Async {

        /**
         * 有界队列容量（缺省 10000——满时降级同步直写不静默丢）
         */
        private int queueCapacity = 10000;

        /**
         * 批量大小（缺省 200）
         */
        private int batchSize = 200;

        /**
         * 批量间隔（缺省 1s）
         */
        private Duration flushInterval = Duration.ofSeconds(1);
    }

    /**
     * 脱敏配置。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Data
    public static class Mask {

        /**
         * 脱敏总开关（缺省 true——false 时字段名黑名单仍生效[红线不可关]，
         * 只关 @LogMask 注解层）
         */
        private boolean enabled = true;

        /**
         * 文本最大长度（超限截断+标记；缺省 2000）
         */
        private int maxTextLength = 2000;
    }
}
