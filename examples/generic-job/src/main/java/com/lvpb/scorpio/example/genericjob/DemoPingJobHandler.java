package com.lvpb.scorpio.example.genericjob;

import com.lvpb.scorpio.framework.job.spi.JobContext;
import com.lvpb.scorpio.framework.job.spi.JobHandler;
import com.lvpb.scorpio.framework.job.spi.JobHandlerAnnotation;
import com.lvpb.scorpio.framework.job.spi.JobResult;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

/**
 * 演示处理器（手动触发计数）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
@JobHandlerAnnotation("demo.ping")
public class DemoPingJobHandler implements JobHandler {

    private final AtomicInteger runs = new AtomicInteger();

    @Override
    public String code() {
        return "demo.ping";
    }

    @Override
    public JobResult execute(JobContext context) {
        runs.incrementAndGet();
        return JobResult.ok("pong");
    }

    /**
     * @return 执行次数
     */
    public int runCount() {
        return runs.get();
    }
}
