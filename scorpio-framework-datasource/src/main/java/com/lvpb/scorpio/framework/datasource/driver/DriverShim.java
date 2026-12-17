package com.lvpb.scorpio.framework.datasource.driver;

import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverPropertyInfo;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.Properties;
import java.util.logging.Logger;

/**
 * 驱动代理类
 *
 * <p>解决 URLClassLoader 加载的驱动无法被 DriverManager 找到的问题。
 *
 * <p>原理：DriverManager.getConnection() 内部用 Class.forName 加载驱动，
 * 使用 DriverManager 自身的 ClassLoader（系统 ClassLoader），
 * 无法找到 URLClassLoader 加载的驱动。DriverShim 由系统 ClassLoader 加载，
 * DriverManager 能找到它；它内部 delegate 到真实驱动（由 URLClassLoader 加载）。
 *
 * @author lvpb
 * @since 2026-09-08
 */
public class DriverShim implements Driver {

    /** 真实驱动（由 URLClassLoader 加载） */
    private final Driver delegate;

    /**
     * 构造方法
     *
     * @param delegate 真实驱动
     */
    public DriverShim(Driver delegate) {
        this.delegate = delegate;
    }

    /**
     * 是否接受该 JDBC URL。
     *
     * {@inheritDoc}
     *
     * @param url 地址
     * @return 是否成立
     */
    @Override
    public boolean acceptsURL(String url) throws SQLException {
        return delegate.acceptsURL(url);
    }

    /**
     * 按 URL 建立数据库连接。
     *
     * {@inheritDoc}
     *
     * @param url 地址
     * @param info 信息
     * @return 结果
     */
    @Override
    public Connection connect(String url, Properties info) throws SQLException {
        return delegate.connect(url, info);
    }

    /**
     * 返回驱动主版本号。
     *
     * {@inheritDoc}
     *
     * @return 数值
     */
    @Override
    public int getMajorVersion() {
        return delegate.getMajorVersion();
    }

    /**
     * 返回驱动次版本号。
     *
     * {@inheritDoc}
     *
     * @return 数值
     */
    @Override
    public int getMinorVersion() {
        return delegate.getMinorVersion();
    }

    /**
     * 返回驱动连接属性。
     *
     * {@inheritDoc}
     *
     * @param url 地址
     * @param info 信息
     * @return 结果
     */
    @Override
    public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) throws SQLException {
        return delegate.getPropertyInfo(url, info);
    }

    /**
     * 是否符合 JDBC 规范。
     *
     * {@inheritDoc}
     *
     * @return 是否成立
     */
    @Override
    public boolean jdbcCompliant() {
        return delegate.jdbcCompliant();
    }

    /**
     * 返回父日志器。
     *
     * {@inheritDoc}
     *
     * @return 结果
     */
    @Override
    public Logger getParentLogger() throws SQLFeatureNotSupportedException {
        return delegate.getParentLogger();
    }
}
