package com.lvpb.scorpio.example.genericcache;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.cache.client.CacheClient;
import com.lvpb.scorpio.framework.cache.definition.CacheDefinition;
import com.lvpb.scorpio.framework.cache.identity.CacheScope;
import com.lvpb.scorpio.framework.cache.store.CacheMode;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 通用 cache：LOCAL 注解命中 + 门面 register/get。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
class GenericCacheIT {

    /** 注解样例服务 */
    @Autowired
    private DictLookupService dictLookupService;

    /** 编程门面 */
    @Autowired
    private CacheClient cacheClient;

    /** 注解通道：二次同参不回源 */
    @Test
    void annotationLocalCacheHitsOnSecondCall() {
        assertThat(dictLookupService.labelOf("order_status")).isEqualTo("label:order_status");
        int afterFirst = dictLookupService.loadCount();
        assertThat(dictLookupService.labelOf("order_status")).isEqualTo("label:order_status");
        assertThat(dictLookupService.loadCount()).isEqualTo(afterFirst);
    }

    /** 门面通道：LOCAL 注册后 get+loader 可命中 */
    @Test
    void facadeLocalRegisterAndGet() {
        cacheClient.register(CacheDefinition.builder()
                .name("facadeDemo")
                .scope(CacheScope.GLOBAL)
                .mode(CacheMode.LOCAL)
                .redisTtl(Duration.ofMinutes(5))
                .localTtl(Duration.ofMinutes(5))
                .localMaxSize(64)
                .cacheNull(false)
                .nullTtl(Duration.ofSeconds(30))
                .sync(true)
                .valueType(String.class)
                .build());
        AtomicInteger loads = new AtomicInteger();
        String first = cacheClient.get("facadeDemo", "k1", String.class, () -> {
            loads.incrementAndGet();
            return "v1";
        });
        String second = cacheClient.get("facadeDemo", "k1", String.class, () -> {
            loads.incrementAndGet();
            return "v2";
        });
        assertThat(first).isEqualTo("v1");
        assertThat(second).isEqualTo("v1");
        assertThat(loads.get()).isEqualTo(1);
    }
}
