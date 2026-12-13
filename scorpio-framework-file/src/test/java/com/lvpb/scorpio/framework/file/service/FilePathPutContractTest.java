package com.lvpb.scorpio.framework.file.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.file.config.ScorpioFileProperties;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import com.lvpb.scorpio.framework.file.security.FileValidator;
import com.lvpb.scorpio.framework.file.spi.FileAudience;
import com.lvpb.scorpio.framework.file.storage.DelegatingObjectStorageFactory;
import com.lvpb.scorpio.framework.file.storage.LocalObjectStorageFactory;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * path 档：无租户、无台账，返回完整 URL，按 objectKey 可读。
 *
 * @author lvpb
 * @since 2026-12-13
 */
class FilePathPutContractTest {

    private static final byte[] PNG = new byte[] {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13
    };

    @TempDir
    Path tempDir;

    private ScorpioFileProperties properties;
    private FileService service;

    @BeforeEach
    void setUp() {
        properties = new ScorpioFileProperties();
        properties.setProfile(ScorpioFileProperties.PROFILE_PATH);
        properties.setGovernance(false);
        properties.setDomain("http://127.0.0.1:8080");
        properties.setBasePath(tempDir.toString());
        properties.setPublicPathPrefix("/files");
        service = new FileService(
                null, null, null, null, null, null,
                new FileValidator(properties), new FileQuotaService(null, properties),
                properties, null, null,
                new DelegatingObjectStorageFactory(List.of(new LocalObjectStorageFactory())),
                null);
    }

    @Test
    void put_returnsFullUrl_andReadByKey() throws Exception {
        FilePutResult result = service.put(FileUploadCommand.builder()
                .stream(new ByteArrayInputStream(PNG))
                .originalName("a.png")
                .contentType("image/png")
                .size((long) PNG.length)
                .instantUploadEnabled(true)
                .build());
        assertTrue(result.url().startsWith("http://127.0.0.1:8080/files/"));
        assertTrue(result.url().endsWith(".png"));
        assertFalse(result.objectKey().contains(".."));
        assertTrue(Files.exists(tempDir.resolve(result.objectKey())));
        try (InputStream in = service.readByKey(result.objectKey())) {
            assertEquals(PNG.length, in.readAllBytes().length);
        }
        assertEquals(result.url(), service.urlOf(result.objectKey()));
    }

    @Test
    void put_rejectsAudience() {
        FrameworkException ex = assertThrows(FrameworkException.class, () -> service.put(FileUploadCommand.builder()
                .stream(new ByteArrayInputStream(PNG))
                .originalName("a.png")
                .contentType("image/png")
                .size((long) PNG.length)
                .audience(FileAudience.PUBLIC)
                .instantUploadEnabled(true)
                .build()));
        assertEquals(FileReason.FILE_PROFILE_UNSUPPORTED, ex.getReason());
    }

    @Test
    void upload_rejectedOnPathProfile() {
        FrameworkException ex = assertThrows(FrameworkException.class, () -> service.upload(FileUploadCommand.builder()
                .stream(new ByteArrayInputStream(PNG))
                .originalName("a.png")
                .contentType("image/png")
                .size((long) PNG.length)
                .instantUploadEnabled(true)
                .build()));
        assertEquals(FileReason.FILE_PROFILE_UNSUPPORTED, ex.getReason());
    }

    @Test
    void domainRequired() {
        properties.setDomain("");
        FrameworkException ex = assertThrows(FrameworkException.class, () -> service.put(FileUploadCommand.builder()
                .stream(new ByteArrayInputStream(PNG))
                .originalName("a.png")
                .contentType("image/png")
                .size((long) PNG.length)
                .instantUploadEnabled(true)
                .build()));
        assertEquals(FileReason.FILE_DOMAIN_REQUIRED, ex.getReason());
    }
}
