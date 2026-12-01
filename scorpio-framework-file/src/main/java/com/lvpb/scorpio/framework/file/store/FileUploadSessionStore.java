package com.lvpb.scorpio.framework.file.store;

import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 分片上传会话 Store SPI（31 号 Q7——持久化修 forge 内存丢失；B-5-3 削面：纯 SPI，实现归能力中心/业务）。
 *
 * @author lvpb
 */
public interface FileUploadSessionStore {

    /**
     * 创建会话（initMultipart 后）。
     *
     * @param session 会话
     * @return 落库后（含 id）
     */
    FileUploadSession insert(FileUploadSession session);

    /**
     * 按 uploadId 查。
     *
     * @param uploadId 会话 ID
     * @return 会话
     */
    Optional<FileUploadSession> findByUploadId(String uploadId);

    /**
     * 记录分片到达（receivedParts 追加序号+lastActiveTime touch）。
     *
     * @param uploadId   会话 ID
     * @param partNumber 分片序号
     */
    void recordPart(String uploadId, int partNumber);

    /**
     * 置 PAUSED（Q7 显式暂停——快照状态+pausedTime）。
     */
    void markPaused(String uploadId);

    /**
     * 置 ACTIVE（Q7 恢复——30 分钟窗重置）。
     */
    void markResumed(String uploadId);

    /**
     * 终结会话（complete/abort 后——物理删行）。
     */
    void deleteByUploadId(String uploadId);

    /**
     * 回收候选（清理任务——Q7 分层：ACTIVE 超 activeTimeout / PAUSED 超 pausedRetention）。
     *
     * @param activeDeadline ACTIVE 判过期锚（lastActiveTime 早于此）
     * @param pausedDeadline PAUSED 判过期锚（pausedTime 早于此）
     * @param limit          批上限
     * @return 候选集
     */
    List<FileUploadSession> listRecyclable(LocalDateTime activeDeadline,
                                           LocalDateTime pausedDeadline, int limit);
}
