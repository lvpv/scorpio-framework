package com.lvpb.scorpio.framework.job.registry;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.job.exception.JobReason;
import com.lvpb.scorpio.framework.job.spi.JobHandler;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JobHandler 白名单。code 来自注解 / code() / Spring Bean 名。
 *
 * @author lvpb
 */
@Slf4j
public class JobHandlerRegistry implements SmartInitializingSingleton {

    private final Map<String, JobHandler> beans;
    private final Map<String, JobHandler> directory = new LinkedHashMap<>();

    /**
     * @param beanFactory 收集全部 JobHandler Bean（含 Bean 名）
     */
    public JobHandlerRegistry(ListableBeanFactory beanFactory) {
        this(beanFactory.getBeansOfType(JobHandler.class));
    }

    /**
     * @param beans beanName → 处理器
     */
    public JobHandlerRegistry(Map<String, JobHandler> beans) {
        this.beans = beans == null ? Map.of() : beans;
        registerAll();
    }

    /**
     * 无 Bean 名时的测试构造。
     *
     * @param handlers 处理器
     */
    public JobHandlerRegistry(List<JobHandler> handlers) {
        Map<String, JobHandler> map = new LinkedHashMap<>();
        int i = 0;
        for (JobHandler handler : ObjectUtil.defaultIfNull(handlers, List.<JobHandler>of())) {
            map.put("handler" + i++, handler);
        }
        this.beans = map;
        registerAll();
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (directory.isEmpty()) {
            registerAll();
        }
        log.info("[scorpio][job] 处理器注册完成（{} 个 code）", directory.size());
    }

    private void registerAll() {
        directory.clear();
        beans.forEach((beanName, handler) -> {
            String code = JobHandlerNames.resolve(handler, beanName);
            JobHandler previous = directory.putIfAbsent(code, handler);
            if (ObjectUtil.isNotNull(previous)) {
                throw new FrameworkException(JobReason.JOB_HANDLER_DUPLICATE);
            }
        });
    }

    /**
     * @return 已注册 code
     */
    public List<String> codes() {
        return List.copyOf(directory.keySet());
    }

    /**
     * @param code 登记名
     * @return 处理器
     */
    public @Nullable JobHandler handlerOf(@Nullable String code) {
        return ObjectUtil.isNull(code) ? null : directory.get(code);
    }

    /**
     * @param code 配置引用
     */
    public void assertRegistered(@Nullable String code) {
        if (ObjectUtil.isNull(code) || !directory.containsKey(code)) {
            throw new FrameworkException(JobReason.JOB_HANDLER_NOT_FOUND);
        }
    }

    /**
     * @return 规模
     */
    public int size() {
        return directory.size();
    }
}
