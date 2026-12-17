package com.lvpb.scorpio.framework.file.store;

import java.util.Optional;

/**
 * Blob 台账 SPI（L1 零表；持久实现由平台 / IdP JDBC 提供）。
 *
 * @author lvpb
 * @since 2026-12-13
 */
public interface FileBlobStore {

    /**
     * 按内容唯一键查找（租户硬边界）。引用为 0、物理对象尚未回收的行也返回，避免再次插入撞唯一键。
     *
     * @param tenantId 租户
     * @param sha256   摘要
     * @param size     字节
     * @return Blob；未命中为空
     */
    Optional<FileBlob> findByDigest(Long tenantId, String sha256, long size);

    /**
     * 主键查。
     *
     * @param id Blob 主键
     * @return Blob
     */
    Optional<FileBlob> findBlobById(Long id);

    /**
     * 新建（refCount 由调用方给出，通常 1）。
     *
     * @param blob 行（id 可空，由实现回填）
     * @return 落库后
     */
    FileBlob insert(FileBlob blob);

    /**
     * 调整引用计数（逻辑删 -1，恢复 +1；不小于 0）。
     *
     * @param id    Blob 主键
     * @param delta 增量
     */
    void adjustRefCount(Long id, int delta);

    /**
     * 物理删除 Blob 行（引用已为 0 且宽限到期后）。
     *
     * @param id Blob 主键
     */
    void deleteById(Long id);

    /**
     * 引用 +1。
     *
     * @param id Blob 主键
     */
    default void incrementRef(Long id) {
        adjustRefCount(id, 1);
    }

    /**
     * 引用 -1（不小于 0）。
     *
     * @param id Blob 主键
     */
    default void decrementRef(Long id) {
        adjustRefCount(id, -1);
    }

    /**
     * 物理删除（与 {@link #deleteById} 同义）。
     *
     * @param id Blob 主键
     */
    default void delete(Long id) {
        deleteById(id);
    }
}
