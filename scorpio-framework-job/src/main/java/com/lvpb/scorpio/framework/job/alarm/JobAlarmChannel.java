package com.lvpb.scorpio.framework.job.alarm;

/**
 * 任务告警渠道 SPI（开放枚举：channel() 值即配置可选值，注册即扩展）。
 *
 * <p>框架唯一默认实现 WEBHOOK（走 outbound JOB_WEBHOOK 场景）；EMAIL/SMS/IM/
 * 站内信归消息中心[用户预告]实现本接口注册 Bean 即接入——job 零改动。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface JobAlarmChannel {

    /**
     * 渠道标识（alarm_targets 地址簿的 channel 匹配键——如 WEBHOOK/EMAIL/SMS/IM/INNER）。
     *
     * @return 渠道标识
     */
    String channel();

    /**
     * 发送告警。
     *
     * @param message 告警消息（target 为本渠道目标地址）
     */
    void alarm(JobAlarmMessage message);
}
