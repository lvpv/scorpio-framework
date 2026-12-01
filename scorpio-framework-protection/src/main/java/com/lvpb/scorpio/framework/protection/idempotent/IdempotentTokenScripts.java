package com.lvpb.scorpio.framework.protection.idempotent;

/**
 * Token 生命周期 Lua 脚本（25 号 Q3——forge 精华整套移植）
 *
 * <p><b>原子性纪律</b>：校验 + 状态写入 + TTL 一体下压单 key 脚本——不在
 * Java 端拆分（拆分即竞态窗口）；单 key 操作天然兼容 Redis Cluster。</p>
 *
 * <p><b>状态机</b>：{@code UNUSED --CONSUME(原子)--> CONSUMED --保留期--> 消失}。
 * CONSUME 后 TTL 压缩到保留期（默认 60s）——双击第二发命中"已消费"显式拒绝，
 * 而非 PTTL 过期误判为新 Token（语义分界的精华）。</p>
 *
 * <p>脚本入参契约（KEYS[1]=token 键，ARGV=参数）：</p>
 * <ul>
 *   <li>GENERATE：ARGV[1]=过期毫秒/ARGV[2]=当前时间戳——EXISTS 防碰撞 0；
 *       HSET createTime/status=UNUSED + EXPIRE</li>
 *   <li>VALIDATE：ARGV[1]=当前时间戳——PTTL≤0 无效（保留期后不可见）</li>
 *   <li>CONSUME：ARGV[1]=保留期毫秒/ARGV[2]=当前时间戳——PTTL≤0 拒 0；
 *       status≠UNUSED 拒 0；否则 status=CONSUMED + EXPIRE 保留期，返 1</li>
 * </ul>
 *
 * <p><b>fail-closed</b>：Redis 异常在 Java 侧捕获转
 * {@link com.lvpb.scorpio.framework.core.exception.CoreExceptionCode#MIDDLEWARE_UNAVAILABLE}
 * （503 拒绝——正确性件不可用不放行）。</p>
 *
 * @author lvpb
 */
public final class IdempotentTokenScripts {

    /**
     * 生成（EXISTS 防碰撞 → UNUSED → TTL）
     */
    public static final String GENERATE = """
            if redis.call('EXISTS', KEYS[1]) == 1 then
                return 0
            end
            redis.call('HSET', KEYS[1], 'createTime', ARGV[2], 'status', 'UNUSED')
            redis.call('EXPIRE', KEYS[1], ARGV[1])
            return 1
            """;

    /**
     * 校验（PTTL≤0 无效——保留期后自然不可见；仅供展示性校验，
     * <b>消费判定必须走 CONSUME</b>——校验与消费两步即竞态）
     */
    public static final String VALIDATE = """
            if redis.call('PTTL', KEYS[1]) <= 0 then
                return 0
            end
            return 1
            """;

    /**
     * 原子消费（UNUSED→CONSUMED + TTL 压缩到保留期——未知状态不能当成未消费，
     * 状态机 fail-closed 契约）
     */
    public static final String CONSUME = """
            if redis.call('PTTL', KEYS[1]) <= 0 then
                return 0
            end
            if redis.call('HGET', KEYS[1], 'status') ~= 'UNUSED' then
                return 0
            end
            redis.call('HSET', KEYS[1], 'status', 'CONSUMED')
            redis.call('EXPIRE', KEYS[1], ARGV[1])
            return 1
            """;

    private IdempotentTokenScripts() {
    }
}
