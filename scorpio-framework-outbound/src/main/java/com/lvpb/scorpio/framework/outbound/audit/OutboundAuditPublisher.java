package com.lvpb.scorpio.framework.outbound.audit;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.event.EventBus;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.outbound.constant.OutboundConstants;
import com.lvpb.scorpio.framework.outbound.security.OutboundUrlNormalizer;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;

/**
 * 出站审计发布器（29 号 Q6——mq 事件 + slf4j 双轨 fail-open）。
 *
 * <p><b>内联闭环</b>（P2-1 修正——零 ThreadLocal）：client execute 的 try/finally
 * 内完成 SUCCESS/REJECTED/FAILED 三态记录；拒绝全记（防火墙 drop 语义）、
 * 失败全记、成功采样慢请求（>3s 可配）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class OutboundAuditPublisher {

    private final ObjectProvider<EventBus> eventBusProvider;
    private final com.lvpb.scorpio.framework.outbound.config.ScorpioOutboundProperties properties;

    /**
     * 构造注入。
     *
     * @param eventBusProvider EventBus Provider（可空——mq 缺席降级纯日志）
     * @param properties       配置面（采样阈值）
     */
    public OutboundAuditPublisher(ObjectProvider<EventBus> eventBusProvider,
                                  com.lvpb.scorpio.framework.outbound.config.ScorpioOutboundProperties properties) {
        this.eventBusProvider = eventBusProvider;
        this.properties = properties;
    }

    /**
     * 出站结果终态（按状态分类——Q6 深化：2xx=SUCCESS 采样/4xx=REJECTED 全记/5xx=FAILED 全记）。
     */
    public void recordOutcome(long startTime, String scene, String method,
                              OutboundUrlNormalizer.NormalizedTarget target, int statusCode) {
        long duration = System.currentTimeMillis() - startTime;
        if (statusCode >= 200 && statusCode < 300) {
            boolean sampled = properties.getAudit().isRecordAllSuccess()
                    || duration >= properties.getAudit().getSlowThreshold().toMillis();
            if (!sampled) {
                return;
            }
            publish(scene, method, target, statusCode, "SUCCESS", null, duration);
            return;
        }
        if (statusCode >= 500) {
            publish(scene, method, target, statusCode, "FAILED", "HTTP_" + statusCode, duration);
            return;
        }
        publish(scene, method, target, statusCode, "REJECTED", "HTTP_" + statusCode, duration);
    }

    /**
     * 拒绝终态（全记——防火墙 drop 语义）。
     */
    public void recordRejection(long startTime, String scene, String method,
                               OutboundUrlNormalizer.@Nullable NormalizedTarget target, Throwable reason) {
        long duration = System.currentTimeMillis() - startTime;
        publish(scene, method, target, null, "REJECTED", failureReason(reason), duration);
    }

    /**
     * 失败终态（网络异常/5xx——全记）。
     */
    public void recordFailure(long startTime, String scene, String method,
                             OutboundUrlNormalizer.@Nullable NormalizedTarget target, Throwable reason) {
        long duration = System.currentTimeMillis() - startTime;
        publish(scene, method, target, null, "FAILED", failureReason(reason), duration);
    }

    private static String failureReason(Throwable reason) {
        if (reason instanceof FrameworkException framework) {
            return framework.getReason().reason();
        }
        return reason.getClass().getSimpleName();
    }

    /**
     * execute finally 收口（无终态时按 FAILED 兜账——观测完整性；client 内联调用后释放）。
     */
    public void closeCall(long startTime) {
        // P2-1 内联形态下终态在调用栈内必达（success/rejection/failure 三出口全覆盖）——
        // 本方法保留为对称收口语义占位，实际终态由三个 record 之一完成
    }

    private void publish(String scene, String method,
                         OutboundUrlNormalizer.@Nullable NormalizedTarget target,
                         @Nullable Integer statusCode, String result,
                         @Nullable String failureReason, long duration) {
        String path = ObjectUtil.isNull(target) ? null : target.path();
        String host = ObjectUtil.isNull(target) ? null : target.host();
        String scheme = ObjectUtil.isNull(target) ? null : target.scheme();
        Integer port = ObjectUtil.isNull(target) ? null : target.port();
        Long tenantId = TenantContext.getTenantId();
        String traceId = com.lvpb.scorpio.framework.core.context.TraceContext.getTraceId();
        log.info("{} scene={} method={} {}://{}:{} path={} status={} result={} reason={} latency={}ms tenant={} traceId={}",
                OutboundConstants.AUDIT_LOG_PREFIX, scene, method, scheme, host, port, path,
                ObjectUtil.defaultIfNull(statusCode, "-"), result,
                ObjectUtil.defaultIfNull(failureReason, "-"), duration, tenantId, traceId);
        EventBus eventBus = eventBusProvider.getIfAvailable();
        if (ObjectUtil.isNull(eventBus)) {
            return;
        }
        try {
            eventBus.publishReliable(new OutboundAuditEvent(scene, method, scheme, host,
                    port, path, statusCode, result, failureReason, duration, tenantId,
                    LocalDateTime.now()));
        } catch (BusinessException ex) {
            if (ex.getCode() == CoreExceptionCode.EVENT_RELIABLE_NOT_SUPPORTED.code()) {
                return;
            }
            log.warn("[scorpio][outbound-audit] 审计事件发布失败降级日志轨: {}", ex.getMessage());
        } catch (Exception e) {
            log.warn("[scorpio][outbound-audit] 审计事件发布失败降级日志轨: {}", e.getMessage());
        }
    }
}
