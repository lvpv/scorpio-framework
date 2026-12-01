package com.lvpb.scorpio.framework.protection.idempotent;

import com.lvpb.scorpio.framework.protection.annotation.Idempotent;
import org.aspectj.lang.ProceedingJoinPoint;

/**
 * 幂等策略 SPI（25 号 Q3——策略 Map 分发，新策略=新 Handler 切面零改动）
 *
 * <p><b>fail-fast 纪律</b>（修 forge 坑：handler 缺失 warn 后放行）：策略
 * 枚举无对应 Handler 时装配启动失败（Map 构建期校验）——防护静默失效零容忍。</p>
 *
 * <p><b>实现方纪律</b>：锁获取/释放必须 try-finally；业务异常原样上抛
 * （幂等层不吞不转译——回放语义归切面）。</p>
 *
 * @author lvpb
 */
public interface IdempotentStrategyHandler {

    /**
     * 执行策略（拦截或回放后委托业务）。
     *
     * @param joinPoint    切点（proceed 即业务执行——args/method 可取）
     * @param idempotentKey 已解析的幂等键（身份段+摘要——切面完成）
     * @return 业务结果（或回放结果）
     * @throws Throwable 业务异常原样上抛
     */
    Object handle(ProceedingJoinPoint joinPoint, String idempotentKey, Idempotent idempotent) throws Throwable;
}
