package com.lvpb.scorpio.framework.log.service;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.context.TraceContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.context.UserInfo;
import com.lvpb.scorpio.framework.log.annotation.LogDeliveryMode;
import com.lvpb.scorpio.framework.log.config.ScorpioLogProperties;
import com.lvpb.scorpio.framework.log.delivery.LogDeliveryRouter;
import com.lvpb.scorpio.framework.log.model.SecurityEventType;
import com.lvpb.scorpio.framework.log.model.SecurityLogEntry;
import com.lvpb.scorpio.framework.log.model.Severity;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;

/**
 * 日志编程式写入服务（39 号 Q5——安全日志首期写入面）。
 *
 * <p><b>定位</b>：protection/web 侧限流、重放、CSRF 事件类实测不存在
 * （Q5 登记缺口）——SecurityEventListener 无事件可听，本服务是业务/
 * protection 演进前的编程式接入面。操作日志走注解切面、登录日志走
 * auth 事件监听，均不经本服务。</p>
 *
 * <p><b>异常语义</b>：编程式调用是业务显式审计意图——投递失败异常
 * 透传（业务感知失败，与监听器的吞异常语义相反——显式调用零静默）。</p>
 *
 * @author lvpb
 */
public class LogService {

    private final ScorpioLogProperties properties;
    private final LogDeliveryRouter router;

    /**
     * 构造注入。
     *
     * @param properties 配置面（security 段）
     * @param router     投递路由器
     */
    public LogService(ScorpioLogProperties properties, LogDeliveryRouter router) {
        this.properties = properties;
        this.router = router;
    }

    /**
     * 记录安全日志（全量构造面——17 字段业务自主控制）。
     *
     * @param entry 安全日志条目
     */
    public void recordSecurity(SecurityLogEntry entry) {
        if (!properties.getSecurity().isEnabled()) {
            return;
        }
        router.route(LogDeliveryMode.valueOf(properties.getSecurity().getDelivery()))
                .deliver(entry);
    }

    /**
     * 记录安全日志（便捷面——上下文七件自动采集，业务只声明事件语义六件）。
     *
     * <p>自动采集：tenantId/userId/username（UserContext）、clientIp/
     * userAgent（请求在场时）、traceId（TraceContext）、eventTime（当前）；
     * 哈希链两位恒 null（36 号决策⑪首期关闭）。</p>
     *
     * @param eventType 事件类型
     * @param severity  严重级
     * @param resource  受影响资源（接口/对象——元数据级）
     * @param action    动作（拒绝/锁定/限流）
     * @param result    结果（REJECTED/LOCKED/LIMITED）
     * @param reason    原因（元数据级——红线：不含攻击 payload）
     */
    public void recordSecurity(SecurityEventType eventType, Severity severity,
                               @Nullable String resource, @Nullable String action,
                               @Nullable String result, @Nullable String reason) {
        if (!properties.getSecurity().isEnabled()) {
            return;
        }
        UserInfo user = UserContext.getUser();
        HttpServletRequest request = currentRequest();
        SecurityLogEntry entry = new SecurityLogEntry(
                null,
                ObjectUtil.isNotNull(user) ? user.getTenantId() : null,
                ObjectUtil.isNotNull(user) ? user.getUserId() : null,
                ObjectUtil.isNotNull(user) ? user.getUsername() : null,
                eventType.name(),
                severity.name(),
                StrUtil.blankToDefault(resource, null),
                StrUtil.blankToDefault(action, null),
                StrUtil.blankToDefault(result, null),
                StrUtil.blankToDefault(reason, null),
                ObjectUtil.isNotNull(request) ? StrUtil.emptyToNull(request.getRemoteAddr()) : null,
                ObjectUtil.isNotNull(request) ? StrUtil.emptyToNull(request.getHeader("User-Agent")) : null,
                null,
                StrUtil.nullToEmpty(TraceContext.getTraceId()).isEmpty() ? null : TraceContext.getTraceId(),
                LocalDateTime.now(),
                null,
                null);
        recordSecurity(entry);
    }

    /**
     * 当前请求（非请求线程返回 null）。
     */
    private @Nullable HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }
}
