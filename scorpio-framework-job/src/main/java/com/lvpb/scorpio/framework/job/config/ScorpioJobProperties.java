package com.lvpb.scorpio.framework.job.config;

import com.lvpb.scorpio.framework.job.constant.JobConstants;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * job 配置面（30 号 Q4/Q7/Q10——Quartz 引擎参数经 spring.quartz 官方键直配，
 * 本 Properties 只持 scorpio 增量键[评审 P2-4 核实结论：SB4 专用键精简，
 * org.quartz.* 原生键透传 properties Map]）。
 *
 * @author lvpb
 */
@Data
@ConfigurationProperties(prefix = "scorpio.job")
public class ScorpioJobProperties {

    /**
     * 模块总开关
     */
    private boolean enabled = true;

    /**
     * 分档：memory（默认）| jdbc（显式）。须与 spring.quartz.job-store-type 对齐。
     */
    private String profile = "memory";

    /**
     * @return 分档枚举
     */
    public JobProfile resolvedProfile() {
        return JobProfile.from(profile);
    }
    /**
     * 悬挂恢复超时（RUNNING 无更新超此时长判悬挂——Q8；缺省 15 分钟）
     */
    private Duration recoveryTimeout = Duration.ofMinutes(15);

    /**
     * 日志留存文件缺省档（Q10 三层裁决序第三档：任务级>动态全局>本值）
     */
    private int logRetentionDays = JobConstants.DEFAULT_LOG_RETENTION_DAYS;

    /**
     * 清理节奏（随调度执行——LIMIT 小批防长事务锁表）
     */
    private int cleanupBatch = 500;

    /**
     * 清理检查间隔（随 Quartz 调度内置系统任务——无需业务配置）
     */
    private Duration cleanupInterval = Duration.ofMinutes(5);

    /**
     * 重试退避表（Q7——第 n 次重试前等待 backoff[min(n-1, 表尾)]）
     */
    private List<Duration> retryBackoff = new ArrayList<>(List.of(
            Duration.ofSeconds(1), Duration.ofSeconds(5), Duration.ofSeconds(15),
            Duration.ofSeconds(30), Duration.ofSeconds(60)));

    /**
     * 重试次数硬上限（Q7——防重试风暴）
     */
    private int maxRetryCount = 5;
}
