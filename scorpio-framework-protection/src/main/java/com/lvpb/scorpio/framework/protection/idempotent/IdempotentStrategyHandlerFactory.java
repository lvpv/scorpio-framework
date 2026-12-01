package com.lvpb.scorpio.framework.protection.idempotent;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.protection.config.ScorpioProtectionProperties;
import com.lvpb.scorpio.framework.cache.client.CacheClient;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RedissonClient;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.EnumMap;
import java.util.Map;

/**
 * 幂等策略 Handler 工厂（25 号 Q3——单例 Map + fail-fast 穷举校验）
 *
 * <p><b>fail-fast 纪律</b>（修 forge 坑：handler 缺失 warn 后放行）：构建期
 * 按策略枚举穷举——任一策略无 Handler 即启动失败（防护静默失效零容忍）。</p>
 *
 * <p>Handler <b>无状态单例</b>（注解参数随调用走——SPI 重构裁决）；TOKEN_REQUIRED
 * 委托 RETURN_CACHE 的装饰器组合在此组装。</p>
 *
 * <p>规范化 mapper 与 {@code ProtectionKeyResolver} 同配置双排序特性
 * （独立构建——评审 P2 的 NoUnique 风险规避）。</p>
 *
 * @author lvpb
 */
public class IdempotentStrategyHandlerFactory {

    private final Map<IdempotentStrategy, IdempotentStrategyHandler> handlers;

    /**
     * 构造组装（穷举校验在此发生——fail-fast）。
     *
     * @param cacheClient cache 门面（KV 直通——标记/结果）
     * @param redisson     Redisson（可空——缺席穿透）
     * @param tokenService Token 门面（Lua 原子消费）
     * @param properties   配置面（锁等待）
     */
    public IdempotentStrategyHandlerFactory(CacheClient cacheClient,
                                            @Nullable RedissonClient redisson,
                                            IdempotentTokenService tokenService,
                                            ScorpioProtectionProperties properties) {
        ObjectMapper mapper = JsonMapper.builder()
                .enable(tools.jackson.databind.MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
                .enable(tools.jackson.databind.SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .build();
        ReturnCacheStrategyHandler returnCache = new ReturnCacheStrategyHandler(
                cacheClient, redisson, properties, mapper);
        Map<IdempotentStrategy, IdempotentStrategyHandler> assembled = new EnumMap<>(IdempotentStrategy.class);
        assembled.put(IdempotentStrategy.STRICT, new StrictStrategyHandler(cacheClient, redisson));
        assembled.put(IdempotentStrategy.RETURN_CACHE, returnCache);
        assembled.put(IdempotentStrategy.TOKEN_REQUIRED, new TokenRequiredStrategyHandler(
                tokenService, returnCache));
        // fail-fast 穷举：任一策略无 Handler 即启动失败（零静默放行——修 forge 坑）
        for (IdempotentStrategy strategy : IdempotentStrategy.values()) {
            if (ObjectUtil.isNull(assembled.get(strategy))) {
                throw new IllegalStateException("幂等策略 " + strategy + " 无对应 Handler——装配缺失");
            }
        }
        this.handlers = assembled;
    }

    /**
     * 策略取件。
     *
     * @param strategy 策略
     * @return 对应 Handler（构建期已保证存在）
     */
    public IdempotentStrategyHandler handler(IdempotentStrategy strategy) {
        IdempotentStrategyHandler handler = handlers.get(strategy);
        if (ObjectUtil.isNull(handler)) {
            // 理论不可达（穷举已校验）——防御性 fail-fast 不放行
            throw new IllegalStateException("幂等策略 " + strategy + " 无对应 Handler");
        }
        return handler;
    }
}
