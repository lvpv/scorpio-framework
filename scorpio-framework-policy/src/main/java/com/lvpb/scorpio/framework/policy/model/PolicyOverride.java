package com.lvpb.scorpio.framework.policy.model;

import java.util.Objects;

import org.jspecify.annotations.Nullable;

/**
 * 策略覆盖行（Store SPI 结构化返回载体，框架零表零实体）
 *
 * <p>DB 只存覆盖行：零行=全接口继承默认；行存在但某字段 INHERIT=该字段继承。
 * <b>表结构归业务 system 模块实现</b>（框架只定义此接口的数据形态）。</p>
 *
 * <p><b>安全红线</b>：path 为 {@code /**} 或 {@code /*} 且 auth=DISABLE
 * 的行在 Store 写入端硬拦（通配改免登录=批量裸奔不可接受）——见
 * {@code PolicyOverrideValidator}（装配校验+Store 实现自检双通道）。</p>
 *
 * @param path           路径（Ant 风格——{@code /open/api/**}）
 * @param method         HTTP 方法（{@code ALL} 或精确大写；{@code null}={@code ALL}）
 * @param auth           鉴权维度三态
 * @param tenant         租户维度三态
 * @param rateLimit      限流维度三态
 * @param encrypt        加密维度三态（建位不接线）
 * @param log            日志维度三态（建位不接线）
 * @param rateLimitQps   限流 QPS（仅 rateLimit=ENABLE 时消费——protection 表值优先）
 * @param rateLimitBurst 限流突发桶（同上）
 * @author lvpb
 * @since 2026-11-27
 */
public record PolicyOverride(
        String path,
        @Nullable String method,
        PolicyState auth,
        PolicyState tenant,
        PolicyState rateLimit,
        PolicyState encrypt,
        PolicyState log,
        @Nullable Integer rateLimitQps,
        @Nullable Integer rateLimitBurst) {

    /**
     * 紧凑构造器：三态字段 null 归一 INHERIT（完整评审 P2 修正——SPI 数据载体
     * 防御：Store 实现方直接 new 传 null 编码（DB 列 nullable 常态）时，不得让
     * 解析层 switch(null) NPE 经 Filter fail-open 静默吞掉整行策略）。
     */
    public PolicyOverride {
        auth = Objects.requireNonNullElse(auth, PolicyState.INHERIT);
        tenant = Objects.requireNonNullElse(tenant, PolicyState.INHERIT);
        rateLimit = Objects.requireNonNullElse(rateLimit, PolicyState.INHERIT);
        encrypt = Objects.requireNonNullElse(encrypt, PolicyState.INHERIT);
        log = Objects.requireNonNullElse(log, PolicyState.INHERIT);
    }

    /**
     * 兼容构造（可选字段宽松——DB 实现从行数据映射时 null/未知编码统一 INHERIT）。
     *
     * @param path           路径
     * @param method         HTTP 方法
     * @param auth           鉴权编码（可 null）
     * @param tenant         租户编码
     * @param rateLimit      限流编码
     * @param encrypt        加密编码
     * @param log            日志编码
     * @param rateLimitQps   QPS（可 null）
     * @param rateLimitBurst 突发（可 null）
     * @return 覆盖行
     */
    public static PolicyOverride of(String path, @Nullable String method,
                                    @Nullable Integer auth, @Nullable Integer tenant,
                                    @Nullable Integer rateLimit, @Nullable Integer encrypt,
                                    @Nullable Integer log,
                                    @Nullable Integer rateLimitQps, @Nullable Integer rateLimitBurst) {
        return new PolicyOverride(
                path, method,
                PolicyState.fromCode(auth), PolicyState.fromCode(tenant),
                PolicyState.fromCode(rateLimit), PolicyState.fromCode(encrypt),
                PolicyState.fromCode(log),
                rateLimitQps, rateLimitBurst);
    }
}