package com.lvpb.scorpio.framework.policy.model;

import java.util.List;

/**
 * 策略覆盖 Store SPI（26 号 Q2——零表依赖，表结构归业务 system 模块实现）
 *
 * <p><b>SPI 归属 S-Degrade（缺失降级，5.2 三策略词表）</b>：无默认实现、
 * 无 DB 部署不注册此 Bean——缺失=DB 零覆盖行合法态（全接口走默认策略，
 * 06 号"DB 只存覆盖项"裁决的常态而非故障：装配自知日志明示、不 WARN）。</p>
 *
 * <p><b>实现方契约</b>：</p>
 * <ul>
 *   <li>返回全部覆盖行（框架自己匹配——简化 Store 侧查询逻辑）</li>
 *   <li><b>变更接线（二选一，默认 no-op 不接线=热刷新死链——forge 坑④免疫）</b>：
 *       覆写本方法转发到 {@code PolicySnapshot.refresh()}，或管理端写入后直接
 *       注入 {@code PolicySnapshot} 调 {@code refresh(description)}——refresh
 *       内聚"本实例重载 + RTopic 广播他实例"完整刷新链</li>
 *   <li><b>写入端必须执行安全红线校验</b>：path 为 {@code /**} 或 {@code /*}
 *       且 auth=DISABLE 拒绝写入（02 号安全红线——框架提供 {@code PolicyOverrideValidator}
 *       校验工具供 Store 实现调用）</li>
 * </ul>
 *
 * @author lvpb
 */
public interface PolicyStore {

    /**
     * 查询全部覆盖行（快照加载时一次性调用——框架自己做 Ant 匹配）。
     *
     * @return 覆盖行集（空=全默认——无 DB 部署的合法态）
     */
    List<PolicyOverride> listOverrides();

    /**
     * Store 变更回调（业务实现覆写转发到 {@code PolicySnapshot.refresh()}——
     * 默认 no-op；不接线则变更仅靠定时校准兜底生效）。
     */
    default void markChanged() {
    }
}
