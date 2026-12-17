package com.lvpb.scorpio.framework.dynamic.sql;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.dynamic.exception.DynamicReason;
import java.util.Objects;
import org.jspecify.annotations.NonNull;

/**
 * 动态表隔离谓词样例（读 TenantContext；不依赖 tenant/datapermission 模块坐标）。
 *
 * <p>数据权限谓词仍由平台用 {@code andRawPredicate} 注入（需组织闭包等 SPI）。</p>
 *
 * @author lvpb
 * @since 2026-12-17
 */
public final class IsolationPredicates {

    /** 固定取值 {@code tenant_id}。 */
    public static final String DEFAULT_TENANT_COLUMN = "tenant_id";
    /** 固定取值 {@code deleted}。 */
    public static final String DEFAULT_DELETED_COLUMN = "deleted";
    /** 固定取值 0。 */
    public static final int NOT_DELETED = 0;

    private IsolationPredicates() {
    }

    /**
     * 追加当前租户等值条件；忽略态跳过；无租户且未忽略 → 机制失败。
     *
     * @param query 查询
     */
    public static void applyTenant(@NonNull QuerySpec query) {
        applyTenant(query, DEFAULT_TENANT_COLUMN);
    }

    /**
     * 把当前租户条件加到语句上。没有租户且未忽略时失败。
     *
     * @param query 查询
     * @param tenantColumn 租户列
     */
    public static void applyTenant(@NonNull QuerySpec query, @NonNull String tenantColumn) {
        Objects.requireNonNull(query, "query");
        if (TenantContext.isIgnore()) {
            return;
        }
        Long tenantId = TenantContext.getTenantId();
        // 热路径：读取 ThreadLocal，保留原始判空。
        if (tenantId == null) {
            throw new FrameworkException(DynamicReason.TENANT_REQUIRED);
        }
        query.eq(tenantColumn, tenantId);
    }

    /**
     * 把当前租户条件加到语句上。没有租户且未忽略时失败。
     *
     * @param update 更新
     */
    public static void applyTenant(@NonNull UpdateSpec update) {
        applyTenant(update, DEFAULT_TENANT_COLUMN);
    }

    /**
     * 把当前租户条件加到语句上。没有租户且未忽略时失败。
     *
     * @param update 更新
     * @param tenantColumn 租户列
     */
    public static void applyTenant(@NonNull UpdateSpec update, @NonNull String tenantColumn) {
        Objects.requireNonNull(update, "update");
        if (TenantContext.isIgnore()) {
            return;
        }
        Long tenantId = TenantContext.getTenantId();
        // 热路径：读取 ThreadLocal，保留原始判空。
        if (tenantId == null) {
            throw new FrameworkException(DynamicReason.TENANT_REQUIRED);
        }
        update.eq(tenantColumn, tenantId);
    }

    /**
     * 把当前租户条件加到语句上。没有租户且未忽略时失败。
     *
     * @param delete 删除
     */
    public static void applyTenant(@NonNull DeleteSpec delete) {
        applyTenant(delete, DEFAULT_TENANT_COLUMN);
    }

    /**
     * 把当前租户条件加到语句上。没有租户且未忽略时失败。
     *
     * @param delete 删除
     * @param tenantColumn 租户列
     */
    public static void applyTenant(@NonNull DeleteSpec delete, @NonNull String tenantColumn) {
        Objects.requireNonNull(delete, "delete");
        if (TenantContext.isIgnore()) {
            return;
        }
        Long tenantId = TenantContext.getTenantId();
        // 热路径：读取 ThreadLocal，保留原始判空。
        if (tenantId == null) {
            throw new FrameworkException(DynamicReason.TENANT_REQUIRED);
        }
        delete.eq(tenantColumn, tenantId);
    }

    /**
     * 逻辑未删条件（默认 {@code deleted = 0}）。
     *
     * @param query 查询
     */
    public static void applyNotDeleted(@NonNull QuerySpec query) {
        applyNotDeleted(query, DEFAULT_DELETED_COLUMN, NOT_DELETED);
    }

    /**
     * 加上未逻辑删除条件。
     *
     * @param query 查询
     * @param deletedColumn 已删除列
     * @param notDeletedValue 否定已删除值
     */
    public static void applyNotDeleted(
            @NonNull QuerySpec query, @NonNull String deletedColumn, @NonNull Object notDeletedValue) {
        Objects.requireNonNull(query, "query");
        query.eq(deletedColumn, notDeletedValue);
    }

    /**
     * INSERT 写入当前租户列；忽略态不写。
     *
     * @param insert 插入
     */
    public static void applyTenantOnInsert(@NonNull InsertSpec insert) {
        applyTenantOnInsert(insert, DEFAULT_TENANT_COLUMN);
    }

    /**
     * 插入时写入当前租户。忽略态不写。
     *
     * @param insert 插入
     * @param tenantColumn 租户列
     */
    public static void applyTenantOnInsert(@NonNull InsertSpec insert, @NonNull String tenantColumn) {
        Objects.requireNonNull(insert, "insert");
        if (TenantContext.isIgnore()) {
            return;
        }
        Long tenantId = TenantContext.getTenantId();
        // 热路径：读取 ThreadLocal，保留原始判空。
        if (tenantId == null) {
            throw new FrameworkException(DynamicReason.TENANT_REQUIRED);
        }
        insert.set(tenantColumn, tenantId);
    }
}
