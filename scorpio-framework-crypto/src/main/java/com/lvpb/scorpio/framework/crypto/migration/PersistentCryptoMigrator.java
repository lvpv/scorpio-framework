package com.lvpb.scorpio.framework.crypto.migration;

import org.jspecify.annotations.Nullable;

/**
 * 持久化密文迁移 SPI（23 号 Q4——inventory/execute 两方法，值级骨架）
 *
 * <p><b>职责边界</b>（裁决 B：格式+双读进框架，迁移编排归业务）：</p>
 * <ul>
 *   <li><b>框架（本 SPI + 默认实现）</b>：单值的盘点分类与重加密——纯函数式、
 *   无 SQL 无事务</li>
 *   <li><b>业务四件事</b>：扫表范围从 mybatis 的 EncryptedFieldRegistry 枚举、
 *   主键游标分页（{@link MigrationContext#DEFAULT_BATCH_SIZE} 默认 500）每批
 *   一事务断点续跑、报告呈现归业务管理端、权限归业务注解</li>
 * </ul>
 *
 * <p><b>S-Default</b>：框架内置 {@code DefaultPersistentCryptoMigrator}，业务可
 * 覆盖 Bean 换编排原语（如包一层带审计的迁移器）。</p>
 *
 * @author lvpb
 */
public interface PersistentCryptoMigrator {

    /**
     * 盘点单值：分类计入报告，不改数据（dry-run/进度看板共用）。
     *
     * @param value  库中值
     * @param report 迁移报告（调用方持有——跨批次累计）
     */
    void inventory(@Nullable String value, CryptoMigrationReport report);

    /**
     * 迁移单值：非 ACTIVE 值解密后以当前密钥重加密，返回新值（ACTIVE/EMPTY
     * 原样返回——幂等）。失败先计 failed 再抛错——由业务决定断点续跑或中止。
     *
     * @param value  库中值
     * @param report 迁移报告
     * @return 重加密后的值（无需变更时原样返回——业务据此跳过 UPDATE）
     */
    @Nullable
    String execute(@Nullable String value, CryptoMigrationReport report);
}
