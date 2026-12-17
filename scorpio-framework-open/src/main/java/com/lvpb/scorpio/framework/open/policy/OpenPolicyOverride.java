package com.lvpb.scorpio.framework.open.policy;

import org.jspecify.annotations.Nullable;

/**
 * 开放动态策略覆盖行（OpenApiPolicyStore SPI 的数据载体）
 *
 * <p><b>三态覆盖语义</b>（每参数独立）：{@code null}=不覆盖（沿用静态注解/路径
 * 声明值）、非 null=覆盖（运营可调面）。enabled 覆盖为 false 即<strong>熔断下线
 * 该接口</strong>（运营一键，无需重启）。qps 覆盖优先于凭据档案配额（动态治理
 * 同通道）。</p>
 *
 * @param path      覆盖目标路径（Ant 风格——匹配归 open 编排，Store 实现方给数据）
 * @param method    HTTP 方法（null=全部方法）
 * @param enabled   接口上下线覆盖（null=不覆盖；false=熔断）
 * @param sign      验签开关覆盖
 * @param idempotent 幂等开关覆盖
 * @param rateLimit  调用方限流开关覆盖
 * @param audit     审计开关覆盖
 * @param qps       调用方配额覆盖（null=不覆盖；0=熔断该调用方语义同）
 * @author lvpb
 * @since 2026-12-02
 */
public record OpenPolicyOverride(
        String path,
        @Nullable String method,
        @Nullable Boolean enabled,
        @Nullable Boolean sign,
        @Nullable Boolean idempotent,
        @Nullable Boolean rateLimit,
        @Nullable Boolean audit,
        @Nullable Integer qps) {
}
