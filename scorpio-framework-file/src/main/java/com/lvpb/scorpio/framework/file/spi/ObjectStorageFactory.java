package com.lvpb.scorpio.framework.file.spi;

import com.lvpb.scorpio.framework.file.store.StorageConfig;

/**
 * 一种 storageType 对应一个工厂。文件服务只按配置类型取工厂，不再写死 switch。
 *
 * <p>local / s3 由 {@code LocalObjectStorageFactory}、{@code S3ObjectStorageFactory} 注册，
 * {@code DelegatingObjectStorageFactory} 按 {@link #storageType()} 转发。</p>
 *
 * @author lvpb
 * @since 2026-12-13
 */
public interface ObjectStorageFactory {

    /**
     * 本工厂认领的存储类型（local / s3）。
     *
     * @return 类型键
     */
    String storageType();

    /**
     * 按配置创建并初始化存储。
     *
     * @param config 已解密配置
     * @return 存储实现
     */
    ObjectStorage create(StorageConfig config);
}
