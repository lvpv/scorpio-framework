package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.job.schedule.SchedulerManager;
import com.lvpb.scorpio.framework.job.store.JobConfig;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台 job 探针：手动触发（台账内存桩）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/job")
public class PlatformJobController {

    private final SchedulerManager schedulerManager;
    private final MemoryJobConfigStore configStore;
    private final SlicePingJobHandler handler;

    public PlatformJobController(SchedulerManager schedulerManager,
                                 MemoryJobConfigStore configStore,
                                 SlicePingJobHandler handler) {
        this.schedulerManager = schedulerManager;
        this.configStore = configStore;
        this.handler = handler;
    }

    @GetMapping("/probe")
    public ActionResult<Map<String, Object>> probe() throws Exception {
        int before = handler.runCount();
        JobConfig config = configStore.findById(1L).orElseThrow();
        schedulerManager.triggerNow(config, "slice", "lowcode-slice");
        long deadline = System.currentTimeMillis() + 10_000;
        while (handler.runCount() <= before && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("before", before);
        body.put("after", handler.runCount());
        body.put("ok", handler.runCount() > before);
        return ActionResult.success(body);
    }
}
