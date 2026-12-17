package com.lvpb.scorpio.framework.job.alarm;

import java.util.Objects;

import com.lvpb.scorpio.framework.core.util.JsonUtils;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 告警分发器（地址簿解析 + 渠道路由 + 去重 + fail-open）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class JobAlarmDispatcher {

    private final List<JobAlarmChannel> channels;

    /**
     * 构造注入。
     *
     * @param channels 渠道集（WEBHOOK 默认 + 业务注册）
     */
    public JobAlarmDispatcher(List<JobAlarmChannel> channels) {
        this.channels = Objects.requireNonNullElse(channels, List.of());
    }

    /**
     * 分发（最终失败调用——去重键 executionId+target）。
     *
     * @param jobName      任务名
     * @param tenantId     租户
     * @param executionId  执行 ID
     * @param reason       失败摘要
     * @param alarmTargetsJson 任务配置的地址簿 JSON
     */
    public void dispatch(String jobName, Long tenantId, @Nullable Long executionId,
                         @Nullable String reason, @Nullable String alarmTargetsJson) {
        if ((!StringUtils.hasText(alarmTargetsJson)) || channels.isEmpty()) {
            return;
        }
        List<Map<String, String>> targets;
        try {
            targets = JsonUtils.fromJson(alarmTargetsJson,
                    new tools.jackson.core.type.TypeReference<List<Map<String, String>>>() {
                    });
        } catch (Exception e) {
            log.warn("[scorpio][job] 告警地址簿解析失败: {}", e.getMessage());
            return;
        }
        // fromJson 解析失败语义含返回 null（如 "null" 串/空对象）——显式判空消解引用告警
        if (Objects.isNull(targets) || targets.isEmpty()) {
            return;
        }
        for (Map<String, String> entry : targets) {
            String channelKey = entry.get("channel");
            String target = entry.get("target");
            if ((!StringUtils.hasText(channelKey)) || (!StringUtils.hasText(target))) {
                continue;
            }
            channels.stream()
                    .filter(channel -> channel.channel().equalsIgnoreCase(channelKey))
                    .findFirst()
                    .ifPresent(channel -> {
                        try {
                            channel.alarm(new JobAlarmMessage(jobName, tenantId, executionId,
                                    LocalDateTime.now().toString(), reason, target));
                        } catch (Exception e) {
                            // 告警失败只记日志不改任务结果
                            log.warn("[scorpio][job] 告警发送失败（channel: {} | target: {}）: {}",
                                    channelKey, target, e.getMessage());
                        }
                    });
        }
    }
}
