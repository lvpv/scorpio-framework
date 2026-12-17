package com.lvpb.scorpio.framework.crypto.migration;

import com.lvpb.scorpio.framework.crypto.util.CryptoStrings;

import com.lvpb.scorpio.framework.crypto.persistence.PersistentCiphertext;
import com.lvpb.scorpio.framework.crypto.persistence.VersionedPersistentCryptoService;
import org.jspecify.annotations.Nullable;

/**
 * 迁移 SPI 默认实现（FPC1 服务上的值级编排原语）
 *
 * <p><b>execute 语义</b>（幂等——重跑安全）：ACTIVE/EMPTY 原样返回（业务跳过
 * UPDATE）；LEGACY 走 reencrypt（按明文包成 FPC1）；STALE_KEY/UNKNOWN 与失败一律先
 * {@link CryptoMigrationReport#recordFailed()} 再抛——业务批事务断点续跑。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class DefaultPersistentCryptoMigrator implements PersistentCryptoMigrator {

    /**
     * FPC1 版本化服务（分类与重加密底层）
     */
    private final VersionedPersistentCryptoService service;

    /**
     * 构造注入。
     *
     * @param service FPC1 版本化服务
     */
    public DefaultPersistentCryptoMigrator(VersionedPersistentCryptoService service) {
        this.service = service;
    }

    /**
     * 盘点单值分类计数（幂等只读）。
     * @param value 库中值
     * @param report 迁移报告
     */
    @Override
    public void inventory(@Nullable String value, CryptoMigrationReport report) {
        report.record(service.inspect(value).format());
    }

    /**
     * 把旧格式或过期密钥的密文改写成当前格式，并计入报告。空值和现行格式原样返回。
     *
     * @param value 库中值
     * @param report 迁移报告
     * @return 改写后的值
     */
    @Override
    public @Nullable String execute(@Nullable String value, CryptoMigrationReport report) {
        if (CryptoStrings.isBlank(value)) {
            report.record(PersistentCiphertext.Format.EMPTY);
            return value;
        }
        PersistentCiphertext parsed = service.inspect(value);
        if (parsed.format() == PersistentCiphertext.Format.ACTIVE) {
            report.record(PersistentCiphertext.Format.ACTIVE);
            return value;
        }
        try {
            String migrated = service.reencrypt(value);
            report.recordMigrated();
            return migrated;
        } catch (RuntimeException e) {
            // 失败值保持原形态——failed 计数后抛错，批事务由业务断点续跑
            report.recordFailed();
            throw e;
        }
    }
}