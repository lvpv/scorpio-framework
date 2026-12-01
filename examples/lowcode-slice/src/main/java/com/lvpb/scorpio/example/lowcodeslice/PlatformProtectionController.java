package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台防护探针：表单同 ID 互斥。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/protection")
public class PlatformProtectionController {

    /** 表单提交互斥 */
    private final PlatformFormSubmitService formSubmitService;

    /**
     * @param formSubmitService 表单互斥服务
     */
    public PlatformProtectionController(PlatformFormSubmitService formSubmitService) {
        this.formSubmitService = formSubmitService;
    }

    /**
     * 双线程同 formId 提交，断言临界区峰值 1。
     *
     * @param formId 表单 ID
     * @return 探针数据
     */
    @GetMapping("/probe")
    public ActionResult<Map<String, Object>> probe(
            @RequestParam(defaultValue = "F-1") String formId) throws Exception {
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
                    formSubmitService.submit(formId);
                    ok.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        }
        ready.await(3, TimeUnit.SECONDS);
        start.countDown();
        pool.shutdown();
        pool.awaitTermination(5, TimeUnit.SECONDS);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ok", ok.get());
        body.put("maxInFlight", formSubmitService.maxInFlight());
        body.put("serialized", formSubmitService.maxInFlight() == 1);
        return ActionResult.success(body);
    }
}
