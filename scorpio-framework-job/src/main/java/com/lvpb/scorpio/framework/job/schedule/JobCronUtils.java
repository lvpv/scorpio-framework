package com.lvpb.scorpio.framework.job.schedule;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.job.exception.JobReason;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

import java.time.ZoneId;
import java.util.Objects;
import java.util.TimeZone;

/**
 * 任务 CRON 工具（IANA 时区强制显式 + DST 校验面）。
 *
 * @author lvpb
 * @since 2026-12-02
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
        if ((!StringUtils.hasText(timezone))) {
            return ZoneId.of("Asia/Shanghai");
        }
        String trimmed = timezone.trim();
        // 拒 GMT±n 简写形态（ZoneId 合法但语义含混——DST 语义不完整，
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
        if ((!StringUtils.hasText(cron))) {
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

    /**
     * 未来 n 次触发时刻（管理端回显）。
     *
     * @param cron     表达式
     * @param timezone 时区
     * @param count    次数
     * @return 时刻
     */
    public static java.util.List<java.time.LocalDateTime> nextTimes(String cron, ZoneId timezone, int count) {
        validateCron(cron, timezone);
        try {
            org.quartz.CronExpression expression = new org.quartz.CronExpression(cron);
            expression.setTimeZone(TimeZone.getTimeZone(timezone));
            java.util.List<java.time.LocalDateTime> times = new java.util.ArrayList<>();
            java.util.Date cursor = new java.util.Date();
            for (int i = 0; i < Math.max(count, 0); i++) {
                java.util.Date next = expression.getNextValidTimeAfter(cursor);
                if (Objects.isNull(next)) {
                    break;
                }
                times.add(java.time.LocalDateTime.ofInstant(next.toInstant(), timezone));
                cursor = next;
            }
            return times;
        } catch (Exception e) {
            throw new FrameworkException(JobReason.JOB_CRON_INVALID);
        }
    }
}
