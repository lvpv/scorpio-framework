package com.lvpb.scorpio.framework.outbound.model;

/**
 * 出站重试声明（29 号 Q8——显式声明制，framework 不默认重试）。
 *
 * <p>写方法（POST/PUT/PATCH/DELETE）声明重试时调用方必须自行保证幂等（超时≠
 * 请求失败——响应丢失歧义不可解）。Webhook 重试归业务经 mq Outbox。</p>
 *
 * @param maxAttempts 总尝试次数（1=不重试）
 * @author lvpb
 */
public record OutboundRetryPolicy(int maxAttempts) {

    /**
     * 不重试（缺省语义）。
     *
     * @return 1 次
     */
    public static OutboundRetryPolicy none() {
        return new OutboundRetryPolicy(1);
    }

    /**
     * 幂等方法常用（GET/HEAD 安全重试一次）。
     *
     * @return 2 次
     */
    public static OutboundRetryPolicy safeRetry() {
        return new OutboundRetryPolicy(2);
    }
}
