package com.lvpb.scorpio.framework.cache.definition;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.cache.annotation.ScorpioCacheConfig;
import com.lvpb.scorpio.framework.cache.annotation.ScorpioCacheable;
import com.lvpb.scorpio.framework.cache.annotation.ScorpioCacheEvict;
import com.lvpb.scorpio.framework.cache.annotation.ScorpioCachePut;
import com.lvpb.scorpio.framework.cache.exception.CacheReason;
import com.lvpb.scorpio.framework.cache.identity.CacheScope;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.core.annotation.AnnotatedElementUtils;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 缓存定义合成器（24 号 Q5——类默认 + 方法覆盖的合成逻辑共享件）
 *
 * <p><b>双消费方</b>：切面运行期合成（首次拦截幂等注册）+ 装配期 Registrar 全量
 * 预注册（启动即管理端可见——批 8 评审补齐的启动预注册缺口）——同一合成逻辑
 * 单点维护。</p>
 *
 * <p><b>缓存键纪律</b>（批 8 评审真缺陷修复）：键为 {@code (Method, targetClass)}
 * 复合——同签名接口方法被多个实现类复用时，类注解（@ScorpioCacheConfig）不同
 * 不能串味（单 Method 键会把首个实现类的定义错误复用给后续实现类）。</p>
 *
 * @author lvpb
 */
public class CacheDefinitionResolver {

    private final ConcurrentMap<DefinitionKey, CacheDefinition> cache = new ConcurrentHashMap<>();

    /**
     * 合成缓存定义（幂等缓存）。
     *
     * @param method          具体方法（AopUtils 解析后的最具体方法）
     * @param targetClass     目标类（类注解来源——复合键组成部分）
     * @param methodCacheName 方法注解 cacheName（空=类默认；Put/Evict 传 null）
     * @param methodScope     方法级 scope 覆盖（UNDEFINED/ null=跟随类）
     * @param methodSync      方法级 sync（Cacheable 传注解值；Put/Evict 传 null=默认 true）
     * @return 缓存定义
     */
    public CacheDefinition resolve(Method method, Class<?> targetClass,
                                   @Nullable String methodCacheName,
                                   @Nullable CacheScope methodScope,
                                   @Nullable Boolean methodSync) {
        return cache.compute(new DefinitionKey(method, targetClass), (key, cached) -> {
            if (ObjectUtil.isNotNull(cached)) {
                return cached;
            }
            List<ScorpioCacheConfig> configs = List.copyOf(AnnotatedElementUtils
                    .findAllMergedAnnotations(targetClass, ScorpioCacheConfig.class));
            if (configs.isEmpty()) {
                throw new FrameworkException(CacheReason.CACHE_CONFIG_INVALID,
                        "方法 " + method.toGenericString()
                                + " 声明了缓存注解但类上无 @ScorpioCacheConfig 声明", null);
            }
            String cacheName = StrUtil.isNotBlank(methodCacheName)
                    ? methodCacheName
                    : configs.getFirst().name();
            ScorpioCacheConfig config = configs.stream()
                    .filter(c -> c.name().equals(cacheName))
                    .findFirst()
                    .orElseThrow(() -> new FrameworkException(CacheReason.CACHE_CONFIG_INVALID,
                            "方法注解指定的缓存名 " + cacheName + " 未在类上声明（@ScorpioCacheConfig）", null));
            CacheScope scope = ObjectUtil.isNotNull(methodScope) && methodScope != CacheScope.UNDEFINED
                    ? methodScope
                    : config.scope();
            boolean sync = ObjectUtil.isNull(methodSync) || methodSync;
            return CacheDefinition.of(
                    config.name(),
                    scope,
                    config.mode(),
                    method.getGenericReturnType(),
                    parseTtl(config.redisTtl(), "redisTtl"),
                    parseTtl(config.localTtl(), "localTtl"),
                    config.localMaxSize(),
                    config.cacheNull(),
                    parseTtl(config.nullTtl(), "nullTtl"),
                    sync);
        });
    }

    /**
     * 类注解扫描（Registrar 预注册用——列出类上全部缓存声明）。
     *
     * @param targetClass 目标类
     * @return 声明集（无声明空集）
     */
    public List<ScorpioCacheConfig> classConfigs(Class<?> targetClass) {
        return List.copyOf(AnnotatedElementUtils.findAllMergedAnnotations(
                targetClass, ScorpioCacheConfig.class));
    }

    /**
     * 方法三注解探测（Registrar 预注册用——是否有任一缓存注解）。
     *
     * @param method 方法
     * @return true 有缓存注解
     */
    public boolean hasCacheAnnotation(Method method) {
        return !AnnotatedElementUtils.findAllMergedAnnotations(method, ScorpioCacheable.class).isEmpty()
                || !AnnotatedElementUtils.findAllMergedAnnotations(method, ScorpioCachePut.class).isEmpty()
                || !AnnotatedElementUtils.findAllMergedAnnotations(method, ScorpioCacheEvict.class).isEmpty();
    }

    /**
     * 方法注解读取（合成优先值——Registrar 与切面同源）。
     *
     * @param method 方法
     * @return 注解三元（无对应注解为 null）
     */
    public MethodAnnotations methodAnnotations(Method method) {
        return new MethodAnnotations(
                AnnotatedElementUtils.findMergedAnnotation(method, ScorpioCacheable.class),
                AnnotatedElementUtils.findMergedAnnotation(method, ScorpioCachePut.class),
                List.copyOf(AnnotatedElementUtils.findAllMergedAnnotations(method, ScorpioCacheEvict.class)));
    }

    private Duration parseTtl(String ttl, String field) {
        try {
            return DurationStyle.detectAndParse(ttl);
        } catch (Exception e) {
            throw new FrameworkException(CacheReason.CACHE_CONFIG_INVALID,
                    "TTL 配置 " + field + "=" + ttl + " 非法（支持 24h/30m/30s——Spring DurationStyle）", e);
        }
    }

    /**
     * 合成缓存键（方法+目标类——类注解不串味）。
     *
     * @param method      方法
     * @param targetClass 目标类
     */
    private record DefinitionKey(Method method, Class<?> targetClass) {
    }

    /**
     * 方法三注解载体。
     *
     * @param cacheable 读缓存注解（可空）
     * @param put       写缓存注解（可空）
     * @param evicts    失效注解全量（Repeatable——预注册不漏多缓存失效）
     */
    public record MethodAnnotations(@Nullable ScorpioCacheable cacheable,
                                    @Nullable ScorpioCachePut put,
                                    List<ScorpioCacheEvict> evicts) {
    }
}