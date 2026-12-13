package com.lvpb.scorpio.framework.file.storage;

import com.lvpb.scorpio.framework.file.spi.ObjectStorage;
import com.lvpb.scorpio.framework.file.spi.ObjectStorageFactory;
import com.lvpb.scorpio.framework.file.store.StorageConfig;

/**
 * S3 存储工厂（仅 SDK 在场时注册）。
 *
 * @author lvpb
 */
public final class S3ObjectStorageFactory implements ObjectStorageFactory {

    @Override
    public String storageType() {
        return StorageConfig.TYPE_S3;
    }

    @Override
    public ObjectStorage create(StorageConfig config) {
        S3ObjectStorage storage = new S3ObjectStorage();
        storage.init(config);
        return storage;
    }
}
