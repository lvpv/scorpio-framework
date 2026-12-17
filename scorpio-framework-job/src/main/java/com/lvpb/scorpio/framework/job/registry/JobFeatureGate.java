package com.lvpb.scorpio.framework.job.registry;

import com.lvpb.scorpio.framework.job.spi.JobHandler;

/**
 * 可选的功能门禁。plugin 不在 classpath 时没有实现，注册与执行保持原样。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public interface JobFeatureGate {

    /**
     * @param handler 处理器
     * @param code    登记名
     * @return false 表示不进入目录
     */
    boolean allowRegister(JobHandler handler, String code);

    /**
     * @param handler 处理器
     * @param code    登记名
     */
    void beforeExecute(JobHandler handler, String code);
}
