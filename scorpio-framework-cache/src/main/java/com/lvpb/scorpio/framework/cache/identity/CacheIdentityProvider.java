package com.lvpb.scorpio.framework.cache.identity;

import org.jspecify.annotations.Nullable;

/**
 * 缓存身份 SPI（24 号 Q4——可让渡的身份来源）
 *
 * <p><b>默认实现</b>：直读 core {@code TenantContext}/{@code UserContext}——
 * core 上下文域即唯一事实源（auth 登录拦截器每请求还原、后台任务经执行身份写入），
 * 不自建会话取值层（对照 forge 的 SessionHelper 三级取值——scorpio 无此需求）。</p>
 *
 * <p><b>让渡语义（S-Default）</b>：业务覆盖 Bean 可从别处取身份（如消息消费场景
 * 从消息头取租户）；实现返回 null 身份字段是合法态（由 scope 判缺失穿透），
 * 但<b>实现方吞异常返回全 null 会被放大为"缓存恒穿透"</b>——异常应上抛由切面
 * 按 fail-open 处理并计数，禁止静默吞掉（forge 坑 13 教训）。</p>
 *
 * @author lvpb
 */
public interface CacheIdentityProvider {

    /**
     * 解析当前上下文的缓存身份。
     *
     * @return 身份材料（GLOBAL 档消费方可传 {@link CacheIdentity#GLOBAL_IDENTITY}；字段可空）
     */
    @Nullable
    CacheIdentity resolve();
}
