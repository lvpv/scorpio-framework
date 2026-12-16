package com.lvpb.scorpio.framework.file.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.context.UserInfo;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.file.config.ScorpioFileProperties;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import com.lvpb.scorpio.framework.file.security.FileValidator;
import com.lvpb.scorpio.framework.file.spi.FileAudience;
import com.lvpb.scorpio.framework.file.spi.FileRole;
import com.lvpb.scorpio.framework.file.spi.ReadPurpose;
import com.lvpb.scorpio.framework.file.storage.DelegatingObjectStorageFactory;
import com.lvpb.scorpio.framework.file.storage.LocalObjectStorageFactory;
import com.lvpb.scorpio.framework.file.store.FileBlob;
import com.lvpb.scorpio.framework.file.store.FileGrant;
import com.lvpb.scorpio.framework.file.store.FileMetadata;
import com.lvpb.scorpio.framework.file.store.memory.InMemoryFileLedger;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 受众始终执法；秒传键是租户+摘要+大小；governance 关闭只跳配额。
 *
 * @author lvpb
 */
class FileServiceAudienceTest {

    private static final byte[] PNG = new byte[] {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13
    };

    private InMemoryFileLedger ledger;
    private ScorpioFileProperties properties;
    private FileService service;

    @BeforeEach
    void setUp() {
        ledger = new InMemoryFileLedger();
        properties = new ScorpioFileProperties();
        properties.setPresignHmacSecret("test-secret");
        service = new FileService(
                ledger, ledger, ledger, ledger, ledger, ledger,
                new FileValidator(properties), new FileQuotaService(ledger, properties),
                properties, null, null,
                new DelegatingObjectStorageFactory(List.of(new LocalObjectStorageFactory())),
                new FileTicketService(ledger, ledger, properties));
        asUser(9L);
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
        TenantContext.clear();
    }

    @Test
    void libraryTenant_readableByOtherMember() {
        FileMetadata meta = upload(FileAudience.TENANT, "order", "1");
        asUser(10L);
        assertNotNull(service.readContent(meta.fileId(), ReadPurpose.BROWSE));
    }

    @Test
    void private_rejectsNonUploader() {
        FileMetadata meta = upload(FileAudience.PRIVATE, "order", "1");
        asUser(10L);
        FrameworkException ex = assertThrows(FrameworkException.class,
                () -> service.readContent(meta.fileId(), ReadPurpose.BROWSE));
        assertEquals(FileReason.FILE_ACCESS_DENIED, ex.getReason());
    }

    @Test
    void private_roleIdGrant_allowsRead() {
        FileMetadata meta = upload(FileAudience.PRIVATE, "order", "1");
        grant(meta.fileId(), FileGrant.SUBJECT_ROLE, "7", FileGrant.ACTION_READ);
        asUser(10L, Set.of(7L), Set.of());
        assertNotNull(service.readContent(meta.fileId(), ReadPurpose.BROWSE));
    }

    @Test
    void private_roleKeyGrant_allowsReadButNotDelete() {
        FileMetadata meta = upload(FileAudience.PRIVATE, "order", "1");
        grant(meta.fileId(), FileGrant.SUBJECT_ROLE, "auditor", FileGrant.ACTION_READ);
        asUserWithRoleKey(10L, "auditor");
        assertNotNull(service.readContent(meta.fileId(), ReadPurpose.BROWSE));
        FrameworkException ex = assertThrows(FrameworkException.class, () -> service.delete(meta.fileId()));
        assertEquals(FileReason.FILE_ACCESS_DENIED, ex.getReason());
    }

    @Test
    void private_deptGrant_allowsReadAndDelete() {
        FileMetadata meta = upload(FileAudience.PRIVATE, "order", "1");
        grant(meta.fileId(), FileGrant.SUBJECT_DEPT, "42", FileGrant.ACTION_READ);
        grant(meta.fileId(), FileGrant.SUBJECT_DEPT, "42", FileGrant.ACTION_DELETE);
        asUser(10L, Set.of(), Set.of(42L));
        assertNotNull(service.readContent(meta.fileId(), ReadPurpose.BROWSE));
        service.delete(meta.fileId());
        assertTrue(ledger.findByFileId(1L, meta.fileId()).orElseThrow().deleted());
    }

    @Test
    void private_otherRoleAndDept_stillDenied() {
        FileMetadata meta = upload(FileAudience.PRIVATE, "order", "1");
        grant(meta.fileId(), FileGrant.SUBJECT_ROLE, "7", FileGrant.ACTION_READ);
        grant(meta.fileId(), FileGrant.SUBJECT_DEPT, "42", FileGrant.ACTION_READ);
        asUser(10L, Set.of(8L), Set.of(99L));
        FrameworkException ex = assertThrows(FrameworkException.class,
                () -> service.readContent(meta.fileId(), ReadPurpose.BROWSE));
        assertEquals(FileReason.FILE_ACCESS_DENIED, ex.getReason());
    }

    @Test
    void governanceOff_skipsQuotaButKeepsAudience() {
        properties.setGovernance(false);
        properties.setMaxTenantBytes("1B");
        ledger.increment(1L, FileMetadata.OWNER_TENANT, 0L, 10_000);
        FileMetadata meta = upload(FileAudience.PRIVATE, "a", "1");
        asUser(10L);
        FrameworkException ex = assertThrows(FrameworkException.class,
                () -> service.readContent(meta.fileId(), ReadPurpose.BROWSE));
        assertEquals(FileReason.FILE_ACCESS_DENIED, ex.getReason());
    }

    @Test
    void blobDedup_twoFileIds_ignoreBusiness() {
        FileMetadata first = upload(FileAudience.PRIVATE, "order", "1");
        FileMetadata second = upload(FileAudience.TENANT, "ticket", "9");
        assertNotEquals(first.fileId(), second.fileId());
        assertEquals(first.blobId(), second.blobId());
        assertEquals(first.checksum(), second.checksum());
        FileBlob blob = ledger.findBlobById(first.blobId()).orElseThrow();
        assertEquals(2, blob.refCount());
        assertTrue(ledger.findInstantMatch(1L, first.checksum(), first.size()).isPresent());
    }

    @Test
    void missingTenant_rejected() {
        TenantContext.clear();
        FrameworkException ex = assertThrows(FrameworkException.class,
                () -> upload(FileAudience.PRIVATE, "a", "1"));
        assertEquals(FileReason.FILE_TENANT_REQUIRED, ex.getReason());
    }

    @Test
    void audienceChange_invalidatesTicketAndPublicUrl() {
        FileMetadata meta = upload(FileAudience.TENANT, "order", "1");
        String url = service.issueLibraryTickets(List.of(meta.fileId())).get(meta.fileId());
        assertTrue(url.contains("ticket="));
        String token = url.substring(url.indexOf("ticket=") + "ticket=".length());
        assertNotNull(service.openByTicket(token).body());
        service.changeAudience(meta.fileId(), FileAudience.PRIVATE);
        FrameworkException ex = assertThrows(FrameworkException.class, () -> service.openByTicket(token));
        assertEquals(FileReason.FILE_PRESIGN_INVALID, ex.getReason());

        FileMetadata pub = upload(FileAudience.PUBLIC, "banner", "1");
        assertNotNull(service.publicUrl(ledger.findByFileId(1L, pub.fileId()).orElseThrow()));
        service.changeAudience(pub.fileId(), FileAudience.PRIVATE);
        assertNull(service.publicUrl(ledger.findByFileId(1L, pub.fileId()).orElseThrow()));
        FrameworkException missing = assertThrows(FrameworkException.class, () -> service.openPublic(pub.fileId()));
        assertEquals(FileReason.FILE_NOT_FOUND, missing.getReason());
    }

    private FileMetadata upload(FileAudience audience, String businessType, String businessId) {
        return service.upload(FileUploadCommand.builder()
                .stream(new ByteArrayInputStream(PNG))
                .originalName("a.png")
                .contentType("image/png")
                .audience(audience)
                .role(FileRole.LIBRARY)
                .businessType(businessType)
                .businessId(businessId)
                .build());
    }

    private void grant(String fileId, String subjectType, String subjectId, String action) {
        ledger.insert(new FileGrant(null, 1L, fileId, subjectType, subjectId, action, null));
    }

    private static void asUser(long userId) {
        asUser(userId, Set.of(), Set.of());
    }

    private static void asUser(long userId, Set<Long> roleIds, Set<Long> orgIds) {
        UserContext.set(UserInfo.builder()
                .userId(userId)
                .username("u" + userId)
                .tenantId(1L)
                .roleIds(roleIds)
                .orgIds(orgIds)
                .build());
        TenantContext.setTenantId(1L);
    }

    private static void asUserWithRoleKey(long userId, String roleKey) {
        UserContext.set(UserInfo.builder()
                .userId(userId)
                .username("u" + userId)
                .tenantId(1L)
                .roleKeys(Set.of(roleKey))
                .build());
        TenantContext.setTenantId(1L);
    }
}
