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
 * 租户开通门面默认实现（16 号规格 Q-T05④/Q-T07）
 *
 * <p><b>开通链四步内置编排</b>（DATABASE 分支——datasource optional 的
 * ObjectProvider 懒取，缺失时 10020050103 指引补引）：建库 SQL（方言域）→
 * Registrar 注册（白名单同一闸）→ 显式迁移（Q-D06 注册≠迁移）→ 事件发布。</p>
 *
 * <p><b>不自动删库</b>（Q-T07②）：delete 只发事件，归档/清理由订阅者决定。</p>
 *
 * @author lvpb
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
     * 禁用：发事件（status 持久化归业务——模式变更 SOP 第①步的原子窗口）。
     */
    @Override
    public void disable(@NonNull Long tenantId) {
        eventPublisher.publishEvent(new TenantDisabledEvent(this, tenantId));
    }

    /**
     * 启用：发事件（SOP 第⑥步——窗口关闭）。
     */
    @Override
    public void enable(@NonNull Long tenantId) {
        eventPublisher.publishEvent(new TenantEnabledEvent(this, tenantId));
    }

    /**
     * 删除：发事件——不删库（Q-T07② fail-safe）。
     */
    @Override
    public void delete(@NonNull Long tenantId) {
        eventPublisher.publishEvent(new TenantDeletedEvent(this, tenantId));
    }

    /**
     * DATABASE 分支内置编排：建库 → 注册 → 显式迁移（Q-T05④）。
     *
     * @param tenantId 租户 ID
     */
    private void provisionDatabase(Long tenantId) {
        DynamicDataSourceManager manager = dataSourceManagerProvider.getIfAvailable();
        if (manager == null) {
            throw new FrameworkException(TenantReason.DATASOURCE_MODULE_REQUIRED);
        }
        TenantDatasourceConfig config = tenantProvider == null
                ? null : tenantProvider.findDatasourceConfig(tenantId);
        if (config == null) {
            throw new FrameworkException(TenantReason.TENANT_PROVIDER_REQUIRED);
        }
        String dsKey = Objects.requireNonNullElse(config.dsKey(), "tenant_" + tenantId);
        manager.addDataSource(dsKey, config.url(), config.username(), config.password(), config.driverClass());
        MultiDsFlywayOrchestrator orchestrator = orchestratorProvider.getIfAvailable();
        if (orchestrator == null) {
            log.warn("[scorpio] 租户 {} 数据源 {} 已注册，未装配 MultiDsFlywayOrchestrator（引入 flyway-core 并开启 scorpio.datasource.flyway.enabled）——跳过迁移",
                    tenantId, dsKey);
            return;
        }
        orchestrator.migrate(dsKey);
    }
}
