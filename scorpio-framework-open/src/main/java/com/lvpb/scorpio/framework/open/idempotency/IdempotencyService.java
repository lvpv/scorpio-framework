package com.lvpb.scorpio.framework.open.idempotency;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.open.exception.OpenReason;
import com.lvpb.scorpio.framework.open.idempotency.IdempotencyKeys.Decision;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RBucket;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.Base64;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Idempotency-Key 幂等（Filter 级 HTTP 快照；Redis 故障 503，体冲突 409）。
 *
 * <p>键含 appId、方法、路由与调用方幂等键。同键不同请求体摘要拒绝，不进入业务链。
 * 回放由 Filter 直接写响应。Redisson 经 {@link ObjectProvider} 在调用时取，
 * 构造期不强制注入客户端。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class IdempotencyService {

    /**
     * 键格式白名单
     */
    static final Pattern KEY_PATTERN = Pattern.compile("^[A-Za-z0-9._:-]{8,128}$");

    private final ObjectProvider<RedissonClient> redissonProvider;
    private final Duration snapshotTtl;
    private final Duration lockWait;

    /**
     * 构造注入。
     *
     * @param redissonProvider Redisson（可缺席——真正使用时 503）
     * @param snapshotTtl      快照 TTL
     * @param lockWait         同键并发等待
     */
    public IdempotencyService(ObjectProvider<RedissonClient> redissonProvider,
                              Duration snapshotTtl, Duration lockWait) {
        this.redissonProvider = redissonProvider;
        this.snapshotTtl = snapshotTtl;
        this.lockWait = lockWait;
    }

    /**
     * 开始一次幂等调用：加锁并决定执行或回放。
     *
     * @param appId      已验签 appId
     * @param method     HTTP 方法
     * @param route      路由模式
     * @param rawKey     Idempotency-Key
     * @param bodyDigest 本次请求体摘要
     * @return 回放或持锁执行
     */
    public IdempotencyOutcome begin(String appId, String method, String route,
                                    String rawKey, String bodyDigest) {
        if ((!StringUtils.hasText(appId)) || (!StringUtils.hasText(rawKey)) || !KEY_PATTERN.matcher(rawKey).matches()) {
            throw new FrameworkException(OpenReason.OPEN_IDEMPOTENCY_KEY_INVALID);
        }
        RedissonClient redisson = redisson();
        String snapshotKey = IdempotencyKeys.redisKey(appId, method, route, rawKey);
        RLock lock = redisson.getLock(snapshotKey + ":lock");
        if (!tryLock(lock)) {
            throw new FrameworkException(OpenReason.OPEN_IDEMPOTENCY_CONFLICT);
        }
        try {
            String stored = read(redisson, snapshotKey);
            IdempotencySnapshot snapshot = Objects.isNull(stored) ? null : decode(stored);
            Decision decision = IdempotencyKeys.decide(
                    Objects.isNull(snapshot) ? null : snapshot.bodyDigest(), bodyDigest);
            if (decision == Decision.CONFLICT) {
                unlockQuietly(lock);
                throw new FrameworkException(OpenReason.OPEN_IDEMPOTENCY_PAYLOAD_MISMATCH);
            }
            if (decision == Decision.REPLAY) {
                unlockQuietly(lock);
                return IdempotencyOutcome.replay(snapshot);
            }
            return IdempotencyOutcome.proceed(lock, snapshotKey);
        } catch (FrameworkException | BusinessException ex) {
            unlockQuietly(lock);
            throw ex;
        } catch (RuntimeException ex) {
            unlockQuietly(lock);
            throw new BusinessException(CoreExceptionCode.MIDDLEWARE_UNAVAILABLE);
        }
    }

    /**
     * 业务完成后写入快照并释放锁。
     *
     * @param outcome     begin 的执行结果
     * @param status      HTTP 状态码
     * @param contentType Content-Type
     * @param body        响应字节
     * @param bodyDigest  首次请求体摘要
     */
    public void commit(IdempotencyOutcome outcome, int status, @Nullable String contentType,
                       byte[] body, String bodyDigest) {
        if (Objects.isNull(outcome) || outcome.replay() || !outcome.holdingLock()) {
            return;
        }
        try {
            IdempotencySnapshot snapshot = new IdempotencySnapshot(
                    status, contentType, bodyDigest, Objects.isNull(body) ? new byte[0] : body);
            redisson().<String>getBucket(outcome.snapshotKey()).set(encode(snapshot), snapshotTtl);
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new BusinessException(CoreExceptionCode.MIDDLEWARE_UNAVAILABLE);
        } finally {
            outcome.releaseLock();
        }
    }

    /**
     * 业务失败：不写快照，释放锁（允许同键重试）。
     *
     * @param outcome begin 的执行结果
     */
    public void abort(@Nullable IdempotencyOutcome outcome) {
        if (Objects.isNull(outcome)) {
            return;
        }
        outcome.releaseLock();
    }

    private RedissonClient redisson() {
        RedissonClient client = redissonProvider.getIfAvailable();
        if (Objects.isNull(client)) {
            throw new BusinessException(CoreExceptionCode.MIDDLEWARE_UNAVAILABLE);
        }
        return client;
    }

    private boolean tryLock(RLock lock) {
        try {
            return lock.tryLock(lockWait.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new FrameworkException(OpenReason.OPEN_IDEMPOTENCY_CONFLICT);
        } catch (RuntimeException ex) {
            throw new BusinessException(CoreExceptionCode.MIDDLEWARE_UNAVAILABLE);
        }
    }

    private static void unlockQuietly(RLock lock) {
        try {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        } catch (RuntimeException ignored) {
            // 失败路径已决定抛出
        }
    }

    private static @Nullable String read(RedissonClient redisson, String snapshotKey) {
        RBucket<String> bucket = redisson.getBucket(snapshotKey);
        return bucket.get();
    }

    static String encode(IdempotencySnapshot snapshot) {
        String type = Objects.isNull(snapshot.contentType()) ? "" : snapshot.contentType().replace('\n', ' ');
        String body = Base64.getEncoder().encodeToString(Objects.isNull(snapshot.body()) ? new byte[0] : snapshot.body());
        return snapshot.status() + "\n" + type + "\n" + snapshot.bodyDigest() + "\n" + body;
    }

    static IdempotencySnapshot decode(String raw) {
        String[] lines = raw.split("\n", 4);
        if (lines.length < 4) {
            throw new BusinessException(CoreExceptionCode.MIDDLEWARE_UNAVAILABLE);
        }
        int status = Integer.parseInt(lines[0]);
        String type = (Objects.isNull(lines[1]) || lines[1].isEmpty()) ? null : lines[1];
        byte[] body = Base64.getDecoder().decode(lines[3]);
        return new IdempotencySnapshot(status, type, lines[2], body);
    }
}
