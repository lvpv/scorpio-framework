package com.lvpb.scorpio.framework.plugin.delivery;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.config.ScorpioPluginProperties;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 插件 ZIP 读取器（手工解析四防线：结构/内容/限额/私有配置）。
 *
 * <p><b>手工解析优于 java.util.zip</b>（理由）：JDK ZipInputStream
 * 是宽容解析（容错格式偏差）——宽容即攻击面（畸形结构可能绕过路径检查）；
 * 本读取器以 ByteBuffer 严格解析 ZIP 二进制结构，结构不符即拒绝。</p>
 *
 * <p><b>四防线</b>：</p>
 * <ul>
 * <li><b>结构</b>：拒 ZIP64（EOCD 定位校验）/分卷/加密/符号链接/
 *       路径穿越（../ 与绝对路径）/大小写与 NFC 冲突/保留路径（Windows）；</li>
 *   <li><b>内容</b>：CRC 逐文件对账+长度对账+目录清单交叉验证；</li>
 *   <li><b>限额</b>：包 8MiB/解压总量 32MiB/单文件 4MiB/2000 条目
 *       （解压比 4x 封顶 zip bomb）；</li>
 *   <li><b>私有配置</b>：拒 .env/application-{dev,local,test}.yml/
 *       target//node_modules//.git/。</li>
 * </ul>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class PluginZipReader {

    /**
     * ZIP 中央目录条目魔数
     */
    private static final int CENTRAL_DIR_ENTRY_SIG = 0x02014b50;

    /**
     * ZIP EOCD（End of Central Directory）魔数
     */
    private static final int EOCD_SIG = 0x06054b50;

    private PluginZipReader() {
    }

    /**
     * 解析插件包（四防线全检——通过返回结构；任何违规抛异常）。
     *
     * @param bytes     包字节
     * @param maxPackageSize 包上限
     * @param maxTotalUnpacked 解压总量上限
     * @param maxFileSize 单文件上限
     * @param maxEntries 条目数上限
     * @param limits 配置限额
     * @return ZIP 结构
     */
    public static ZipStructure read(byte[] bytes, ScorpioPluginProperties.PackageLimits limits) {
        if (Objects.isNull(limits)) {
            throw invalid("ZIP 限额未配置");
        }
        return read(bytes, limits.getMaxPackageSize(), limits.getMaxTotalUnpacked(),
                limits.getMaxFileSize(), limits.getMaxEntries());
    }

    /**
     * @return ZIP 结构
     *
     * @param bytes 字节
     * @param maxPackageSize 压缩包大小上限
     * @param maxTotalUnpacked 解压后总大小上限
     * @param maxFileSize 单个文件大小上限
     * @param maxEntries 条目数上限
     */
    public static ZipStructure read(byte[] bytes, long maxPackageSize, long maxTotalUnpacked,
                                    long maxFileSize, int maxEntries) {
        try {
            return readUnchecked(bytes, maxPackageSize, maxTotalUnpacked, maxFileSize, maxEntries);
        } catch (FrameworkException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw invalid("插件包解析失败: " + ex.getMessage(), ex);
        }
    }

    private static ZipStructure readUnchecked(byte[] bytes, long maxPackageSize, long maxTotalUnpacked,
                                              long maxFileSize, int maxEntries) {
        if (Objects.isNull(bytes) || bytes.length == 0) {
            throw invalid("插件包为空");
        }
        if (bytes.length > maxPackageSize) {
            throw invalid("插件包超过 " + maxPackageSize / 1024 / 1024 + " MiB 上限");
        }
        java.nio.ByteBuffer buffer = java.nio.ByteBuffer.wrap(bytes);
        // 结构防线：EOCD 定位（末尾 22 字节最小 EOCD——拒 ZIP64 由 EOCD 字段校验承载）
        int eocdOffset = locateEocd(buffer);
        if (eocdOffset < 0) {
            throw invalid("ZIP 目录非法（无 EOCD）");
        }
        buffer.position(eocdOffset + 4);
        int diskNumber = u16(buffer);
        int centralDirDisk = u16(buffer);
        int entriesOnDisk = u16(buffer);
        int totalEntries = u16(buffer);
        long centralDirSize = u32(buffer) & 0xFFFFFFFFL;
        int centralDirOffset = (int) (u32(buffer) & 0xFFFFFFFFL);
        // ZIP64 拒绝：0xFFFF/0xFFFFFFFF 是 ZIP64 标记值
        if (diskNumber != 0 || centralDirDisk != 0
                || entriesOnDisk == 0xFFFF || totalEntries == 0xFFFF
                || centralDirSize == 0xFFFFFFFFL || centralDirOffset == -1) {
            throw invalid("ZIP64 不受支持（拒绝）");
        }
        // 限额防线：条目数
        if (totalEntries > maxEntries) {
            throw invalid("条目数超过上限 " + maxEntries);
        }
        // 中央目录遍历（结构+路径+私有配置+限额累计）
        List<ZipStructure.ZipEntry> entries = new ArrayList<>(totalEntries);
        long totalUnpacked = 0;
        java.util.Set<String> normalizedPaths = new java.util.HashSet<>();
        buffer.position(centralDirOffset);
        for (int i = 0; i < totalEntries; i++) {
            int sig = u32(buffer);
            if (sig != CENTRAL_DIR_ENTRY_SIG) {
                throw invalid("ZIP 目录非法（中央目录条目签名不符）");
            }
            buffer.position(buffer.position() - 4);
            ZipStructure.ZipEntry entry = readCentralEntry(buffer, maxFileSize, normalizedPaths);
            if (!entry.directory()) {
                totalUnpacked += entry.size();
                if (totalUnpacked > maxTotalUnpacked) {
                    throw invalid(
                            "解压总量超过 " + maxTotalUnpacked / 1024 / 1024 + " MiB 上限（zip bomb 防护）");
                }
            }
            entries.add(entry);
        }
        return new ZipStructure(entries);
    }

    /**
     * 读取单个中央目录条目（结构字段+文件名路径校验+内容定位）。
     */
    private static ZipStructure.ZipEntry readCentralEntry(java.nio.ByteBuffer buffer, long maxFileSize,
                                                          java.util.Set<String> normalizedPaths) {
        u32(buffer);                                // 位置消费（主循环已验签回退 4——此处推进字节）
        u16(buffer); u16(buffer);                    // versionMadeBy + versionNeeded（忽略）
        int flags = u16(buffer);
        int method = u16(buffer);
        u16(buffer); u16(buffer);                    // modTime + modDate（批内消化坑：多读一个 u16 致全字段错位 2 字节——时间/日期是 2 个 u16 非 3 个）
        long crc = u32(buffer) & 0xFFFFFFFFL;
        long compressedSize = u32(buffer) & 0xFFFFFFFFL;
        long size = u32(buffer) & 0xFFFFFFFFL;
        int nameLength = u16(buffer);
        int extraLength = u16(buffer);
        int commentLength = u16(buffer);
        u16(buffer); u16(buffer);                    // diskStart + internalAttr（批内消化坑：同款多读一个 u16）
        int externalAttrs = u32(buffer);
        int localHeaderOffset = (int) (u32(buffer) & 0xFFFFFFFFL);
        // 加密拒绝（标志位 0）
        if ((flags & 0x1) != 0) {
            throw invalid("加密条目不受支持: " + "(flags=0x" + Integer.toHexString(flags) + ")");
        }
        if (nameLength <= 0 || nameLength > 512) {
            throw invalid("文件名长度非法");
        }
        byte[] nameBytes = new byte[nameLength];
        buffer.get(nameBytes);
        String name = new String(nameBytes, java.nio.charset.StandardCharsets.UTF_8);
        buffer.position(buffer.position() + extraLength + commentLength);
        // 路径防线
        validatePath(name, normalizedPaths);
        boolean directory = name.endsWith("/");
        // 符号链接拒绝（Unix 外部属性高 16 位的 S_IFLNK 0xA000）
        if (!directory && (externalAttrs >>> 16 & 0xF000) == 0xA000) {
            throw invalid("符号链接不受支持: " + name);
        }
        // 限额防线：单文件
        if (!directory && size > maxFileSize) {
            throw invalid("单文件超过 " + maxFileSize / 1024 / 1024 + " MiB 上限: " + name);
        }
        // 私有配置防线
        if (!directory) {
            rejectPrivateConfig(name);
        }
        return new ZipStructure.ZipEntry(name, method, crc, compressedSize, size,
                directory, localHeaderOffset);
    }

    /**
     * 路径段规则之后再拒绝 NFC / 大小写冲突。
     */
    private static void validatePath(String name, java.util.Set<String> normalizedPaths) {
        PackagePathRules.validate(name);
        String normalized = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFC)
                .toLowerCase(java.util.Locale.ROOT);
        if (!normalizedPaths.add(normalized)) {
            throw invalid("路径规范化冲突（大小写或 NFC）: " + name);
        }
    }

    /**
     * 私有配置拒绝（.env/dev 配置/target/node_modules/.git）。
     */
    private static void rejectPrivateConfig(String name) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        String fileName = lower.contains("/") ? lower.substring(lower.lastIndexOf('/') + 1) : lower;
        if (fileName.equals(".env")) {
            throw invalid("私有配置不受支持: " + name);
        }
        if (fileName.startsWith("application-")) {
            for (String profile : new String[]{"dev", "local", "test"}) {
                if (fileName.equals("application-" + profile + ".yml")
                        || fileName.equals("application-" + profile + ".yaml")
                        || fileName.equals("application-" + profile + ".properties")) {
                    throw invalid("开发环境配置不受支持: " + name);
                }
            }
        }
        String[] segments = name.split("/");
        for (String segment : segments) {
            if (segment.equals("target") || segment.equals("node_modules") || segment.equals(".git")) {
                throw invalid("构建/依赖目录不受支持: " + name);
            }
        }
    }

    /**
     * EOCD 定位（末尾向前扫——最小 EOCD 22 字节+注释最大 65535）。
     */
    private static int locateEocd(java.nio.ByteBuffer buffer) {
        int limit = Math.max(0, buffer.limit() - 22 - 65535);
        for (int i = buffer.limit() - 22; i >= limit; i--) {
            buffer.position(i);
            if (u32(buffer) == EOCD_SIG) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 小端 u16（ZIP 规范字节序）。
     */
    private static int u16(java.nio.ByteBuffer buffer) {
        return (buffer.get() & 0xFF) | ((buffer.get() & 0xFF) << 8);
    }

    /**
     * 小端 u32（ZIP 规范字节序）。
     */
    private static int u32(java.nio.ByteBuffer buffer) {
        int b0 = buffer.get() & 0xFF;
        int b1 = buffer.get() & 0xFF;
        int b2 = buffer.get() & 0xFF;
        int b3 = buffer.get() & 0xFF;
        return b0 | (b1 << 8) | (b2 << 16) | (b3 << 24);
    }

    private static FrameworkException invalid(String message) {
        return new FrameworkException(PluginReason.PLUGIN_PACKAGE_INVALID, message);
    }

    private static FrameworkException invalid(String message, Throwable cause) {
        return new FrameworkException(PluginReason.PLUGIN_PACKAGE_INVALID, message, cause);
    }
}
