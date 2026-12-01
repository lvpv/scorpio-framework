package com.lvpb.scorpio.framework.datasource.migration;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.dynamic.datasource.DynamicRoutingDataSource;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.datasource.exception.DataSourceReason;
import java.util.List;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;

/**
 * 多库迁移编排器（15 号规格 Q-D06——D 裁决的 datasource 半边）
 *
 * <p><b>指挥权分工</b>：主源迁移永远由 SB 原生链路执行（mybatis 传递的
 * starter-flyway 自动跑）；本编排器只负责 <b>非主源</b>——遍历
 * {@code scorpio.datasource.flyway.migrate-ds} 清单逐库构建独立 Flyway 实例，
 * 并公开显式增量 API（动态接入的租户库/平台数据源注册后由调用方调用）。</p>
 *
 * <p><b>注册≠迁移</b>（存量库/只读接入保护）：动态源注册后不会自动迁移，
 * 必须显式调用 {@link #migrate(String)}。</p>
 *
 * <p>Forge 三条生产经验为每库默认（15 号 Q-D06 吸收）：
 * {@code baselineOnMigrate=true}（存量库接管不炸）/ {@code failOnMissingLocations=true}
 * （目录配错 fail-fast 不静默）/ {@code placeholderReplacement=false}（${} 免疫）。
 * 版本表名跟随标准 {@code flyway_schema_history}（与主源一致，不引入配置分裂）。</p>
 *
 * @author lvpb
 */
public class MultiDsFlywayOrchestrator implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(MultiDsFlywayOrchestrator.class);

    /**
     * 动态路由数据源（取子源用；非动态路由环境为 null——编排器降级为不可用）
     */
    private final DynamicRoutingDataSource routingDataSource;

    /**
     * 主源 key（防御性跳过——主源归 SB 原生，防重复执行）
     */
    private final String primaryDsKey;

    /**
     * 编排迁移的源清单（migrate-ds）
     */
    private final List<String> migrateDsKeys;

    /**
     * 迁移脚本位置（默认与主源共用 classpath:db/migration——同构语义）
     */
    private final String locations;

    /**
     * 构造注入。
     *
     * @param dataSource    容器数据源（DynamicRoutingDataSource，dynamic-ds 引入时为路由实现）
     * @param primaryDsKey  主源 key（spring.datasource.dynamic.primary，未配置时为 master）
     * @param migrateDsKeys 编排迁移清单（scorpio.datasource.flyway.migrate-ds）
     * @param locations     脚本位置（scorpio.datasource.flyway.locations）
     */
    public MultiDsFlywayOrchestrator(@NonNull DataSource dataSource, String primaryDsKey,
                                     List<String> migrateDsKeys, String locations) {
        this.routingDataSource = dataSource instanceof DynamicRoutingDataSource routing ? routing : null;
        this.primaryDsKey = primaryDsKey;
        this.migrateDsKeys = migrateDsKeys;
        this.locations = StrUtil.blankToDefault(locations, "classpath:db/migration");
    }

    /**
     * 启动期全量：单例就绪后（流量前）逐库执行清单迁移。
     */
    @Override
    public void afterSingletonsInstantiated() {
        if (CollUtil.isEmpty(migrateDsKeys)) {
            return;
        }
        for (String dsKey : migrateDsKeys) {
            migrate(dsKey);
        }
    }

    /**
     * 对指定源执行迁移（启动清单全量与动态增量共用本入口）。
     *
     * <p>主源防御性跳过（SB 原生已跑，防重复执行与误导日志）。</p>
     *
     * @param dsKey 数据源 key
     * @throws FrameworkException 迁移失败（MULTI_DS_MIGRATION_FAILED，消息带库名定位）
     */
    public void migrate(@NonNull String dsKey) {
        if (StrUtil.equals(dsKey, primaryDsKey)) {
            log.info("[scorpio] 数据源 {} 为主源——迁移由 SB 原生链路执行，编排器跳过", dsKey);
            return;
        }
        DataSource target = resolveTarget(dsKey);
        try {
            Flyway flyway = Flyway.configure()
                    .dataSource(target)
                    .locations(locations)
                    .baselineOnMigrate(true)
                    .failOnMissingLocations(true)
                    .placeholderReplacement(false)
                    .load();
            flyway.migrate();
            log.info("[scorpio] 数据源 {} 迁移编排完成（locations={}）", dsKey, locations);
        } catch (Exception e) {
            throw new FrameworkException(DataSourceReason.MULTI_DS_MIGRATION_FAILED,
                    "数据源 " + dsKey + " 迁移失败: " + e.getMessage(), e);
        }
    }

    /**
     * 解析目标子源（路由数据源缺位或 key 未注册时报清晰错误）。
     *
     * @param dsKey 数据源 key
     * @return 子源
     */
    private DataSource resolveTarget(String dsKey) {
        if (ObjectUtil.isNull(routingDataSource)) {
            throw new FrameworkException(DataSourceReason.DATASOURCE_REGISTER_FAILED,
                    "容器数据源不是动态路由类型，无法解析子源: " + dsKey, null);
        }
        DataSource target = routingDataSource.getDataSource(dsKey);
        if (ObjectUtil.isNull(target)) {
            throw new FrameworkException(DataSourceReason.DATASOURCE_REGISTER_FAILED,
                    "数据源未注册或不可达: " + dsKey, null);
        }
        return target;
    }
}
