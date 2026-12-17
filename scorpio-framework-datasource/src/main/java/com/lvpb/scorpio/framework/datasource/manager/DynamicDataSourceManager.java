package com.lvpb.scorpio.framework.datasource.manager;

import com.baomidou.dynamic.datasource.DynamicRoutingDataSource;
import com.lvpb.scorpio.framework.datasource.constant.DataSourceConstants;
import com.lvpb.scorpio.framework.datasource.manager.DruidDataSourceCreator;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.datasource.exception.DataSourceReason;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import javax.sql.DataSource;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.util.StringUtils;

/**
 * 动态数据源生命周期管理器
 *
 * <p>封装 dynamic-datasource 的 DynamicRoutingDataSource，
 * 提供数据源的动态注册、注销、查询和健康检查能力。
 * 供 tenant 模块（租户路由）和 connector 模块（外部数据源）调用。
 *
 * @author lvpb
 * @since 2026-09-08
 */
@Slf4j
public class DynamicDataSourceManager {

    /** 动态路由数据源*/
    @Getter
    private final DynamicRoutingDataSource routingDataSource;

    /** Druid 数据源创建器 */
    private final DruidDataSourceCreator creator;

    /**
     * per-key 锁容器 ——确保同一数据源的并发创建只执行一次
     * <p>
     * 不同 dsKey 之间不互斥（租户 A 创建数据源不影响租户 B），
     * 同一 dsKey 并发创建只有一个执行 create()。
     * 创建完成后锁对象移除，避免内存泄漏。
     */
    private final Map<String, Object> dsKeyLocks = new ConcurrentHashMap<>();

    /**
     * 构造方法
     *
     * <p>Spring 注入的 {@link DataSource} 实际实现类为 {@link DynamicRoutingDataSource}
     * （dynamic-datasource 注册的 Bean 声明类型为 DataSource 接口），此处转型保存。
     *
     * @param dataSource dynamic-datasource 注册的数据源（实际为 DynamicRoutingDataSource）
     * @param creator    Druid 数据源创建器
     * @throws FrameworkException 注入的 DataSource 不是 DynamicRoutingDataSource 时抛出
     */
    public DynamicDataSourceManager(DataSource dataSource,
                                    DruidDataSourceCreator creator) {
        if (!(dataSource instanceof DynamicRoutingDataSource dynamicRoutingDataSource)) {
            throw new FrameworkException(
                    DataSourceReason.DATASOURCE_REGISTER_FAILED,
                    "DynamicDataSourceManager 要求 DataSource 实现类为 DynamicRoutingDataSource，"
                            + "实际类型: " + dataSource.getClass().getName());
        }
        this.routingDataSource = dynamicRoutingDataSource;
        this.creator = creator;
    }

    /**
     * 动态注册数据源（内置驱动）
     *
     * @param dsKey    数据源名称
     * @param url      JDBC URL
     * @param username 用户名
     * @param password 密码（明文）
     * @param driver   驱动类名
     */
    public void addDataSource(String dsKey, String url, String username,
                              String password, String driver) {
        addDataSource(dsKey, url, username, password, driver, null, null);
    }

    /**
     * 动态注册数据源（内置驱动，带连接池参数）
     *
     * @param dsKey      数据源名称
     * @param url        JDBC URL
     * @param username   用户名
     * @param password   密码（明文）
     * @param driver     驱动类名
     * @param poolParams 连接池参数（null 时回退到全局默认值）
     */
    public void addDataSource(String dsKey, String url, String username,
                              String password, String driver,
                              DruidDataSourceCreator.PoolParams poolParams) {
        addDataSource(dsKey, url, username, password, driver, poolParams, null);
    }

    /**
     * 动态注册数据源（外部驱动模式，带连接池参数）
     *
     * <p>并发保护：per-key 锁 + double-check，确保同一数据源的并发创建只执行一次。
     * 不同 dsKey 之间不互斥，同一 dsKey 并发只有一个执行 create()。
     *
     * @param dsKey       数据源名称
     * @param url         JDBC URL
     * @param username    用户名
     * @param password    密码（明文）
     * @param driverClass 驱动类名
     * @param poolParams  连接池参数（null 时回退到全局默认值）
     * @param classLoader 外部驱动的 ClassLoader（null 表示内置驱动）
     */
    public void addDataSource(String dsKey, String url, String username,
                              String password, String driverClass,
                              DruidDataSourceCreator.PoolParams poolParams,
                              ClassLoader classLoader) {
        // fast path：已存在直接返回
        if (routingDataSource.getDataSources().containsKey(dsKey)) {
            return;
        }
        // per-key lock：同一 dsKey 串行创建，不同 dsKey 并行创建
        Object lock = dsKeyLocks.computeIfAbsent(dsKey, k -> new Object());
        try {
            synchronized (lock) {
                // double-check：进入锁后再次确认
                if (routingDataSource.getDataSources().containsKey(dsKey)) {
                    return;
                }
                DataSource ds = creator.create(url, username, password, driverClass, classLoader, poolParams);
                routingDataSource.addDataSource(dsKey, ds);
                log.info("[scorpio][datasource] 动态数据源注册成功: {}", dsKey);
            }
        } finally {
            dsKeyLocks.remove(dsKey);
        }
    }

    /**
     * 注销数据源
     *
     * @param dsKey 数据源名称
     */
    public void removeDataSource(String dsKey) {
        routingDataSource.removeDataSource(dsKey);
    }

    /**
     * 查询已注册的数据源名称列表
     *
     * @return 数据源名称集合
     */
    public Set<String> listDataSourceKeys() {
        return routingDataSource.getDataSources().keySet();
    }

    /**
     * 数据源是否存在
     *
     * @param dsKey 数据源名称
     * @return true=存在
     */
    public boolean hasDataSource(String dsKey) {
        return routingDataSource.getDataSources().containsKey(dsKey);
    }

    /**
     * 关闭所有已注册的数据源
     *
     * <p>用于 SmartLifecycle 优雅停机场景，逐一注销所有动态数据源（含 Master + 租户 + 外部）。
     */
    public void closeAll() {
        Set<String> keys = new HashSet<>(routingDataSource.getDataSources().keySet());
        for (String key : keys) {
            try {
                removeDataSource(key);
            } catch (Exception e) {
                log.warn("[scorpio][datasource] 关闭数据源 [{}] 时发生异常: {}", key, e.getMessage());
            }
        }
    }

    /**
     * 连接池参数校验（注册数据源前强制校验，不合法直接抛异常）
     *
     * <p>参数约束：
     * <ul>
     *   <li>maxWait ≤ 30000ms（30 秒）——超过大概率连接池耗尽或 DB 不可达，快速失败更安全</li>
     *   <li>maxActive ≥ minIdle</li>
     *   <li>initialSize ≤ maxActive</li>
     *   <li>maxActive ≥ 1</li>
     *   <li>testWhileIdle=true 时必须配置 validationQuery</li>
     * </ul>
     *
     * @param initialSize 初始连接数
     * @param minIdle     最小空闲连接
     * @param maxActive   最大活跃连接
     * @param maxWait     获取连接超时（毫秒）
     * @param testWhileIdle 是否空闲检测
     * @param validationQuery 有效性检测 SQL
     * @throws FrameworkException 参数不合法时抛出
     */
    public void validatePoolParams(int initialSize, int minIdle, int maxActive,
                                   long maxWait, boolean testWhileIdle, String validationQuery) {
        if (maxWait > DataSourceConstants.MAX_MAX_WAIT) {
            throw new FrameworkException(DataSourceReason.POOL_CONFIG_INVALID, "连接池参数校验失败：maxWait=" + maxWait
                    + "ms 超过上限 30000ms（30s），过长的等待会阻塞业务线程");
        }
        if (maxActive < minIdle) {
            throw new FrameworkException(DataSourceReason.POOL_CONFIG_INVALID, "连接池参数校验失败：maxActive("
                    + maxActive + ") 不能小于 minIdle(" + minIdle + ")");
        }
        if (initialSize > maxActive) {
            throw new FrameworkException(DataSourceReason.POOL_CONFIG_INVALID, "连接池参数校验失败：initialSize("
                    + initialSize + ") 不能超过 maxActive(" + maxActive + ")");
        }
        if (maxActive < 1) {
            throw new FrameworkException(DataSourceReason.POOL_CONFIG_INVALID, "连接池参数校验失败：maxActive 至少为 1");
        }
        if (testWhileIdle && (!StringUtils.hasText(validationQuery))) {
            throw new FrameworkException(DataSourceReason.POOL_CONFIG_INVALID, "连接池参数校验失败：testWhileIdle=true 时必须配置 validationQuery");
        }
    }
}