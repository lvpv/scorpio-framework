package com.lvpb.scorpio.framework.job.registry;

import java.util.Objects;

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
 * @since 2026-12-02
 */
@Slf4j
public class JobHandlerRegistry implements SmartInitializingSingleton {

    private final Map<String, JobHandler> beans;
    private final Map<String, JobHandler> directory = new LinkedHashMap<>();
    private final @Nullable JobFeatureGate featureGate;

    /**
     * @param beanFactory 收集全部 JobHandler Bean（含 Bean 名）
     */
    public JobHandlerRegistry(ListableBeanFactory beanFactory) {
        this(beanFactory, null);
    }

    /**
     * @param beanFactory 收集全部 JobHandler Bean
     * @param featureGate 可选功能门禁
     */
    public JobHandlerRegistry(ListableBeanFactory beanFactory, @Nullable JobFeatureGate featureGate) {
        this(beanFactory.getBeansOfType(JobHandler.class), featureGate);
    }

    /**
     * @param beans beanName → 处理器
     */
    public JobHandlerRegistry(Map<String, JobHandler> beans) {
        this(beans, null);
    }

    /**
     * @param beans       beanName → 处理器
     * @param featureGate 可选功能门禁
     */
    public JobHandlerRegistry(Map<String, JobHandler> beans, @Nullable JobFeatureGate featureGate) {
        this.beans = Objects.isNull(beans) ? Map.of() : beans;
        this.featureGate = featureGate;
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
        for (JobHandler handler : Objects.requireNonNullElse(handlers, List.<JobHandler>of())) {
            map.put("handler" + i++, handler);
        }
        this.beans = map;
        this.featureGate = null;
        registerAll();
    }

    /**
     * 全部单例就绪后执行启动检查。
     */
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
            if (Objects.nonNull(featureGate) && !featureGate.allowRegister(handler, code)) {
                log.info("[scorpio][job] 功能未开放，跳过注册: {}", code);
                return;
            }
            JobHandler previous = directory.putIfAbsent(code, handler);
            if (Objects.nonNull(previous)) {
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
        return Objects.isNull(code) ? null : directory.get(code);
    }

    /**
     * @param code 配置引用
     */
    public void assertRegistered(@Nullable String code) {
        if (Objects.isNull(code) || !directory.containsKey(code)) {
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
