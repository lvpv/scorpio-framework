package com.lvpb.scorpio.framework.datasource.migration;

import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import javax.sql.DataSource;

import com.baomidou.dynamic.datasource.DynamicRoutingDataSource;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.datasource.exception.DataSourceReason;
import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.util.StringUtils;

/**
 * 多库迁移编排器。
 *
 * <p>主源归 SB 原生 Flyway；本类只编排非主源。具体迁移动作由条件配置注入，
 * 本类不链接 Flyway 类型。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class MultiDsFlywayOrchestrator implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(MultiDsFlywayOrchestrator.class);

    private final DynamicRoutingDataSource routingDataSource;
    private final String primaryDsKey;
    private final List<String> migrateDsKeys;
    private final String locations;
    private final BiConsumer<DataSource, String> migrator;

    /**
     * @param dataSource    容器数据源
     * @param primaryDsKey  主源 key
     * @param migrateDsKeys 编排清单
     * @param locations     脚本位置
     * @param migrator      非主源迁移动作（由 Flyway 条件配置注入）
     */
    public MultiDsFlywayOrchestrator(@NonNull DataSource dataSource, String primaryDsKey,
                                     List<String> migrateDsKeys, String locations,
                                     @NonNull BiConsumer<DataSource, String> migrator) {
        this.routingDataSource = dataSource instanceof DynamicRoutingDataSource routing ? routing : null;
        this.primaryDsKey = primaryDsKey;
        this.migrateDsKeys = migrateDsKeys;
        this.locations = (!StringUtils.hasText(locations) ? "classpath:db/migration" : locations);
        this.migrator = migrator;
    }

    /**
     * 全部单例就绪后做启动检查或注册。
     *
     * {@inheritDoc}
     */
    @Override
    public void afterSingletonsInstantiated() {
        if (Objects.isNull(migrateDsKeys) || migrateDsKeys.isEmpty()) {
            return;
        }
        for (String dsKey : migrateDsKeys) {
            migrate(dsKey);
        }
    }

    /**
     * @param dsKey 数据源 key
     */
    public void migrate(@NonNull String dsKey) {
        if (Objects.equals(dsKey, primaryDsKey)) {
            log.info("[scorpio] 数据源 {} 为主源——迁移由 SB 原生链路执行，编排器跳过", dsKey);
            return;
        }
        DataSource target = resolveTarget(dsKey);
        try {
            migrator.accept(target, locations);
            log.info("[scorpio] 数据源 {} 迁移编排完成（locations={}）", dsKey, locations);
        } catch (FrameworkException e) {
            throw e;
        } catch (RuntimeException e) {
            Throwable cause = Objects.nonNull(e.getCause()) ? e.getCause() : e;
            throw new FrameworkException(DataSourceReason.MULTI_DS_MIGRATION_FAILED,
                    "数据源 " + dsKey + " 迁移失败: " + cause.getMessage(), cause);
        }
    }

    private DataSource resolveTarget(String dsKey) {
        if (Objects.isNull(routingDataSource)) {
            throw new FrameworkException(DataSourceReason.DATASOURCE_REGISTER_FAILED,
                    "容器数据源不是动态路由类型，无法解析子源: " + dsKey, null);
        }
        DataSource target = routingDataSource.getDataSource(dsKey);
        if (Objects.isNull(target)) {
            throw new FrameworkException(DataSourceReason.DATASOURCE_REGISTER_FAILED,
                    "数据源未注册或不可达: " + dsKey, null);
        }
        return target;
    }
}
