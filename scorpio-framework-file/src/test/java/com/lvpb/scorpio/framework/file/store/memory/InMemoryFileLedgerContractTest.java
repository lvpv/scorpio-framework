package com.lvpb.scorpio.framework.file.store.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lvpb.scorpio.framework.file.spi.FileAudience;
import com.lvpb.scorpio.framework.file.spi.FileRole;
import com.lvpb.scorpio.framework.file.store.FileDownloadLog;
import com.lvpb.scorpio.framework.file.store.FileMetadata;
import com.lvpb.scorpio.framework.file.store.FileUploadSession;
import com.lvpb.scorpio.framework.file.store.FileUsage;
import com.lvpb.scorpio.framework.file.store.StorageConfig;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 进程内五 Store 默认台账契约（FR-2 / X4）。
 *
 * @author lvpb
 * @since 2026-12-12
 */
class InMemoryFileLedgerContractTest {

    private InMemoryFileLedger ledger;
    private LocalDateTime now;

    @BeforeEach
    void setUp() {
        ledger = new InMemoryFileLedger();
        now = LocalDateTime.of(2026, 12, 12, 1, 0);
    }

    @Test
    void storageConfig_exposesLocalDefault() {
        assertTrue(ledger.findDefault().isPresent());
        assertEquals(StorageConfig.TYPE_LOCAL, ledger.findDefault().orElseThrow().storageType());
        assertEquals(1, ledger.listEnabled().size());
        assertTrue(ledger.findById(1L).isPresent());
        assertTrue(ledger.findById(99L).isEmpty());
    }

    @Test
    void metadata_roundTripAndInstantMatch() {
        FileMetadata inserted = ledger.insert(sampleMeta("f-1", "chk-a", 10));
        assertEquals("f-1", inserted.fileId());
        assertTrue(ledger.findByFileId(1L, "f-1").isPresent());
        ledger.insert(sampleMeta("f-2", "chk-a", 10, "other", "X"));
        assertTrue(ledger.findInstantMatch(1L, "chk-a", 10).isPresent());
        assertTrue(ledger.findInstantMatch(1L, "chk-b", 10).isEmpty());

        ledger.incrementDownloadCount(1L, "f-1");
        assertEquals(1, ledger.findByFileId(1L, "f-1").orElseThrow().downloadCount());

        ledger.markDeleted(1L, "f-1");
        assertTrue(ledger.findByFileId(1L, "f-1").orElseThrow().deleted());
        ledger.deletePhysical(1L, "f-1");
        assertTrue(ledger.findByFileId(1L, "f-1").isEmpty());
    }

    @Test
    void usage_incrementAndDecrement() {
        ledger.increment(1L, FileMetadata.OWNER_USER, 9L, 100);
        FileUsage usage = ledger.find(1L, FileMetadata.OWNER_USER, 9L).orElseThrow();
        assertEquals(100, usage.usedBytes());
        assertEquals(1, usage.fileCount());
        ledger.decrement(1L, FileMetadata.OWNER_USER, 9L, 40);
        usage = ledger.find(1L, FileMetadata.OWNER_USER, 9L).orElseThrow();
        assertEquals(60, usage.usedBytes());
        assertEquals(0, usage.fileCount());
        assertEquals(1, ledger.listByTenantAndType(1L, FileMetadata.OWNER_USER).size());
    }

    @Test
    void downloadLog_appendAndCleanExpired() {
        ledger.append(new FileDownloadLog(
                null, 1L, 2L, "u", "f-1", "a.png", 10,
                FileDownloadLog.SOURCE_FILE, "DOWNLOAD", null, null, null, null, null,
                now.minusDays(10)));
        ledger.append(new FileDownloadLog(
                null, 1L, 2L, "u", "f-2", "b.png", 10,
                FileDownloadLog.SOURCE_FILE, "DOWNLOAD", null, null, null, null, null, now));
        assertEquals(1, ledger.cleanExpired(now.minusDays(1), 10));
        assertEquals(0, ledger.cleanExpired(now.minusDays(1), 10));
    }

    @Test
    void uploadSession_lifecycle() {
        FileUploadSession session = ledger.insert(new FileUploadSession(
                null, "up-1", 1L, 1L, "local", "k", "a.bin", "application/octet-stream",
                100, 2, "", FileUploadSession.STATUS_ACTIVE, null, now, null,
                now.plusHours(1), now));
        assertEquals("up-1", session.uploadId());
        // lastActiveTime=fixture now，deadline 更晚 → ACTIVE 可回收（recordPart 会刷新为墙钟）
        assertEquals(1, ledger.listRecyclable(now.plusMinutes(1), now.plusDays(1), 10).size());
        ledger.recordPart("up-1", 1);
        assertTrue(ledger.findByUploadId("up-1").orElseThrow().receivedParts().contains("1"));
        ledger.markPaused("up-1");
        assertEquals(FileUploadSession.STATUS_PAUSED,
                ledger.findByUploadId("up-1").orElseThrow().status());
        ledger.markResumed("up-1");
        assertEquals(FileUploadSession.STATUS_ACTIVE,
                ledger.findByUploadId("up-1").orElseThrow().status());
        ledger.deleteByUploadId("up-1");
        assertTrue(ledger.findByUploadId("up-1").isEmpty());
    }

    private FileMetadata sampleMeta(String fileId, String checksum, long size) {
        return sampleMeta(fileId, checksum, size, "order", "O1");
    }

    private FileMetadata sampleMeta(String fileId, String checksum, long size, String businessType, String businessId) {
        return new FileMetadata(
                null, 1L, fileId, 1L, StorageConfig.TYPE_LOCAL, "local", "202612/" + fileId,
                fileId + ".bin", "bin", "application/octet-stream", size, checksum,
                FileAudience.PRIVATE, FileRole.LIBRARY, null, 1,
                FileMetadata.OWNER_USER, 9L, businessType, businessId,
                9L, null, null, 0, null, false, null, now, now);
    }
}
