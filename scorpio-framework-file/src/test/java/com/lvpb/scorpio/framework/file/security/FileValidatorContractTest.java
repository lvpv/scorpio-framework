package com.lvpb.scorpio.framework.file.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.file.config.ScorpioFileProperties;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 文件名/类型/大小五防线契约（魔数嗅探 = Apache Tika）。
 *
 * @author lvpb
 * @since 2026-12-12
 */
class FileValidatorContractTest {

    private static final byte[] PNG_MAGIC = new byte[] {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    private static final byte[] JPEG_MAGIC = new byte[] {
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10,
            'J', 'F', 'I', 'F', 0x00, 0x00, 0x00, 0x00, 0x00, 0x00
    };

    private FileValidator validator;
    private ScorpioFileProperties properties;

    @BeforeEach
    void setUp() {
        properties = new ScorpioFileProperties();
        validator = new FileValidator(properties);
    }

    @Test
    void validateName_stripsPathAndKeepsBasename() {
        assertEquals("report.pdf", validator.validateName("../../report.pdf"));
        assertEquals("a.png", validator.validateName("C:\\uploads\\a.png"));
    }

    @Test
    void validateName_rejectsBlankAndControlChars() {
        assertReason(FileReason.FILE_NAME_INVALID, () -> validator.validateName(""));
        assertReason(FileReason.FILE_NAME_INVALID, () -> validator.validateName("../"));
        assertReason(FileReason.FILE_NAME_INVALID, () -> validator.validateName(".."));
        assertReason(FileReason.FILE_NAME_INVALID, () -> validator.validateName("bad\0name.txt"));
    }

    @Test
    void validateType_blocksDangerousEvenWhenWhitelistEmpty() {
        assertReason(FileReason.FILE_TYPE_FORBIDDEN,
                () -> validator.validateType("shell.jsp", "text/plain", null));
    }

    @Test
    void validateType_enforcesWhitelist() {
        properties.setAllowedTypes(List.of("png", "jpg"));
        assertEquals("png", validator.validateType("a.png", "image/png", PNG_MAGIC));
        assertReason(FileReason.FILE_TYPE_FORBIDDEN,
                () -> validator.validateType("a.gif", "image/gif", null));
    }

    @Test
    void validateType_rejectsMagicMismatch() {
        properties.setAllowedTypes(List.of("jpg", "png"));
        FrameworkException ex = assertThrows(FrameworkException.class,
                () -> validator.validateType("fake.jpg", "image/jpeg", PNG_MAGIC));
        assertEquals(FileReason.FILE_TYPE_MISMATCH, ex.getReason());
        assertTrue(ex.getMessage().contains("image/png"));
        assertTrue(ex.getMessage().contains("jpg"));
    }

    @Test
    void validateType_allowsJpegForJpgExtension() {
        assertEquals("jpg", validator.validateType("a.jpg", "image/jpeg", JPEG_MAGIC));
    }

    @Test
    void validateType_allowsDmgWhenMagicLooksLikeCompressedArchive() {
        // Apple UDIF（bzip2 压缩）头常被 Tika 识别为 application/x-bzip2
        byte[] bz2Head = "BZh91AY&SY......".getBytes();
        assertEquals("dmg", validator.validateType("Installer.dmg", "application/octet-stream", bz2Head));
        byte[] gzHead = new byte[] {0x1f, (byte) 0x8b, 0x08, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};
        assertEquals("dmg", validator.validateType("App.dmg", "application/x-apple-diskimage", gzHead));
    }

    @Test
    void validateType_stillRejectsDmgWithImageMagic() {
        assertReason(FileReason.FILE_TYPE_MISMATCH,
                () -> validator.validateType("fake.dmg", "application/octet-stream", PNG_MAGIC));
    }

    @Test
    void validateType_allowsZipMagicForOoxmlExtension() {
        byte[] zipHead = new byte[] {'P', 'K', 0x03, 0x04, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};
        assertEquals("xlsx", validator.validateType("a.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", zipHead));
    }

    @Test
    void validateSize_rejectsOverMax() {
        properties.setMaxFileSize("1KB");
        assertReason(FileReason.FILE_TOO_LARGE, () -> validator.validateSize(2048));
        validator.validateSize(512);
    }

    private static void assertReason(FileReason expected, Runnable action) {
        FrameworkException ex = assertThrows(FrameworkException.class, action::run);
        assertEquals(expected, ex.getReason());
    }
}
