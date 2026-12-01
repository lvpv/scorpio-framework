package com.lvpb.scorpio.framework.excel.spi;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.excel.exception.ExcelReason;
import java.io.InputStream;
import java.time.Duration;

/**
 * 同步导入导出缺省通道（无 file 时：仅允许不落盘的同步字节流路径；任务/产物动作拒绝）。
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

    private static FrameworkException unsupported() {
        return new FrameworkException(ExcelReason.EXCEL_TASK_STORE_REQUIRED,
                "Excel 文件通道未就绪——同步字节导出可用；任务/产物请引入 scorpio-framework-file "
                        + "或注册 ExcelFileChannel");
    }
}
