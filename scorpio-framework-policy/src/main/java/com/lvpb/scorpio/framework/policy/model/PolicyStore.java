package com.lvpb.scorpio.framework.policy.model;

import java.util.List;

/**
 * 策略覆盖的读取来源。没有实现时视为没有任何覆盖。
 *
 * <p>实现方返回全部覆盖行，由框架做路径匹配。数据变更后调用
 * {@code PolicySnapshot.refresh(description)}，让本实例重载并通知其他实例。
 * 拒绝把整站或一级通配路径设成关闭认证。</p>
 *
 * @author lvpb
 * @since 2026-11-27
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
