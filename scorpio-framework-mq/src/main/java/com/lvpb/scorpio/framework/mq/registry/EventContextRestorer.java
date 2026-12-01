package com.lvpb.scorpio.framework.mq.registry;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.TraceContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.context.UserInfo;
import com.lvpb.scorpio.framework.core.event.DomainEvent;

/**
 * 事件上下文恢复器（27 号 Q7——调度/广播/Stream/RocketMQ 投递线程共用）
 *
 * <p>投递线程是后台线程，原线程上下文早已消亡——从<b>事件持久化字段重建</b>
 * （事件即发布时刻快照，唯一可信源；不用 ContextSnapshot 线程移交通道——
 * 两条通道各司其职）。userId-only 重建（其余身份字段不编造，消费者可经事件
 * 对象取全量）。finally 必清（线程池防串号）。</p>
 *
 * @author lvpb
 */
public final class EventContextRestorer {

    private EventContextRestorer() {
    }

    /**
     * 从事件字段重建三上下文。
     *
     * @param event 事件（发布时刻快照）
     */
    public static void restore(DomainEvent event) {
        // P1-29 修复：平台级事件（发布线程无租户上下文）租户兜底与 record 落账口径
        // 统一——此前 restore 对 null 租户等同清除（doWrite 覆盖），multi-tenant 部署下
        // 消费端任何 DB 操作抛 TENANT_REQUIRED，平台事件重试 8 次全部 DEAD
        TenantContext.setTenantId(ObjectUtil.defaultIfNull(event.getTenantId(),
                com.lvpb.scorpio.framework.core.constant.CommonConstants.PLATFORM_TENANT_ID));
        if (ObjectUtil.isNotNull(event.getUserId())) {
            UserContext.set(UserInfo.builder().userId(event.getUserId()).build());
        }
        if (StrUtil.isNotBlank(event.getTraceId())) {
            TraceContext.setTraceId(event.getTraceId());
        }
    }

    /**
     * 收尾必清（投递 finally 调用）。
     */
    public static void clear() {
        TenantContext.clear();
        UserContext.clear();
        TraceContext.clear();
    }
}
