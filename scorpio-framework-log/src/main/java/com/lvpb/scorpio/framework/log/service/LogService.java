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

import java.time.LocalDateTime;

/**
 * 安全日志编程式写入。请求字段经 {@link LogRequestSupport}，无 web 时为空。
 */
public class LogService {

    private final ScorpioLogProperties properties;
    private final LogDeliveryRouter router;
    private final LogRequestSupport requestSupport;

    public LogService(ScorpioLogProperties properties, LogDeliveryRouter router,
                      LogRequestSupport requestSupport) {
        this.properties = properties;
        this.router = router;
        this.requestSupport = requestSupport;
    }

    public void recordSecurity(SecurityLogEntry entry) {
        if (!properties.getSecurity().isEnabled()) {
            return;
        }
        router.route(LogDeliveryMode.valueOf(properties.getSecurity().getDelivery()))
                .deliver(entry);
    }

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
                user != null ? user.getTenantId() : null,
                user != null ? user.getUserId() : null,
                user != null ? user.getUsername() : null,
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
        return value == null || value.isBlank() ? null : value;
    }
}
