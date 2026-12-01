package com.lvpb.scorpio.framework.datapermission.core;

import org.jspecify.annotations.Nullable;

/**
 * 数据权限跳过与请求级缓存持有者（19 号规格——Q3-B ThreadLocal + Q8 请求缓存）
 *
 * <p>双 ThreadLocal：①跳过标记（@IgnoreDataScope AOP 维护——显式跳过审计可见）；
 * ②请求级上下文缓存（同请求多表回调共享一次范围集——Q8 业务自缓存的请求内补充）。
 * 生命周期：AOP/Filter finally 清理——本类不提供公开 setter（防误用泄漏）。</p>
 *
 * @author lvpb
 */
public final class DataScopeIgnoreContext {

    private static final ThreadLocal<Boolean> SKIP = new ThreadLocal<>();
    private static final ThreadLocal<DataScopeContext> REQUEST_CONTEXT = new ThreadLocal<>();

    private DataScopeIgnoreContext() {
    }

    /**
     * 是否跳过（handler 首查）。
     *
     * @return true=显式跳过通道
     */
    public static boolean isSkip() {
        Boolean skip = SKIP.get();
        return Boolean.TRUE.equals(skip);
    }

    /**
     * 设置跳过（包内 + Support 桥接）。
     */
    static void markSkip() {
        SKIP.set(true);
    }

    /**
     * 清理跳过标记（包内 + Support 桥接）。
     */
    static void clearSkip() {
        SKIP.remove();
    }

    /**
     * Support 桥接入（公开包装的唯一通道）。
     */
    static void internalMark() {
        markSkip();
    }

    /**
     * Support 桥接清理（含请求级缓存）。
     */
    static void internalClear() {
        clearAll();
    }

    /**
     * 请求级缓存上下文（Q8：同请求多表共享一次范围集查询）。
     *
     * @return 缓存的上下文；null=未缓存
     */
    static @Nullable DataScopeContext currentScopeContext() {
        return REQUEST_CONTEXT.get();
    }

    /**
     * 缓存上下文（handler 内部调用）。
     *
     * @param context 已构建上下文
     */
    static void cacheScopeContext(DataScopeContext context) {
        REQUEST_CONTEXT.set(context);
    }

    /**
     * 请求结束清理（AOP/Filter finally——防线程池复用泄漏；P1-31 提 public：
     * 请求出口 Filter 跨包消费的公开清理面）。
     */
    public static void clearAll() {
        SKIP.remove();
        REQUEST_CONTEXT.remove();
    }

    /**
     * 编程式跳过模板（后台任务显式跳过——Q3-B 通道之一，同 forge
     * executeWithoutDataScope 模式 / scorpio TenantIgnoreScope 先例）。
     *
     * @param runnable 无数据权限操作
     */
    public static void executeWithoutDataScope(Runnable runnable) {
        try {
            markSkip();
            runnable.run();
        } finally {
            clearSkip();
        }
    }
}

