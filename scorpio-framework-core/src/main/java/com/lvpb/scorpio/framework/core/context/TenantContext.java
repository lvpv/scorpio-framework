package com.lvpb.scorpio.framework.core.context;

import com.lvpb.scorpio.framework.core.annotation.FrameworkInternal;
import com.lvpb.scorpio.framework.core.constant.CommonConstants;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/**
 * 租户上下文（ThreadLocal 薄槽：tenantId + ignore 标记的 get/set/clear）。
 *
 * <p>{@code requireTenantId} / 忽略作用域见 tenant 模块
 * {@code TenantContexts} / {@code TenantIgnoreScope}。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TenantContext {

    /** 平台租户 ID（单租户部署恒为 1） */
    public static final Long PLATFORM_TENANT_ID = CommonConstants.PLATFORM_TENANT_ID;

    /** 当前线程租户 ID */
    private static final ThreadLocal<Long> TENANT_ID_HOLDER = new ThreadLocal<>();

    /** 当前线程租户忽略标记 */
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
     * 是否处于租户忽略态。
     *
     * @return 忽略态返回 true
     */
    public static boolean isIgnore() {
        return Boolean.TRUE.equals(IGNORE_HOLDER.get());
    }

    /**
     * 写入租户 ID。
     *
     * @param tenantId 租户 ID；null 等同清除
     */
    @FrameworkInternal("仅 auth/job/mq/tenant 等框架模块调用，业务代码禁止写入")
    public static void setTenantId(@Nullable Long tenantId) {
        doWrite(tenantId);
    }

    /**
     * 写入忽略标记（供 tenant 作用域与 ContextSnapshot 使用）。
     *
     * @param ignore 是否忽略租户行过滤
     */
    @FrameworkInternal("仅 tenant 忽略作用域与 ContextSnapshot 调用")
    public static void setIgnore(boolean ignore) {
        doSetIgnore(ignore);
    }

    /**
     * 清除租户上下文（tenantId + ignore）。
     */
    @FrameworkInternal("仅 auth/job/mq/tenant 等框架模块调用，业务代码禁止清除")
    public static void clear() {
        TENANT_ID_HOLDER.remove();
        IGNORE_HOLDER.remove();
    }

    /**
     * 写入租户 ID（包私有，供 ContextScope 恢复）。
     *
     * @param tenantId 租户 ID
     */
    static void doWrite(Long tenantId) {
        if (tenantId == null) {
            TENANT_ID_HOLDER.remove();
            return;
        }
        TENANT_ID_HOLDER.set(tenantId);
    }

    /**
     * 写入忽略标记（包私有）。
     *
     * @param ignore 是否忽略
     */
    static void doSetIgnore(boolean ignore) {
        if (ignore) {
            IGNORE_HOLDER.set(Boolean.TRUE);
        } else {
            IGNORE_HOLDER.remove();
        }
    }
}
