package com.lvpb.scorpio.framework.excel.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * excel 配置面。主开关是 {@code profile}（sync 缺省 / task）；{@code enabled=false} 不装配模块。
 *
 * <p>已删除且出现即启动失败的键：mask-enabled、permission-enabled、batch-import-enabled、
 * simple-mode、endpoint-enabled。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Data
@ConfigurationProperties(prefix = "scorpio.excel")
public class ScorpioExcelProperties {

    /**
     * 模块总开关。false 时不装配门面与任务链。
     */
    private boolean enabled = true;

    /**
     * 能力档位：sync（缺省）或 task。
     */
    private String profile = "sync";

    /**
     * 导入行数上限。超过即失败。
     */
    private int maxImportRows = 50000;

    /**
     * 交给 handler 的批大小，也是任务取消/进度的批次边界。
     */
    private int batchImportSize = 200;

    /**
     * 同步写出行数阈值。超过即失败，并提示改上限或改 profile=task。
     */
    private int syncExportRowThreshold = 10000;

    /**
     * 导出行数硬顶（同步与任务都生效）。
     */
    private int maxExportRows = 1000000;

    /**
     * 任务保留期。
     */
    private Duration taskRetention = Duration.ofHours(24);

    /**
     * 未知列表头策略：ignore（缺省）或 error。
     */
    private String unknownColumnStrategy = "ignore";
}
