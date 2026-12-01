package com.lvpb.scorpio.framework.expression.compile;

import cn.hutool.core.util.ObjectUtil;
import com.googlecode.aviator.Expression;
import com.lvpb.scorpio.framework.expression.config.ScorpioExpressionProperties;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 编译缓存（35 号 Q8——四元 key 有界 LRU + 命中率计数器）。
 *
 * <p><b>四元 key</b>：hash(表达式文本) + 函数集版本 + 白名单指纹 +
 * 引擎配置指纹——同文本不同白名单/配置不误命中；函数集版本为将来
 * 热替换形态预留防御（当前启动期锁定恒定）。</p>
 *
 * <p><b>模块内私有</b>（Q1-Ext 裁决）：编译产物为运行期动态生成类
 * （AviatorScript_xxx——进程间不可传输[本地实证 CNFE]），缓存语义是
 * 本地性能优化非分布式状态；CacheClient 受管通道无"只借 stats"口子
 * ——硬接要造伪缓存定义（显式优于隐式）。轻量计数器三计数自知输出。</p>
 *
 * @author lvpb
 */
public class CompileCache {

    private final int maxSize;
    private final Map<String, Expression> store;
    private final AtomicLong hits = new AtomicLong();
    private final AtomicLong misses = new AtomicLong();
    private final AtomicLong evictions = new AtomicLong();

    /**
     * 构造注入。
     *
     * @param properties 配置面（cache-max-size）
     */
    public CompileCache(ScorpioExpressionProperties properties) {
        this.maxSize = Math.max(properties.getCacheMaxSize(), 16);
        this.store = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Expression> eldest) {
                boolean remove = size() > maxSize;
                if (remove) {
                    evictions.incrementAndGet();
                }
                return remove;
            }
        };
    }

    /**
     * 读缓存（LRU 访问序维护）。
     *
     * @param key 四元 key
     * @return 编译产物（null=miss）
     */
    public synchronized Expression get(String key) {
        Expression expression = store.get(key);
        if (ObjectUtil.isNotNull(expression)) {
            hits.incrementAndGet();
        } else {
            misses.incrementAndGet();
        }
        return expression;
    }

    /**
     * 写缓存（超容量淘汰最旧）。
     *
     * @param key        四元 key
     * @param expression 编译产物
     */
    public synchronized void put(String key, Expression expression) {
        store.put(key, expression);
    }

    /**
     * 命中率统计（自知日志用）。
     *
     * @return 三计数描述
     */
    public String stats() {
        long hit = hits.get();
        long miss = misses.get();
        long total = hit + miss;
        String rate = total == 0 ? "n/a" : (hit * 100 / total) + "%";
        return "hits=" + hit + " misses=" + miss + " evictions=" + evictions.get()
                + " hitRate=" + rate + " size=" + store.size() + "/" + maxSize;
    }

    /**
     * 四元 key 构造。
     *
     * @param text              表达式文本
     * @param functionSetVersion 函数集版本
     * @param scopeFingerprint  白名单指纹
     * @param configFingerprint 引擎配置指纹
     * @return 缓存 key
     */
    public static String keyOf(String text, long functionSetVersion,
                               String scopeFingerprint, String configFingerprint) {
        return Integer.toHexString(text.hashCode()) + ":" + functionSetVersion
                + ":" + scopeFingerprint + ":" + configFingerprint;
    }
}
