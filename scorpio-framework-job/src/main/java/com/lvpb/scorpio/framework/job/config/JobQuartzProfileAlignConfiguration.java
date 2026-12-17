package com.lvpb.scorpio.framework.job.config;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.job.constant.JobConstants;
import com.lvpb.scorpio.framework.job.exception.JobReason;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.quartz.autoconfigure.JobStoreType;
import org.springframework.boot.quartz.autoconfigure.QuartzAutoConfiguration;
import org.springframework.boot.quartz.autoconfigure.QuartzProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.env.Environment;

/**
 * 在官方 QuartzAutoConfiguration 之前对齐 job-store-type；禁止盖掉已绑定的官方键。
 *
 * @author lvpb
 * @since 2026-12-14
 */
@AutoConfiguration(before = QuartzAutoConfiguration.class)
@ConditionalOnClass(name = "org.quartz.Scheduler")
@ConditionalOnProperty(prefix = JobConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties({ScorpioJobProperties.class, QuartzProperties.class})
public class JobQuartzProfileAlignConfiguration {

    /**
     * @param job    scorpio.job
     * @param quartz spring.quartz
     * @param env    是否已绑定 job-store-type
     */
    public JobQuartzProfileAlignConfiguration(ScorpioJobProperties job, QuartzProperties quartz, Environment env) {
        JobProfile profile = job.resolvedProfile();
        boolean storeTypeBound = env.containsProperty("spring.quartz.job-store-type");
        if (profile == JobProfile.JDBC) {
            if (storeTypeBound && quartz.getJobStoreType() != JobStoreType.JDBC) {
                throw new FrameworkException(JobReason.JOB_PROFILE_CONFLICT);
            }
            if (!storeTypeBound) {
                quartz.setJobStoreType(JobStoreType.JDBC);
            }
        } else if (storeTypeBound && quartz.getJobStoreType() == JobStoreType.JDBC) {
            throw new FrameworkException(JobReason.JOB_PROFILE_CONFLICT);
        }
    }
}
