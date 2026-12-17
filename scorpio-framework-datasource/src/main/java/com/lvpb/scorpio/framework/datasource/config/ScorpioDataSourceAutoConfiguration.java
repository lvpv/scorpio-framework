package com.lvpb.scorpio.framework.datasource.config;

import com.baomidou.dynamic.datasource.DynamicRoutingDataSource;
import com.lvpb.scorpio.framework.datasource.manager.DruidDataSourceCreator;
import com.lvpb.scorpio.framework.datasource.database.DatabaseRegistry;
import com.lvpb.scorpio.framework.datasource.database.AbstractDatabase;
import com.lvpb.scorpio.framework.datasource.database.impl.DMDatabase;
import com.lvpb.scorpio.framework.datasource.database.impl.KingbaseDatabase;
import com.lvpb.scorpio.framework.datasource.database.impl.MySQLDatabase;
import com.lvpb.scorpio.framework.datasource.database.impl.OracleDatabase;
import com.lvpb.scorpio.framework.datasource.database.impl.PostgreSQLDatabase;
import com.lvpb.scorpio.framework.datasource.database.impl.SQLServerDatabase;
import com.lvpb.scorpio.framework.datasource.driver.DriverLoader;
import com.lvpb.scorpio.framework.datasource.manager.DynamicDataSourceTaskDecorator;
import com.lvpb.scorpio.framework.datasource.manager.DataSourceLifecycle;
import com.lvpb.scorpio.framework.datasource.manager.DynamicDataSourceManager;
import com.lvpb.scorpio.framework.datasource.driver.DriverWhitelistRegistry;
import com.lvpb.scorpio.framework.datasource.config.ScorpioDataSourceProperties;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import javax.sql.DataSource;
import java.util.List;
import java.util.Objects;

import lombok.extern.slf4j.Slf4j;

/**
 * 数据源模块唯一配置类
 *
 * <p>条件加载规则：scorpio.datasource.enabled=true（默认开启）时加载。
 *
 * <p>仅注册纯数据源管理能力（创建器/驱动加载器/生命周期管理器），
 * 租户路由相关逻辑在 framework-tenant 模块。</p>
 *
 * @author lvpb
 * @date 2026-09-08
 */
@Slf4j
@AutoConfiguration
@AutoConfigureAfter(name = "com.baomidou.dynamic.datasource.spring.boot.autoconfigure.DynamicDataSourceAutoConfiguration")
@EnableConfigurationProperties({ScorpioDataSourceProperties.class})
@ConditionalOnProperty(prefix = "scorpio.datasource", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ScorpioDataSourceAutoConfiguration implements InitializingBean {

    /**
     * 内置数据库适配器列表
     */
    private static final AbstractDatabase[] BUILTIN_DATABASES = {
            new MySQLDatabase(),
            new OracleDatabase(),
            new PostgreSQLDatabase(),
            new SQLServerDatabase(),
            new DMDatabase(),
            new KingbaseDatabase()
    };

    /**
     * 用户自定义数据库适配器（通过 Spring Bean 注册）
     */
    private final List<AbstractDatabase> customDatabases;

    /**
     * 模块配置面（白名单种子来源）
     */
    private final ScorpioDataSourceProperties properties;

    /**
     * 构造方法
     *
     * @param customDatabases 用户自定义的 AbstractDatabase Bean 列表（可为空）
     * @param properties      模块配置面（非 null）
     */
    public ScorpioDataSourceAutoConfiguration(List<AbstractDatabase> customDatabases,
                                             ScorpioDataSourceProperties properties) {
        this.customDatabases = customDatabases;
        this.properties = properties;
    }

    /**
     * 容器初始化后注册所有数据库适配器
     *
     * <p>内置适配器先注册，用户自定义适配器后注册（覆盖同名 DbType）。
     */
    @Override
    public void afterPropertiesSet() {
        for (AbstractDatabase db : BUILTIN_DATABASES) {
            DatabaseRegistry.registerBuiltin(db);
        }
        for (AbstractDatabase db : customDatabases) {
            DatabaseRegistry.registerCustom(db);
        }
        log.info("[scorpio] datasource 已装配（内置数据库适配器: {} | 自定义适配器: {} | 驱动白名单种子: {} 项）",
                BUILTIN_DATABASES.length,
                Objects.isNull(customDatabases) ? 0 : customDatabases.size(),
                Objects.isNull(properties.getDriverWhitelist()) ? 0 : properties.getDriverWhitelist().size());
    }

    /**
     * Druid 数据源创建器
     *
     * <p>Bean 名称使用 framework 前缀，避免与 dynamic-datasource 库自带的
     * {@code druidDataSourceCreator} Bean 冲突。
     *
     * @param properties 数据源配置属性
     * @return DruidDataSourceCreator 实例
     */
    @Bean(name = "scorpioDruidDataSourceCreator")
    @ConditionalOnMissingBean
    public DruidDataSourceCreator druidDataSourceCreator(ScorpioDataSourceProperties properties) {
        return new DruidDataSourceCreator(properties);
    }

    /**
     * JDBC 驱动动态加载器
     *
     * @return DriverLoader 实例
     */
    @Bean
    @ConditionalOnMissingBean
    public DriverLoader driverLoader() {
        return new DriverLoader();
    }

    /**
     * 动态数据源生命周期管理器
     *
     * <p>注入 {@link DataSource}（dynamic-datasource 注册的 Bean 声明类型为 DataSource，
     * 实际实现类为 {@link DynamicRoutingDataSource}），内部转型使用。
     *
     * @param dataSource     dynamic-datasource 注册的数据源
     * @param creator         Druid 数据源创建器
     * @return DynamicDataSourceManager 实例
     */
    @Bean
    @ConditionalOnBean(DataSource.class)
    @ConditionalOnMissingBean
    public DynamicDataSourceManager dynamicDataSourceManager(DataSource dataSource, DruidDataSourceCreator creator) {
        return new DynamicDataSourceManager(dataSource, creator);
    }

    /**
     * 数据源生命周期管理（优雅停机）
     *
     * @param dataSourceManager 数据源管理器
     * @return DataSourceLifecycle 实例
     */
    @Bean
    @ConditionalOnMissingBean
    public DataSourceLifecycle dataSourceLifecycle(DynamicDataSourceManager dataSourceManager) {
        return new DataSourceLifecycle(dataSourceManager);
    }

    /**
     * 数据源感知线程池 —— 跨线程传递数据源标识
     *
     * <p>仅此线程池自动传播数据源上下文，其他线程池不受影响。
     * 使用方式：{@code @Async("dsAwareExecutor")} 或手动注入使用。
     *
     * @param properties 数据源配置属性
     * @return ThreadPoolTaskExecutor 实例
     */
    @Bean(name = "dsAwareExecutor")
    @ConditionalOnMissingBean(name = "dataSourceAwareExecutor")
    public ThreadPoolTaskExecutor dataSourceAwareExecutor(ScorpioDataSourceProperties properties) {
        ScorpioDataSourceProperties.Executor exec = properties.getExecutor();
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(exec.getCorePoolSize());
        executor.setMaxPoolSize(exec.getMaxPoolSize());
        executor.setQueueCapacity(exec.getQueueCapacity());
        executor.setThreadNamePrefix(exec.getThreadNamePrefix());
        executor.setTaskDecorator(new DynamicDataSourceTaskDecorator());
        return executor;
    }

    /**
     * 驱动准入白名单注册表（Q-D04：运行时注册表，空即放行配置即执法；
     * 持久化归平台业务，启动灌回——平台管理端 register API 动态登记）。
     *
     * @return 白名单注册表
     */
    @Bean
    @ConditionalOnMissingBean
    public DriverWhitelistRegistry driverWhitelistRegistry() {
        DriverWhitelistRegistry registry = new DriverWhitelistRegistry();
        // 白名单种子灌入（Q-D04：yml 类型名 → DatabaseRegistry 补全三元组 → 运行时注册表；
        // 本方法内完成以解装配类自引用循环——动态接入的第七库由管理端 register API
        // 登记，持久化归平台业务）
        for (String type : properties.getDriverWhitelist()) {
            AbstractDatabase db = DatabaseRegistry.get(
                    com.baomidou.mybatisplus.annotation.DbType.valueOf(type.trim().toUpperCase(java.util.Locale.ROOT)));
            registry.register(db.getTypeName(), db.getDefaultDriver(), db.getUrlPrefix());
        }
        return registry;
    }

    /**
     * Flyway 多库编排：嵌套隔离，无 flyway-core 时不加载编排类。
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(org.flywaydb.core.Flyway.class)
    @ConditionalOnProperty(prefix = "scorpio.datasource.flyway", name = "enabled", havingValue = "true")
    static class MultiDsFlywayConfiguration {

        /**
         * @param dataSource  路由数据源
         * @param environment 环境
         * @param properties  模块配置
         * @return 编排器
         */
        @Bean
        public com.lvpb.scorpio.framework.datasource.migration.MultiDsFlywayOrchestrator multiDsFlywayOrchestrator(
                DataSource dataSource,
                org.springframework.core.env.Environment environment,
                ScorpioDataSourceProperties properties) {
            String primary = environment.getProperty("spring.datasource.dynamic.primary", "master");
            return new com.lvpb.scorpio.framework.datasource.migration.MultiDsFlywayOrchestrator(
                    dataSource, primary,
                    properties.getFlyway().getMigrateDs(), properties.getFlyway().getLocations(),
                    (ds, locations) -> org.flywaydb.core.Flyway.configure()
                            .dataSource(ds)
                            .locations(locations)
                            .baselineOnMigrate(true)
                            .failOnMissingLocations(true)
                            .placeholderReplacement(false)
                            .load()
                            .migrate());
        }
    }
}
