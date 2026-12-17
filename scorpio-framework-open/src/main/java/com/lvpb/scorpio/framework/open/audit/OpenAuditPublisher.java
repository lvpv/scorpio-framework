package com.lvpb.scorpio.framework.open.audit;

import java.util.Objects;

import com.lvpb.scorpio.framework.core.context.ExecutionIdentityContext;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.event.EventBus;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.open.policy.OpenResolved;
import com.lvpb.scorpio.framework.open.constant.OpenConstants;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;

/**
 * 开放调用审计发布器（mq 可靠事件 + slf4j 双轨，观测件 fail-open）
 *
 * <p><b>请求级状态机</b>：openContext（Filter 建立请求槽）→ recordSuccess /
 * recordRejection（终态唯一）→ closeRequest（Filter finally——终态未记按"链中断"
 * 记）。拒绝也记（安全取证核心——签名失败/超窗/限流/熔断的调用最可疑）。</p>
 *
 * <p><b>红线</b>：只记元数据永不记 payload——appId/路径/方法/
 * IP/结果码/耗时/traceId。</p>
 *
 * <p><b>fail-open</b>：mq 缺席/发布失败 → WARN 降级（审计是观测件不阻断——矩阵）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class OpenAuditPublisher {

    private final ObjectProvider<EventBus> eventBusProvider;

    /**
     * 请求级槽（Filter 单线程顺序消费——ThreadLocal 即可）
     */
    private static final ThreadLocal<AuditSlot> SLOT = new ThreadLocal<>();

    /**
     * 构造注入。
     *
     * @param eventBusProvider EventBus Provider（可空——mq 缺席降级纯日志）
     */
    public OpenAuditPublisher(ObjectProvider<EventBus> eventBusProvider) {
        this.eventBusProvider = eventBusProvider;
    }

    /**
     * 建立请求审计槽（Filter 进链时）。
     *
     * @param appId    调用方（验签前解析的头值——拒绝也记）
     * @param resolved 合成后生效的行为参数（audit 开关在此判定）
     *
     * @param path 路径
     * @param method 方法
     * @param clientIp 客户端IP
     */
    public void openContext(@Nullable String appId, OpenResolved resolved, String path, String method,
                             String clientIp) {
        if (!resolved.audit()) {
            return;
        }
        AuditSlot slot = new AuditSlot();
        slot.appId = appId;
        slot.path = path;
        slot.method = method;
        slot.clientIp = clientIp;
        slot.startTime = System.currentTimeMillis();
        SLOT.set(slot);
    }

    /**
     * 记成功终态（Filter 的 chain 正常返回）。
     */
    public void recordSuccess() {
        finish("SUCCESS", null);
    }

    /**
     * 记拒绝终态（防线异常——异常类型与码入审计）。
     *
     * @param error 拒绝异常
     */
    public void recordRejection(Exception error) {
        String reason = error instanceof BusinessException business
                ? String.valueOf(business.getCode()) : error.getClass().getSimpleName();
        finish("REJECTED", reason);
    }

    /**
     * Filter finally 收口（终态未记按链中断记账——观测完整性）。
     */
    public void closeRequest() {
        AuditSlot slot = SLOT.get();
        if (Objects.isNull(slot)) {
            return;
        }
        try {
            if (slot.finished) {
                return;
            }
            finish("BROKEN", "CHAIN_INTERRUPTED");
        } finally {
            SLOT.remove();
        }
    }

    private void finish(String result, @Nullable String reason) {
        AuditSlot slot = SLOT.get();
        if (Objects.isNull(slot) || slot.finished) {
            return;
        }
        slot.finished = true;
        long latency = System.currentTimeMillis() - slot.startTime;
        String traceId = com.lvpb.scorpio.framework.core.context.TraceContext.getTraceId();
        // slf4j 双轨之日志轨（无 mq 也留痕）
        log.info("{} appId={} tenant={} path={} result={} reason={} latency={}ms traceId={}",
                OpenConstants.AUDIT_LOG_PREFIX, slot.appId, TenantContext.getTenantId(),
                slot.path, result, Objects.requireNonNullElse(reason, "-"), latency, traceId);
        // 事件轨（mq 在场——RELIABLE 审计证据；缺席/失败 fail-open 降级）
        EventBus eventBus = eventBusProvider.getIfAvailable();
        if (Objects.isNull(eventBus)) {
            return;
        }
        try {
            OpenApiAuditEvent event = new OpenApiAuditEvent(slot.appId, result, reason,
                    slot.path, slot.method, latency, LocalDateTime.now());
            event.setClientIp(slot.clientIp);
            eventBus.publishReliable(event);
        } catch (BusinessException ex) {
            if (ex.getCode() == CoreExceptionCode.EVENT_RELIABLE_NOT_SUPPORTED.code()) {
                return;
            }
            log.warn("[scorpio][open-audit] 审计事件发布失败降级日志轨: {}", ex.getMessage());
        } catch (Exception e) {
            log.warn("[scorpio][open-audit] 审计事件发布失败降级日志轨: {}", e.getMessage());
        }
    }

    /**
     * 请求级审计槽（路径/方法/结果/耗时——元数据红线内的全部观测面）。
     */
    static final class AuditSlot {
        String appId;
        String path;
        String method;
        String clientIp;
        long startTime;
        boolean finished;
    }
}
