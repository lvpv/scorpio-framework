package com.lvpb.scorpio.framework.tenant.executor;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.tenant.exception.TenantReason;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.tenant.spi.TenantDatasourceConfig;
import com.lvpb.scorpio.framework.tenant.spi.TenantProvider;
import com.lvpb.scorpio.framework.tenant.web.TenantDatabaseRoutingFilter;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 租户执行模板（16 号 Q-T05 编程式双轨的 Executor 半轨——41 号遗留③补齐）
 *
 * <p><b>定位：</b>后台任务/定时作业/消息消费等无 Filter 链场景，业务需要
 * 以指定租户身份执行一段逻辑（库路由+行级改写双效）。模板保证三件套
 * 原子性：租户上下文写入 → 数据源 key 入栈 → finally 双清理。</p>
 *
 * <pre>{@code
 * tenantExecutor.execute(42L, () -> {
 *     // 本块内：行级改写自动带 tenant_id=42；DB 操作路由 tenant_42 库（DATABASE 模式）
 *     orderService.syncFromErp();
 * });
 * }</pre>
 *
 * <p><b>双轨分工（Q-T05 契约）：</b>Filter 自动式覆盖 Web 请求；本模板覆盖
 * 编程场景（漏标注解式已否决——漏标=租户数据落主库的事故）。注解切面式
 * 在 16 号裁决中明确否决。</p>
 *
 * <p><b>optional 隔离（F23 教训）：</b>datasource 模块缺席（纯 FIELD 模式）
 * 时 keyRouter 为 null——execute 退化为纯租户上下文模板（行级改写仍生效，
 * 库路由跳过）；装配层负责按类在场性选择构造形态。</p>
 *
 * @author lvpb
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
            if (ObjectUtil.isNotNull(keyRouter) && ObjectUtil.isNotNull(tenantProvider)) {
                TenantDatasourceConfig config = tenantProvider.findDatasourceConfig(tenantId);
                if (ObjectUtil.isNull(config)) {
                    throw new FrameworkException(TenantReason.TENANT_ROUTING_FAILED);
                }
                keyRouter.push(config.dsKey());
                pushedKey = config.dsKey();
            }
            return action.run();
        } finally {
            if (ObjectUtil.isNotNull(pushedKey)) {
                keyRouter.poll();
            }
            if (ObjectUtil.isNull(outer)) {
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
         * @return 返回值
         */
        T run();
    }
}
