package com.lvpb.scorpio.framework.outbound.policy;

import java.util.List;

/**
 * 出站白名单 Store SPI（S-Degrade 形态、必需性跟场景启用走）。
 *
 * <p><b>必需性</b>：profile 为 strict 或 platform 时，yml {@code rules} 或本 SPI
 * 至少要有一个（都没有则启动失败）。profile 为 public 时可以不提供。
 * yml 规则由 {@code YmlOutboundWhitelistStore} 装入，同样算策略源。</p>
 *
 * <p><b>实现方契约</b>（policy/mq Store 同款纪律）：全量行、框架自己匹配；
 * 变更接线二选一（覆写 markChanged 转发快照 refresh 或靠校准兜底）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface OutboundWhitelistStore {

    /**
     * 全量白名单规则行。
     *
     * @return 规则行集（空=零放行——启用白名单控制的场景全拒）
     */
    List<OutboundWhitelistRule> listRules();

    /**
     * 场景级白名单控制开关行（管理界面逐场景配置的读面）。
     *
     * @return 开关行集（缺省空=全部走全局缺省档）
     */
    List<OutboundSceneControl> listSceneControls();

    /**
     * 变更回调（覆写转发快照 refresh——policy markChanged 同款纪律）。
     */
    default void markChanged() {
    }
}
