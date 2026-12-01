package com.lvpb.scorpio.framework.file.store;

/**
 * 下载日志 Store SPI（31 号 Q9——append-only 直写，只记内容离站；B-5-3 削面：纯 SPI，实现归能力中心/业务）。
 *
 * @author lvpb
 */
public interface FileDownloadLogStore {

    /**
     * 追加下载记录（DOWNLOAD 语义/记名单命中——BROWSE 不进此）。
     *
     * @param log 日志行（id 生成回填）
     */
    void append(FileDownloadLog log);

    /**
     * 留存期物理清理（Q8 每天清）。
     *
     * @param before download_time 早于此删除
     * @param limit  批上限
     * @return 清理条数
     */
    int cleanExpired(java.time.LocalDateTime before, int limit);
}
