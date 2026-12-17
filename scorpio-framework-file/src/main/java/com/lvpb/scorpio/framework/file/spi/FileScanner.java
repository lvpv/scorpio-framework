package com.lvpb.scorpio.framework.file.spi;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * 文件扫描 SPI（病毒扫描，默认 no-op；生产接 ClamAV 业务注册 Bean）。
 *
 * <p><b>单趟流契约</b>：scan 消费流时摘要经内嵌回调同步累积（DigestInputStream）——
 * 2GB 文件读两遍=4GB IO 性能红线免。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface FileScanner {

    /**
     * 扫描（上传链第②步——infected 拒绝）。
     *
     * @param stream 内容流（经 DigestInputStream 包装——消费即摘要）
     * @param fileName 文件名（日志用）
     * @return 扫描结果
     */
    ScanResult scan(InputStream stream, String fileName);

    /**
     * 按路径扫描（默认把文件打开成流再交给 {@link #scan(InputStream, String)}）。
     *
     * @param path 已落盘的文件
     * @return 扫描结果；读失败为 {@link ScanResult#UNKNOWN}
     */
    default ScanResult scan(Path path) {
        if (Objects.isNull(path)) {
            return ScanResult.UNKNOWN;
        }
        String fileName = Objects.isNull(path.getFileName()) ? "file" : path.getFileName().toString();
        try (InputStream in = Files.newInputStream(path)) {
            return scan(in, fileName);
        } catch (IOException ex) {
            return ScanResult.UNKNOWN;
        }
    }

    /**
     * 扫描结果。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    enum ScanResult {

        /**
         * 干净（默认 no-op 返回值）
         */
        CLEAN,

        /**
         * 感染（拒绝上传 FILE_INFECTED）
         */
        INFECTED,

        /**
         * 无法判定（默认放行——扫描器缺席语义；强合规业务可自行加严）
         */
        UNKNOWN
    }
}
