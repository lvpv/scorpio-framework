package com.lvpb.scorpio.framework.tenant.web;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.tenant.config.ScorpioTenantProperties;
import com.lvpb.scorpio.framework.tenant.enums.TenantIsolationMode;
import com.lvpb.scorpio.framework.tenant.exception.TenantReason;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.tenant.resolver.TenantIsolationResolver;
import com.lvpb.scorpio.framework.tenant.spi.TenantDatasourceConfig;
import com.lvpb.scorpio.framework.tenant.spi.TenantProvider;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import java.io.IOException;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 租户库路由过滤器（16 号 Q-T05 Filter 自动式——41 号遗留③补齐）
 *
 * <p><b>为什么此前是缺口：</b>tenant 模块 DATABASE 模式只实现了开通链
 * （ProvisionService 建库/注册/迁移），请求期"TenantContext 租户 →
 * 对应数据源"的路由从未落码——租户声明 DATABASE 后全部请求仍落主库，
 * 声明与实现脱节（41 号第五章遗留③原文）。</p>
 *
 * <p><b>执行链位置：</b>order=16（TenantWebFilter=15 写入租户上下文之后、
 * 安全头 +20 之前）——租户身份先解析、本层随后路由，Controller/拦截器
 * 层的 DB 操作全部落租户库。</p>
 *
 * <p><b>三段逻辑：</b></p>
 * <ol>
 *   <li>租户上下文为空或非 DATABASE 模式直通（模式经 TenantIsolationResolver
 *       唯一判定点——租户声明 &gt; 全局默认，与开通链同源）；</li>
 *   <li>DATABASE 模式：TenantProvider.findDatasourceConfig 取 dsKey（缺省
 *       {@code "tenant_"+tenantId}，一库多租户由 Provider 返回相同 dsKey
 *       实现）→ 未配置 fail-fast（TENANT_PROVIDER_REQUIRED——运行期缺失
 *       是配置错误不是可降级场景）；</li>
 *   <li>dsKey 入栈（经 {@link DatasourceKeyRouter} 函数接口——datasource
 *       模块实现 push/poll）→ try/finally 弹栈（池化线程防串号）。</li>
 * </ol>
 *
 * <p><b>optional 隔离（F23 教训固化）：</b>本 Filter 本体只 import
 * tenant/core 类；dynamic-ds 的 push/poll 经构造注入的函数接口隔离，
 * 嵌套装配类在 AutoConfiguration 内以
 * {@code @ConditionalOnClass(name="com.baomidou.dynamic.datasource.toolkit.DynamicDataSourceContextHolder")}
 * 类级守护——datasource 缺席时 Filter 不注册（DATABASE 模式在
 * afterSingletonsInstantiated 已 fail-fast，双保险）。</p>
 *
 * @author lvpb
 */
public class TenantDatabaseRoutingFilter implements Filter {

    /**
     * 数据源 key 路由器（datasource 模块实现——push/poll 双动作）
     */
    private final DatasourceKeyRouter keyRouter;

    /**
     * 租户提供者（DATABASE 模式必需——装配层已校验非 null）
     */
    private final TenantProvider tenantProvider;

    /**
     * 模块配置面（全局默认隔离模式来源）
     */
    private final ScorpioTenantProperties properties;

    /**
     * 路由判定器（模式唯一判定点）
     */
    private final TenantIsolationResolver isolationResolver;

    /**
     * 构造注入。
     *
     * @param keyRouter        数据源 key 路由器（非 null）
     * @param tenantProvider   租户提供者（非 null——装配层保证）
     * @param properties       模块配置面（非 null）
     * @param isolationResolver 模式判定器（非 null）
     */
    public TenantDatabaseRoutingFilter(@NonNull DatasourceKeyRouter keyRouter,
                                       @NonNull TenantProvider tenantProvider,
                                       @NonNull ScorpioTenantProperties properties,
                                       @NonNull TenantIsolationResolver isolationResolver) {
        this.keyRouter = keyRouter;
        this.tenantProvider = tenantProvider;
        this.properties = properties;
        this.isolationResolver = isolationResolver;
    }

    /**
     * 请求期路由：DATABASE 模式把租户上下文映射到数据源 key 并入栈。
     *
     * @param request  请求
     * @param response 响应
     * @param chain    过滤器链
     */
    @Override
    public void doFilter(@NonNull ServletRequest request, @NonNull ServletResponse response,
                         @NonNull FilterChain chain) throws IOException, ServletException {
        Long tenantId = TenantContext.getTenantId();
        if (ObjectUtil.isNull(tenantId)) {
            chain.doFilter(request, response);
            return;
        }
        // 模式唯一判定点：租户声明 > 全局默认；非 DATABASE 直通（FIELD 行级改写在拦截器层）
        if (isolationResolver.resolve(tenantId) != TenantIsolationMode.DATABASE) {
            chain.doFilter(request, response);
            return;
        }
        TenantDatasourceConfig config = tenantProvider.findDatasourceConfig(tenantId);
        if (ObjectUtil.isNull(config)) {
            // 运行期查不到租户库配置=配置错误（开通漏配/注册丢失）——fail-fast 不降级
            throw new FrameworkException(TenantReason.TENANT_PROVIDER_REQUIRED);
        }
        String dsKey = config.dsKey();
        keyRouter.push(dsKey);
        try {
            chain.doFilter(request, response);
        } finally {
            keyRouter.poll();
        }
    }

    /**
     * 数据源 key 路由动作（datasource 模块注入实现——optional 类隔离缝）。
     *
     * <p>实现方：push=DynamicDataSourceContextHolder.push(dsKey)；
     * poll=DynamicDataSourceContextHolder.poll()（栈式——嵌套请求/转发
     * 场景内外层正确恢复）。双方法非 @FunctionalInterface（接口语义是
     * "栈操作对"而非单函数）。</p>
     */
    public interface DatasourceKeyRouter {

        /**
         * 数据源 key 入栈（本请求后续 DB 操作路由该 key）。
         *
         * @param dsKey 数据源 key（非 null）
         */
        void push(String dsKey);

        /**
         * 弹栈恢复外层 key（finally 必经——池化线程防串号）。
         */
        void poll();
    }
}
