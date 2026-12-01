package com.lvpb.scorpio.framework.policy.web;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.annotation.FrameworkInternal;
import lombok.AccessLevel;
import com.lvpb.scorpio.framework.policy.model.ResolvedPolicy;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/**
 * 请求级策略上下文（26 号 Q3——forge 坑⑪"ThreadLocal 预留未接线"的兑现）
 *
 * <p>Filter 层一次解析 → 本 ThreadLocal 携带 {@link ResolvedPolicy} →
 * auth/tenant/crypto/log/protection 五模块消费方只读——兑现 02 号"一次请求
 * 解析一次、多处共读"。</p>
 *
 * <p><b>消费方判读契约</b>：{@link #getPolicy()} 为 null = policy 未部署 /
 * 非 Web 执行边界（MQ 消费者、job、异步线程）/ Filter 解析降级——消费方一律
 * 走自有原语义（null-tolerant，policy 是增强非前置）。</p>
 *
 * <p><b>异步边界</b>：Filter 跳过 async dispatch、请求线程 finally 必清——
 * 容器线程池复用下残留会串策略（硬性收尾纪律，同 TraceContext）。异步执行
 * 线程不经透传（消费方消费点在 Filter/Interceptor 层，先于异步展开）。</p>
 *
 * @author lvpb
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RequestPolicyContext {

    /**
     * 解析结果持有器
     */
    private static final ThreadLocal<ResolvedPolicy> POLICY_HOLDER = new ThreadLocal<>();

    /**
     * 当前请求的解析结果；未解析时为 null（消费方 null-tolerant）。
     *
     * @return 解析结果或 null
     */
    public static @Nullable ResolvedPolicy getPolicy() {
        return POLICY_HOLDER.get();
    }

    /**
     * 填充解析结果（框架内部：仅 PolicyFilter 请求入口调用，业务代码禁止写入）。
     *
     * @param policy 解析结果；null 等同清除
     */
    @FrameworkInternal("仅 policy 的 PolicyFilter 请求入口调用，业务代码禁止写入")
    public static void setPolicy(@Nullable ResolvedPolicy policy) {
        if (ObjectUtil.isNull(policy)) {
            clear();
            return;
        }
        POLICY_HOLDER.set(policy);
    }

    /**
     * 清除当前线程策略上下文（框架内部：Filter finally 收尾）。
     */
    @FrameworkInternal("仅 policy 的 PolicyFilter 收尾调用")
    public static void clear() {
        POLICY_HOLDER.remove();
    }
}
