package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.protection.annotation.Lock;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Service;

/**
 * 平台表单提交互斥：同 formId 串行写，防双开覆盖。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Service
public class PlatformFormSubmitService {

    /** 临界区并发峰值 */
    private final AtomicInteger inFlight = new AtomicInteger();

    /** 观测峰值 */
    private final AtomicInteger maxInFlight = new AtomicInteger();

    /**
     * @param formId 表单实例 ID
     * @return 回显
     */
    @Lock(key = "'form:' + #formId", waitTime = "2s")
    public String submit(String formId) {
        int now = inFlight.incrementAndGet();
        maxInFlight.accumulateAndGet(now, Math::max);
        try {
            try {
                Thread.sleep(50L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return "submitted:" + formId;
        } finally {
            inFlight.decrementAndGet();
        }
    }

    /**
     * @return 观测峰值
     */
    public int maxInFlight() {
        return maxInFlight.get();
    }
}
