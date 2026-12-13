package com.lvpb.scorpio.framework.job;

import com.lvpb.scorpio.framework.job.config.JobProfile;
import com.lvpb.scorpio.framework.job.config.JobQuartzProfileAlignConfiguration;
import com.lvpb.scorpio.framework.job.config.ScorpioJobAutoConfiguration;
import com.lvpb.scorpio.framework.job.config.ScorpioJobProperties;
import com.lvpb.scorpio.framework.job.schedule.JobScheduleService;
import com.lvpb.scorpio.framework.job.spi.JobHandler;
import com.lvpb.scorpio.framework.job.spi.JobResult;
import com.lvpb.scorpio.framework.job.store.JobConfig;
import com.lvpb.scorpio.framework.job.store.JobConfigStore;
import com.lvpb.scorpio.framework.job.store.JobLogRecord;
import com.lvpb.scorpio.framework.job.store.JobLogStore;
import com.lvpb.scorpio.framework.job.store.memory.InMemoryJobConfigStore;
import org.junit.jupiter.api.Test;
import org.quartz.Scheduler;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.quartz.autoconfigure.QuartzAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * memory 档：无库无 Redis 可装配；registry 构造即用；短 API 可触发。
 */
class JobMemoryProfileContractTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    JobQuartzProfileAlignConfiguration.class,
                    QuartzAutoConfiguration.class,
                    ScorpioJobAutoConfiguration.class))
            .withUserConfiguration(PingHandlerConfig.class)
            .withPropertyValues(
                    "scorpio.job.enabled=true",
                    "scorpio.job.profile=memory",
                    "spring.quartz.job-store-type=memory",
                    "spring.quartz.auto-startup=true");

    @Test
    void memoryProfileStartsWithoutDataSource() {
        runner.run(ctx -> {
            assertThat(ctx).hasNotFailed();
            assertThat(ctx.getBean(ScorpioJobProperties.class).resolvedProfile()).isEqualTo(JobProfile.MEMORY);
            assertThat(ctx.getBean(JobConfigStore.class)).isInstanceOf(InMemoryJobConfigStore.class);
            assertThat(ctx.getBean(Scheduler.class)).isNotNull();
            assertThat(ctx.getBean(JobScheduleService.class).handlerCodes())
                    .contains("ping", "demoReportHandler");
        });
    }

    @Test
    void jdbcWithoutDataSourceFails() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        JobQuartzProfileAlignConfiguration.class,
                        QuartzAutoConfiguration.class,
                        ScorpioJobAutoConfiguration.class))
                .withPropertyValues(
                        "scorpio.job.enabled=true",
                        "scorpio.job.profile=jdbc")
                .run(ctx -> assertThat(ctx).hasFailed());
    }

    @Test
    void profileConflictWhenMemoryMeetsJdbcQuartz() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(JobQuartzProfileAlignConfiguration.class))
                .withPropertyValues(
                        "scorpio.job.enabled=true",
                        "scorpio.job.profile=memory",
                        "spring.quartz.job-store-type=jdbc")
                .run(ctx -> assertThat(ctx).hasFailed());
    }

    @Test
    void registerAndTriggerNowWritesLog() {
        runner.run(ctx -> {
            JobScheduleService jobs = ctx.getBean(JobScheduleService.class);
            JobConfig stored = jobs.create(new JobConfig(
                    null, 1L, "ping-once", "lab", "demo", "ping",
                    JobConfig.SCHEDULE_CRON, "0/10 * * * * ?", null, "Asia/Shanghai",
                    "{}", 1, JobConfig.CONCURRENT_ALLOW, JobConfig.MISFIRE_DO_NOTHING,
                    false, 0, null, null, null, null, LocalDateTime.now(), LocalDateTime.now()));
            jobs.triggerNow(stored.id(), "tester", null);
            JobLogStore logs = ctx.getBean(JobLogStore.class);
            waitUntil(() -> !logs.listRecent(stored.id(), 10).isEmpty(), 8000);
            JobLogRecord row = logs.listRecent(stored.id(), 10).getFirst();
            assertThat(row.status()).isIn(JobLogRecord.STATUS_SUCCESS, JobLogRecord.STATUS_RUNNING,
                    JobLogRecord.STATUS_ACCEPTED);
            assertThat(row.triggerType()).isEqualTo(JobLogRecord.TRIGGER_MANUAL);
        });
    }

    @Test
    void retryWithoutIdempotentRejected() {
        runner.run(ctx -> {
            JobScheduleService jobs = ctx.getBean(JobScheduleService.class);
            assertThatThrownBy(() -> jobs.create(new JobConfig(
                    null, 1L, "bad-retry", "lab", null, "ping",
                    JobConfig.SCHEDULE_CRON, "0/10 * * * * ?", null, "Asia/Shanghai",
                    null, 1, JobConfig.CONCURRENT_ALLOW, JobConfig.MISFIRE_DO_NOTHING,
                    false, 3, null, null, null, null, LocalDateTime.now(), LocalDateTime.now())))
                    .hasMessageContaining("幂等");
        });
    }

    @Test
    void hangingRecoveryMarksTimeout() {
        runner.run(ctx -> {
            JobLogStore logs = ctx.getBean(JobLogStore.class);
            JobLogRecord hanging = logs.append(new JobLogRecord(
                    null, 1L, 99L, "hang", "lab", "ping", null,
                    JobLogRecord.TRIGGER_SCHEDULED, null, null, null, "f1",
                    LocalDateTime.now().minusHours(1), LocalDateTime.now().minusHours(1),
                    null, null, JobLogRecord.STATUS_RUNNING, null, null, 0, "t",
                    LocalDateTime.now().minusHours(1)));
            int n = ctx.getBean(JobScheduleService.class).recoverHanging();
            assertThat(n).isGreaterThanOrEqualTo(1);
            assertThat(logs.findById(hanging.id()).orElseThrow().status())
                    .isEqualTo(JobLogRecord.STATUS_TIMEOUT);
        });
    }

    @Test
    void disabledJobIsPausedNotDeleted() {
        runner.run(ctx -> {
            JobScheduleService jobs = ctx.getBean(JobScheduleService.class);
            JobConfig stored = jobs.create(new JobConfig(
                    null, 1L, "paused-job", "lab", null, "ping",
                    JobConfig.SCHEDULE_CRON, "0 0 0 1 1 ? 2099", null, "Asia/Shanghai",
                    null, 0, JobConfig.CONCURRENT_ALLOW, JobConfig.MISFIRE_DO_NOTHING,
                    false, 0, null, null, null, null, LocalDateTime.now(), LocalDateTime.now()));
            ctx.getBean(com.lvpb.scorpio.framework.job.execute.JobReconciliationService.class).reconcile();
            assertThat(jobs.list()).extracting(JobConfig::jobName).contains("paused-job");
            assertThat(ctx.getBean(Scheduler.class).checkExists(
                    org.quartz.JobKey.jobKey("paused-job", "t1:lab"))).isTrue();
            assertThat(stored.status()).isZero();
        });
    }

    private static void waitUntil(java.util.function.BooleanSupplier cond, long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (cond.getAsBoolean()) {
                return;
            }
            Thread.sleep(50);
        }
    }

    @Configuration
    static class PingHandlerConfig {
        @Bean
        DemoReportHandler demoReportHandler() {
            return new DemoReportHandler();
        }

        @Bean
        JobHandler pingHandler() {
            AtomicInteger n = new AtomicInteger();
            return new JobHandler() {
                @Override
                public String code() {
                    return "ping";
                }

                @Override
                public JobResult execute(com.lvpb.scorpio.framework.job.spi.JobContext context) {
                    n.incrementAndGet();
                    return JobResult.ok("ping-" + n.get());
                }
            };
        }
    }

    static class DemoReportHandler implements JobHandler {
        @Override
        public JobResult execute(com.lvpb.scorpio.framework.job.spi.JobContext context) {
            return JobResult.ok();
        }
    }
}
