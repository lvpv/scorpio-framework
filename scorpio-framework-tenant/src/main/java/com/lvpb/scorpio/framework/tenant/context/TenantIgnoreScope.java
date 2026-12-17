package com.lvpb.scorpio.framework.tenant.context;

import com.lvpb.scorpio.framework.core.context.TenantContext;

/**
 * 租户忽略作用域（try-with-resources；close 恢复原忽略态，嵌套安全）。
 *
 * <pre>{@code
 * try (TenantIgnoreScope ignored = TenantIgnoreScope.open()) {
 *     // 跨租户查询
 * }
 * }</pre>
 *
 * @author lvpb
 * @since 2026-12-04
 */
public final class TenantIgnoreScope implements AutoCloseable {

    private final boolean originalIgnore;

    private TenantIgnoreScope() {
        this.originalIgnore = TenantContext.isIgnore();
        TenantContext.setIgnore(true);
    }

    /**
     * 开启忽略作用域。
     *
     * @return 作用域
     */
    public static TenantIgnoreScope open() {
        return new TenantIgnoreScope();
    }

    /**
     * 结束当前范围并恢复外层状态。
     *
     * {@inheritDoc}
     */
    @Override
    public void close() {
        TenantContext.setIgnore(originalIgnore);
    }
}
