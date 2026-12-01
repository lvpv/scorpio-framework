package com.lvpb.scorpio.framework.core.context;

import com.lvpb.scorpio.framework.core.annotation.FrameworkInternal;
import com.lvpb.scorpio.framework.core.constant.CommonConstants;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/**
 * 租户上下文（tenantId + ignore 双 ThreadLocal，失败关闭）
 *
 * <p>{@link #requireTenantId()} 语义为失败关闭：租户缺失即抛
 * {@link CoreExceptionCode#TENANT_REQUIRED}，禁止以平台租户兜底。</p>
 *
 * <p>租户忽略（越租户查询）必须走 {@link TenantIgnoreScope}（try-with-resources），
 * 作用域结束自动恢复原值——<b>本类不提供任何公开的 setIgnore</b>。</p>
 *
 * @author lvpb
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TenantContext {

    /**
     * 平台租户 ID（单租户部署恒为 1）
     */
    public static final Long PLATFORM_TENANT_ID = CommonConstants.PLATFORM_TENANT_ID;

    /**
     * 租户 ID 持有器
     */
    private static final ThreadLocal<Long> TENANT_ID_HOLDER = new ThreadLocal<>();

    /**
     * 租户忽略标记持有器
     */
    private static final ThreadLocal<Boolean> IGNORE_HOLDER = new ThreadLocal<>();

    /**
     * 当前租户 ID；未写入时 null。
     *
     * @return 租户 ID 或 null
     */
    public static @Nullable Long getTenantId() {
        return TENANT_ID_HOLDER.get();
    }

    /**
     * 当前租户 ID，缺失即抛 TENANT_REQUIRED（失败关闭，不兜底）。
     * <p>热路径：租户隔离下每业务调用高频执行，保留原始判空避免包装调用开销。</p>
     *
     * @return 租户 ID
     */
    public static Long requireTenantId() {
        Long tenantId = TENANT_ID_HOLDER.get();
        if (tenantId == null) {
            throw new BusinessException(CoreExceptionCode.TENANT_REQUIRED);
        }
        return tenantId;
    }

    /**
     * 是否处于租户忽略态（跨租户查询放行）。
     *
     * @return 忽略态返回 true
     */
    public static boolean isIgnore() {
        return Boolean.TRUE.equals(IGNORE_HOLDER.get());
    }

    /**
     * 写入租户 ID（框架内部：auth LoginInterceptor 还原会话 / job / mq 恢复）。
     *
     * @param tenantId 租户 ID；null 等同清除
     */
    @FrameworkInternal("仅 auth/job/mq 等框架模块调用，业务代码禁止写入")
    public static void setTenantId(@Nullable Long tenantId) {
        doWrite(tenantId);
    }

    /**
     * 清除租户上下文（tenantId + ignore 一起清，框架内部：请求出口/任务收尾）。
     */
    @FrameworkInternal("仅 auth/job/mq 等框架模块调用，业务代码禁止清除")
    public static void clear() {
        TENANT_ID_HOLDER.remove();
        IGNORE_HOLDER.remove();
    }

    /**
     * 开启租户忽略作用域（try-with-resources；close 自动恢复原值，嵌套安全）。
     *
     * <pre>{@code
     * try (TenantIgnoreScope scope = TenantContext.ignore()) {
     *     // 跨租户查询
     * }
     * }</pre>
     *
     * @return 忽略作用域
     */
    public static TenantIgnoreScope ignore() {
        return new TenantIgnoreScope();
    }

    /**
     * 写入租户 ID（包私有原子操作，供 ContextScope 恢复用）。
     */
    static void doWrite(Long tenantId) {
        if (tenantId == null) {
            TENANT_ID_HOLDER.remove();
            return;
        }
        TENANT_ID_HOLDER.set(tenantId);
    }

    /**
     * 写入忽略标记（包私有，仅供本包 TenantIgnoreScope / ContextScope 使用）。
     */
    static void doSetIgnore(boolean ignore) {
        if (ignore) {
            IGNORE_HOLDER.set(Boolean.TRUE);
        } else {
            IGNORE_HOLDER.remove();
        }
    }

    /**
     * 租户忽略作用域：构造时记录原值并开启忽略，close 恢复原值。
     *
     * <p>实现说明：任务书原文"构造 setIgnore(true)，close 恢复原值"——
     * 本实现构造时<b>先记录原值再置 true</b>，close 恢复记录值而非强制 false，
     * 保证嵌套作用域逐层还原。</p>
     *
     * @author lvpb
     */
    public static final class TenantIgnoreScope implements AutoCloseable {

        /**
         * open 前的忽略态原值
         */
        private final boolean originalIgnore;

        private TenantIgnoreScope() {
            this.originalIgnore = isIgnore();
            doSetIgnore(true);
        }

        @Override
        public void close() {
            doSetIgnore(originalIgnore);
        }
    }
}
