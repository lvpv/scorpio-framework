package com.lvpb.scorpio.framework.file.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.context.UserInfo;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.file.config.ScorpioFileProperties;
import com.lvpb.scorpio.framework.file.constant.FileConstants;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import com.lvpb.scorpio.framework.file.security.FileValidator;
import com.lvpb.scorpio.framework.file.spi.FileAudience;
import com.lvpb.scorpio.framework.file.spi.ReadPurpose;
import com.lvpb.scorpio.framework.file.storage.DelegatingObjectStorageFactory;
import com.lvpb.scorpio.framework.file.storage.LocalObjectStorageFactory;
import com.lvpb.scorpio.framework.file.store.FileBlob;
import com.lvpb.scorpio.framework.file.store.FileMetadata;
import com.lvpb.scorpio.framework.file.store.FileUsage;
import com.lvpb.scorpio.framework.file.store.memory.InMemoryFileLedger;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 受众始终执法，同租户按内容块去重，稳定地址不是短票。
 *
 * @author lvpb
 * @since 2026-12-12
 */
class FileAudienceBlobContractTest {

    private static final byte[] PNG = new byte[] {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    };

    private InMemoryFileLedger ledger;
    private FileService files;
    private FileTicketService tickets;

    @BeforeEach
    void setUp() throws Exception {
        Path dir = Files.createTempDirectory("scorpio-file-aud");
        ledger = new InMemoryFileLedger(dir.toString());
        ScorpioFileProperties properties = new ScorpioFileProperties();
        properties.setLocalStoragePath(dir.toString());
        properties.setPresignHmacSecret("contract-secret");
        FileValidator validator = new FileValidator(properties);
        FileQuotaService quota = new FileQuotaService(ledger, properties);
        tickets = new FileTicketService(ledger, ledger, properties);
        files = new FileService(ledger, ledger, ledger, ledger, ledger, ledger,
                validator, quota, properties, null, null,
                new DelegatingObjectStorageFactory(List.of(new LocalObjectStorageFactory())),
                tickets);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        UserContext.clear();
    }

    @Test
    void sameTenantReusesBlob_crossTenantDoesNot() {
        login(1L, 10L);
        FileMetadata first = upload(FileAudience.PRIVATE);
        FileMetadata second = upload(FileAudience.PRIVATE);
        assertNotEquals(first.fileId(), second.fileId());
        assertEquals(first.blobId(), second.blobId());
        FileBlob blob = ledger.findByDigest(1L, first.checksum(), first.size()).orElseThrow();
        assertEquals(2, blob.refCount());

        login(2L, 20L);
        FileMetadata other = upload(FileAudience.PRIVATE);
        assertNotEquals(first.blobId(), other.blobId());
        assertTrue(ledger.findByDigest(2L, other.checksum(), other.size()).isPresent());
        assertEquals(2, ledger.findByDigest(1L, first.checksum(), first.size()).orElseThrow().refCount());
    }

    @Test
    void reuploadAfterLogicalDeleteReusesZeroRefBlob() {
        login(1L, 10L);
        FileMetadata first = upload(FileAudience.PRIVATE);
        files.delete(first.fileId());
        assertEquals(0, ledger.findBlobById(first.blobId()).orElseThrow().refCount());
        FileMetadata again = upload(FileAudience.TENANT);
        assertEquals(first.blobId(), again.blobId());
        assertEquals(1, ledger.findBlobById(first.blobId()).orElseThrow().refCount());
        assertNotEquals(first.fileId(), again.fileId());
    }

    @Test
    void tenantAudience_allowsSameTenantOtherUser_hidesOtherTenant() throws Exception {
        login(1L, 10L);
        FileMetadata metadata = upload(FileAudience.TENANT);
        login(1L, 11L);
        assertEquals(PNG.length, files.readContent(metadata.fileId(), ReadPurpose.BROWSE).readAllBytes().length);

        login(2L, 20L);
        FrameworkException missing = assertThrows(FrameworkException.class,
                () -> files.readContent(metadata.fileId(), ReadPurpose.BROWSE));
        assertEquals(FileReason.FILE_NOT_FOUND, missing.getReason());
    }

    @Test
    void privateAudience_deniesOtherUser_evenWhenGovernanceOff() {
        login(1L, 10L);
        FileMetadata metadata = upload(FileAudience.PRIVATE);
        login(1L, 11L);
        FrameworkException denied = assertThrows(FrameworkException.class,
                () -> files.readContent(metadata.fileId(), ReadPurpose.BROWSE));
        assertEquals(FileReason.FILE_ACCESS_DENIED, denied.getReason());
    }

    @Test
    void governanceOffStillEnforcesAudience() {
        login(1L, 10L);
        files = rebuildWithGovernanceOff();
        FileMetadata metadata = upload(FileAudience.PRIVATE);
        login(1L, 11L);
        FrameworkException denied = assertThrows(FrameworkException.class,
                () -> files.readContent(metadata.fileId(), ReadPurpose.BROWSE));
        assertEquals(FileReason.FILE_ACCESS_DENIED, denied.getReason());
    }

    @Test
    void publicDowngrade_invalidatesOpenPrefixAndOldTicket() {
        login(1L, 10L);
        FileMetadata metadata = upload(FileAudience.PUBLIC);
        String ticket = tickets.issueRaw(metadata, ReadPurpose.BROWSE);
        assertTrue(files.stableContentUrl(metadata).endsWith("/file/public/" + metadata.fileId() + "/content"));
        files.changeAudience(metadata.fileId(), FileAudience.PRIVATE);
        FrameworkException hidden = assertThrows(FrameworkException.class,
                () -> files.openPublic(metadata.fileId()));
        assertEquals(FileReason.FILE_NOT_FOUND, hidden.getReason());
        FrameworkException stale = assertThrows(FrameworkException.class, () -> files.openByTicket(ticket));
        assertEquals(FileReason.FILE_PRESIGN_INVALID, stale.getReason());
        String stable = files.stableContentUrl(metadata.fileId());
        assertEquals("/file/" + metadata.fileId() + "/content", stable);
        assertFalse(stable.contains("ticket"));
        assertFalse(stable.contains("exp="));
    }

    @Test
    void logicalDeleteDropsTenantUsageImmediately() {
        login(1L, 10L);
        FileMetadata metadata = upload(FileAudience.PRIVATE);
        FileUsage before = ledger.find(1L, FileMetadata.OWNER_TENANT, FileConstants.TENANT_OWNER_ID).orElseThrow();
        assertEquals(metadata.size(), before.usedBytes());
        files.delete(metadata.fileId());
        FileUsage after = ledger.find(1L, FileMetadata.OWNER_TENANT, FileConstants.TENANT_OWNER_ID).orElseThrow();
        assertEquals(0, after.usedBytes());
        assertEquals(0, after.fileCount());
    }

    private FileMetadata upload(FileAudience audience) {
        return files.upload(FileUploadCommand.builder()
                .stream(new ByteArrayInputStream(PNG))
                .originalName("photo.png")
                .contentType("image/png")
                .size((long) PNG.length)
                .audience(audience)
                .build());
    }

    private FileService rebuildWithGovernanceOff() {
        ScorpioFileProperties properties = new ScorpioFileProperties();
        properties.setGovernance(false);
        properties.setPresignHmacSecret("contract-secret");
        properties.setLocalStoragePath(ledger.findDefault().orElseThrow().basePath());
        tickets = new FileTicketService(ledger, ledger, properties);
        return new FileService(ledger, ledger, ledger, ledger, ledger, ledger,
                new FileValidator(properties), new FileQuotaService(ledger, properties), properties, null, null,
                new DelegatingObjectStorageFactory(List.of(new LocalObjectStorageFactory())),
                tickets);
    }

    private static void login(long tenantId, long userId) {
        TenantContext.setTenantId(tenantId);
        UserContext.set(UserInfo.builder().userId(userId).username("u" + userId).build());
    }
}
