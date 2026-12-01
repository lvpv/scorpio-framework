package com.lvpb.scorpio.framework.job.spi;

/**
 * 任务处理器 SPI（30 号 Q1/Q2——业务任务的唯一接入面）。
 *
 * <p><b>注册</b>：实现本接口并标注 {@link com.lvpb.scorpio.framework.job.spi.JobHandlerAnnotation}
 * （或直接 @Component——code() 即注册键）；code 全局唯一（重复启动失败）；
 * 任务配置只能引用注册目录内 code（RCE 防线——禁任意 Bean/Method 反射）。</p>
 *
 * <p><b>执行环境</b>：框架已注入 TenantContext/SERVICE 执行身份/traceId
 * （Q3 六步）——下游 mybatis 租户改写/cache 隔离全链自动正确。</p>
 *
 * @author lvpb
 */
public interface JobHandler {

    /**
     * 处理器 code（注册键——任务配置引用此值）。
     *
     * @return 全局唯一 code
     */
    String code();

    /**
     * 执行任务。
     *
     * @param context 执行上下文（租户/参数/traceId/重试计数）
     * @return 执行结果（fail 进退避重试链——若配置）
     */
    JobResult execute(JobContext context);
}
