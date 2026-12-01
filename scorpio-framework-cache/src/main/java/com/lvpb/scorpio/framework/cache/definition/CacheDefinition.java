package com.lvpb.scorpio.framework.cache.definition;

import com.lvpb.scorpio.framework.cache.identity.CacheScope;
import com.lvpb.scorpio.framework.cache.store.CacheMode;
import lombok.Builder;

import java.lang.reflect.Type;
import java.time.Duration;

/**
 * 缓存定义（24 号核心模型——类默认 + 方法覆盖的合成产物）
 *
 * <p><b>来源</b>：注解层由切面合成（类级 @ScorpioCacheConfig 默认 + 方法级覆盖）；
 * 编程层经 {@code CacheClient.register()} 直注。定义即策略唯一源（Q8 单源纪律）。</p>
 *
 * <p><b>校验</b>（注册期 fail-fast，Registrar 执行）：缓存名模式 / MULTI 强制
 * localTtl≤redisTtl / 同名定义十字段全等幂等、不等抛冲突（免疫旧平台"同名吞配置"
 * 与类型污染）。</p>
 *
 * <p>不可变（@Builder 构建后全字段 final）。</p>
 *
 * @param name         缓存名（定义身份——模式 [a-zA-Z0-9] 开头 2~128 位）
 * @param scope        身份隔离档（Q4 三档）
 * @param mode         存储模式（Q3 三模式）
 * @param redisTtl     L2 TTL（默认 30m）
 * @param localTtl     L1 TTL（默认 60s——MULTI/LOCAL 用）
 * @param localMaxSize L1 容量（默认 1000）
 * @param cacheNull    空值保护开关（默认 false 显式开——Q3）
 * @param nullTtl      空值信封 TTL（默认 30s）
 * @param sync         击穿互斥开关（默认 true——Q1/Q3 两平台空白补齐）
 * @param valueType    声明值类型（Q7——方法签名/注册给定，序列化类型保真锚）
 * @author lvpb
 */
@Builder
public record CacheDefinition(
        String name,
        CacheScope scope,
        CacheMode mode,
        Duration redisTtl,
        Duration localTtl,
        long localMaxSize,
        boolean cacheNull,
        Duration nullTtl,
        boolean sync,
        Type valueType) {

    /**
     * 默认构造辅助（注解属性缺失时兜底——与 @ScorpioCacheConfig 默认值一致）。
     *
     * @param name       缓存名
     * @param scope      身份档
     * @param mode       存储模式
     * @param valueType  值类型
     * @param redisTtl   L2 TTL
     * @param localTtl   L1 TTL
     * @param localMaxSize L1 容量
     * @param cacheNull  空值开关
     * @param nullTtl    空值 TTL
     * @param sync       击穿互斥开关
     * @return 缓存定义
     */
    @SuppressWarnings("checkstyle:ParameterNumber")
    public static CacheDefinition of(String name, CacheScope scope, CacheMode mode, Type valueType,
                                     Duration redisTtl, Duration localTtl, long localMaxSize,
                                     boolean cacheNull, Duration nullTtl, boolean sync) {
        return CacheDefinition.builder()
                .name(name)
                .scope(scope)
                .mode(mode)
                .valueType(valueType)
                .redisTtl(redisTtl)
                .localTtl(localTtl)
                .localMaxSize(localMaxSize)
                .cacheNull(cacheNull)
                .nullTtl(nullTtl)
                .sync(sync)
                .build();
    }
}
