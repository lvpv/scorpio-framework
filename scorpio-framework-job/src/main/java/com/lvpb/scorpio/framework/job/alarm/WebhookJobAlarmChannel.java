package com.lvpb.scorpio.framework.job.alarm;

import com.lvpb.scorpio.framework.core.util.JsonUtils;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 默认 WEBHOOK 渠道：POST JSON 到地址簿 target。缺 outbound 时仍可用。
 *
 * @author lvpb
 */
@Slf4j
public class WebhookJobAlarmChannel implements JobAlarmChannel {

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @Override
    public String channel() {
        return "WEBHOOK";
    }

    @Override
    public void alarm(JobAlarmMessage message) {
        String target = message.target();
        if (target == null || target.isBlank()) {
            return;
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("jobName", message.jobName());
        body.put("tenantId", message.tenantId());
        body.put("executionId", message.executionId());
        body.put("failedAt", message.failedAt());
        body.put("reason", message.reason());
        HttpRequest request = HttpRequest.newBuilder(URI.create(target.trim()))
                .timeout(Duration.ofSeconds(8))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(JsonUtils.toJson(body)))
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                log.warn("[scorpio][job] webhook 告警 HTTP {}（target: {}）", response.statusCode(), redact(target));
            }
        } catch (Exception e) {
            log.warn("[scorpio][job] webhook 告警失败（target: {}）: {}", redact(target), e.getMessage());
        }
    }

    private static String redact(@Nullable String url) {
        if (url == null) {
            return "";
        }
        int query = url.indexOf('?');
        return query < 0 ? url : url.substring(0, query);
    }
}
