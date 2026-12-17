package com.lvpb.scorpio.framework.tenant.provision;

import java.util.Objects;

import com.baomidou.mybatisplus.annotation.DbType;
import com.lvpb.scorpio.framework.datasource.database.DatabaseRegistry;
import com.lvpb.scorpio.framework.datasource.database.AbstractDatabase;
import com.lvpb.scorpio.framework.datasource.manager.DynamicDataSourceManager;
import com.lvpb.scorpio.framework.datasource.migration.MultiDsFlywayOrchestrator;
import com.lvpb.scorpio.framework.tenant.enums.TenantIsolationMode;
import com.lvpb.scorpio.framework.tenant.event.TenantCreatedEvent;
import com.lvpb.scorpio.framework.tenant.event.TenantDeletedEvent;
import com.lvpb.scorpio.framework.tenant.event.TenantDisabledEvent;
import com.lvpb.scorpio.framework.tenant.event.TenantEnabledEvent;
import com.lvpb.scorpio.framework.tenant.exception.TenantReason;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.tenant.resolver.TenantIsolationResolver;
import com.lvpb.scorpio.framework.tenant.spi.TenantDatasourceConfig;
import com.lvpb.scorpio.framework.tenant.spi.TenantInfo;
import com.lvpb.scorpio.framework.tenant.spi.TenantProvider;
import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;

/**
 * {@link TenantProvisionService} 的默认实现。
 *
 * <p>DATABASE 模式依次建库、注册数据源、显式迁移、发布事件。
 * 注册数据源不会自动执行迁移。未引入 datasource 时开通失败并提示补齐依赖。</p>
 *
 * <p>删除只发布事件，不删除数据库。归档和清理由订阅者决定。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class DefaultTenantProvisionService implements TenantProvisionService {

    private static final Logger log = LoggerFactory.getLogger(DefaultTenantProvisionService.class);

    /**
     * 事件发布器
     */
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 模式判定（租户声明 > 全局默认）
     */
    private final TenantIsolationResolver isolationResolver;

    /**
     * 租户提供者（连接配置查询；可空——DATABASE 分支必需性由装配类校验）
     */
    private final TenantProvider tenantProvider;

    /**
     * datasource 能力（optional——ObjectProvider 懒取）
     */
    private final ObjectProvider<DynamicDataSourceManager> dataSourceManagerProvider;

    /**
     * datasource 迁移编排（optional）
     */
    private final ObjectProvider<MultiDsFlywayOrchestrator> orchestratorProvider;

    /**
     * 构造注入。
     *
     * @param eventPublisher          事件发布器
     * @param isolationResolver       模式判定器
     * @param tenantProvider          租户提供者
     * @param dataSourceManagerProvider datasource 能力（optional）
     * @param orchestratorProvider    迁移编排能力（optional）
     */
    public DefaultTenantProvisionService(@NonNull ApplicationEventPublisher eventPublisher,
                                         @NonNull TenantIsolationResolver isolationResolver,
                                         TenantProvider tenantProvider,
                                         ObjectProvider<DynamicDataSourceManager> dataSourceManagerProvider,
                                         ObjectProvider<MultiDsFlywayOrchestrator> orchestratorProvider) {
        this.eventPublisher = eventPublisher;
        this.isolationResolver = isolationResolver;
        this.tenantProvider = tenantProvider;
        this.dataSourceManagerProvider = dataSourceManagerProvider;
        this.orchestratorProvider = orchestratorProvider;
    }

    /**
     * 开通：按模式分支（DATABASE→建库/注册/迁移；FIELD→零操作）→ 发事件。
     *
     * @param tenantInfo 租户信息
     */
    @Override
    public void provision(@NonNull TenantInfo tenantInfo) {
        TenantIsolationMode mode = Objects.requireNonNullElse(tenantInfo.isolationMode(), isolationResolver.resolve(tenantInfo.tenantId()));
        if (mode == TenantIsolationMode.DATABASE) {
            provisionDatabase(tenantInfo.tenantId());
        }
        eventPublisher.publishEvent(new TenantCreatedEvent(this, tenantInfo.tenantId()));
        log.info("[scorpio] 租户 {} 已开通（隔离模式 {}）", tenantInfo.tenantId(), mode);
    }

    /**
     * 禁用：发布事件。状态由业务持久化；Filter 读到禁用后拒绝访问。
     *
     * @param tenantId 租户标识
     */
    @Override
    public void disable(@NonNull Long tenantId) {
        eventPublisher.publishEvent(new TenantDisabledEvent(this, tenantId));
    }

    /**
     * 启用：发布事件，结束禁用窗口。
     *
     * @param tenantId 租户标识
     */
    @Override
    public void enable(@NonNull Long tenantId) {
        eventPublisher.publishEvent(new TenantEnabledEvent(this, tenantId));
    }

    /**
     * 删除：发布事件，不删除数据库。
     *
     * @param tenantId 租户标识
     */
    @Override
    public void delete(@NonNull Long tenantId) {
        eventPublisher.publishEvent(new TenantDeletedEvent(this, tenantId));
    }

    /**
     * DATABASE 模式：建库、注册数据源，再显式迁移。
     *
     * @param tenantId 租户 ID
     */
    private void provisionDatabase(Long tenantId) {
        DynamicDataSourceManager manager = dataSourceManagerProvider.getIfAvailable();
        if (Objects.isNull(manager)) {
            throw new FrameworkException(TenantReason.DATASOURCE_MODULE_REQUIRED);
        }
        TenantDatasourceConfig config = Objects.isNull(tenantProvider)
                ? null : tenantProvider.findDatasourceConfig(tenantId);
        if (Objects.isNull(config)) {
            throw new FrameworkException(TenantReason.TENANT_PROVIDER_REQUIRED);
        }
        String dsKey = Objects.requireNonNullElse(config.dsKey(), "tenant_" + tenantId);
        manager.addDataSource(dsKey, config.url(), config.username(), config.password(), config.driverClass());
        MultiDsFlywayOrchestrator orchestrator = orchestratorProvider.getIfAvailable();
        if (Objects.isNull(orchestrator)) {
            log.warn("[scorpio] 租户 {} 数据源 {} 已注册，未装配 MultiDsFlywayOrchestrator（引入 flyway-core 并开启 scorpio.datasource.flyway.enabled）——跳过迁移",
                    tenantId, dsKey);
            return;
        }
        orchestrator.migrate(dsKey);
    }
}
