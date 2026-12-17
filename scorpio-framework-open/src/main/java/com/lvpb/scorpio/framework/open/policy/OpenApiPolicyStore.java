package com.lvpb.scorpio.framework.open.policy;

import java.util.List;

/**
 * 开放动态策略 Store SPI（业务开放平台实现，S-Degrade 缺失=纯静态）
 *
 * <p><b>SPI 归属 S-Degrade（缺失降级）</b>：无实现 Bean 时 open 以纯静态形态运行
 * （注解+配置路径——渐进式架构）；业务开放平台实现本接口后动态治理全开（上下线
 * 熔断/参数覆盖/配额调整不重启）。</p>
 *
 * <p><b>实现方契约</b>（对齐 policy PolicyStore 纪律）：</p>
 * <ul>
 *   <li>返回全量覆盖行（框架自己匹配——简化 Store 查询）；行非法由框架启动校验拦截</li>
 *   <li>变更接线二选一：覆写 markChanged 转发 {@code OpenPolicySnapshot.refresh()}
 *   或靠定时校准兜底（不接线则变更最坏延迟一个校准周期生效）</li>
 * </ul>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface OpenApiPolicyStore {

    /**
     * 查询全量动态覆盖行。
     *
     * @return 覆盖行集（空=无覆盖全静态）
     */
    List<OpenPolicyOverride> listOverrides();

    /**
     * 变更回调（业务实现覆写转发 OpenPolicySnapshot.refresh——默认 no-op，
     * 不接线靠校准兜底，policy markChanged 同款纪律）。
     */
    default void markChanged() {
    }
}
