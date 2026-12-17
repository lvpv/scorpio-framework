package com.lvpb.scorpio.framework.datasource.driver;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * JDBC 驱动动态加载器
 *
 * <p>管理用户上传的 JDBC 驱动 JAR 包的生命周期：
 * 加载（URLClassLoader）→ 注册（DriverManager via DriverShim）→ 缓存 → 注销。
 *
 * <p>每种数据库类型（dbType）对应一个独立的 URLClassLoader，驱动之间互相隔离。
 *
 * @author lvpb
 * @since 2026-09-08
 */
public class DriverLoader {

    /** 驱动缓存：dbType → ClassLoader */
    private final Map<String, URLClassLoader> driverCache = new ConcurrentHashMap<>();

    /** 本实例注册的 DriverShim 记录（仅注销本实例注册的，不影响其他 dbType 的驱动） */
    private final Map<String, DriverShim> registeredDrivers = new ConcurrentHashMap<>();

    /**
     * 加载 JDBC 驱动 JAR
     *
     * <p>如果该 dbType 的驱动已加载，直接返回缓存的 ClassLoader。
     * 否则创建 URLClassLoader，加载驱动类，通过 DriverShim 注册到 DriverManager。
     *
     * @param jarPath     JAR 文件路径
     * @param driverClass 驱动类名（如 oracle.jdbc.OracleDriver）
     * @param dbType      数据库类型标识（如 oracle / sqlserver / mongodb）
     * @return 对应的 ClassLoader
     * @throws Exception 加载失败时抛出
     */
    public URLClassLoader loadDriver(String jarPath, String driverClass, String dbType)
            throws Exception {
        if (driverCache.containsKey(dbType)) {
            return driverCache.get(dbType);
        }
        File jarFile = new File(jarPath);
        URL[] urls = {jarFile.toURI().toURL()};
        URLClassLoader classLoader = new URLClassLoader(urls, ClassLoader.getSystemClassLoader());

        // 通过 ClassLoader 加载驱动类
        Class<?> clazz = classLoader.loadClass(driverClass);
        Driver driver = (Driver) clazz.getDeclaredConstructor().newInstance();
        // 用 DriverShim 包装后注册（解决 URLClassLoader 可见性问题）
        DriverShim shim = new DriverShim(driver);
        DriverManager.registerDriver(shim);
        // 记录本实例注册的 DriverShim，供 unloadDriver 精确注销
        registeredDrivers.put(dbType, shim);

        driverCache.put(dbType, classLoader);
        return classLoader;
    }

    /**
     * 获取已加载驱动的 ClassLoader
     *
     * @param dbType 数据库类型标识
     * @return ClassLoader，未加载返回 null
     */
    public URLClassLoader getClassLoader(String dbType) {
        return driverCache.get(dbType);
    }

    /**
     * 注销驱动（删除外部数据源时调用）
     *
     * <p>从 DriverManager 注销 DriverShim，关闭 URLClassLoader，移除缓存。
     * 仅注销本实例注册的 DriverShim，不影响其他 dbType 的驱动。
     *
     * @param dbType 数据库类型标识
     */
    public void unloadDriver(String dbType) {
        URLClassLoader classLoader = driverCache.remove(dbType);
        if (Objects.nonNull(classLoader)) {
            try {
                DriverShim shim = registeredDrivers.remove(dbType);
                if (Objects.nonNull(shim)) {
                    DriverManager.deregisterDriver(shim);
                }
                classLoader.close();
            } catch (SQLException | IOException e) {
                // 注销失败不影响主流程
            }
        }
    }

    /**
     * 驱动是否已加载
     *
     * @param dbType 数据库类型标识
     * @return true=已加载
     */
    public boolean isLoaded(String dbType) {
        return driverCache.containsKey(dbType);
    }
}