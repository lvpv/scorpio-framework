package com.lvpb.scorpio.framework.protection.idempotent;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.cache.client.CacheClient;
import com.lvpb.scorpio.framework.protection.annotation.Idempotent;
import com.lvpb.scorpio.framework.protection.config.ScorpioProtectionProperties;
import com.lvpb.scorpio.framework.protection.constant.ProtectionConstants;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import org.aspectj.lang.ProceedingJoinPoint;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * RETURN_CACHE 结果回放策略（25 号 Q3 默认策略——三处 forge 坑修正）
 *
 * <p><b>流程</b>：查结果缓存（命中→<b>按方法返回 JavaType 反序列化回放</b>，
 * 修 LinkedHashMap 擦除坑——cache Q7 姿势复用）→ miss → RLock watchdog
 * → 锁内 double-check → 执行 → <b>成功才写缓存</b>（失败不缓存不回放——
 * "失败重试是新请求"裁决）→ 退避探测后仍无 → 409 并发冲突。</p>
 *
 * <p><b>fail 语义</b>（Q8 矩阵）：结果缓存读写是性能件（通道异常=退化为无缓存
 * 裸执行，fail-open）；执行锁同 STRICT（获取异常全并发）。业务异常原样上抛。</p>
 *
 * <p><b>回放序列化</b>：结果按 PROTECTION_MAPPER 动态序列化为 JSON 落 KV
 * 直通（String 通道），回放按方法返回泛型构造 JavaType 反序列化——类型保真闭环。</p>
 *
 * @author lvpb
 */
public class ReturnCacheStrategyHandler implements IdempotentStrategyHandler {

    /**
     * 抢锁失败后的退避探测次数（修 forge sleep(100) 单发坑）
     */
    private static final int BACKOFF_ATTEMPTS = 3;

    /**
     * 退避间隔（毫秒）
     */
    private static final long BACKOFF_INTERVAL_MS = 50L;

    private final CacheClient cacheClient;
    private final @Nullable RedissonClient redisson;
    private final ScorpioProtectionProperties properties;
    private final ObjectMapper mapper;

    /**
     * 构造注入。
     *
     * @param cacheClient cache 门面（KV 直通——结果存取）
     * @param redisson     Redisson（可空——缺席穿透）
     * @param idempotent   注解实例
     * @param properties   配置面（锁等待）
     * @param mapper       规范化 mapper（结果序列化/信封——与 ProtectionKeyResolver 同源配置）
     */
    public ReturnCacheStrategyHandler(CacheClient cacheClient, @Nullable RedissonClient redisson,
                                      ScorpioProtectionProperties properties,
                                      ObjectMapper mapper) {
        this.cacheClient = cacheClient;
        this.redisson = redisson;
        this.properties = properties;
        this.mapper = mapper;
    }

    @Override
    public Object handle(ProceedingJoinPoint joinPoint, String idempotentKey,
                                      Idempotent idempotent) throws Throwable {
        String resultKey = resultKey(idempotentKey);
        // 前置查缓存（命中回放——类型保真反序列化）
        Object cached = replay(resolveMethod(joinPoint), resultKey);
        if (ObjectUtil.isNotNull(cached)) {
            return ((ReplayHit) cached).value();
        }
        if (ObjectUtil.isNull(redisson)) {
            return joinPoint.proceed();
        }
        // 第一段：锁获取（通道异常 fail-open 全并发——Q8 矩阵）
        RLock lock = redisson.getLock(lockKey(idempotentKey));
        long waitMillis = properties.getIdempotent().getLockWaitTime().toMillis();
        boolean locked;
        try {
            locked = lock.tryLock(waitMillis, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            // 中断位已恢复——线程被取消时不应执行业务（request cancel 场景），
            // 传播中断使上层终止请求而非继续业务（fail-open 的边界在通道故障，不含线程取消）
            throw e;
        } catch (Exception channelFailure) {
            return joinPoint.proceed();
        }
        // 第二段：持锁业务（double-check→执行→成功写缓存）
        try {
            if (locked) {
                Object second = replay(resolveMethod(joinPoint), resultKey);
                if (ObjectUtil.isNotNull(second)) {
                    return ((ReplayHit) second).value();
                }
                Object result = joinPoint.proceed();
                cacheResultQuietly(resultKey, result, idempotent);
                return result;
            }
            // 未获锁：退避探测等待持锁者回填（修单发 sleep 坑）
            return awaitBackoff(joinPoint, resultKey);
        } finally {
            unlockQuietly(locked, lock);
        }
    }

    private Object awaitBackoff(ProceedingJoinPoint joinPoint, String resultKey) throws Throwable {
        for (int i = 0; i < BACKOFF_ATTEMPTS; i++) {
            try {
                Thread.sleep(BACKOFF_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            Object replayed = replay(resolveMethod(joinPoint), resultKey);
            if (ObjectUtil.isNotNull(replayed)) {
                return ((ReplayHit) replayed).value();
            }
        }
        throw new BusinessException(CoreExceptionCode.CONCURRENT_MODIFY_CONFLICT);
    }

    private @Nullable Object replay(Method method, String resultKey) {
        String envelopeJson;
        try {
            envelopeJson = cacheClient.get(resultKey);
        } catch (Exception e) {
            // 读通道异常——fail-open 退化为无缓存执行（性能件 Q8 矩阵）
            return null;
        }
        if (ObjectUtil.isNull(envelopeJson)) {
            return null;
        }
        try {
            IdempotentResult envelope = mapper.readValue(envelopeJson, IdempotentResult.class);
            return replayEnvelope(method.getGenericReturnType(), envelope);
        } catch (Exception e) {
            // 信封损坏（类型演进不兼容）——删除损坏条目回源重建（Q7 损坏自愈）
            // 而非永久回退裸执行——长期不愈是静默裸奔的放大器
            deleteQuietly(resultKey);
            return null;
        }
    }

    private @Nullable Object replayEnvelope(java.lang.reflect.Type returnType, IdempotentResult envelope) {
        if (ObjectUtil.isNull(envelope.resultJson())) {
            return null;
        }
        // 回放类型保真（修 forge 擦除坑）：按方法返回泛型构造 JavaType 反序列化；
        // null 结果以哨兵区分"未命中"（JSON "null" 回放为 null 值合法态）
        try {
            Object value = mapper.readValue(envelope.resultJson(),
                    mapper.getTypeFactory().constructType(returnType));
            return new ReplayHit(value);
        } catch (Exception e) {
            // resultJson 损坏（类型演进不兼容）——同损坏自愈路径
            return null;
        }
    }

    private void deleteQuietly(String resultKey) {
        try {
            cacheClient.delete(resultKey);
        } catch (Exception e) {
            // 删除失败不影响当前回放判定（下轮再试删）
        }
    }

    private void cacheResultQuietly(String resultKey, Object result, Idempotent idempotent) {
        // null 也是合法成功结果（JSON "null" 形态回放为 null——防 null 反复打源）；
        // deleteKeyAfterSuccess 主要面向 STRICT 标记——RETURN_CACHE 忽略（回放窗口=cacheExpire 语义恒定）
        try {
            String resultJson = mapper.writeValueAsString(result);
            IdempotentResult envelope = new IdempotentResult(System.currentTimeMillis(), resultJson);
            Duration ttl = org.springframework.boot.convert.DurationStyle
                    .detectAndParse(idempotent.cacheExpire());
            cacheClient.set(resultKey, mapper.writeValueAsString(envelope), ttl);
        } catch (Exception e) {
            // 写缓存失败不影响成功结果返回（fail-open——退化为无缓存裸执行）
        }
    }

    private String resultKey(String idempotentKey) {
        return ProtectionConstants.IDEMPOTENT_PREFIX + idempotentKey
                + ProtectionConstants.IDEMPOTENT_RESULT_SUFFIX;
    }

    private String lockKey(String idempotentKey) {
        return ProtectionConstants.IDEMPOTENT_PREFIX + idempotentKey
                + ProtectionConstants.IDEMPOTENT_LOCK_SUFFIX;
    }

    private void unlockQuietly(boolean locked, RLock lock) {
        if (!locked) {
            return;
        }
        try {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        } catch (Exception e) {
            // 解锁失败不阻塞
        }
    }

    /**
     * 回放命中哨兵（区分"命中 null 结果"与"未命中"——replay 返回 null 双义消歧：
     * 命中包 ReplayHit(null) 仍视为命中）
     */
    private record ReplayHit(@Nullable Object value) {
    }

    private java.lang.reflect.Method resolveMethod(ProceedingJoinPoint joinPoint) {
        java.lang.reflect.Method declared =
                ((org.aspectj.lang.reflect.MethodSignature) joinPoint.getSignature()).getMethod();
        Class<?> target = ObjectUtil.isNotNull(joinPoint.getTarget())
                ? joinPoint.getTarget().getClass()
                : declared.getDeclaringClass();
        return org.springframework.aop.support.AopUtils.getMostSpecificMethod(declared, target);
    }
}
