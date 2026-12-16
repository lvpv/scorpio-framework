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

    @Override
    public String publishArtifact(InputStream in, String fileName, String contentType) {
        throw unsupported();
    }

    @Override
    public String presignArtifact(String fileId, Duration ttl) {
        throw unsupported();
    }

    @Override
    public void deleteArtifact(String fileId) {
        throw unsupported();
    }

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
