package com.lvpb.scorpio.framework.plugin.delivery;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;

import java.util.List;

/**
 * ZIP 结构（解析产物：条目清单与描述文件字节）。
 *
 * <p>条目记录中央目录的六要素（名称/压缩方法/CRC/压缩尺寸/原尺寸/
 * 本地头偏移）——内容提取（{@link #extract}）按本地头定位并做
 * <b>CRC 逐文件对账+长度对账</b>（内容防线——解压结果与目录声明
 * 逐字节验证）。</p>
 *
 * @param entries 条目清单
 * @author lvpb
 * @since 2026-12-02
 */
public record ZipStructure(List<ZipEntry> entries) {

    /**
     * 按名称查找条目。
     *
     * @param name 条目名
     * @return 条目（null=不存在）
     */
    public ZipEntry find(String name) {
        return entries.stream().filter(e -> e.name().equals(name)).findFirst().orElse(null);
    }

    /**
     * 提取条目内容（本地头定位+偏移跳过+长度读取+CRC 对账——内容防线）。
     *
     * <p><b>支持方法</b>：0（STORED——明文直读）与 8（DEFLATED
     * {@link java.util.zip.Inflater} 解压，解压后做 CRC+长度对账）。
     * 其他方法拒（LZMA/PPMD 等 ZIP 高压缩面不在插件包合理形态内）。</p>
     *
     * @param bytes  包字节（整体——本地头偏移的参照系）
     * @param entry  条目
     * @return 内容字节
     * @return 内容字节。CRC 在这里对账。
     */
    public byte[] extract(byte[] bytes, ZipEntry entry) {
        try {
            return extractUnchecked(bytes, entry);
        } catch (FrameworkException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new FrameworkException(PluginReason.PLUGIN_PACKAGE_INVALID,
                    "条目读取失败: " + entry.name(), ex);
        }
    }

    private byte[] extractUnchecked(byte[] bytes, ZipEntry entry) {
        int offset = entry.localHeaderOffset();
        java.nio.ByteBuffer buffer = java.nio.ByteBuffer.wrap(bytes);
        buffer.position(offset);
        if (u32(buffer) != 0x04034b50) {
            throw packageInvalid("本地文件头签名不符: " + entry.name());
        }
        u16(buffer); u16(buffer); u16(buffer); u16(buffer); u16(buffer); // 版本/标志/方法/时间/日期
        u32(buffer);                                            // CRC（本地头可空——以中央目录为准）
        u32(buffer); u32(buffer);                              // 压缩尺寸/原尺寸（同上）
        int nameLength = u16(buffer);
        int extraLength = u16(buffer);
        buffer.position(offset + 30 + nameLength + extraLength);
        byte[] result;
        if (entry.method() == 0) {
            // STORED：明文直读
            result = new byte[(int) entry.size()];
            buffer.get(result);
        } else if (entry.method() == 8) {
            // DEFLATED：Inflater 解压
            byte[] compressed = new byte[(int) entry.compressedSize()];
            buffer.get(compressed);
            java.util.zip.Inflater inflater = new java.util.zip.Inflater(true);
            inflater.setInput(compressed);
            result = new byte[(int) entry.size()];
            try {
                int inflated = inflater.inflate(result);
                if (inflated != entry.size() || !inflater.finished()) {
                    throw packageInvalid("解压长度不符: " + entry.name());
                }
            } catch (java.util.zip.DataFormatException e) {
                throw packageInvalid("DEFLATE 数据非法: " + entry.name(), e);
            } finally {
                inflater.end();
            }
        } else {
            throw packageInvalid("压缩方法不受支持 (" + entry.method() + "): " + entry.name());
        }
        // 内容防线：长度+CRC 逐文件对账
        if (result.length != entry.size()) {
            throw packageInvalid("长度对账失败: " + entry.name());
        }
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(result);
        if (crc.getValue() != entry.crc()) {
            throw packageInvalid("CRC 对账失败: " + entry.name());
        }
        return result;
    }

    /**
     * ZIP 条目（中央目录六要素）。
     *
     * @param name             条目名（含路径）
     * @param method           压缩方法（0=STORED/8=DEFLATED）
     * @param crc              CRC32
     * @param compressedSize   压缩尺寸
     * @param size             原尺寸
     * @param directory        是否目录
     * @param localHeaderOffset 本地文件头偏移
     */
    public record ZipEntry(String name, int method, long crc, long compressedSize,
                          long size, boolean directory, int localHeaderOffset) {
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
        return (buffer.get() & 0xFF) | ((buffer.get() & 0xFF) << 8)
                | ((buffer.get() & 0xFF) << 16) | ((buffer.get() & 0xFF) << 24);
    }

    private static FrameworkException packageInvalid(String message) {
        return new FrameworkException(PluginReason.PLUGIN_PACKAGE_INVALID, message);
    }

    private static FrameworkException packageInvalid(String message, Throwable cause) {
        return new FrameworkException(PluginReason.PLUGIN_PACKAGE_INVALID, message, cause);
    }
}
