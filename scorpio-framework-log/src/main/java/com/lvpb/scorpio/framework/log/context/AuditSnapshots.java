package com.lvpb.scorpio.framework.log.context;

import com.lvpb.scorpio.framework.core.util.JsonUtils;
import com.lvpb.scorpio.framework.log.config.ScorpioLogProperties;
import com.lvpb.scorpio.framework.log.mask.LogMasker;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;

/**
 * 业务侧变更前后快照写入 {@link AuditContext}（配合 {@code @OperationLog(recordDiff=true)}）。
 *
 * <p>各业务项目共用，勿在业务仓再复制一份。</p>
 *
 * @author lvpb
 * @since 2026-12-03
 */
@RequiredArgsConstructor
public class AuditSnapshots {

    private final ScorpioLogProperties logProperties;

    /**
     * 写入前后快照与字段级 diff（仅变更键）。
     *
     * @param before 变更前视图（Map/POJO，密码等敏感字段由 LogMasker 脱敏）
     * @param after  变更后视图
     */
    public void capture(@Nullable Object before, @Nullable Object after) {
        String beforeJson = LogMasker.mask(before, logProperties);
        String afterJson = LogMasker.mask(after, logProperties);
        AuditContext.setBeforeData(beforeJson);
        AuditContext.setAfterData(afterJson);
        AuditContext.setDiffData(buildDiff(beforeJson, afterJson));
    }

    private @Nullable String buildDiff(@Nullable String beforeJson, @Nullable String afterJson) {
        Map<String, Object> beforeMap = JsonUtils.toMap(beforeJson);
        Map<String, Object> afterMap = JsonUtils.toMap(afterJson);
        if (beforeMap.isEmpty() && afterMap.isEmpty()) {
            return null;
        }
        Map<String, Object> diff = new LinkedHashMap<>();
        for (String key : unionKeys(beforeMap, afterMap)) {
            Object left = beforeMap.get(key);
            Object right = afterMap.get(key);
            if (Objects.equals(stringify(left), stringify(right))) {
                continue;
            }
            Map<String, Object> change = new LinkedHashMap<>(2);
            change.put("before", left);
            change.put("after", right);
            diff.put(key, change);
        }
        if (diff.isEmpty()) {
            return null;
        }
        return LogMasker.mask(diff, logProperties);
    }

    private static Iterable<String> unionKeys(Map<String, Object> left, Map<String, Object> right) {
        Map<String, Object> keys = new LinkedHashMap<>();
        left.keySet().forEach(k -> keys.put(k, Boolean.TRUE));
        right.keySet().forEach(k -> keys.put(k, Boolean.TRUE));
        return keys.keySet();
    }

    private static String stringify(@Nullable Object value) {
        if (Objects.isNull(value)) {
            return "";
        }
        if (value instanceof String s) {
            return s;
        }
        return JsonUtils.toJson(value);
    }
}
