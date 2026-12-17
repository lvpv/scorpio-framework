package com.lvpb.scorpio.framework.expression.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * expression 配置面（九项+trace 嵌套三项）。
 *
 * <p><b>数值语义</b>：timeout/max-loop/max-stack 是<b>单表达式预算</b>
 * 非整批——批量重算（万行×公式）的节奏归调用方切片，不放大单表达式
 * 预算。trace 三级全关起步（结构性不采集优于后脱敏）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Data
@ConfigurationProperties(prefix = "scorpio.expression")
public class ScorpioExpressionProperties {

    /**
     * 模块总开关（缺省 true）
     */
    private boolean enabled = true;

    /**
     * 表达式长度上限（缺省 2048）
     */
    private int maxLength = 2048;

    /**
     * 单表达式执行超时（Future+cancel(true) 中断，缺省 3s）
     */
    private Duration timeout = Duration.ofSeconds(3);

    /**
     * 最大循环次数（缺省 10000）
     */
    private int maxLoopCount = 10000;

    /**
     * 最大栈深度（表达式内语法树深度，缺省 64）
     */
    private int maxStackDepth = 64;

    /**
     * 依赖链最大深度。超出即失败。
     */
    private int maxDependencyDepth = 3;

    /**
     * 编译缓存容量（缺省 2000，模块内私有+命中率计数器）
     */
    private int cacheMaxSize = 2000;

    /**
     * trace 调试配置（三级开关全关起步，静态配置无热开）
     */
    private Trace trace = new Trace();

    /**
     * trace 三级开关。
     */
    @Data
    public static class Trace {

        /**
         * trace 总开关（缺省 false——生产常态仅六件元数据日志）
         */
        private boolean enabled = false;

        /**
         * trace 含输入值（缺省 false——即使 trace 开，输入值也默认不记；
         * 仅测试环境调公式用）
         */
        private boolean includeInput = false;

        /**
         * trace 含输出值（缺省 false——同上）
         */
        private boolean includeOutput = false;
    }
}