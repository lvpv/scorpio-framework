package com.lvpb.scorpio.framework.crypto.migration;

/**
 * 迁移批次参数载体（23 号 Q4——业务四件事的"批大小"锚点）
 *
 * <p>框架只提供骨架（值级 inventory/execute + 报告），<b>编排归业务</b>：
 * 扫表范围从 mybatis 模块的 EncryptedFieldRegistry 枚举，主键游标分页按
 * {@code batchSize} 推进、每批一事务断点续跑，报告呈现与权限归业务管理端。
 * 本载体由业务编排侧构造，dryRun=true 时业务循环只盘点不回写。</p>
 *
 * @param batchSize 批大小（游标分页——默认 500）
 * @param dryRun    只盘点不回写（true=inventory-only，业务侧自主决定 UPDATE 与否）
 * @author lvpb
 */
public record MigrationContext(int batchSize, boolean dryRun) {

    /**
     * 默认批大小（主键游标分页——23 号 Q4 裁决）
     */
    public static final int DEFAULT_BATCH_SIZE = 500;

    /**
     * 默认构造（批 500 / 非演练）。
     */
    public MigrationContext() {
        this(DEFAULT_BATCH_SIZE, false);
    }

    /**
     * 紧凑构造器（批大小校验——fail-fast）。
     */
    public MigrationContext {
        if (batchSize <= 0) {
            throw new IllegalArgumentException("批大小必须为正数: " + batchSize);
        }
    }

    /**
     * 指定批大小的正式上下文。
     *
     * @param batchSize 批大小（正数）
     * @return 正式上下文
     */
    public static MigrationContext of(int batchSize) {
        return new MigrationContext(batchSize, false);
    }

    /**
     * 描述（报告/日志用）。
     *
     * @return 可读描述
     */
    public String describe() {
        return "MigrationContext{batchSize=" + batchSize + ", dryRun=" + dryRun + "}";
    }
}
