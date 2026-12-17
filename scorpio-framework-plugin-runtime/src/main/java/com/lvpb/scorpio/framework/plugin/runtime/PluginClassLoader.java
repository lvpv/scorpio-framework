package com.lvpb.scorpio.framework.plugin.runtime;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Objects;

/**
 * 插件类加载器。平台 API 与 JDK 走父加载器；其余先查插件 jar。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public class PluginClassLoader extends URLClassLoader {

    private static final String[] PARENT_FIRST = {
            "java.", "javax.", "jakarta.", "jdk.", "sun.",
            "org.springframework.", "org.slf4j.", "org.jspecify.",
            "com.lvpb.scorpio.framework.core.",
            "com.lvpb.scorpio.framework.plugin.",
            "com.lvpb.scorpio.framework.web."
    };

    /**
     * @param jarPath 插件 jar
     * @param parent  宿主类加载器
     * @throws IOException URL 转换失败
     */
    public PluginClassLoader(Path jarPath, ClassLoader parent) throws IOException {
        super(new URL[]{jarPath.toUri().toURL()}, parent);
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        synchronized (getClassLoadingLock(name)) {
            Class<?> loaded = findLoadedClass(name);
            if (Objects.nonNull(loaded)) {
                return loaded;
            }
            if (parentFirst(name)) {
                return super.loadClass(name, resolve);
            }
            try {
                Class<?> clazz = findClass(name);
                if (resolve) {
                    resolveClass(clazz);
                }
                return clazz;
            } catch (ClassNotFoundException ex) {
                return super.loadClass(name, resolve);
            }
        }
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param name 名称
     * @return 结果
     */
    @Override
    public URL getResource(String name) {
        if (!parentFirstResource(name)) {
            URL local = findResource(name);
            if (Objects.nonNull(local)) {
                return local;
            }
        }
        return super.getResource(name);
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param name 名称
     * @return 结果
     */
    @Override
    public Enumeration<URL> getResources(String name) throws IOException {
        if (!parentFirstResource(name)) {
            Enumeration<URL> local = findResources(name);
            if (local.hasMoreElements()) {
                return local;
            }
        }
        return super.getResources(name);
    }

    private static boolean parentFirst(String name) {
        for (String prefix : PARENT_FIRST) {
            if (name.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static boolean parentFirstResource(String name) {
        return parentFirst(name.replace('/', '.'));
    }

    /**
     * 供测试观察父加载器前缀，避免把整个 {@code com.lvpb.scorpio} 交给插件。
     *
     * @return 前缀
     */
    public static java.util.List<String> parentFirstPrefixes() {
        return Collections.unmodifiableList(new ArrayList<>(java.util.List.of(PARENT_FIRST)));
    }
}
