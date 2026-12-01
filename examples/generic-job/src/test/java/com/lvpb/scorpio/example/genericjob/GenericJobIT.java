package com.lvpb.scorpio.example.genericjob;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.job.schedule.SchedulerManager;
import com.lvpb.scorpio.framework.job.store.JobConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 通用 job：Quartz JDBC + 内存台账，手动触发处理器。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
class GenericJobIT {

    @Autowired
    private SchedulerManager schedulerManager;

    @Autowired
    private MemoryJobConfigStore ledger;

    @Autowired
    private DemoPingJobHandler handler;

    /** triggerNow 执行注册处理器 */
    @Test
    void triggerNowRunsRegisteredHandler() throws Exception {
        JobConfig config = ledger.findById(1L).orElseThrow();
        schedulerManager.triggerNow(config, "tester", "generic-job");
        long deadline = System.currentTimeMillis() + 10_000;
        while (handler.runCount() < 1 && System.currentTimeMillis() < deadline) {
            Thread.sleep(100);
        }
        assertThat(handler.runCount()).isGreaterThanOrEqualTo(1);
    }
}
