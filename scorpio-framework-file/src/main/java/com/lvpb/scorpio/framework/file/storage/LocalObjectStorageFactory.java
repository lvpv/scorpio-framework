package com.lvpb.scorpio.framework.file.storage;

import com.lvpb.scorpio.framework.file.spi.ObjectStorage;
import com.lvpb.scorpio.framework.file.spi.ObjectStorageFactory;
import com.lvpb.scorpio.framework.file.store.StorageConfig;

/**
 * local 存储工厂。
 *
 * @author lvpb
 * @since 2026-12-13
 */
public final class LocalObjectStorageFactory implements ObjectStorageFactory {

    @Override
    public String storageType() {
        return StorageConfig.TYPE_LOCAL;
    }

    /**
     * 返回创建。
     *
     * @param config 配置
     * @return 结果
     */
    @Override
    public ObjectStorage create(StorageConfig config) {
        LocalObjectStorage storage = new LocalObjectStorage();
        storage.init(config);
        return storage;
    }
}
