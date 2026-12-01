package com.lvpb.scorpio.framework.datasource.manager;

import cn.hutool.core.util.ObjectUtil;
import com.baomidou.dynamic.datasource.toolkit.DynamicDataSourceContextHolder;
import org.jspecify.annotations.NullMarked;
import org.springframework.core.task.TaskDecorator;

/**
 * 动态数据源线程上下文装饰器 —— 跨线程池传递数据源标识
 *
 * <p>仅对显式设置了此装饰器的线程池生效，不影响其他线程池。
 * 任务提交时捕获当前线程的数据源标识（ThreadLocal），
 * 任务执行前在工作线程中恢复，执行后清理。
 *
 * <p>当前线程未设置数据源标识时（peek 返回 null），
 * 装饰器直接放行，无任何额外操作。
 *
 * @author lvpb
 * @date 2026-09-08
 */
@NullMarked
public class DynamicDataSourceTaskDecorator implements TaskDecorator {

    /**
     * 装饰任务，使其在工作线程中继承提交线程的数据源标识
     *
     * @param runnable 原始任务
     * @return 装饰后的任务
     */
    @Override
    public Runnable decorate(Runnable runnable) {
        String dsKey = DynamicDataSourceContextHolder.peek();
        if (ObjectUtil.isNull(dsKey)) {
            return runnable;
        }
        return () -> {
            DynamicDataSourceContextHolder.push(dsKey);
            try {
                runnable.run();
            } finally {
                DynamicDataSourceContextHolder.poll();
            }
        };
    }
}
