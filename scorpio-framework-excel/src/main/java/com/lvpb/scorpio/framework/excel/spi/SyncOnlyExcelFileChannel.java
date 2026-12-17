package com.lvpb.scorpio.framework.excel.spi;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.excel.exception.ExcelReason;

import java.io.InputStream;
import java.time.Duration;

/**
 * 同步档缺省通道。写出走调用方的 OutputStream；任务产物动作拒绝。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public final class SyncOnlyExcelFileChannel implements ExcelFileChannel {

    @Override
    public InputStream readSource(String fileId) {
        throw unsupported();
    }

    /**
     * 返回发布Artifact。
     *
     * @param in 入
     * @param fileName 文件名称
     * @param contentType 内容类型
     * @return 文本
     */
    @Override
    public String publishArtifact(InputStream in, String fileName, String contentType) {
        throw unsupported();
    }

    /**
     * 生成产物的预签名地址。
     *
     * @param fileId 文件标识
     * @param ttl 存活时间
     * @return 文本
     */
    @Override
    public String presignArtifact(String fileId, Duration ttl) {
        throw unsupported();
    }

    /**
     * 删除Artifact。
     *
     * @param fileId 文件标识
     */
    @Override
    public void deleteArtifact(String fileId) {
        throw unsupported();
    }

    /**
     * 是否支持读写任务产物。
     *
     * @return 是否满足
     */
    @Override
    public boolean supportsTaskArtifacts() {
        return false;
    }

    private static FrameworkException unsupported() {
        return new FrameworkException(ExcelReason.EXCEL_FILE_CHANNEL_REQUIRED,
                "当前是同步占位通道，不能读写任务产物。请引入 scorpio-framework-file 且 "
                        + "scorpio.file.profile=library|ops，或注册 ExcelFileChannel");
    }
}
