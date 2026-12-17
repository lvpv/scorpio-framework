package com.lvpb.scorpio.framework.job.spi;

/**
 * 任务处理器。业务实现本接口并注册为 Spring Bean。
 *
 * <p>登记名：{@link JobHandlerAnnotation} 非空值 &gt; {@link #code()} 非空 &gt;
 * Spring Bean 名（默认类名首字母小写）。管理端提交任务时引用这个名字，
 * 由管理端 Service 写入台账并登记 Quartz——业务不要自己调调度 API。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface JobHandler {

    /**
     * 自定义处理器名。默认空，交给登记器按 Bean 名 / 类名解析。
     *
     * @return code；空=用 Bean 名
     */
    default String code() {
        return "";
    }

    /**
     * 执行任务。
     *
     * @param context 执行上下文
     * @return 结果（fail 且配置了重试则进退避）
     */
    JobResult execute(JobContext context);
}
