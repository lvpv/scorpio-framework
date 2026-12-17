package com.lvpb.scorpio.framework.tenant.executor;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.tenant.exception.TenantReason;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.tenant.spi.TenantDatasourceConfig;
import com.lvpb.scorpio.framework.tenant.spi.TenantProvider;
import com.lvpb.scorpio.framework.tenant.web.TenantDatabaseRoutingFilter;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 编程式租户执行模板。后台任务、定时作业和消息消费没有 Filter 链时使用。
 *
 * <p>执行前写入租户上下文并压入数据源标识，{@code finally} 中成对清理。
 * 效果是行级条件带上该租户，DATABASE 模式同时切到对应库。</p>
 *
 * <pre>{@code
 * tenantExecutor.execute(42L, () -> {
 *     // 本块内：行级改写自动带 tenant_id=42；DB 操作路由 tenant_42 库（DATABASE 模式）
 *     orderService.syncFromErp();
 * });
 * }</pre>
 *
 * <p>Web 请求由 Filter 处理。本模板只覆盖编程调用，避免漏标后数据落到主库。</p>
 *
 * <p>未引入 datasource 时只切换租户上下文，行级条件仍然生效，不切换库。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class TenantExecutor {

    /**
     * 数据源 key 路由器（可空——FIELD 模式无 datasource 模块时）
     */
    private final TenantDatabaseRoutingFilter.@Nullable DatasourceKeyRouter keyRouter;

    /**
     * 租户提供者（可空——FIELD 模式不需要）
     */
    private final @Nullable TenantProvider tenantProvider;

    /**
     * 构造注入（FIELD 形态——无库路由）。
     */
    public TenantExecutor() {
        this(null, null);
    }

    /**
     * 构造注入（DATABASE 形态——库路由生效）。
     *
     * @param keyRouter      数据源 key 路由器（非 null）
     * @param tenantProvider 租户提供者（非 null）
     */
    public TenantExecutor(TenantDatabaseRoutingFilter.@NonNull DatasourceKeyRouter keyRouter,
                          @NonNull TenantProvider tenantProvider) {
        this.keyRouter = keyRouter;
        this.tenantProvider = tenantProvider;
    }

    /**
     * 以指定租户身份执行（上下文+库路由双效，finally 双清理）。
     *
     * @param tenantId 租户 ID（非 null）
     * @param action   业务逻辑
     * @param <T>      返回类型
     * @return action 返回值
     */
    public <T> T execute(@NonNull Long tenantId, @NonNull TenantAction<T> action) {
        // 已有租户上下文：嵌套场景内层不改写外层身份（与 Filter"权威值不覆盖"同语义）
        Long outer = TenantContext.getTenantId();
        TenantContext.setTenantId(tenantId);
        String pushedKey = null;
        try {
            if (Objects.nonNull(keyRouter) && Objects.nonNull(tenantProvider)) {
                TenantDatasourceConfig config = tenantProvider.findDatasourceConfig(tenantId);
                if (Objects.isNull(config)) {
                    throw new FrameworkException(TenantReason.TENANT_ROUTING_FAILED);
                }
                keyRouter.push(config.dsKey());
                pushedKey = config.dsKey();
            }
            return action.run();
        } finally {
            if (Objects.nonNull(pushedKey)) {
                keyRouter.poll();
            }
            if (Objects.isNull(outer)) {
                TenantContext.clear();
            } else {
                TenantContext.setTenantId(outer);
            }
        }
    }

    /**
     * 以指定租户身份执行（无返回值形态）。
     *
     * @param tenantId 租户 ID
     * @param action   业务逻辑
     */
    public void execute(@NonNull Long tenantId, @NonNull Runnable action) {
        execute(tenantId, () -> {
            action.run();
            return null;
        });
    }

    /**
     * 租户作用域业务动作。
     *
     * @param <T> 返回类型
     */
    @FunctionalInterface
    public interface TenantAction<T> {

        /**
         * 业务逻辑（执行期处于租户上下文与租户库路由内）。
         *
         * @return 结果
         */
        T run();
    }
}
