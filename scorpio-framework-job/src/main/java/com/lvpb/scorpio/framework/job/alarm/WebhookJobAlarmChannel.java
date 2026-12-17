package com.lvpb.scorpio.framework.job.alarm;

import com.lvpb.scorpio.framework.core.util.JsonUtils;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * JOB_WEBHOOK 告警：有 outbound 发送器时走受控出站；未启用则拒绝发送并告警。
 *
 * <p>不直接依赖 outbound 类型，避免 optional 未引入时 ClassNotFound。</p>
 *
 * @author lvpb
 * @since 2026-12-14
 */
@Slf4j
public class WebhookJobAlarmChannel implements JobAlarmChannel {

    /**
     * 发送 JSON Webhook：参数为 (url, bodyBytes)。
     */
    private final @Nullable BiConsumer<String, byte[]> sender;

    /**
     * @param sender 可空——outbound 未启用
     */
    public WebhookJobAlarmChannel(@Nullable BiConsumer<String, byte[]> sender) {
        this.sender = sender;
    }

    /**
     * 返回通道。
     *
     * @return 文本
     */
    @Override
    public String channel() {
        return "WEBHOOK";
    }

    /**
     * 告警。
     *
     * @param message 说明
     */
    @Override
    public void alarm(JobAlarmMessage message) {
        String target = message.target();
        if (!StringUtils.hasText(target)) {
            return;
        }
        if (Objects.isNull(sender)) {
            log.warn("[scorpio][job] Webhook 告警跳过：scorpio.outbound 未启用（target: {}）", redact(target));
            return;
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("jobName", message.jobName());
        body.put("tenantId", message.tenantId());
        body.put("executionId", message.executionId());
        body.put("failedAt", message.failedAt());
        body.put("reason", message.reason());
        byte[] payload = JsonUtils.toJson(body).getBytes(StandardCharsets.UTF_8);
        try {
            sender.accept(target.trim(), payload);
        } catch (Exception e) {
            log.warn("[scorpio][job] webhook 告警失败（target: {}）: {}", redact(target), e.getMessage());
        }
    }

    private static String redact(@Nullable String url) {
        if (Objects.isNull(url)) {
            return "";
        }
        int query = url.indexOf('?');
        return query < 0 ? url : url.substring(0, query);
    }
}
