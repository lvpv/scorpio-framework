package com.lvpb.scorpio.framework.file.storage;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import com.lvpb.scorpio.framework.file.spi.ObjectStorage;
import com.lvpb.scorpio.framework.file.spi.ObjectStorageFactory;
import com.lvpb.scorpio.framework.file.store.StorageConfig;
import java.util.List;

/**
 * 按 storageType 转给已注册工厂。新增类型只加工厂，不改文件服务。
 *
 * @author lvpb
 */
public final class DelegatingObjectStorageFactory implements ObjectStorageFactory {

    private final List<ObjectStorageFactory> delegates;

    /**
     * @param delegates 具体工厂（local / s3 / …）
     */
    public DelegatingObjectStorageFactory(List<ObjectStorageFactory> delegates) {
        this.delegates = List.copyOf(delegates);
    }

    @Override
    public String storageType() {
        return "*";
    }

    @Override
    public ObjectStorage create(StorageConfig config) {
        for (ObjectStorageFactory factory : delegates) {
            if (factory.storageType().equals(config.storageType())) {
                return factory.create(config);
            }
        }
        throw new FrameworkException(FileReason.FILE_STORAGE_CONFIG_REQUIRED);
    }
}
