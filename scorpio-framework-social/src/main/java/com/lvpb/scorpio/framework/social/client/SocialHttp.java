package com.lvpb.scorpio.framework.social.client;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import com.lvpb.scorpio.framework.social.constant.SocialConstants;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.StringJoiner;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 社交 IdP HTTP（JDK {@link HttpClient} + {@link JsonUtils}）。
 *
 * @author lvpb
 * @since 2026-12-17
 */
final class SocialHttp {

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private SocialHttp() {
    }

    static @NonNull String postForm(
            @NonNull String url, @NonNull Map<String, String> form, int timeoutMs) {
        String body = encodeForm(form);
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMillis(timeoutMs))
                .header(
                        SocialConstants.Header.CONTENT_TYPE,
                        SocialConstants.Header.APPLICATION_FORM)
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        return send(request);
    }

    static @NonNull String postJson(
            @NonNull String url, @NonNull Map<String, Object> jsonBody, int timeoutMs) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMillis(timeoutMs))
                .header(
                        SocialConstants.Header.CONTENT_TYPE,
                        SocialConstants.Header.APPLICATION_JSON)
                .POST(HttpRequest.BodyPublishers.ofString(
                        JsonUtils.toJson(jsonBody), StandardCharsets.UTF_8))
                .build();
        return send(request);
    }

    static @NonNull String get(
            @NonNull String url,
            @Nullable Map<String, String> headers,
            @Nullable Map<String, String> query,
            int timeoutMs) {
        String target = appendQuery(url, query);
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(target))
                .timeout(Duration.ofMillis(timeoutMs))
                .GET();
        if (Objects.nonNull(headers)) {
            headers.forEach(builder::header);
        }
        return send(builder.build());
    }

    static @NonNull Map<String, Object> parseObject(@Nullable String body) {
        return JsonUtils.toMap(body);
    }

    static @Nullable String str(@Nullable Map<String, Object> map, @NonNull String key) {
        if (Objects.isNull(map)) {
            return null;
        }
        Object value = map.get(key);
        if (Objects.isNull(value)) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() || "null".equals(text) ? null : text;
    }

    private static @NonNull String send(@NonNull HttpRequest request) {
        try {
            HttpResponse<String> response =
                    CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return Objects.isNull(response.body()) ? "" : response.body();
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new BusinessException(CoreExceptionCode.INTERNAL_ERROR, "社交 IdP 请求失败: " + ex.getMessage());
        }
    }

    private static @NonNull String encodeForm(@NonNull Map<String, String> form) {
        StringJoiner joiner = new StringJoiner("&");
        for (Map.Entry<String, String> entry : form.entrySet()) {
            if (Objects.isNull(entry.getKey()) || Objects.isNull(entry.getValue())) {
                continue;
            }
            joiner.add(enc(entry.getKey()) + "=" + enc(entry.getValue()));
        }
        return joiner.toString();
    }

    private static @NonNull String appendQuery(
            @NonNull String url, @Nullable Map<String, String> query) {
        if (Objects.isNull(query) || query.isEmpty()) {
            return url;
        }
        StringJoiner joiner = new StringJoiner("&");
        for (Map.Entry<String, String> entry : query.entrySet()) {
            if (Objects.isNull(entry.getKey()) || Objects.isNull(entry.getValue())) {
                continue;
            }
            joiner.add(enc(entry.getKey()) + "=" + enc(entry.getValue()));
        }
        char sep = url.indexOf(SocialConstants.Symbol.QUESTION) >= 0
                ? SocialConstants.Symbol.AMP
                : SocialConstants.Symbol.QUESTION;
        return url + sep + joiner;
    }

    private static @NonNull String enc(@NonNull String raw) {
        return URLEncoder.encode(raw, StandardCharsets.UTF_8);
    }

    static @NonNull Map<String, Object> mapOf(@NonNull Object... keyValues) {
        if (keyValues.length % 2 != 0) {
            throw new IllegalArgumentException("keyValues length must be even");
        }
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return map;
    }
}
