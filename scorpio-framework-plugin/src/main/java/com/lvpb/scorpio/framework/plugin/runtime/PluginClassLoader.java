package com.lvpb.scorpio.framework.plugin.runtime;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.plugin.constant.PluginConstants;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;

/**
 * 插件类加载器（38 号 Q5 三件套之一——child-first + 白名单 parent-first）。
 *
 * <p><b>双策略</b>（评审本地实证：String 身份一致=true 类不分裂）：</p>
 * <ul>
 *   <li><b>parent-first 白名单</b>：java、javax、jakarta、jdk、sun、
 *       com.lvpb.scorpio、org.springframework、org.slf4j、org.jspecify 前缀
 *       强制走宿主——插件与宿主共享平台 API 的类身份（路由器才能把请求/
 *       异常语义传递过去，防 ClassCastException）；</li>
 *   <li><b>child-first 其余</b>：插件自带依赖优先（插件用自己的 hutool 5.8
 *       不被迫用宿主的——依赖版本自由；纯 parent-first 会绑架插件依赖
 *       [宿主 guava 29 插件要 32 → NoClassDefFoundError]）。</li>
 * </ul>
 *
 * <p><b>泄漏诚实声明</b>（Q5 裁剪点登记第 3 项）：第三方库的静态缓存/
 * ThreadLocal/JDBC Driver 可能持类引用——卸载尽力清理+泄漏敏感插件走
 * PROCESS 通道（sidecar 根治）。</p>
 *
 * @author lvpb
 */
public class PluginClassLoader extends URLClassLoader {

    /**
     * 构造（插件 jar/目录的 URL 集）。
     *
     * @param urls   插件资源（jar 文件或 classes 目录）
     * @param parent 宿主类加载器
     */
    public PluginClassLoader(URL[] urls, ClassLoader parent) {
        super(urls, parent);
    }

    /**
     * 便捷构造（插件 jar 路径）。
     *
     * @param jarPath 插件 jar 路径
     * @param parent  宿主类加载器
     * @throws IOException URL 转换失败
     */
    public PluginClassLoader(Path jarPath, ClassLoader parent) throws IOException {
        this(new URL[]{jarPath.toUri().toURL()}, parent);
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        synchronized (getClassLoadingLock(name)) {
            Class<?> loaded = findLoadedClass(name);
            if (ObjectUtil.isNotNull(loaded)) {
                return loaded;
            }
            // parent-first 白名单：平台 API 强制走宿主（类身份不分裂）
            if (isParentFirst(name)) {
                return super.loadClass(name, resolve);
            }
            // child-first：插件自带依赖优先，找不到落宿主
            try {
                Class<?> clazz = findClass(name);
                if (resolve) {
                    resolveClass(clazz);
                }
                return clazz;
            } catch (ClassNotFoundException e) {
                return super.loadClass(name, resolve);
            }
        }
    }

    private boolean isParentFirst(String name) {
        for (String prefix : PluginConstants.PARENT_FIRST_PREFIXES) {
            if (name.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
