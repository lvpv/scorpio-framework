package com.lvpb.scorpio.framework.outbound.policy;

import java.util.List;

/**
 * 出站白名单 Store SPI（29 号 Q1/Q3——S-Degrade 形态、必需性跟场景启用走）。
 *
 * <p><b>必需性裁决（Q1）</b>：存在任何 {@code whitelistEnabled=true} 的场景控制行
 * 时 Store 必需（缺席启动失败）；全免管形态（无启用场景）Store 可缺席。</p>
 *
 * <p><b>实现方契约</b>（policy/mq Store 同款纪律）：全量行、框架自己匹配；
 * 变更接线二选一（覆写 markChanged 转发快照 refresh 或靠校准兜底）。</p>
 *
 * @author lvpb
 */
public interface OutboundWhitelistStore {

    /**
     * 全量白名单规则行。
     *
     * @return 规则行集（空=零放行——启用白名单控制的场景全拒）
     */
    List<OutboundWhitelistRule> listRules();

    /**
     * 场景级白名单控制开关行（Q1——管理界面逐场景配置的读面）。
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
