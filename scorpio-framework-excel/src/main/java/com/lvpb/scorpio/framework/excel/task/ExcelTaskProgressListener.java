package com.lvpb.scorpio.framework.excel.task;

/**
 * 任务进度监听（32 号 Q4/Q5——段边界的进度上报+取消检查锚）。
 *
 * <p><b>同一边界循环</b>（32 号记录 7）：分批导入的批间检查点与取消检查
 * 复用同一边界——编排方（ExcelService）在段边界调 {@link #onSegment}，
 * 任务执行器实现本接口做 updateProgress+心跳；{@link #isCanceled}
 * 在同边界查询任务行 cancel_flag，true 时编排方抛取消终止。</p>
 *
 * @author lvpb
 */
public interface ExcelTaskProgressListener {

    /**
     * 空实现（同步链路——无进度上报与取消）。
     */
    ExcelTaskProgressListener NOOP = new ExcelTaskProgressListener() {
        @Override
        public void onSegment(long processed, long success, long failed) {
        }

        @Override
        public boolean isCanceled() {
            return false;
        }
    };

    /**
     * 段边界回调（进度三计数快照——执行器更新任务行+心跳）。
     *
     * @param processed 已处理
     * @param success   成功
     * @param failed    失败
     */
    void onSegment(long processed, long success, long failed);

    /**
     * 取消检查（同边界——true 时编排方抛 {@link ExcelTaskCanceledException} 终止）。
     *
     * @return true 已请求取消
     */
    boolean isCanceled();
}
