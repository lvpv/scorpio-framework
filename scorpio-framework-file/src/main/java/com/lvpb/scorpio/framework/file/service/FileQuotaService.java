package com.lvpb.scorpio.framework.file.service;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.file.config.ScorpioFileProperties;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import com.lvpb.scorpio.framework.file.store.FileMetadata;
import com.lvpb.scorpio.framework.file.store.FileUsageStore;
import org.jspecify.annotations.Nullable;
import org.springframework.util.unit.DataSize;

/**
 * 配额服务（31 号 Q8——simple-mode 跳过；单文件上限恒有效）。
 *
 * <p>并发微超限接受（治理线非硬墙——偏差=并发数×单文件，上传链⑦同步收敛；
 * 分布式预扣 backlog）。</p>
 *
 * @author lvpb
 */
public class FileQuotaService {

    private final FileUsageStore usageStore;
    private final ScorpioFileProperties properties;

    /**
     * 构造注入。
     *
     * @param usageStore 占用 Store
     * @param properties 配置面
     */
    public FileQuotaService(@Nullable FileUsageStore usageStore, ScorpioFileProperties properties) {
        this.usageStore = usageStore;
        this.properties = properties;
    }

    /**
     * 配额校验（上传链①——simple-mode 直接返回）。
     *
     * @param tenantId 租户
     * @param incomingBytes 本次上传字节数
     */
    public void checkQuota(Long tenantId, long incomingBytes) {
        if (properties.isSimpleMode()) {
            return;
        }
        long quota = resolveQuota(tenantId);
        if (quota <= 0) {
            return;  // 无配额=不限
        }
        long used = usageStore.find(tenantId, FileMetadata.OWNER_TENANT, 0L)
                .map(usage -> usage.usedBytes())
                .orElse(0L);
        if (used + incomingBytes > quota) {
            throw new FrameworkException(FileReason.FILE_QUOTA_EXCEEDED);
        }
    }

    /**
     * 解析生效配额（Q8 层级：租户级 Store 行 > 全局缺省）。
     */
    private long resolveQuota(Long tenantId) {
        return usageStore.tenantQuota(tenantId)
                .map(this::parseSize)
                .filter(bytes -> bytes > 0)
                .orElseGet(() -> parseSize(properties.getMaxTenantBytes()));
    }

    private long parseSize(String text) {
        try {
            return ObjectUtil.isNull(text) ? 0 : DataSize.parse(text).toBytes();
        } catch (Exception e) {
            return 0;
        }
    }
}
