package com.lvpb.scorpio.framework.file.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 本地路径穿越防线契约。
 *
 * @author lvpb
 * @since 2026-12-12
 */
class FilePathContractTest {

    @TempDir
    Path temp;

    @Test
    void resolveSecure_keepsPathUnderBase() {
        Path base = temp.toAbsolutePath().normalize();
        Path resolved = FilePathContract.resolveSecure(base, "local", "202612/uuid.png");
        assertTrue(resolved.startsWith(base));
        assertEquals(base.resolve("local").resolve("202612/uuid.png").normalize(), resolved);
    }

    @Test
    void resolveSecure_rejectsTraversal() {
        Path base = temp.toAbsolutePath().normalize();
        FrameworkException ex = assertThrows(FrameworkException.class,
                () -> FilePathContract.resolveSecure(base, "local", "../../etc/passwd"));
        assertEquals(FileReason.FILE_NAME_INVALID, ex.getReason());
    }

    @Test
    void resolveSecure_rejectsAbsoluteObjectKeyEscape() {
        Path base = temp.toAbsolutePath().normalize();
        Path outside = base.getRoot() == null ? Path.of("/tmp/escape") : base.getRoot().resolve("escape");
        FrameworkException ex = assertThrows(FrameworkException.class,
                () -> FilePathContract.resolveSecure(base, "b", outside.toString()));
        assertEquals(FileReason.FILE_NAME_INVALID, ex.getReason());
    }
}
