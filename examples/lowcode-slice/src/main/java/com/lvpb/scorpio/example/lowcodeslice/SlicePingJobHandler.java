package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.job.spi.JobContext;
import com.lvpb.scorpio.framework.job.spi.JobHandler;
import com.lvpb.scorpio.framework.job.spi.JobHandlerAnnotation;
import com.lvpb.scorpio.framework.job.spi.JobResult;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

/**
 * 切片演示处理器。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
@JobHandlerAnnotation("slice.ping")
public class SlicePingJobHandler implements JobHandler {

    private final AtomicInteger runs = new AtomicInteger();

    @Override
    public String code() {
        return "slice.ping";
    }

    @Override
    public JobResult execute(JobContext context) {
        runs.incrementAndGet();
        return JobResult.ok("slice-pong");
    }

    public int runCount() {
        return runs.get();
    }
}
