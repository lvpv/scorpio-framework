package com.lvpb.scorpio.framework.job.spi;

import org.jspecify.annotations.Nullable;

/**
 * 任务执行结果（处理器返回值契约）。
 *
 * @param success 是否成功（false 进重试/告警链）
 * @param message 结果摘要（截断 2000 入日志）
 * @param data    附加数据（当前不落库——预留扩展位）
 * @author lvpb
 * @since 2026-12-02
 */
public record JobResult(boolean success, @Nullable String message, @Nullable Object data) {

    /**
     * 成功快捷构造。
     *
     * @return 成功结果
     */
    public static JobResult ok() {
        return new JobResult(true, null, null);
    }

    /**
     * 成功（带摘要）。
     *
     * @param message 摘要
     * @return 成功结果
     */
    public static JobResult ok(String message) {
        return new JobResult(true, message, null);
    }

    /**
     * 失败快捷构造（进退避重试链——若任务配了重试）。
     *
     * @param message 失败原因
     * @return 失败结果
     */
    public static JobResult fail(String message) {
        return new JobResult(false, message, null);
    }
}
