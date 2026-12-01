package com.lvpb.scorpio.framework.open.policy;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.open.annotation.OpenApi;
import org.jspecify.annotations.Nullable;

/**
 * 开放行为合成结果（28 号 Q3——动态&gt;注解&gt;路径裁决序的运行态载体）
 *
 * <p>Filter/切面消费的最终生效参数——与 {@link com.lvpb.scorpio.framework.open.annotation.OpenApi}
 * 声明分离（声明是静态契约，本类是逐请求合成态）。</p>
 *
 * @param enabled    接口开放态（动态熔断覆盖为 false——Filter 直接拒 404）
 * @param sign       验签防线
 * @param idempotent 幂等防线
 * @param rateLimit  调用方配额
 * @param audit      审计
 * @param qps        配额覆盖（null=不覆盖——回落凭据档案；0=熔断该调用方）
 * @author lvpb
 */
public record OpenResolved(
        boolean enabled,
        boolean sign,
        boolean idempotent,
        boolean rateLimit,
        boolean audit,
        @Nullable Integer qps) {

    /**
     * 静态基线（无动态覆盖时的合成缺省——@OpenApi 参数或缺省全防线）。
     *
     * @param annotation 静态注解参数（null=路径声明用缺省）
     * @return 合成基线
     */
    public static OpenResolved ofBaseline(@Nullable OpenApi annotation) {
        if (ObjectUtil.isNull(annotation)) {
            return new OpenResolved(true, true, false, true, true, null);
        }
        return new OpenResolved(true, annotation.sign(), annotation.idempotent(),
                annotation.rateLimit(), annotation.audit(), null);
    }
}
