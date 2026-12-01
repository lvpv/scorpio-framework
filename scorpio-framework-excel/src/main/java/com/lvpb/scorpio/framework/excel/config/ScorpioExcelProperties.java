package com.lvpb.scorpio.framework.excel.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * excel 配置面（32 号 Q1 三开关/Q5 限制/Q6 阈值/Q7 水印）。
 *
 * <p><b>三开关独立</b>（Q1——A 纯导入导出/B 脱敏/C 字段权限/D 全量四场景矩阵）：
 * mask-enabled/permission-enabled/task-enabled 各自缺省 false——A 场景零表零负担；
 * 配置表（Store）随任一治理件开启而装配。</p>
 *
 * @author lvpb
 */
@Data
@ConfigurationProperties(prefix = "scorpio.excel")
public class ScorpioExcelProperties {

    /**
     * 模块总开关
     */
    private boolean enabled = true;

    /**
     * 脱敏开关（B 场景——列 maskType 经 crypto DesensitizeService 生效）
     */
    private boolean maskEnabled = false;

    /**
     * 字段权限开关（C 场景——列 permissionCode 校验不足列不导出）
     */
    private boolean permissionEnabled = false;

    /**
     * 异步任务开关（D 场景——任务表+专用线程池+轮询兜底；false 时同步上限即硬顶）
     */
    private boolean taskEnabled = false;
    /**
     * 导入行数上限（Q5——默认 5 万；超限拒绝或分批[batchImportEnabled]）
     */
    private int maxImportRows = 50000;

    /**
     * 导入上传大小上限（Q5——默认 20MB；复用 file 校验线联动）
     */
    private String maxImportFileSize = "20MB";

    /**
     * 导入批次大小（Q5——默认 200 行一批交 handler）
     */
    private int batchImportSize = 200;

    /**
     * 超限自动分批导入（Q5-Ext——20 万行文件自动拆 4 批顺序执行）
     */
    private boolean batchImportEnabled = false;

    /**
     * 同步导出行阈值（Q6——默认 1 万；超限按 taskEnabled 分流）
     */
    private int syncExportRowThreshold = 10000;

    /**
     * 异步导出行上限（Q6——默认 100 万可配；超限显式报错不截断）
     */
    private int maxExportRows = 1000000;

    /**
     * 导出文件保留期（Q10——默认 24h 可配 1-7d）
     */
    private Duration taskRetention = Duration.ofHours(24);

    /**
     * 水印段（Q7）
     */
    private Watermark watermark = new Watermark();

    /**
     * 水印段。
     */
    @Data
    public static class Watermark {

        /**
         * 水印开关（默认关——导出加水印是敏感数据场景的显式选择）
         */
        private boolean enabled = false;

        /**
         * 自定义文本（系统名/租户名/用户名/时间之外的追加段——不含敏感信息）
         */
        private String text = "";
    }
}
