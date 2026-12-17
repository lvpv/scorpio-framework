package com.lvpb.scorpio.framework.excel.task;

/**
 * 任务取消信号（段边界检查命中 cancel_flag——编排方抛出终止执行链）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class ExcelTaskCanceledException extends RuntimeException {

    /**
     * 构造（无栈信号——取消是正常业务流非异常态，零栈开销）。
     */
    public ExcelTaskCanceledException() {
        super("任务已取消", null, false, false);
    }
}
