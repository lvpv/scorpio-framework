package com.lvpb.scorpio.example.genericcache;

import com.lvpb.scorpio.framework.cache.annotation.ScorpioCacheConfig;
import com.lvpb.scorpio.framework.cache.annotation.ScorpioCacheable;
import com.lvpb.scorpio.framework.cache.identity.CacheScope;
import com.lvpb.scorpio.framework.cache.store.CacheMode;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Service;

/**
 * LOCAL + GLOBAL 注解样例（字典类全局缓存——身份隔离不依赖用户表）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Service
@ScorpioCacheConfig(name = "dictLabel", scope = CacheScope.GLOBAL, mode = CacheMode.LOCAL,
        localTtl = "5m", localMaxSize = 256)
public class DictLookupService {

    /** 回源计数（验证命中） */
    private final AtomicInteger loads = new AtomicInteger();

    /**
     * 按类型取标签（同参二次走缓存）。
     *
     * @param type 字典类型
     * @return 标签
     */
    @ScorpioCacheable(cacheName = "dictLabel", key = "#type")
    public String labelOf(String type) {
        loads.incrementAndGet();
        return "label:" + type;
    }

    /**
     * @return 回源次数
     */
    public int loadCount() {
        return loads.get();
    }
}
