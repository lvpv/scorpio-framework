package com.lvpb.scorpio.framework.excel.spi;

import java.io.InputStream;

/**
 * Excel 任务读写文件的通道。
 *
 * <p>异步任务通过本接口读源文件、发布产物，不直接依赖 file 模块。
 * file 在场时由装配层桥接；缺席时任务启动失败，因为没有文件落点就不能导入或导出。</p>
 *
 * <p><b>窄面</b>：读源按 BROWSE 语义（在线预览用途）；产物发布即
 * 系统附件（返回文件 ID——展示/下载由消费方走 file 门面）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface ExcelFileChannel {

    /**
     * 读任务源文件（导入链入口——BROWSE 在线预览语义）。
     *
     * @param fileId 源文件 ID
     * @return 内容流（调用方负责关闭）
     */
    InputStream readSource(String fileId);

    /**
     * 发布产物（导出结果/错误报告——系统附件形态）。
     *
     * @param in          内容流（调用方负责关闭）
     * @param fileName    展示名（含扩展名）
     * @param contentType MIME 类型
     * @return 文件 ID
     */
    String publishArtifact(InputStream in, String fileName, String contentType);

    /**
     * 产物预签名（限时直连下载地址——任务面板展示用）。
     *
     * @param fileId 文件 ID
     * @param ttl    有效期
     * @return 预签名地址
     */
    String presignArtifact(String fileId, java.time.Duration ttl);

    /**
     * 产物删除（过期清理——三段式第三段入口）。
     *
     * @param fileId 文件 ID
     */
    void deleteArtifact(String fileId);

    /**
     * 能否承接 task 档的源文件与产物。同步占位通道返回 false。
     *
     * @return true 可读写任务文件
     */
    default boolean supportsTaskArtifacts() {
        return true;
    }
}
