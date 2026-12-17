package com.lvpb.scorpio.framework.log.service;

import com.lvpb.scorpio.framework.core.context.TraceContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.context.UserInfo;
import com.lvpb.scorpio.framework.log.annotation.LogDeliveryMode;
import com.lvpb.scorpio.framework.log.aspect.LogRequestSupport;
import com.lvpb.scorpio.framework.log.config.ScorpioLogProperties;
import com.lvpb.scorpio.framework.log.delivery.LogDeliveryRouter;
import com.lvpb.scorpio.framework.log.model.SecurityEventType;
import com.lvpb.scorpio.framework.log.model.SecurityLogEntry;
import com.lvpb.scorpio.framework.log.model.Severity;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 安全日志编程式写入。请求字段经 {@link LogRequestSupport}，无 web 时为空。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class LogService {

    private final ScorpioLogProperties properties;
    private final LogDeliveryRouter router;
    private final LogRequestSupport requestSupport;

    /**
     * 日志服务。
     *
     * @param properties 配置
     * @param router 路由器
     * @param requestSupport 请求支持
     */
    public LogService(ScorpioLogProperties properties, LogDeliveryRouter router,
                      LogRequestSupport requestSupport) {
        this.properties = properties;
        this.router = router;
        this.requestSupport = requestSupport;
    }

    /**
     * 写入一条安全日志。
     *
     * @param entry 条目
     */
    public void recordSecurity(SecurityLogEntry entry) {
        if (!properties.getSecurity().isEnabled()) {
            return;
        }
        router.route(LogDeliveryMode.valueOf(properties.getSecurity().getDelivery()))
                .deliver(entry);
    }

    /**
     * 写入一条安全日志。
     *
     * @param eventType 事件类型
     * @param severity 严重级别
     * @param resource 资源
     * @param action 动作
     * @param result 结果
     * @param reason 原因
     */
    public void recordSecurity(SecurityEventType eventType, Severity severity,
                               @Nullable String resource, @Nullable String action,
                               @Nullable String result, @Nullable String reason) {
        if (!properties.getSecurity().isEnabled()) {
            return;
        }
        UserInfo user = UserContext.getUser();
        String traceId = TraceContext.getTraceId();
        SecurityLogEntry entry = new SecurityLogEntry(
                null,
                Objects.nonNull(user) ? user.getTenantId() : null,
                Objects.nonNull(user) ? user.getUserId() : null,
                Objects.nonNull(user) ? user.getUsername() : null,
                eventType.name(),
                severity.name(),
                blankToNull(resource),
                blankToNull(action),
                blankToNull(result),
                blankToNull(reason),
                requestSupport.clientIp(),
                requestSupport.userAgent(),
                null,
                blankToNull(traceId),
                LocalDateTime.now(),
                null,
                null);
        recordSecurity(entry);
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return !StringUtils.hasText(value) ? null : value;
    }
}
