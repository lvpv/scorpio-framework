package com.lvpb.scorpio.framework.job.schedule;

import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.job.exception.JobReason;
import org.jspecify.annotations.Nullable;

import java.time.ZoneId;
import java.util.TimeZone;

/**
 * 任务 CRON 工具（30 号 Q4——IANA 时区强制显式 + DST 校验面）。
 *
 * @author lvpb
 */
public final class JobCronUtils {

    private JobCronUtils() {
    }

    /**
     * 解析并校验时区（IANA 形态强制——拒 GMT+8 简写，缺省 Asia/Shanghai 但显式存储）。
     *
     * @param timezone 配置的时区串；空返回缺省
     * @return ZoneId（有效 IANA）
     * @throws BusinessException JOB_TIMEZONE_INVALID
     */
    public static ZoneId resolveTimezone(@Nullable String timezone) {
        if (StrUtil.isBlank(timezone)) {
            return ZoneId.of("Asia/Shanghai");
        }
        String trimmed = timezone.trim();
        // Q4 裁决：拒 GMT±n 简写形态（ZoneId 合法但语义含混——DST 语义不完整，
        // IANA 区域形态才是完整时区语义；实测发现 ZoneId.of("GMT+8") 合法故需显式拒）
        if (trimmed.toUpperCase().startsWith("GMT") || trimmed.toUpperCase().startsWith("UTC")) {
            throw new FrameworkException(JobReason.JOB_TIMEZONE_INVALID);
        }
        try {
            return ZoneId.of(trimmed);
        } catch (Exception e) {
            throw new FrameworkException(JobReason.JOB_TIMEZONE_INVALID);
        }
    }

    /**
     * 校验 CRON 表达式（Quartz CronExpression + 指定时区）。
     *
     * @param cron CRON 表达式
     * @param timezone 任务时区
     * @throws BusinessException JOB_CRON_INVALID
     */
    public static void validateCron(String cron, ZoneId timezone) {
        if (StrUtil.isBlank(cron)) {
            throw new FrameworkException(JobReason.JOB_CRON_INVALID);
        }
        try {
            org.quartz.CronExpression expression = new org.quartz.CronExpression(cron);
            expression.setTimeZone(TimeZone.getTimeZone(timezone));
            // 首个未来触发点计算（DST 边界的可触发性验证——不存在时间会抛）
            expression.getNextValidTimeAfter(new java.util.Date());
        } catch (FrameworkException e) {
            throw e;
        } catch (Exception e) {
            throw new FrameworkException(JobReason.JOB_CRON_INVALID);
        }
    }
}
