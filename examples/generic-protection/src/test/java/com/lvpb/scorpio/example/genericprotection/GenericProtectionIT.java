package com.lvpb.scorpio.example.genericprotection;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 通用 protection：同 key @Lock 串行（maxInFlight=1）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
class GenericProtectionIT {

    /** 互斥服务 */
    @Autowired
    private OrderMutexService orderMutexService;

    /** 两线程同单互斥，临界区峰值应为 1 */
    @Test
    void lockSerializesSameOrderId() throws Exception {
        int threads = 2;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger ok = new AtomicInteger();
        for (int i = 0; i < threads; i++) {
            pool.submit(() -> {
                ready.countDown();
                try {
                    start.await(3, TimeUnit.SECONDS);
                    assertThat(orderMutexService.process("O-100")).startsWith("ok:");
                    ok.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        }
        assertThat(ready.await(3, TimeUnit.SECONDS)).isTrue();
        start.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
        assertThat(ok.get()).isEqualTo(threads);
        assertThat(orderMutexService.maxInFlight()).isEqualTo(1);
    }
}
