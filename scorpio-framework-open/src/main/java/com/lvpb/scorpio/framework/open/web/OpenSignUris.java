package com.lvpb.scorpio.framework.open.web;

import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * 开放验签 URI（path + 规范化 query）。
 *
 * <p>protection 的材料字段仍叫 {@code uri}。本类只负责 open 侧把 query 收成稳定字符串，
 * 再交给 {@code SignVerificationMaterial}。不解码，避免 {@code %20} 与 {@code +} 被折叠。</p>
 *
 * @author lvpb
 * @since 2026-12-16
 */
public final class OpenSignUris {

    private OpenSignUris() {
    }

    /**
     * 规范化签名 URI。
     *
     * <p>无 query 时返回 path。有 query 时返回 {@code path + '?' + 按原始参数对字典序排序}。
     * 参数顺序不同、值相同则结果相同；任一值变化则结果变化。</p>
     *
     * @param path        请求路径（不含 query、不含 contextPath）
     * @param queryString 原始 query（可空）
     * @return 入签 URI
     */
    public static String canonical(@Nullable String path, @Nullable String queryString) {
        String safePath = (!StringUtils.hasText(path)) ? "/" : path;
        if ((!StringUtils.hasText(queryString))) {
            return safePath;
        }
        List<String> pairs = new ArrayList<>();
        for (String part : queryString.split("&", -1)) {
            if ((Objects.nonNull(part) && !part.isEmpty())) {
                pairs.add(part);
            }
        }
        if (pairs.isEmpty()) {
            return safePath;
        }
        pairs.sort(Comparator.naturalOrder());
        return safePath + "?" + String.join("&", pairs);
    }
}
