package com.lvpb.scorpio.example.genericprotection;

import com.lvpb.scorpio.framework.protection.annotation.Lock;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Service;

/**
 * 业务互斥样例（同 orderId 串行）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Service
public class OrderMutexService {

    /** 临界区并发计数峰值观测 */
    private final AtomicInteger inFlight = new AtomicInteger();

    /** 观测到的最大并发 */
    private final AtomicInteger maxInFlight = new AtomicInteger();

    /**
     * 同单互斥处理。
     *
     * @param orderId 订单号
     * @return 回显
     */
    @Lock(key = "'order:' + #orderId", waitTime = "2s")
    public String process(String orderId) {
        int now = inFlight.incrementAndGet();
        maxInFlight.accumulateAndGet(now, Math::max);
        try {
            try {
                Thread.sleep(80L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return "ok:" + orderId;
        } finally {
            inFlight.decrementAndGet();
        }
    }

    /**
     * @return 观测到的最大临界区并发
     */
    public int maxInFlight() {
        return maxInFlight.get();
    }
}
