package com.lvpb.scorpio.framework.file.storage;

import com.lvpb.scorpio.framework.file.spi.ObjectStorage;
import com.lvpb.scorpio.framework.file.spi.ObjectStorageFactory;
import com.lvpb.scorpio.framework.file.store.StorageConfig;

/**
 * local 存储工厂。
 *
 * @author lvpb
 */
public final class LocalObjectStorageFactory implements ObjectStorageFactory {

    @Override
    public String storageType() {
        return StorageConfig.TYPE_LOCAL;
    }

    @Override
    public ObjectStorage create(StorageConfig config) {
        LocalObjectStorage storage = new LocalObjectStorage();
        storage.init(config);
        return storage;
    }
}
