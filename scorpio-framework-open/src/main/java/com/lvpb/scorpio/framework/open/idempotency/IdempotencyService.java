package com.lvpb.scorpio.framework.open.idempotency;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import com.lvpb.scorpio.framework.open.constant.OpenConstants;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RBucket;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Idempotency-Key 幂等服务（28 号 Q4——锁串行 + 快照回放，防线 fail-closed）
 *
 * <p><b>六契约兑现</b>：头键（格式白名单）+ appId 维度隔离 + 快照回放语义 +
 * Redisson 锁串行（等待回放/超时 409）+ TTL 快照 + 响应幂等红线（执行中崩溃
 * 重试会再执行——副作用归业务唯一键，承诺面在响应不重复）。</p>
 *
 * <p><b>序列化保真</b>（P1-1 修正）：快照经 JsonUtils 序列化为 ActionResult 的
 * JSON——回放反序列化后 MVC 原样输出（LinkedHashMap 逐字段一致——零定制
 * mapper 的 LocalDateTime 格式漂移免疫）。</p>
 *
 * <p><b>fail-closed</b>（Q8 微裁决）：Redis 运行故障 → 503（幂等承诺不可静默
 * 降级——宁不服务不重复执行）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class IdempotencyService {

    /**
     * 键格式白名单（forge 同款契约）
     */
    static final Pattern KEY_PATTERN = Pattern.compile("^[A-Za-z0-9._:-]{8,128}$");

    private final RedissonClient redisson;
    private final Duration snapshotTtl;
    private final Duration lockWait;

    /**
     * 构造注入。
     *
     * @param redisson    Redisson（在场——启动防线保证）
     * @param snapshotTtl 快照 TTL（缺省 24h）
     * @param lockWait    锁等待（同键并发窗——超时 409）
     */
    public IdempotencyService(RedissonClient redisson, Duration snapshotTtl, Duration lockWait) {
        this.redisson = redisson;
        this.snapshotTtl = snapshotTtl;
        this.lockWait = lockWait;
    }

    /**
     * 幂等执行（编程式门面——切面场景与直接调用共用）。
     *
     * @param appId  调用方（键隔离维度；null 拒——开放幂等必在验签后）
     * @param rawKey 调用方声明的 Idempotency-Key
     * @param action 业务执行
     * @return 首次响应（新执行或快照回放）
     */
    public Object execute(@Nullable String appId, String rawKey, Supplier<Object> action) {
        if (StrUtil.isBlank(appId) || !KEY_PATTERN.matcher(rawKey).matches()) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM);
        }
        String snapshotKey = OpenConstants.IDEMPOTENCY_KEY_PREFIX + appId + ":" + hashKey(rawKey);
        String lockKey = snapshotKey + ":lock";
        try {
            RLock lock = redisson.getLock(lockKey);
            boolean acquired = lock.tryLock(lockWait.toMillis(), TimeUnit.MILLISECONDS);
            if (!acquired) {
                throw new BusinessException(CoreExceptionCode.CONCURRENT_MODIFY_CONFLICT);
            }
            try {
                // 锁内快照查——并发第二请求等待后回放
                RBucket<String> bucket = redisson.getBucket(snapshotKey);
                String snapshot = bucket.get();
                if (ObjectUtil.isNotNull(snapshot)) {
                    log.info("[scorpio][open] 幂等快照回放（appId: {} | key: {}）", appId, StrUtil.brief(rawKey, 16));
                    return JsonUtils.fromJson(snapshot, Object.class);
                }
                Object result = action.get();
                bucket.set(JsonUtils.toJson(result), snapshotTtl);
                return result;
            } finally {
                lock.unlock();
            }
        } catch (BusinessException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(CoreExceptionCode.CONCURRENT_MODIFY_CONFLICT);
        } catch (Exception e) {
            // fail-closed（Q8）：幂等承诺不可静默降级——503 拒绝
            throw new IllegalStateException("幂等设施不可用（fail-closed——承诺不可降级）: " + e.getMessage(), e);
        }
    }

    /**
     * 快照观测（运维门面——排障"这个键有没有快照"）。
     *
     * @return 快照 JSON；null 无
     */
    public @Nullable String peek(String appId, String rawKey) {
        Object snapshot = redisson.getBucket(
                OpenConstants.IDEMPOTENCY_KEY_PREFIX + appId + ":" + hashKey(rawKey)).get();
        return ObjectUtil.isNull(snapshot) ? null : String.valueOf(snapshot);
    }

    /**
     * 快照失效（运维门面——调用方申诉"首次响应有问题要重执行"：删快照放重）。
     */
    public void invalidate(String appId, String rawKey) {
        redisson.getBucket(OpenConstants.IDEMPOTENCY_KEY_PREFIX + appId + ":" + hashKey(rawKey)).delete();
    }

    private String hashKey(String rawKey) {
        return cn.hutool.crypto.SecureUtil.sha256(rawKey);
    }
}
