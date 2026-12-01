package com.lvpb.scorpio.framework.job.registry;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.job.exception.JobReason;
import com.lvpb.scorpio.framework.job.spi.JobHandler;
import com.lvpb.scorpio.framework.job.spi.JobHandlerAnnotation;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.SmartInitializingSingleton;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 任务处理器注册目录（30 号 Q2——RCE 防线的执行面）。
 *
 * <p>装配期收集全部 {@link JobHandler} Bean（注解值优先于 code() 返回值），
 * code 全局唯一（重复 fail-fast）；任务配置引用注册目录外 code 即拒
 * （{@link #assertRegistered}——写入与执行双校验）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class JobHandlerRegistry implements SmartInitializingSingleton {

    private final List<JobHandler> handlers;
    private final Map<String, JobHandler> directory = new LinkedHashMap<>();

    /**
     * 构造注入。
     *
     * @param handlers 容器内全部 JobHandler Bean
     */
    public JobHandlerRegistry(List<JobHandler> handlers) {
        this.handlers = handlers;
    }

    /**
     * 装配期注册（code 唯一性 fail-fast）。
     */
    @Override
    public void afterSingletonsInstantiated() {
        for (JobHandler handler : ObjectUtil.defaultIfNull(handlers, List.<JobHandler>of())) {
            String code = resolveCode(handler);
            if (StrUtil.isBlank(code)) {
                throw new IllegalStateException("JobHandler code 为空: " + handler.getClass().getName());
            }
            JobHandler previous = directory.putIfAbsent(code, handler);
            if (ObjectUtil.isNotNull(previous)) {
                throw new FrameworkException(JobReason.JOB_HANDLER_DUPLICATE);
            }
        }
        log.info("[scorpio][job] 处理器注册完成（{} 个 code）", directory.size());
    }

    /**
     * code 查处理器。
     *
     * @param code 注册 code
     * @return 处理器；null 未注册
     */
    public @Nullable JobHandler handlerOf(@Nullable String code) {
        return ObjectUtil.isNull(code) ? null : directory.get(code);
    }

    /**
     * 注册断言（配置引用校验——RCE 防线：未注册即拒）。
     *
     * @param code 配置引用的处理器 code
     * @throws BusinessException JOB_HANDLER_NOT_FOUND
     */
    public void assertRegistered(@Nullable String code) {
        if (ObjectUtil.isNull(code) || !directory.containsKey(code)) {
            throw new FrameworkException(JobReason.JOB_HANDLER_NOT_FOUND);
        }
    }

    /**
     * 目录规模（自知日志）。
     */
    public int size() {
        return directory.size();
    }

    private String resolveCode(JobHandler handler) {
        JobHandlerAnnotation annotation = handler.getClass().getAnnotation(JobHandlerAnnotation.class);
        if (ObjectUtil.isNotNull(annotation) && StrUtil.isNotBlank(annotation.value())) {
            return annotation.value();
        }
        return handler.code();
    }
}
