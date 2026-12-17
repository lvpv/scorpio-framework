package com.lvpb.scorpio.framework.mq.registry;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.TraceContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.context.UserInfo;
import com.lvpb.scorpio.framework.core.event.DomainEvent;
import java.util.Objects;
import org.springframework.util.StringUtils;

/**
 * 从事件字段恢复监听器上下文。
 *
 * <p>只包住监听器。null 租户保持 null，不写成平台租户。不读 ContextSnapshot，
 * 不把权限编进事件。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class EventContextRestorer {

    private EventContextRestorer() {
    }

    /**
     * 按事件字段写入三上下文。
     *
     * @param event 已重放身份的事件
     */
    public static void restore(DomainEvent event) {
        TenantContext.setTenantId(event.getTenantId());
        if (Objects.nonNull(event.getUserId())) {
            UserContext.set(UserInfo.builder().userId(event.getUserId()).build());
        } else {
            UserContext.clear();
        }
        if ((StringUtils.hasText(event.getTraceId()))) {
            TraceContext.setTraceId(event.getTraceId());
        } else {
            TraceContext.clear();
        }
    }

    /**
     * 监听器结束后清除。
     */
    public static void clear() {
        TenantContext.clear();
        UserContext.clear();
        TraceContext.clear();
    }
}
