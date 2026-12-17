package com.lvpb.scorpio.framework.file.store;

/**
 * 下载日志 Store SPI（append-only 直写，只记内容离站；由使用方实现）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface FileDownloadLogStore {

    /**
     * 追加下载记录（DOWNLOAD 语义/记名单命中——BROWSE 不进此）。
     *
     * @param log 日志行（id 生成回填）
     */
    void append(FileDownloadLog log);

    /**
     * 留存期物理清理（每天清）。
     *
     * @param before download_time 早于此删除
     * @param limit  批上限
     * @return 清理条数
     */
    int cleanExpired(java.time.LocalDateTime before, int limit);
}
