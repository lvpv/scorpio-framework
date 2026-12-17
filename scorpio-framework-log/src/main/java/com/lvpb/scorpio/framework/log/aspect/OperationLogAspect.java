package com.lvpb.scorpio.framework.log.aspect;

import com.lvpb.scorpio.framework.core.context.TraceContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.context.UserInfo;
import com.lvpb.scorpio.framework.core.exception.BaseException;
import com.lvpb.scorpio.framework.log.annotation.OperationLog;
import com.lvpb.scorpio.framework.log.config.ScorpioLogProperties;
import com.lvpb.scorpio.framework.log.constant.LogConstants;
import com.lvpb.scorpio.framework.log.context.AuditContext;
import com.lvpb.scorpio.framework.log.delivery.LogDeliveryRouter;
import com.lvpb.scorpio.framework.log.mask.LogMasker;
import com.lvpb.scorpio.framework.log.model.OperationLogEntry;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 操作日志切面。只织入标了 {@link OperationLog} 的方法。
 *
 * <p><b>零负担语义</b>：未标注方法零织入零开销（切点匹配发生在启动期
 * 织入阶段）；类级注解覆盖全部公开方法（方法级显式标注优先
 * 双切点 {@code !@annotation} 互斥防双织入双记录）。</p>
 *
 * <p>{@code recordRequest}、{@code recordResponse}、{@code recordDiff} 缺省 false，
 * 默认不记载荷。Authorization、Cookie、Set-Cookie 一律不记录。</p>
 *
 * <p><b>SYNC 阻断语义</b>：同事务直写失败——有业务异常时 addSuppressed
 * 归并（业务异常优先不被覆盖），无业务异常时投递异常上抛阻断业务
 * （注解显式声明 SYNC 即接受此代价）。</p>
 *
 * <p><b>降级链</b>：RELIABLE 目标投递器缺席（mq 不在）→ ASYNC 降级
 * + WARN 采样（降档不降功能）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Aspect
public class OperationLogAspect {

    /**
     * 配置面
     */
    private final ScorpioLogProperties properties;

    /**
     * 投递路由器。切面、监听器与 LogService 共用同一套降级选择。
     */
    private final LogDeliveryRouter router;

    private final LogRequestSupport requestSupport;

    /**
     * 独立事务投递模板（businessError 非空时兜底；null=无事务管理器部署）
     */
    private final @Nullable TransactionTemplate standaloneDelivery;

    /**
     * 构造注入。
     *
     * @param properties 配置面
     * @param router     投递路由器
     * @param requestSupport 请求采集（无 web 时为 NOOP）
     */
    public OperationLogAspect(ScorpioLogProperties properties, LogDeliveryRouter router,
                               LogRequestSupport requestSupport,
                               @Nullable PlatformTransactionManager transactionManager) {
        this.properties = properties;
        this.router = router;
        this.requestSupport = requestSupport;
        // 业务异常态的审计投递走 REQUIRES_NEW 独立事务
        // 否则 SYNC 直写/RELIABLE 账本均随注定回滚的业务事务一起蒸发
        if (Objects.nonNull(transactionManager)) {
            TransactionTemplate template = new TransactionTemplate(transactionManager);
            template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            this.standaloneDelivery = template;
        } else {
            this.standaloneDelivery = null;
        }
    }

    /**
     * 方法级切面（@OperationLog 标注的方法）。
     *
     * @param joinPoint    切点
     * @param operationLog 方法上的注解（切点绑定）
     * @return 目标方法返回值
     * @throws Throwable 目标方法异常透传（SYNC 投递异常按契约归并/上抛）
     */
    @Around("@annotation(operationLog)")
    public Object aroundMethod(ProceedingJoinPoint joinPoint, OperationLog operationLog) throws Throwable {
        return proceedAndLog(joinPoint, operationLog);
    }

    /**
     * 类级切面（@OperationLog 标注的类的公开方法——方法级已标注的走上一切点，
     * 此处 {@code !@annotation} 互斥防双织入）。
     *
     * <p>切点字符串里的类名必须写全限定名，这是 AspectJ 的要求。</p>
     *
     * @param joinPoint    切点
     * @param operationLog 类上的注解
     * @return 目标方法返回值
     * @throws Throwable 透传
     */
    @Around("@within(operationLog) && !@annotation(com.lvpb.scorpio.framework.log.annotation.OperationLog)")
    public Object aroundClass(ProceedingJoinPoint joinPoint, OperationLog operationLog) throws Throwable {
        return proceedAndLog(joinPoint, operationLog);
    }

    private Object proceedAndLog(ProceedingJoinPoint joinPoint, OperationLog annotation) throws Throwable {
        if (requestSupport.excluded(properties.getOperation().getExcludePaths())) {
            return joinPoint.proceed();
        }
        long start = System.currentTimeMillis();
        LogRequestCollector.Collected collected = requestSupport.collect();
        Object result = null;
        Throwable businessError = null;
        try {
            result = joinPoint.proceed();
            return result;
        } catch (Throwable t) {
            businessError = t;
            throw t;
        } finally {
            deliverEntry(joinPoint, annotation, collected, result, businessError, start);
        }
    }

    /**
     * 构造条目并投递（finally 消费——异常/成功两态均落日志）。
     */
    private void deliverEntry(ProceedingJoinPoint joinPoint, OperationLog annotation,
                              LogRequestCollector.@Nullable Collected collected, @Nullable Object result,
                              @Nullable Throwable businessError, long start) {
        OperationLogEntry entry = buildEntry(joinPoint, annotation, collected, result, businessError, start);
        try {
            // 业务异常态走 REQUIRES_NEW 独立事务投递——finally 里的
            // 审计若随注定回滚的业务事务走（SYNC 直写同连接/RELIABLE 账本同事务），
            // 失败操作的审计将全部蒸发（与"异常/成功两态均落日志"契约相悖）
            if (Objects.nonNull((businessError)) && isTxActive()) {
                if (Objects.nonNull((standaloneDelivery))) {
                    standaloneDelivery.executeWithoutResult(
                            status -> router.route(annotation.delivery()).deliver(entry));
                } else {
                    router.route(annotation.delivery()).deliver(entry);
                }
            } else {
                router.route(annotation.delivery()).deliver(entry);
            }
        } catch (RuntimeException e) {
            if (Objects.nonNull((businessError))) {
                businessError.addSuppressed(e);
            } else {
                throw e;
            }
        }
    }

    /**
     * 当前线程事务活跃判定。
     */
    private boolean isTxActive() {
        return TransactionSynchronizationManager.isActualTransactionActive();
    }

    /**
     * 构造 26 字段条目（三快照红线：三开关缺省 false 默认零 payload）。
     */
    private OperationLogEntry buildEntry(ProceedingJoinPoint joinPoint, OperationLog annotation,
                                         LogRequestCollector.@Nullable Collected collected,
                                         @Nullable Object result, @Nullable Throwable businessError, long start) {
        UserInfo user = UserContext.getUser();
        AuditContext.Snapshot snapshot = AuditContext.current();
        return new OperationLogEntry(
                null,
                Objects.nonNull((user)) ? user.getTenantId() : null,
                Objects.nonNull((user)) ? user.getUserId() : null,
                Objects.nonNull((user)) ? user.getUsername() : null,
                Objects.nonNull((user)) ? user.getRealName() : null,
                annotation.module(),
                annotation.type().name(),
                // operationContent（AuditContext 第四位）设置时覆盖注解 desc——补充位语义
                resolveDesc(annotation, snapshot),
                Objects.nonNull(collected) ? emptyToNull(collected.pagePath()) : null,
                Objects.nonNull(collected) ? emptyToNull(collected.pageTitle()) : null,
                null,
                blankToNull(TraceContext.getTraceId()),
                Objects.nonNull(collected) ? collected.method() : null,
                Objects.nonNull(collected) ? collected.uri() : null,
                annotation.recordRequest() ? renderArgs(joinPoint.getArgs()) : null,
                annotation.recordResponse() && Objects.isNull(businessError)
                        ? LogMasker.mask(result, properties) : null,
                annotation.recordDiff() && Objects.nonNull(snapshot) ? snapshot.beforeData() : null,
                annotation.recordDiff() && Objects.nonNull(snapshot) ? snapshot.afterData() : null,
                annotation.recordDiff() && Objects.nonNull(snapshot) ? snapshot.diffData() : null,
                Objects.isNull(businessError),
                Objects.nonNull(businessError) ? errorCode(businessError) : null,
                Objects.nonNull(businessError) ? truncate(businessError.getMessage()) : null,
                Objects.nonNull(collected) ? emptyToNull(collected.clientIp()) : null,
                Objects.nonNull(collected)
                        ? LogRequestCollector.locate(collected.clientIp()) : null,
                Objects.nonNull(collected) ? emptyToNull(collected.userAgent()) : null,
                Objects.nonNull(collected) ? emptyToNull(collected.clientCode()) : null,
                System.currentTimeMillis() - start,
                LocalDateTime.now());
    }

    /**
     * 参数序列化（单参直脱敏 / 多参索引包装——不依赖 -parameters 编译参数，
     * 参数名不可靠时索引键恒稳定）。
     */
    /**
     * 操作描述解析（AuditContext.operationContent 显式设置时覆盖注解 desc
     * 业务自由文本补充位，；两者皆空返回 null）。
     */
    private String resolveDesc(OperationLog annotation, AuditContext.@Nullable Snapshot snapshot) {
        if (Objects.nonNull(snapshot) && StringUtils.hasText(snapshot.operationContent())) {
            return snapshot.operationContent();
        }
        return blankToNull(annotation.desc());
    }

    private String renderArgs(Object[] args) {
        if (Objects.isNull(args) || args.length == 0) {
            return null;
        }
        if (args.length == 1) {
            return LogMasker.mask(args[0], properties);
        }
        Map<String, Object> params = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i++) {
            params.put("arg" + i, args[i]);
        }
        return LogMasker.mask(params, properties);
    }

    private String errorCode(Throwable error) {
        if (error instanceof BaseException baseException) {
            return String.valueOf(baseException.getCode());
        }
        return error.getClass().getSimpleName();
    }

    private String truncate(@Nullable String message) {
        if (Objects.isNull(message)) {
            return null;
        }
        return message.length() <= properties.getMask().getMaxTextLength()
                ? message
                : message.substring(0, properties.getMask().getMaxTextLength()) + LogConstants.TRUNCATED_SUFFIX;
    }

    private static @Nullable String emptyToNull(@Nullable String value) {
        return Objects.isNull(value) || value.isEmpty() ? null : value;
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return !StringUtils.hasText(value) ? null : value;
    }
}
