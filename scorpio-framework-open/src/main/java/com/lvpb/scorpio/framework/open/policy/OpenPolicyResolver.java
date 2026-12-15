package com.lvpb.scorpio.framework.open.policy;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.open.annotation.OpenApi;
import org.jspecify.annotations.Nullable;
import org.springframework.http.server.PathContainer;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * 开放行为裁决合成器（28 号 Q3 裁决序：动态策略 &gt; 注解 &gt; 配置路径）
 *
 * <p>逐请求合成 {@link OpenResolved}——动态覆盖行按 PathPattern 匹配具体请求路径
 * （{@code {var}} 不是字面量）；null 字段不覆盖。enabled=false 即熔断。</p>
 *
 * @author lvpb
 */
public class OpenPolicyResolver {

    private final OpenPolicySnapshot snapshot;

    /**
     * 构造注入。
     *
     * @param snapshot 动态策略快照（无 Store 恒空集——纯静态形态）
     */
    public OpenPolicyResolver(OpenPolicySnapshot snapshot) {
        this.snapshot = snapshot;
    }

    /**
     * 合成请求级生效参数。
     *
     * @param annotation 静态注解参数（null=配置路径声明——用缺省全防线基线）
     * @param uri        归一化路径
     * @param method     HTTP 方法
     * @return 合成结果（含熔断态）
     */
    public OpenResolved resolve(@Nullable OpenApi annotation, String uri, String method) {
        OpenResolved baseline = OpenResolved.ofBaseline(annotation);
        for (OpenPolicyOverride override : snapshot.current()) {
            if (!matches(override.path(), uri)) {
                continue;
            }
            if (StrUtil.isNotBlank(override.method())
                    && !override.method().equalsIgnoreCase(method)) {
                continue;
            }
            return applyOverride(baseline, override);
        }
        return baseline;
    }

    private OpenResolved applyOverride(OpenResolved baseline, OpenPolicyOverride override) {
        return new OpenResolved(
                orOverride(override.enabled(), baseline.enabled()),
                orOverride(override.sign(), baseline.sign()),
                orOverride(override.idempotent(), baseline.idempotent()),
                orOverride(override.rateLimit(), baseline.rateLimit()),
                orOverride(override.audit(), baseline.audit()),
                ObjectUtil.isNotNull(override.qps()) ? override.qps() : baseline.qps());
    }

    private static boolean orOverride(@Nullable Boolean override, boolean fallback) {
        return ObjectUtil.isNotNull(override) ? override : fallback;
    }

    private static boolean matches(String pattern, String path) {
        try {
            return new PathPatternParser().parse(pattern).matches(PathContainer.parsePath(path));
        } catch (RuntimeException ex) {
            return false;
        }
    }
}
