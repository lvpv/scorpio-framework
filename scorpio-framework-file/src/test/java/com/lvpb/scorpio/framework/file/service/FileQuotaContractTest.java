package com.lvpb.scorpio.framework.file.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.file.config.ScorpioFileProperties;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import com.lvpb.scorpio.framework.file.store.FileMetadata;
import com.lvpb.scorpio.framework.file.store.memory.InMemoryFileLedger;
import org.junit.jupiter.api.Test;

/**
 * 配额契约：governance 关闭则跳过；开启时超额失败。受众不在这里跳。
 *
 * @author lvpb
 * @since 2026-12-12
 */
class FileQuotaContractTest {

    @Test
    void governanceOff_skipsQuota() {
        ScorpioFileProperties properties = new ScorpioFileProperties();
        properties.setGovernance(false);
        properties.setMaxTenantBytes("1B");
        InMemoryFileLedger ledger = new InMemoryFileLedger();
        ledger.increment(1L, FileMetadata.OWNER_TENANT, 0L, 100);
        FileQuotaService quota = new FileQuotaService(ledger, properties);
        assertDoesNotThrow(() -> quota.checkQuota(1L, 1000));
    }

    @Test
    void governanceOn_rejectsWhenExceeded() {
        ScorpioFileProperties properties = new ScorpioFileProperties();
        properties.setGovernance(true);
        properties.setMaxTenantBytes("100B");
        InMemoryFileLedger ledger = new InMemoryFileLedger();
        ledger.increment(1L, FileMetadata.OWNER_TENANT, 0L, 80);
        FileQuotaService quota = new FileQuotaService(ledger, properties);
        FrameworkException ex = assertThrows(FrameworkException.class, () -> quota.checkQuota(1L, 30));
        assertEquals(FileReason.FILE_QUOTA_EXCEEDED, ex.getReason());
        assertDoesNotThrow(() -> quota.checkQuota(1L, 10));
    }
}
