package com.lvpb.scorpio.framework.datasource.manager;

import com.alibaba.druid.pool.DruidDataSource;
import com.lvpb.scorpio.framework.datasource.driver.DriverShim;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.datasource.exception.DataSourceReason;
import com.lvpb.scorpio.framework.datasource.config.ScorpioDataSourceProperties;
import lombok.Data;

import javax.sql.DataSource;
import java.sql.Driver;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Optional;

/**
 * Druid 数据源创建器
 *
 * <p>统一创建 DruidDataSource，确保所有动态创建的数据源
 * （租户/外部数据源）使用一致的连接池参数和过滤器配置。
 *
 * <p>支持两种驱动加载方式：
 * <ol>
 *   <li>内置驱动：通过 driverClassName 反射加载（系统 ClassLoader）</li>
 *   <li>外部驱动：通过指定 ClassLoader 加载用户上传的 JDBC 驱动 JAR</li>
 * </ol>
 *
 * @author lvpb
 * @since 2026-09-08
 */
public class DruidDataSourceCreator {

    /** 数据源配置属性（动态创建数据源的默认参数模板） */
    private final ScorpioDataSourceProperties properties;

    /**
     * 构造方法
     *
     * @param properties 数据源配置属性
     */
    public DruidDataSourceCreator(ScorpioDataSourceProperties properties) {
        this.properties = properties;
    }

    /**
     * 创建 Druid 数据源（内置驱动，全局默认池参数）
     *
     * @param url             JDBC URL
     * @param username        用户名
     * @param password        密码（明文，调用方负责解密）
     * @param driverClassName 驱动类名
     * @return 已初始化的 DruidDataSource
     */
    public DataSource create(String url, String username, String password, String driverClassName) {
        return create(url, username, password, driverClassName, null, null);
    }

    /**
     * 创建 Druid 数据源（支持外部驱动，全局默认池参数）
     *
     * @param url             JDBC URL
     * @param username        用户名
     * @param password        密码（明文，调用方负责解密）
     * @param driverClassName 驱动类名
     * @param classLoader     外部驱动的 ClassLoader（null 表示使用内置驱动）
     * @return 已初始化的 DruidDataSource
     */
    public DataSource create(String url, String username, String password,
                             String driverClassName, ClassLoader classLoader) {
        return create(url, username, password, driverClassName, classLoader, null);
    }

    /**
     * 创建 Druid 数据源（支持外部驱动 + 连接池参数覆盖）
     *
     * <p>poolParams 中非 null 字段覆盖全局 {@link ScorpioDataSourceProperties.Defaults} 默认值，
     * null 字段回退到全局默认值。
     *
     * @param url             JDBC URL
     * @param username        用户名
     * @param password        密码（明文，调用方负责解密）
     * @param driverClassName 驱动类名
     * @param classLoader     外部驱动的 ClassLoader（null 表示使用内置驱动）
     * @param poolParams      连接池参数（null 表示使用全局默认值）
     * @return 已初始化的 DruidDataSource
     */
    public DataSource create(String url, String username, String password,
                             String driverClassName, ClassLoader classLoader,
                             PoolParams poolParams) {
        DruidDataSource ds = new DruidDataSource();
        ds.setUrl(url);
        ds.setUsername(username);
        ds.setPassword(password);

        if (Objects.nonNull(classLoader)) {
            // 外部驱动：用指定 ClassLoader 加载驱动类，通过 DriverShim 注册
            try {
                Class<?> driverClass = classLoader.loadClass(driverClassName);
                Driver driver = (Driver) driverClass.getDeclaredConstructor().newInstance();
                ds.setDriver(new DriverShim(driver));
            } catch (ReflectiveOperationException e) {
                throw new FrameworkException(DataSourceReason.DRIVER_LOAD_FAILED, "外部驱动加载失败: " + e.getMessage(), e);
            }
        } else {
            // 内置驱动：直接用类名
            ds.setDriverClassName(driverClassName);
        }

        // 连接池参数：poolParams 优先，兜底全局默认值
        ScorpioDataSourceProperties.Defaults defaults = properties.getDefaults();
        PoolParams params = Optional.ofNullable(poolParams).orElse(new PoolParams());
        ds.setInitialSize(Objects.requireNonNullElse(params.getInitialSize(), defaults.getInitialSize()));
        ds.setMinIdle(Objects.requireNonNullElse(params.getMinIdle(), defaults.getMinIdle()));
        ds.setMaxActive(Objects.requireNonNullElse(params.getMaxActive(), defaults.getMaxActive()));
        ds.setMaxWait(Objects.requireNonNullElse(params.getMaxWait(), defaults.getMaxWait()));
        ds.setTestWhileIdle(Objects.requireNonNullElse(params.getTestWhileIdle(), defaults.isTestWhileIdle()));
        ds.setValidationQuery(Objects.requireNonNullElse(params.getValidationQuery(), defaults.getValidationQuery()));
        try {
            // filters 固定为 stat,wall,slf4j（与全局 druid 配置一致）
            ds.setFilters("stat,wall,slf4j");
            ds.init();
        } catch (SQLException e) {
            throw new FrameworkException(DataSourceReason.DATASOURCE_REGISTER_FAILED, "DruidDataSource 初始化失败: " + e.getMessage(), e);
        }
        return ds;
    }

    /**
     * 连接池参数 DTO（支持动态数据源覆盖）
     *
     * <p>null 字段表示使用全局 {@link ScorpioDataSourceProperties.Defaults} 默认值。
     *
     * @author lvpb
     * @date 2026-09-08
     */
    @Data
    public static class PoolParams {

        /** 初始连接数（null=使用全局默认值） */
        private Integer initialSize;

        /** 最小空闲连接（null=使用全局默认值） */
        private Integer minIdle;

        /** 最大活跃连接（null=使用全局默认值） */
        private Integer maxActive;

        /** 获取连接超时毫秒（null=使用全局默认值） */
        private Long maxWait;

        /** 空闲时检测连接有效性（null=使用全局默认值） */
        private Boolean testWhileIdle;

        /** 连接有效性检测 SQL（null=使用全局默认值） */
        private String validationQuery;
    }
}