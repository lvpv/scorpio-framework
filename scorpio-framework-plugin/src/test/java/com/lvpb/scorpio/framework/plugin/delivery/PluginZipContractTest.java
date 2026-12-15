package com.lvpb.scorpio.framework.plugin.delivery;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.config.ScorpioPluginProperties;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * ZIP 按段拒绝路径穿越，并拒绝 ZIP64 标记、加密条目和超限声明尺寸。
 */
class PluginZipContractTest {

    @Test
    void readsOrdinaryZip() throws Exception {
        ZipStructure structure = PluginZipReader.read(zip("META-INF/scorpio-plugin.json", "{\"id\":\"demo\"}"),
                new ScorpioPluginProperties.PackageLimits());
        assertThat(structure.entries()).extracting(ZipStructure.ZipEntry::name)
                .contains("META-INF/scorpio-plugin.json");
    }

    @Test
    void rejectsParentAndAbsolutePaths() {
        assertInvalid(zip("..", "x"));
        assertInvalid(zip("foo/..", "x"));
        assertInvalid(zip("foo/../secret.txt", "x"));
        assertInvalid(zip("/etc/passwd", "x"));
        assertInvalid(zip("C:/windows/system.ini", "x"));
    }

    @Test
    void rejectsNulBackslashAndReservedNamesBySegment() {
        assertThatThrownBy(() -> PackagePathRules.validate("foo\\bar"))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(PluginReason.PLUGIN_PACKAGE_INVALID);
        assertThatThrownBy(() -> PackagePathRules.validate("foo\0bar"))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(PluginReason.PLUGIN_PACKAGE_INVALID);
        assertThatThrownBy(() -> PackagePathRules.validate("CON"))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(PluginReason.PLUGIN_PACKAGE_INVALID);
    }

    @Test
    void rejectsZip64Marker() throws Exception {
        byte[] marked = withZip64TotalEntries(zip("readme.txt", "hello"));
        assertInvalid(marked);
    }

    @Test
    void rejectsEncryptedEntry() throws Exception {
        byte[] encrypted = withEncryptionFlag(zip("readme.txt", "hello"));
        assertInvalid(encrypted);
    }

    @Test
    void rejectsDeclaredSizeOverLimit() throws Exception {
        ScorpioPluginProperties.PackageLimits limits = new ScorpioPluginProperties.PackageLimits();
        limits.setMaxFileSize(8);
        byte[] bytes = zip("readme.txt", "0123456789abcdef");
        assertThatThrownBy(() -> PluginZipReader.read(bytes, limits))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(PluginReason.PLUGIN_PACKAGE_INVALID);
    }

    private static void assertInvalid(byte[] bytes) {
        assertThatThrownBy(() -> PluginZipReader.read(bytes, new ScorpioPluginProperties.PackageLimits()))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(PluginReason.PLUGIN_PACKAGE_INVALID);
    }

    private static byte[] zip(String name, String content) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write(content.getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static byte[] withZip64TotalEntries(byte[] zip) {
        byte[] copy = zip.clone();
        for (int i = copy.length - 22; i >= 0; i--) {
            if (copy[i] == 0x50 && copy[i + 1] == 0x4b && copy[i + 2] == 0x05 && copy[i + 3] == 0x06) {
                copy[i + 10] = (byte) 0xFF;
                copy[i + 11] = (byte) 0xFF;
                return copy;
            }
        }
        throw new IllegalStateException("EOCD not found");
    }

    private static byte[] withEncryptionFlag(byte[] zip) {
        byte[] copy = zip.clone();
        for (int i = 0; i < copy.length - 10; i++) {
            if (copy[i] == 0x50 && copy[i + 1] == 0x4b && copy[i + 2] == 0x01 && copy[i + 3] == 0x02) {
                copy[i + 8] = (byte) (copy[i + 8] | 0x01);
                return copy;
            }
        }
        throw new IllegalStateException("central directory not found");
    }
}
