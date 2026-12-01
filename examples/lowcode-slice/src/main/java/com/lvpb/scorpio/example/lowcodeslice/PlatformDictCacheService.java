package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.cache.annotation.ScorpioCacheConfig;
import com.lvpb.scorpio.framework.cache.annotation.ScorpioCacheable;
import com.lvpb.scorpio.framework.cache.identity.CacheScope;
import com.lvpb.scorpio.framework.cache.store.CacheMode;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Service;

/**
 * 平台字典缓存样例：GLOBAL 身份隔离，不依赖平台用户表。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Service
@ScorpioCacheConfig(name = "platformDict", scope = CacheScope.GLOBAL, mode = CacheMode.LOCAL,
        localTtl = "5m", localMaxSize = 256)
public class PlatformDictCacheService {

    /** 回源计数 */
    private final AtomicInteger loads = new AtomicInteger();

    /**
     * @param type 字典类型
     * @return 展示标签
     */
    @ScorpioCacheable(cacheName = "platformDict", key = "#type")
    public String labelOf(String type) {
        loads.incrementAndGet();
        return "platform:" + type;
    }

    /**
     * @return 回源次数
     */
    public int loadCount() {
        return loads.get();
    }
}
