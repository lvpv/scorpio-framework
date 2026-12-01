package com.lvpb.scorpio.framework.log.aspect;

import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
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
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 操作日志切面（39 号 Q2——@annotation 切点，修 forge 全量拦截+URL 猜类型病灶）。
 *
 * <p><b>零负担语义</b>：未标注方法零织入零开销（切点匹配发生在启动期
 * 织入阶段）；类级注解覆盖全部公开方法（方法级显式标注优先——
 * 双切点 {@code !@annotation} 互斥防双织入双记录）。</p>
 *
 * <p><b>红线落地</b>（Q2 分层裁决）：recordRequest/recordResponse/recordDiff
 * 三开关缺省 false——默认零 payload；Header 黑名单（Authorization/Cookie/
 * Set-Cookie）在 LogMasker 层无条件生效（显式声明也不可越过）。</p>
 *
 * <p><b>SYNC 阻断语义</b>：同事务直写失败——有业务异常时 addSuppressed
 * 归并（业务异常优先不被覆盖），无业务异常时投递异常上抛阻断业务
 * （注解显式声明 SYNC 即接受此代价）。</p>
 *
 * <p><b>降级链</b>：RELIABLE 目标投递器缺席（mq 不在）→ ASYNC 降级
 * + WARN 采样（Q4 裁决——降档不降功能）。</p>
 *
 * @author lvpb
 */
@Aspect
public class OperationLogAspect {

    /**
     * 配置面
     */
    private final ScorpioLogProperties properties;

    /**
     * 投递路由器（批 4 重构——resolveDelivery 逻辑提取为公共件，监听器/LogService 共用）
     */
    private final LogDeliveryRouter router;

    /**
     * 独立事务投递模板（P1-30——businessError 非空时兜底；null=无事务管理器部署）
     */
    private final @Nullable TransactionTemplate standaloneDelivery;

    /**
     * 构造注入。
     *
     * @param properties 配置面
     * @param router     投递路由器
     */
    public OperationLogAspect(ScorpioLogProperties properties, LogDeliveryRouter router,
                               @Nullable PlatformTransactionManager transactionManager) {
        this.properties = properties;
        this.router = router;
        // P1-30：业务异常态的审计投递走 REQUIRES_NEW 独立事务——
        // 否则 SYNC 直写/RELIABLE 账本均随注定回滚的业务事务一起蒸发
        if (ObjectUtil.isNotNull(transactionManager)) {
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
     * <p>注：切点表达式字符串内的全限定类名是 AspectJ 语法必需
     * （CONVENTIONS §9——字符串字面量内类名串不可内联改写）。</p>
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
        HttpServletRequest request = currentRequest();
        if (ObjectUtil.isNotNull(request) && excluded(request.getRequestURI())) {
            return joinPoint.proceed();
        }
        long start = System.currentTimeMillis();
        LogRequestCollector.Collected collected =
                ObjectUtil.isNotNull(request) ? LogRequestCollector.collect(request) : null;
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
            // P1-30 修复：业务异常态走 REQUIRES_NEW 独立事务投递——finally 里的
            // 审计若随注定回滚的业务事务走（SYNC 直写同连接/RELIABLE 账本同事务），
            // 失败操作的审计将全部蒸发（与"异常/成功两态均落日志"契约相悖）
            if (ObjectUtil.isNotNull(businessError) && isTxActive()) {
                if (ObjectUtil.isNotNull(standaloneDelivery)) {
                    standaloneDelivery.executeWithoutResult(
                            status -> router.route(annotation.delivery()).deliver(entry));
                } else {
                    router.route(annotation.delivery()).deliver(entry);
                }
            } else {
                router.route(annotation.delivery()).deliver(entry);
            }
        } catch (RuntimeException e) {
            if (ObjectUtil.isNotNull(businessError)) {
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
                ObjectUtil.isNotNull(user) ? user.getTenantId() : null,
                ObjectUtil.isNotNull(user) ? user.getUserId() : null,
                ObjectUtil.isNotNull(user) ? user.getUsername() : null,
                ObjectUtil.isNotNull(user) ? user.getRealName() : null,
                annotation.module(),
                annotation.type().name(),
                // operationContent（AuditContext 第四位）设置时覆盖注解 desc——36 号卡 5.9 补充位语义
                resolveDesc(annotation, snapshot),
                ObjectUtil.isNotNull(collected) ? StrUtil.emptyToNull(collected.pagePath()) : null,
                ObjectUtil.isNotNull(collected) ? StrUtil.emptyToNull(collected.pageTitle()) : null,
                null,
                StrUtil.nullToEmpty(TraceContext.getTraceId()).isEmpty() ? null : TraceContext.getTraceId(),
                ObjectUtil.isNotNull(collected) ? collected.method() : null,
                ObjectUtil.isNotNull(collected) ? collected.uri() : null,
                annotation.recordRequest() ? renderArgs(joinPoint.getArgs()) : null,
                annotation.recordResponse() && ObjectUtil.isNull(businessError)
                        ? LogMasker.mask(result, properties) : null,
                annotation.recordDiff() && ObjectUtil.isNotNull(snapshot) ? snapshot.beforeData() : null,
                annotation.recordDiff() && ObjectUtil.isNotNull(snapshot) ? snapshot.afterData() : null,
                annotation.recordDiff() && ObjectUtil.isNotNull(snapshot) ? snapshot.diffData() : null,
                ObjectUtil.isNull(businessError),
                ObjectUtil.isNotNull(businessError) ? errorCode(businessError) : null,
                ObjectUtil.isNotNull(businessError) ? truncate(businessError.getMessage()) : null,
                ObjectUtil.isNotNull(collected) ? StrUtil.emptyToNull(collected.clientIp()) : null,
                ObjectUtil.isNotNull(collected)
                        ? LogRequestCollector.locate(collected.clientIp()) : null,
                ObjectUtil.isNotNull(collected) ? StrUtil.emptyToNull(collected.userAgent()) : null,
                ObjectUtil.isNotNull(collected) ? StrUtil.emptyToNull(collected.clientCode()) : null,
                System.currentTimeMillis() - start,
                LocalDateTime.now());
    }

    /**
     * 参数序列化（单参直脱敏 / 多参索引包装——不依赖 -parameters 编译参数，
     * 参数名不可靠时索引键恒稳定）。
     */
    /**
     * 操作描述解析（AuditContext.operationContent 显式设置时覆盖注解 desc
     * ——业务自由文本补充位，36 号卡 5.9；两者皆空返回 null）。
     */
    private String resolveDesc(OperationLog annotation, AuditContext.@Nullable Snapshot snapshot) {
        if (ObjectUtil.isNotNull(snapshot) && StrUtil.isNotBlank(snapshot.operationContent())) {
            return snapshot.operationContent();
        }
        return StrUtil.blankToDefault(annotation.desc(), null);
    }

    private String renderArgs(Object[] args) {
        if (ArrayUtil.isEmpty(args)) {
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

    /**
     * 错误码采集（BaseException 取业务码 / 其他取异常类名）。
     */
    private String errorCode(Throwable error) {
        if (error instanceof BaseException baseException) {
            return String.valueOf(baseException.getCode());
        }
        return error.getClass().getSimpleName();
    }

    /**
     * 错误消息截断（与脱敏快照同截断限——错误消息可能携带长栈信息）。
     */
    private String truncate(@Nullable String message) {
        if (ObjectUtil.isNull(message)) {
            return null;
        }
        return message.length() <= properties.getMask().getMaxTextLength()
                ? message
                : message.substring(0, properties.getMask().getMaxTextLength()) + LogConstants.TRUNCATED_SUFFIX;
    }

    /**
     * 排除路径判定（前缀匹配——验证码/健康检查等高频低值接口不产日志）。
     */
    private boolean excluded(String uri) {
        for (String path : properties.getOperation().getExcludePaths()) {
            if (uri.startsWith(path)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 当前请求（非请求线程返回 null——Job/MQ 触发的 Service 方法六件缺席）。
     */
    private @Nullable HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }
}
